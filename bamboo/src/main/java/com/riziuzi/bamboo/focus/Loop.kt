package com.riziuzi.bamboo.focus

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.EndReason
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.desk.DeskCheck
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.rest.NextWidget
import com.riziuzi.bamboo.rest.Rest
import com.riziuzi.bamboo.text.Subjects
import com.riziuzi.bamboo.ui.MainActivity
import com.riziuzi.bamboo.ui.Pal
import com.riziuzi.bamboo.voice.VoiceLog
import kotlinx.coroutines.launch

/**
 * The loop on Home: a block started by hand begins again by itself after a break, until the student ends it. A check-in
 * nobody answers ends the block, and with it the loop. A planned block has the right of way: the last round before it
 * is shortened, or left out when there is no room.
 */
object Loop {
    /** The breaks to choose from, in minutes. */
    val BREAKS = listOf(0, 5, 10, 15)
    const val BREAK = 5

    /** After so many rounds it ends by itself. */
    const val ROUNDS = 8
    private const val LEAST = 15
    private const val CODE = 4102
    private const val NOTE_ID = 46
    private const val TEST_BREAK_MS = 15_000L

    /** The round that begins after the break. */
    data class Next(val atUtc: Long, val minutes: Int, val plant: Int, val title: String?, val round: Int, val test: Boolean = false)

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("loop", Context.MODE_PRIVATE)

    fun on(ctx: Context) = prefs(ctx).getBoolean("on", false)
    fun setOn(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("on", on).apply(); if (!on) stop(ctx) }

    fun breakMinutes(ctx: Context) = prefs(ctx).getInt("break", BREAK)
    fun setBreak(ctx: Context, minutes: Int) = prefs(ctx).edit().putInt("break", minutes.coerceIn(0, 60)).apply()

    /** How long the round that begins at [startUtc] may be, when the next planned block begins at [plannedUtc]. Null: no room for one. */
    fun room(startUtc: Long, minutes: Int, plannedUtc: Long?): Int? {
        if (plannedUtc == null) return minutes
        val free = ((plannedUtc - startUtc) / 60_000L - 1).toInt()
        return if (free >= minutes) minutes else if (free >= LEAST) free else null
    }

    /** A block was started by hand: with the loop on, it is the first round. */
    fun begin(ctx: Context, blockId: String, test: Boolean = false) {
        stop(ctx)
        if (on(ctx) || test) prefs(ctx).edit().putString("block", blockId).putInt("round", 1).putBoolean("test", test).apply()
    }

    /** Whether [block] belongs to the loop and it goes on after it. */
    fun goesOn(ctx: Context, block: BlockRow): Boolean {
        val p = prefs(ctx)
        return p.getString("block", null) == block.clientEventId && (on(ctx) || p.getBoolean("test", false)) && block.plannedMinutes > 0 &&
            block.status != BlockStatus.IN_PROGRESS.name && block.endReason == EndReason.ALL_SESSIONS_DONE.name && block.completedSessions > 0 &&
            p.getInt("round", 1) < (if (p.getBoolean("test", false)) 2 else ROUNDS) && !Rest.resting(ctx)
    }

    fun next(ctx: Context): Next? {
        val p = prefs(ctx)
        val at = p.getLong("at", 0L)
        return if (at == 0L) null else Next(at, p.getInt("min", 25), p.getInt("plant", 0), p.getString("title", null), p.getInt("round", 1), p.getBoolean("test", false))
    }

    /** [block] is over: sets the next round, and gives it back. Null: the loop ends here. */
    suspend fun after(ctx: Context, block: BlockRow, now: Long = System.currentTimeMillis()): Next? {
        if (!goesOn(ctx, block)) { if (prefs(ctx).getString("block", null) == block.clientEventId) stop(ctx); return null }
        val test = prefs(ctx).getBoolean("test", false)
        val at = now + if (test) TEST_BREAK_MS else breakMinutes(ctx) * 60_000L
        val minutes = if (test) block.plannedMinutes else {
            val planned = DayPlan.upcoming(ctx, DayPlan.real(ctx, BambooDb.get(ctx).dao().plan()).filter { !Rest.holds(ctx, it, now) }, now)?.startUtc
            room(at, maxOf(block.plannedMinutes, prefs(ctx).getInt("full", 0)), planned) ?: run { stop(ctx); return null }
        }
        val round = prefs(ctx).getInt("round", 1) + 1
        prefs(ctx).edit().putLong("at", at).putInt("min", minutes).putInt("plant", block.plant).putString("title", block.title).putInt("round", round)
            .putInt("full", maxOf(block.plannedMinutes, prefs(ctx).getInt("full", 0))).apply()
        val n = next(ctx)!!
        if (at > now) { setAlarm(ctx, at); runCatching { ctx.getSystemService(NotificationManager::class.java).notify(NOTE_ID, note(ctx, n)) } }
        VoiceLog.add("loop:break:$round")
        return n
    }

