package com.riziuzi.bamboo.focus

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.ui.CheckInActivity
import com.riziuzi.bamboo.voice.VoiceLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Utho's check-in, used for Bamboo's 30-minute voice check: when a session ends, a pop-up opens by itself (also
 * over the lock screen, turning the screen on), plays the soft bowl sound when the mic is really listening, shows
 * the words as they are heard, and saves the subject and mood. Saying nothing ends the block (handbook Ch 2).
 */
object CheckIns {
    /** Extra time for the screen to wake and the pop-up to open before an unseen check-in counts as unanswered. */
    const val GRACE_MS = 90_000L

    /** The phone did not let the pop-up open: then there is only its notification to tap, and that takes longer. */
    const val TAP_GRACE_MS = 5 * 60_000L

    /** After this long without the pop-up, the notification is given a sound of its own. */
    const val NUDGE_MS = 5_000L
    private const val NOTIF_ID = 43

    /**
     * A new channel id: Android keeps an old channel's settings for good, so a phone that once had "checkin" at a
     * lower importance (or hidden on the lock screen) would never show the check-in there again.
     */
    private const val CHANNEL = "checkin_lock"
    private const val OLD_CHANNEL = "checkin"

    /** The same note, but heard and felt: used only when the pop-up could not open by itself. */
    private const val TAP_CHANNEL = "checkin_tap"

    /** Writes that must finish even when the pop-up closes right after. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** "blockId#index" of the check-in whose pop-up is on screen; from then on the pop-up decides. */
    @Volatile var shownKey: String? = null

    /** The check-in whose page made room for a phone call: it opens again when the call is over ([FocusService]). */
    @Volatile var later: String? = null

    /** The check-in that no longer waits for the call: the call has the microphone, so this one is answered by typing. */
    @Volatile var typed: String? = null

    /** When the page of a check-in last opened. */
    @Volatile var pageAt = 0L

    /** When a check-in last woke the phone (that is not a pick-up). */
    @Volatile var openedAt = 0L

    fun key(blockId: String, index: Int) = "$blockId#$index"

    private fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        runCatching { nm.deleteNotificationChannel(OLD_CHANNEL) }
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Voice check-ins", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Opens the check-in every 30 minutes, also on the lock screen."
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(TAP_CHANNEL, "Check-in, if it cannot open automatically", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "One sound. Tap to open the check-in."
                enableVibration(true)
                setBypassDnd(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
    }

    /** What the phone allows right now, for the voice log: locked, full-screen allowed, may open over other apps. */
    private fun state(ctx: Context): String {
        val locked = ctx.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        val fsi = if (Build.VERSION.SDK_INT >= 34) ctx.getSystemService(NotificationManager::class.java).canUseFullScreenIntent() else true
        val overlay = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(ctx)
        return "locked=$locked fsi=$fsi overlay=$overlay"
    }

    /**
     * Can the pop-up open without a tap right now? Over a locked or dark phone the full-screen notification opens it;
     * while the phone is in use only "Display over other apps" lets it (or Bamboo itself being on the screen).
     */
    fun opensItself(ctx: Context): Boolean {
        if (com.riziuzi.bamboo.ui.shown || Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(ctx)) return true
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val dark = ctx.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true || ctx.getSystemService(PowerManager::class.java)?.isInteractive == false
        return dark && nm.areNotificationsEnabled() && (Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent())
    }

    /**
     * Shows the pop-up, the way the wake-up alarm does ([com.riziuzi.bamboo.sleep.ScreenPop]): the screen is lit, a
     * one-pixel window goes up first (Android 15 and later ask for one on the screen), then it opens, also over the
     * lock screen. The full-screen notification stands behind it for phones without that permission.
     */
    fun open(ctx: Context, blockId: String, index: Int, sessions: Int) {
        openedAt = System.currentTimeMillis()
        com.riziuzi.bamboo.ui.BackToDark.wasOff = ctx.getSystemService(PowerManager::class.java)?.isInteractive == false
        ensureChannel(ctx)
        VoiceLog.add("checkin:open ${state(ctx)}")
        // In the hand the page opens at once, and its note would only lie on top of it. If it does not open, [nudge] shows the note.
        if (!opensInHand(ctx)) post(ctx, blockId, index, CHANNEL)
        com.riziuzi.bamboo.sleep.ScreenPop.open(ctx, page(ctx, blockId, index))
    }

    /** The same way for a test: over the lock screen as well, and nothing is saved. */
    fun openTest(ctx: Context) {
        openedAt = System.currentTimeMillis()
        com.riziuzi.bamboo.ui.BackToDark.wasOff = ctx.getSystemService(PowerManager::class.java)?.isInteractive == false
        ensureChannel(ctx)
        VoiceLog.add("checkin:test ${state(ctx)}")
        val i = CheckInActivity.test(ctx)
        val pi = PendingIntent.getActivity(ctx, NOTIF_ID + 9, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = note(ctx).setPriority(NotificationCompat.PRIORITY_MAX).setCategory(NotificationCompat.CATEGORY_ALARM).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(pi, true).setContentIntent(pi).setAutoCancel(true).build()
        fun show() { runCatching { ctx.getSystemService(NotificationManager::class.java).notify(NOTIF_ID, n) } }
        val began = openedAt
        if (opensInHand(ctx)) android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ if (pageAt < began) show() }, NUDGE_MS) else show()
        com.riziuzi.bamboo.sleep.ScreenPop.open(ctx, i)
    }