    /** The break is over, or was ended by a tap. */
    suspend fun go(ctx: Context) {
        val n = next(ctx) ?: return
        clear(ctx)
        val dao = BambooDb.get(ctx).dao()
        if (dao.runningBlock() != null || Rest.resting(ctx)) { stop(ctx); return }
        val run = if (n.test) FocusEngine.startTest(ctx, n.plant, 15_000L) ?: return else FocusEngine.start(ctx, n.minutes, plant = n.plant, title = n.title, subject = n.title?.takeIf { it in Subjects.list(ctx) } ?: Subjects.chosen(ctx))
        prefs(ctx).edit().putString("block", run).apply()
        n.title?.let { t -> if (t in Subjects.list(ctx)) Subjects.choose(ctx, t) }
        FocusService.start(ctx)
        DeskCheck.goOn(ctx, run)
        com.riziuzi.bamboo.ui.UiSounds.start(ctx)
        VoiceLog.add("loop:round:${n.round}")
    }

    /** No further round. */
    fun stop(ctx: Context) {
        val waiting = next(ctx) != null
        clear(ctx)
        prefs(ctx).edit().remove("block").remove("round").remove("full").remove("test").apply()
        if (waiting) { DeskCheck.stop(ctx); NextWidget.refresh(ctx) }
    }

    private fun clear(ctx: Context) {
        prefs(ctx).edit().remove("at").apply()
        ctx.getSystemService(AlarmManager::class.java)?.cancel(tap(ctx, GO, CODE))
        runCatching { ctx.getSystemService(NotificationManager::class.java).cancel(NOTE_ID) }
    }

    /** The phone was off, or Bamboo was closed: a break that is still running keeps its alarm, an old one is forgotten. */
    fun recover(ctx: Context, now: Long = System.currentTimeMillis()) {
        val n = next(ctx) ?: return
        if (now - n.atUtc > 10 * 60_000L) stop(ctx) else setAlarm(ctx, maxOf(n.atUtc, now + 1_000L))
    }

    private fun setAlarm(ctx: Context, at: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = tap(ctx, GO, CODE)
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setAlarmClock(AlarmManager.AlarmClockInfo(at, open(ctx)), pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    private fun open(ctx: Context) = PendingIntent.getActivity(
        ctx, CODE + 1, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun tap(ctx: Context, action: String, code: Int) = PendingIntent.getBroadcast(
        ctx, code, Intent(ctx, LoopReceiver::class.java).setAction(action), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    internal fun note(ctx: Context, n: Next): Notification = with(com.riziuzi.bamboo.notify.Notes) {
        Notifications.ensureChannels(ctx)
        val what = "${n.title ?: "The next block"} starts automatically."
        NotificationCompat.Builder(ctx, "focus").setSmallIcon(R.drawable.ic_stat_bamboo).setColor(0xFF2BA379.toInt())
            .setContentTitle("Break").setContentText(what).dressed(ctx, Pal.KON_TEA, null, what)
            .setOngoing(true).setSilent(true).setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setContentIntent(open(ctx))
            .setWhen(n.atUtc).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
            .setTimeoutAfter((n.atUtc - System.currentTimeMillis()).coerceAtLeast(1_000L) + 60_000L)
            .addAction(0, "Start now", tap(ctx, GO, CODE + 2)).addAction(0, "Stop for today", tap(ctx, STOP, CODE + 3)).build()
    }

    internal const val GO = "com.riziuzi.bamboo.LOOP_GO"
    internal const val STOP = "com.riziuzi.bamboo.LOOP_STOP"
}

/** The end of the break, and the two buttons on its note. */
class LoopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val done = goAsync()
        CheckIns.scope.launch { try { if (intent.action == Loop.STOP) Loop.stop(app) else Loop.go(app) } finally { done.finish() } }
    }
}