    /** The phone is in use and unlocked, and it lets the page open over whatever is on the screen. */
    private fun opensInHand(ctx: Context): Boolean =
        ctx.getSystemService(PowerManager::class.java)?.isInteractive == true &&
            ctx.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false && opensItself(ctx)

    /** The page that asks: the usual check-in, or the one question after ten minutes ([Back]). */
    fun page(ctx: Context, blockId: String, index: Int): Intent =
        if (Back.isTen(ctx, blockId)) com.riziuzi.bamboo.ui.GoOnActivity.intent(ctx, blockId, index) else CheckInActivity.timed(ctx, blockId, index)

    /** The pop-up is still not there: once more, and the note is heard this time. */
    fun nudge(ctx: Context, blockId: String, index: Int) {
        VoiceLog.add("checkin:$index:not-open ${state(ctx)}")
        cancel(ctx)
        post(ctx, blockId, index, TAP_CHANNEL)
        com.riziuzi.bamboo.sleep.ScreenPop.open(ctx, page(ctx, blockId, index))
    }

    private fun post(ctx: Context, blockId: String, index: Int, channel: String) {
        if (Back.isTen(ctx, blockId)) { runCatching { ctx.getSystemService(NotificationManager::class.java).notify(NOTIF_ID, tenNote(ctx, blockId, index, channel)) }; return }
        val pi = PendingIntent.getActivity(
            ctx, NOTIF_ID, CheckInActivity.timed(ctx, blockId, index), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val write = PendingIntent.getBroadcast(
            ctx, NOTIF_ID, Intent(ctx, CheckInReply::class.java).putExtra(CheckInActivity.EXTRA_BLOCK, blockId).putExtra(CheckInActivity.EXTRA_INDEX, index),
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0,
        )
        val n = note(ctx, channel)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(pi, true)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .addAction(0, "Speak", pi)
            .addAction(NotificationCompat.Action.Builder(0, "Write", write).addRemoteInput(androidx.core.app.RemoteInput.Builder(CheckInReply.WORDS).setLabel("I worked on …").build()).build())
            .build()
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(NOTIF_ID, n) }
    }

    /** After ten minutes: go on or stop, also straight from the note. */
    private fun tenNote(ctx: Context, blockId: String, index: Int, channel: String): Notification {
        val pi = PendingIntent.getActivity(ctx, NOTIF_ID, page(ctx, blockId, index), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        fun say(on: Boolean) = PendingIntent.getBroadcast(
            ctx, NOTIF_ID + if (on) 7 else 8, Intent(ctx, GoOnReply::class.java).putExtra(CheckInActivity.EXTRA_BLOCK, blockId).putExtra(CheckInActivity.EXTRA_INDEX, index).putExtra("on", on),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return with(com.riziuzi.bamboo.notify.Notes) {
            NotificationCompat.Builder(ctx, channel).setSmallIcon(R.drawable.ic_stat_bamboo).setColor(0xFF2BA379.toInt())
                .setContentTitle("10 minutes completed").setContentText("Continue or stop?")
                .dressed(ctx, com.riziuzi.bamboo.ui.Pal.KON_LOOK, null, "Continue or stop?")
        }.setPriority(NotificationCompat.PRIORITY_MAX).setCategory(NotificationCompat.CATEGORY_ALARM).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(pi, true).setContentIntent(pi).setAutoCancel(true).addAction(0, "Continue", say(true)).addAction(0, "Stop", say(false)).build()
    }

    /** It never says that it listens: only the open page does, and that page takes this note away. */
    private fun note(ctx: Context, channel: String = CHANNEL) = with(com.riziuzi.bamboo.notify.Notes) {
        NotificationCompat.Builder(ctx, channel).setSmallIcon(R.drawable.ic_stat_bamboo).setColor(0xFF2BA379.toInt())
            .setContentTitle("What did you study?").setContentText("Tap, then speak.")
            .dressed(ctx, com.riziuzi.bamboo.ui.Pal.KON_LOOK, null, "Tap, then speak.")
    }

    /** An answer written into the notification itself: understood like a typed one on the page. */
    suspend fun written(ctx: Context, blockId: String, index: Int, said: String) {
        if (said.isBlank()) return
        val words = com.riziuzi.bamboo.voice.VoiceSettings.note(ctx, listOf(said))
        val heard = if ((com.riziuzi.bamboo.text.YesNo.of(said) ?: com.riziuzi.bamboo.text.YesNo.of(words)) == com.riziuzi.bamboo.text.YesNo.Said.NO) Heard.No else {
            val subjects = com.riziuzi.bamboo.text.Subjects.list(ctx)
            val tag = com.riziuzi.bamboo.text.Subjects.classifier(ctx).classify("$said $words").best ?: com.riziuzi.bamboo.text.Subjects.chosen(ctx)?.takeIf { it in subjects }
            Heard.Words(words, (System.currentTimeMillis() - openedAt).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(), tag, com.riziuzi.bamboo.text.Moods.detect(words) ?: com.riziuzi.bamboo.text.Moods.detect(said))
        }
        VoiceLog.add("checkin:$index:written")
        FocusEngine.onCheckIn(ctx, blockId, index, heard)
        // Android keeps a note that was answered in place until it is updated: it says what was understood, and leaves.
        kotlinx.coroutines.delay(700)
        ensureChannel(ctx)
        val no = heard == Heard.No
        val thanks = with(com.riziuzi.bamboo.notify.Notes) {
            NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_stat_bamboo).setColor(0xFF2BA379.toInt())
                .setContentTitle("Answer saved").setContentText(words)
                .dressed(ctx, if (no) com.riziuzi.bamboo.ui.Pal.KON_TEA else com.riziuzi.bamboo.ui.Pal.KON_CHEER, null, words)
        }.setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setOnlyAlertOnce(true).setTimeoutAfter(4000).build()
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(NOTIF_ID, thanks) }
    }

    /** The check-in's note as it looks, for Test › All notifications. */
    fun sample(ctx: Context): Notification { ensureChannel(ctx); return note(ctx).setAutoCancel(true).build() }

    fun cancel(ctx: Context) {
        runCatching { ctx.getSystemService(NotificationManager::class.java).cancel(NOTIF_ID) }
    }

    /** Opens the check-in that is waiting now (from the notification or the grove screen). */
    fun reopen(ctx: Context, blockId: String, index: Int) {
        runCatching { ctx.startActivity(page(ctx, blockId, index)) }
    }
}

/** "Go on" and "Stop here" on the note after ten minutes. */
class GoOnReply : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val block = intent.getStringExtra(CheckInActivity.EXTRA_BLOCK) ?: return
        val done = goAsync()
        CheckIns.scope.launch { try { Back.answer(context.applicationContext, block, intent.getIntExtra(CheckInActivity.EXTRA_INDEX, 0), intent.getBooleanExtra("on", false)) } finally { done.finish() } }
    }
}

/** "Write" on the check-in's notification. */
class CheckInReply : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val said = androidx.core.app.RemoteInput.getResultsFromIntent(intent)?.getCharSequence(WORDS)?.toString().orEmpty()
        val block = intent.getStringExtra(CheckInActivity.EXTRA_BLOCK) ?: return
        val index = intent.getIntExtra(CheckInActivity.EXTRA_INDEX, -1)
        val done = goAsync()
        CheckIns.scope.launch { try { CheckIns.written(context.applicationContext, block, index, said) } finally { done.finish() } }
    }

    companion object { const val WORDS = "words" }
}
