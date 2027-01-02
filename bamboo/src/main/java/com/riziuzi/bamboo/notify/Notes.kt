package com.riziuzi.bamboo.notify

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.core.app.NotificationCompat
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.focus.Attendance
import com.riziuzi.bamboo.focus.Back
import com.riziuzi.bamboo.focus.CheckIns
import com.riziuzi.bamboo.focus.GoOn
import com.riziuzi.bamboo.focus.GoOnTap
import com.riziuzi.bamboo.focus.Notifications
import com.riziuzi.bamboo.phone.Touches
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.rest.NextWidget
import com.riziuzi.bamboo.rest.Rest
import com.riziuzi.bamboo.ui.MainActivity
import com.riziuzi.bamboo.ui.Pal
import com.riziuzi.bamboo.ui.shown
import com.riziuzi.bamboo.voice.VoiceLog
import com.riziuzi.bamboo.web.Choices
import com.riziuzi.bamboo.web.Coaches
import com.riziuzi.bamboo.web.WebState
import com.riziuzi.bamboo.world.IslandRule
import com.riziuzi.bamboo.world.IslandState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Bamboo's notifications, each from the friend it belongs to: one short line, a picture where it says more, silent
 * unless something has to be answered or bedtime comes. Only bedtime is said while Bamboo itself is on the screen, and
 * never more than one comes from the village in a day. Settings › Notifications turns each kind off. The running block and the alarm draw theirs in
 * their own services, with the pictures from here.
 */
object Notes {
    private const val PLAN = "plan_note"
    private const val END = "ended"
    private const val DAY = "day_note"
    private const val WORLD = "village"
    private const val APPS = "apps"
    private const val BACK = "back"
    private const val BED = "bedtime"

    private const val SOON_ID = 61
    private const val END_ID = 62
    private const val PASS_ID = 63
    private const val WORLD_ID = 64
    private const val STORY_ID = 65
    private const val MORNING_ID = 66
    private const val HOUSE_ID = 67
    private const val BACK_ID = 68
    private const val WIDGET_ID = 69
    private const val LATE_ID = 70
    private const val NO_ALARM_ID = 71
    private const val PAY_ID = 72
    private const val BED_ID = 73
    private const val TRY_ID = 9000
    private const val ALARM_CODE = 6200

    // ------------------------------------------------------------------ pictures

    /** A friend's first picture, for a notification's corner. */
    fun face(ctx: Context, pal: Pal, frame: Int = 0): Bitmap? {
        if (!Choices.friends(ctx)) return null
        return runCatching {
            val o = BitmapFactory.Options().apply { inScaled = false }
            val sheet = BitmapFactory.decodeResource(ctx.resources, pal.sheet, o)
            val s = sheet.width / Pal.COLUMNS
            val out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
            android.graphics.Canvas(out).drawBitmap(sheet, Rect(frame % Pal.COLUMNS * s, frame / Pal.COLUMNS * s, (frame % Pal.COLUMNS + 1) * s, (frame / Pal.COLUMNS + 1) * s), Rect(0, 0, s, s), null)
            sheet.recycle()
            out
        }.getOrNull()
    }

    fun picture(ctx: Context, @DrawableRes id: Int): Bitmap? = runCatching { BitmapFactory.decodeResource(ctx.resources, id, BitmapFactory.Options().apply { inScaled = false }) }.getOrNull()

    /** [pic] when the note is opened, [pal] in its corner when it is folded. */
    fun NotificationCompat.Builder.dressed(ctx: Context, pal: Pal, @DrawableRes pic: Int? = null, text: String = ""): NotificationCompat.Builder {
        val f = face(ctx, pal)
        if (f != null) setLargeIcon(f)
        val p = if (pic != null && Choices.friends(ctx)) picture(ctx, pic) else null
        if (p != null) setStyle(NotificationCompat.BigPictureStyle().bigPicture(p).bigLargeIcon(null as Bitmap?).setSummaryText(text))
        else if (text.isNotEmpty()) setStyle(NotificationCompat.BigTextStyle().bigText(text))
        return this
    }

    // ------------------------------------------------------------------ the kinds

    private fun channel(ctx: Context, id: String, name: String, what: String, level: Int, buzz: Boolean = false) {
        if (Build.VERSION.SDK_INT < 26) return
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(id, name, level).apply { description = what; setSound(null, null); enableVibration(buzz); setShowBadge(false) },
        )
    }

    /**
     * Bedtime has a soft sound, without a banner over what is on the screen, and without a buzz. The sound is the closing bowl,
     * by its name: a channel keeps the sound it was made with, and numbers change with every build. It is also heard while
     * Bamboo's own Do Not Disturb of the night is on; while the student's own is on, the note is silent ([quietly]).
     */
    private fun bedChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(BED, "Bedtime", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "5 minutes before bedtime, and when it begins. One soft sound."
                setSound(Uri.parse("android.resource://${ctx.packageName}/raw/snd_bowl_close"), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                enableVibration(false)
                setBypassDnd(true)
                setShowBadge(false)
            },
        )
    }

    /** Bedtime is said in the drawer only, never on the lock screen, and without a sound if the student wants silence. */
    private fun NotificationCompat.Builder.quietly(ctx: Context) = setVisibility(NotificationCompat.VISIBILITY_SECRET).setSilent(com.riziuzi.bamboo.phone.Quiet.silent(ctx))

    private fun open(ctx: Context, where: String?, code: Int): PendingIntent = PendingIntent.getActivity(
        ctx, code, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP).apply { if (where != null) putExtra("open", where) },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun base(ctx: Context, ch: String, title: String, text: String, where: String?, code: Int): NotificationCompat.Builder {
        when (ch) {
            PLAN -> channel(ctx, PLAN, "Before a block", "5 minutes before a planned block starts.", NotificationManager.IMPORTANCE_DEFAULT, buzz = true)
            END -> channel(ctx, END, "Block results", "When a block ends.", NotificationManager.IMPORTANCE_LOW)
            DAY -> channel(ctx, DAY, "Morning and evening", "After the alarm, and when your daily story is ready.", NotificationManager.IMPORTANCE_LOW)
            WORLD -> channel(ctx, WORLD, "World", "When the state of your world changes.", NotificationManager.IMPORTANCE_LOW)
            BACK -> channel(ctx, BACK, "Missed blocks", "When a block was stopped or missed.", NotificationManager.IMPORTANCE_DEFAULT, buzz = true)
            BED -> bedChannel(ctx)
            APPS -> channel(ctx, APPS, "Blocked apps", "While a blocked app is open for 5 minutes.", NotificationManager.IMPORTANCE_LOW)
        }
        return NotificationCompat.Builder(ctx, ch).setSmallIcon(R.drawable.ic_stat_bamboo).setColor(0xFF2BA379.toInt()).setContentTitle(title).setContentText(text)
            .setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setContentIntent(open(ctx, where, code)).setGroup("$ch$code")
    }

    private fun post(ctx: Context, id: Int, n: Notification) {
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(id, n) }.onFailure { VoiceLog.add("note:$id:${it.javaClass.simpleName}") }
    }

    private fun hide(ctx: Context, id: Int) { runCatching { ctx.getSystemService(NotificationManager::class.java).cancel(id) } }

    /** While the widget is on the home screen it says all this, so these notes stay away, unless somebody wants both. */
    internal fun inWidget(ctx: Context) = NextWidget.ids(ctx).isNotEmpty() && !Choices.on(ctx, "nboth")

    /** Without the widget every one of these notes can be exchanged for it. */
    private fun NotificationCompat.Builder.exchange(ctx: Context): NotificationCompat.Builder {
        if (NextWidget.canOffer(ctx)) addAction(0, "Use the widget instead", open(ctx, "widget", WIDGET_ID))
        return this
    }

    /** The third note of this kind is followed, once, by the offer to have a widget instead of notes. */
    private fun counted(ctx: Context) {
        val n = (Choices.text(ctx, "notecount").toIntOrNull() ?: 0) + 1
        Choices.setText(ctx, "notecount", n.toString())
        if (n < 3 || Choices.flag(ctx, "widgetnoted") || !NextWidget.canOffer(ctx)) return
        Choices.setFlag(ctx, "widgetnoted", true)
        post(ctx, WIDGET_ID, widgetNote(ctx))
    }

    // ------------------------------------------------------------------ what each one says

    private fun widgetNote(ctx: Context): Notification = "The home screen widget shows your next block. These notifications then stop.".let { t ->
        base(ctx, DAY, "Fewer notifications", t, "widget", WIDGET_ID).dressed(ctx, Pal.PAN_THINK, null, t).addAction(0, "Add the widget", open(ctx, "widget", WIDGET_ID)).build()
    }

    private fun backNote(ctx: Context, o: Back.Offer, broke: Int? = null): Notification {
        val (title, text) = Back.words(o, broke)
        val pal = when (o.step) { Back.Step.EASY -> Pal.KON_WAVE; Back.Step.OTHER -> Pal.KON_THINK; Back.Step.WORDS -> Pal.PAN_LOVE }
        return base(ctx, BACK, title, text, "help", BACK_ID).dressed(ctx, pal, null, text)
            .addAction(0, "Start 10 minutes", open(ctx, "ten", BACK_ID + 100)).exchange(ctx).build()
    }

    private fun soonNote(ctx: Context, name: String, sleep: Boolean, at: Long, night: Boolean = false): Notification {
        // Something is still off that the block needs: say it now, while there is time to turn it on.
        val ready = com.riziuzi.bamboo.ui.gateReady(ctx, if (sleep) com.riziuzi.bamboo.ui.GatePurpose.SLEEP else com.riziuzi.bamboo.ui.GatePurpose.PLANNED)
        val text = if (!ready) (if (sleep) "The alarm needs one more permission. Tap to allow it." else "Check-ins need one more permission. Tap to allow it.")
        else if (sleep) "Place the phone face down. The alarm is set." else "Starts automatically. Place the phone on the table."
        return base(ctx, if (night) BED else PLAN, if (sleep) "Sleep in ${DayPlan.REMIND_MINUTES} minutes" else "$name in ${DayPlan.REMIND_MINUTES} minutes", text, if (ready) null else if (sleep) "gate_sleep" else "gate_plan", SOON_ID)
            // The widget does not take the place of bedtime.
            .run { if (night) quietly(ctx) else exchange(ctx) }
            .dressed(ctx, if (sleep) Pal.FUKU_TEA else Pal.KON_WAVE, if (sleep) R.drawable.n_sleep else R.drawable.n_soon, text)
            .setWhen(at).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true).setTimeoutAfter((at - System.currentTimeMillis()).coerceIn(1_000L, 600_000L)).build()
    }

    /** The night has begun: put the phone down now, and this is when the alarm rings, or what keeps it from ringing. */
    private fun bedNote(ctx: Context, wake: Long, off: Boolean): Notification {
        val alarm = if (off) "No alarm this morning." else com.riziuzi.bamboo.sleep.AlarmCheck.first(ctx, wake)?.let { "${it.title}. ${it.text}" } ?: "The alarm rings at ${com.riziuzi.bamboo.sleep.SleepService.timeText(wake)}."
        val text = "Place the phone face down. $alarm"
        return base(ctx, BED, "Bedtime", text, null, BED_ID).quietly(ctx).dressed(ctx, Pal.FUKU_TEA, R.drawable.n_sleep, text).setTimeoutAfter(15 * 60_000L).build()
    }

    /** Still awake, and little of the night is left: does the student want the alarm later, only this once? */
    private fun lateNote(ctx: Context, now: Long, wake: Long): Notification {
        val at = com.riziuzi.bamboo.sleep.SleepService.timeText(wake)
        val text = "The alarm rings at $at. Sleep from now: ${com.riziuzi.bamboo.core.LateRule.span(com.riziuzi.bamboo.core.LateRule.left(now, wake))}."
        val page = PendingIntent.getActivity(ctx, LATE_ID, com.riziuzi.bamboo.sleep.LaterActivity.intent(ctx), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        // Do Not Disturb is on in the night, and this note is for somebody who still uses the phone: it is heard like bedtime.
        return base(ctx, BED, "Do you want to delay the alarm?", text, null, LATE_ID).quietly(ctx).dressed(ctx, Pal.FUKU_TEA, null, text).setContentIntent(page)
            .addAction(0, "Choose a time", page).setTimeoutAfter((wake - now).coerceIn(60_000L, 3 * 3_600_000L)).build()
    }

    /** The night was ended by hand before its alarm: there is none now, and one touch sets it again. */
    private fun noAlarmNote(ctx: Context, wake: Long): Notification {
        val at = com.riziuzi.bamboo.sleep.SleepService.timeText(wake)
        val text = "You ended the sleep, so the alarm is off."
        val again = PendingIntent.getBroadcast(
            ctx, NO_ALARM_ID, Intent(ctx, com.riziuzi.bamboo.sleep.WakeReceiver::class.java).setAction(com.riziuzi.bamboo.sleep.WakeReceiver.ACTION_AGAIN).putExtra(com.riziuzi.bamboo.sleep.WakeReceiver.EXTRA_AT, wake),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return base(ctx, BACK, "No alarm at $at", text, "home", NO_ALARM_ID).dressed(ctx, Pal.FUKU_TEA, null, text)
            .addAction(0, "Set the alarm again", again).setTimeoutAfter((wake - System.currentTimeMillis()).coerceAtLeast(60_000L)).build()
    }

    /** Before the free days end: what is paid, when, and that it can still be cancelled. */
    private fun paymentNote(ctx: Context, first: Long, price: String): Notification {
        val day = java.time.Instant.ofEpochMilli(first).atZone(ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("d MMMM", java.util.Locale.ENGLISH))
        val text = "$price on $day. You can cancel in Google Play."
        return base(ctx, DAY, "First payment in ${com.riziuzi.bamboo.pay.Pro.REMIND_DAYS} days", text, "pro", PAY_ID).dressed(ctx, Pal.POKO_LOOK, null, text).build()
    }

    private fun phoneOffNote(ctx: Context, wake: Long): Notification {
        val text = "The phone was off at ${com.riziuzi.bamboo.sleep.SleepService.timeText(wake)}."
        return base(ctx, BACK, "The alarm did not ring", text, "home", NO_ALARM_ID).dressed(ctx, Pal.TOKI_STRICT, null, text).build()
    }

    private fun skippedNote(ctx: Context, name: String): Notification {
        val text = "Another block was still running. Tap to start it from Home."
        return base(ctx, PLAN, "$name did not start", text, "home", SOON_ID).dressed(ctx, Pal.KON_SHRUG, null, text).build()
    }

    /** How a block ended. Null: nothing worth a note (stopped by hand, or in its first seconds). */
    internal fun endWords(reason: String?, complete: Boolean, name: String, minutes: Int, coins: Int, touches: Int): Pair<String, String>? = when {
        complete -> "$name completed" to ("Time: ${Coaches.span(minutes)}. Coins: $coins." + if (touches == 0) " Phone not used." else "")
        reason == "NO_VOICE_REPLY" -> "$name stopped" to "No answer at the check-in. Completed time is saved."
        reason == "APP_STOPPED" -> "$name stopped" to "Android closed the app. Completed time is saved."
        else -> null
    }

    private fun endNote(ctx: Context, words: Pair<String, String>, complete: Boolean): Notification =
        base(ctx, END, words.first, words.second, "home", END_ID).dressed(ctx, if (complete) Pal.KON_CHEER else Pal.KON_TEA, if (complete) R.drawable.n_end else R.drawable.n_early, words.second).build()

    /** The time of a block runs, and nobody studies: whether to continue until its planned end. [why]: how its last run ended, null if there was none. After a stop by hand without a sound. */
    private fun goOnNote(ctx: Context, name: String, end: Long, why: String?): Notification {
        val reason = when (why) { "NO_VOICE_REPLY" -> "No answer at the check-in. "; "APP_STOPPED" -> "Android closed the app. "; else -> "" }
        val text = "${reason}Planned until ${com.riziuzi.bamboo.sleep.SleepService.timeText(end)}."
        fun tap(action: String, code: Int) = GoOnTap.tap(ctx, action, code)
        val begun = why != null && why != "BLOCK_RUNNING"
        return base(ctx, if (why == "STOPPED_BY_STUDENT") END else BACK, if (begun) "Continue $name?" else "Start $name now?", text, "home", END_ID).dressed(ctx, Pal.KON_WAVE, null, text).setOnlyAlertOnce(true)
            .apply { if (why == "STOPPED_BY_STUDENT") setSilent(true) }
            .addAction(0, if (begun) "Continue" else "Start", tap(GoOnTap.GO, 6311)).addAction(0, "Not today", tap(GoOnTap.NOT_TODAY, 6312))
            .setTimeoutAfter((end - GoOn.LEAST_MINUTES * 60_000L - System.currentTimeMillis()).coerceAtLeast(1_000L)).build()
    }

    fun goOn(ctx: Context, name: String, end: Long, why: String?) = post(ctx, END_ID, goOnNote(ctx, name, end, why))

    /** Its time is over, or something runs: the question goes. */
    fun hideGoOn(ctx: Context) = hide(ctx, END_ID)

    private const val PASS_LINE = "Blocked again when the time is over."

    private fun passNote(ctx: Context, app: String, until: Long): Notification = base(ctx, APPS, "$app is open", PASS_LINE, null, PASS_ID)
        .dressed(ctx, Pal.KURO_LIE, R.drawable.n_kuro, PASS_LINE).setOngoing(true).setAutoCancel(false).setOnlyAlertOnce(true)
        .setWhen(until).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true).setTimeoutAfter((until - System.currentTimeMillis()).coerceAtLeast(1_000L)).build()

    private fun morningNote(ctx: Context, delay: Int, next: String): Notification = "Time to get up: ${Notifications.delayText(delay)}. $next".let { next ->
        base(ctx, DAY, "Good morning", next, "home", MORNING_ID).dressed(ctx, Pal.TOKI_JOYFUL, R.drawable.n_morning, next).build() }

    private fun storyNote(ctx: Context, week: Boolean): Notification = "It is two minutes long.".let { t ->
        base(ctx, DAY, if (week) "Your weekly story is ready" else "Your daily story is ready", "Tap to view it.", "stories", STORY_ID).dressed(ctx, Pal.PAN_LOVE, R.drawable.n_story, "Tap to view it.").build()
    }

    private fun houseNote(ctx: Context): Notification = "Each coach covers one part of your day.".let { t ->
        base(ctx, DAY, "Meet your seven coaches", t, "house", HOUSE_ID).dressed(ctx, Pal.PAN_WAVE, R.drawable.n_house, t).build()
    }

    internal enum class Village { PRAY, STORM, RAIN, GROW }

    /** The state of the world, with the names of the page World (js/godchron.js). */
    internal fun stateName(stage: Int, why: String): String = when (stage) {
        0 -> "Golden days"; 1 -> "Ordinary days"; 2 -> "First signs"; 3 -> "Hard times"
        4 -> when (why) { "wake" -> "Deep freeze"; "study" -> "Famine"; "sleep" -> "Great fire"; else -> "Empty temple" }
        5 -> "They build boats"; 6 -> "The exodus"; else -> "The last family"
    }

    private fun cause(why: String) = when (why) { "wake" -> "missed mornings"; "study" -> "missed study"; "sleep" -> "too little sleep"; else -> "no activity" }

    private fun villageNote(ctx: Context, v: Village, t: String, line: String): Notification {
        val pic = when (v) { Village.PRAY -> R.drawable.n_pray; Village.STORM -> R.drawable.n_storm; Village.RAIN -> R.drawable.n_rain; Village.GROW -> R.drawable.n_grow }
        return base(ctx, WORLD, t, line, "world", WORLD_ID).dressed(ctx, Pal.POKO_LOOK, pic, line).build()
    }

    // ------------------------------------------------------------------ when each one comes

    /** Five minutes before a planned block. [night]: before bedtime, which is also said while Bamboo is open, and beside the widget. */
    fun soon(ctx: Context, name: String, sleep: Boolean, at: Long, night: Boolean = false) {
        if (!Choices.on(ctx, "nplan")) return
        if (night) return post(ctx, SOON_ID, soonNote(ctx, name, true, at, night = true))
        if (shown) return
        // A missing permission is said in any case: the widget cannot.
        if (inWidget(ctx) && com.riziuzi.bamboo.ui.gateReady(ctx, if (sleep) com.riziuzi.bamboo.ui.GatePurpose.SLEEP else com.riziuzi.bamboo.ui.GatePurpose.PLANNED)) return
        post(ctx, SOON_ID, soonNote(ctx, name, sleep, at))
        counted(ctx)
    }

    /** A way back to work, when there is no widget to show it. */
    fun back(ctx: Context, o: Back.Offer, broke: Int? = null) { if (!shown) { post(ctx, BACK_ID, backNote(ctx, o, broke)); counted(ctx) } }
    fun hideBack(ctx: Context) = hide(ctx, BACK_ID)

    /**
     * Bedtime: the night of the plan has begun. Once more five minutes later, but only if somebody still uses the phone
     * then ([com.riziuzi.bamboo.sleep.SleepService]): nobody who sleeps is woken by it.
     */
    fun bed(ctx: Context) {
        val s = com.riziuzi.bamboo.sleep.SleepEngine.state(ctx) ?: return
        if (s.nap || !Choices.on(ctx, "nplan") || Rest.resting(ctx)) return
        hide(ctx, SOON_ID)
        post(ctx, BED_ID, bedNote(ctx, s.wakeAtUtc, s.off))
    }
    fun hideBed(ctx: Context) = hide(ctx, BED_ID)

    fun late(ctx: Context, now: Long, wake: Long) = post(ctx, LATE_ID, lateNote(ctx, now, wake))
    fun hideLate(ctx: Context) = hide(ctx, LATE_ID)

    fun noAlarm(ctx: Context, wake: Long) = post(ctx, NO_ALARM_ID, noAlarmNote(ctx, wake))
    fun payment(ctx: Context, first: Long) = post(ctx, PAY_ID, paymentNote(ctx, first, Choices.text(ctx, "proprice", "Bamboo Pro")))
    fun hideNoAlarm(ctx: Context) = hide(ctx, NO_ALARM_ID)
    fun phoneOff(ctx: Context, wake: Long) = post(ctx, NO_ALARM_ID, phoneOffNote(ctx, wake))

    fun skipped(ctx: Context, name: String) { if (Choices.on(ctx, "nplan") && !shown && !inWidget(ctx)) post(ctx, SOON_ID, skippedNote(ctx, name)) }

    /** The block has started: its reminder is over. */
    fun hideSoon(ctx: Context) = hide(ctx, SOON_ID)

    /** A block or a sleep is over. */
    fun ended(ctx: Context, b: BlockRow) {
        val app = ctx.applicationContext
        if (com.riziuzi.bamboo.focus.FocusEngine.isTest(app, b.clientEventId)) return
        CheckIns.scope.launch {
            if (b.blockType == BlockType.SLEEP_WAKE.name) {
                if (b.endReason != "PUSHUPS_DONE" || !Choices.on(app, "nday") || inWidget(app)) return@launch
                val n = DayPlan.announced(app, DayPlan.real(app, BambooDb.get(app).dao().plan()), System.currentTimeMillis())?.takeIf { it.item.blockType == BlockType.FOCUS.name }
                val next = n?.let { "First block: ${WebState.name(it.item)}, ${DayPlan.label(it.item.startMinute)}" } ?: "No block planned yet"
                post(app, MORNING_ID, morningNote(app, b.wakeDelaySeconds ?: 0, next))
                return@launch
            }
            // Its time still runs: one notification asks whether to continue. With the widget, silence is asked about by the button first ([GoOn.watch]).
            if ((b.endReason == "STOPPED_BY_STUDENT" || !inWidget(app)) && b.status != BlockStatus.COMPLETED.name && GoOn.ask(app)) return@launch
            if (!Choices.on(app, "nend") || shown || inWidget(app)) return@launch
            val dao = BambooDb.get(app).dao()
            val ui = app.getSharedPreferences("ui", Context.MODE_PRIVATE)
            val ss = dao.sessionsOf(b.clientEventId)
            val name = WebState.itemOf(b) { ui.getString("slot:$it", null) }?.let { dao.planItem(it) }?.let(WebState::name)
                ?: b.title?.takeIf { it.isNotBlank() } ?: ss.firstNotNullOfOrNull { it.subjectTag } ?: "Focus"
            val end = b.endedAtUtc ?: System.currentTimeMillis()
            val done = b.status == BlockStatus.COMPLETED.name
            val words = endWords(b.endReason, done, name, if (b.plannedMinutes > 0) b.plannedMinutes else ((end - b.startedAtUtc) / 60_000L).toInt(), ss.sumOf { it.coinsAwarded }, Touches.between(Touches.all(app), b.startedAtUtc, end).size)
            if (words != null) { post(app, END_ID, endNote(app, words, done)); counted(app) }
        }
    }

    fun hideEnd(ctx: Context) = hide(ctx, END_ID)

    /** Five minutes in a closed app: Kuro counts them down. */
    fun pass(ctx: Context, app: String, until: Long) = post(ctx, PASS_ID, passNote(ctx, app, until))
    fun passOver(ctx: Context) = hide(ctx, PASS_ID)

    // ------------------------------------------------------------------ once a day

    private val VILLAGE_AT: LocalTime = LocalTime.of(18, 0)
    private val STORY_AT: LocalTime = LocalTime.of(21, 0)

    /** Sets the day's next quiet moment: the village at 6 in the evening, the story at 9. */
    fun daily(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val now = LocalDateTime.now()
        val at = listOf(VILLAGE_AT, STORY_AT).map { t -> now.toLocalDate().atTime(t).let { if (it.isAfter(now)) it else it.plusDays(1) } }.min()
        val pi = PendingIntent.getBroadcast(
            ctx, ALARM_CODE, Intent(ctx, NotesReceiver::class.java).putExtra("story", at.toLocalTime() == STORY_AT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pi) }
    }

    /**
     * What the village has to say on a day: a new storm or a worse one, the rain after it, or a new stage of the
     * island. Null on an ordinary day, and on a day that is just as bad as the one before (they never nag).
     */
    internal fun village(days: List<IslandState>, worked: Boolean): Triple<Village, String, String>? {
        val today = days.lastOrNull() ?: return null
        val s = today.stage
        val before = days.getOrNull(days.size - 2)?.stage ?: 1
        val dayNumber = today.day
        return when {
            s > before && s >= 2 -> Triple(if (s >= 4) Village.STORM else Village.PRAY, stateName(s, today.why), "Cause: ${cause(today.why)}. One completed block helps your island.")
            before > 1 && s <= 1 -> Triple(Village.RAIN, "Ordinary days", "Your island has recovered.")
            worked && dayNumber in setOf(5, 12, 24, 48, 105, 180, 240) -> Triple(Village.GROW, "Your island has grown", "Day $dayNumber. New land and new houses.")
            else -> null
        }
    }

    internal suspend fun evening(ctx: Context, story: Boolean) {
        val now = System.currentTimeMillis()
        if (shown || Rest.resting(ctx, now) || !Choices.flag(ctx, "onboarded")) return
        val dao = BambooDb.get(ctx).dao()
        if (dao.runningBlock() != null) return
        val today = LocalDate.now()
        val input = WebState.input(ctx, now)
        val worked = input.minutesOn(today) > 0
        if (story) {
            if (Choices.on(ctx, "nday") && worked && !inWidget(ctx)) post(ctx, STORY_ID, storyNote(ctx, today.dayOfWeek == DayOfWeek.SUNDAY))
            return
        }
        val began = Choices.time(ctx, "onboarded")
        if (began > 0 && now - began > 2 * 86_400_000L && !com.riziuzi.bamboo.pay.Pro.open(ctx) && !Choices.flag(ctx, "houseshown")) {
            Choices.setFlag(ctx, "houseshown", true)
            post(ctx, HOUSE_ID, houseNote(ctx))
            return
        }
        if (!Choices.on(ctx, "nworld") || Choices.text(ctx, "villageday") == today.toString()) return
        // Before the first finished block nobody lives there yet.
        if (input.blocks.none { it.completedSessions > 0 }) return
        val (v, title, line) = village(IslandRule.play(WebState.island(ctx, today)), worked) ?: return
        Choices.setText(ctx, "villageday", today.toString())
        post(ctx, WORLD_ID, villageNote(ctx, v, title, line))
    }

    /** One of them by itself, with made-up words, for the Test page. */
    fun one(ctx: Context, k: String) {
        val now = System.currentTimeMillis()
        val n = when (k) {
            "soon" -> soonNote(ctx, "Polity", false, now + 300_000L)
            "bed" -> soonNote(ctx, "Sleep", true, now + 300_000L, night = true)
            "skipped" -> skippedNote(ctx, "Maths")
            "ended" -> endNote(ctx, endWords(null, true, "Polity", 150, 50, 0)!!, true)
            "stopped" -> endNote(ctx, endWords("NO_VOICE_REPLY", false, "Maths", 60, 0, 2)!!, false)
            "evening" -> Attendance.sample(ctx)
            "late" -> lateNote(ctx, now, now + 296 * 60_000L)
            "noalarm" -> noAlarmNote(ctx, now + 296 * 60_000L)
            "phoneoff" -> phoneOffNote(ctx, now - 3 * 3_600_000L)
            "morning" -> morningNote(ctx, 130, "First block: Maths, 9:00 am")
            "back" -> backNote(ctx, Back.Offer(Back.Step.EASY, "Maths", 43, "yesterday at 4:10 pm"))
            "island" -> villageNote(ctx, Village.GROW, "Your island has grown", "Day 48. New land and new houses.")
            else -> return
        }
        post(ctx, TRY_ID + 40, n)
    }

    /** Test › All notifications: every one at once, with made-up words. */
    fun all(ctx: Context) {
        val now = System.currentTimeMillis()
        val l = listOf(
            soonNote(ctx, "Polity", false, now + 300_000L), soonNote(ctx, "Sleep", true, now + 300_000L, night = true), bedNote(ctx, now + 7 * 3_600_000L, false), skippedNote(ctx, "Maths"),
            endNote(ctx, endWords(null, true, "Polity", 150, 50, 0)!!, true), endNote(ctx, endWords("NO_VOICE_REPLY", false, "Maths", 60, 0, 2)!!, false),
            passNote(ctx, "Instagram", now + 300_000L), morningNote(ctx, 130, "First block: Maths, 9:00 am"), storyNote(ctx, false), houseNote(ctx),
            villageNote(ctx, Village.PRAY, "First signs", "Cause: missed study. One completed block helps your island."), villageNote(ctx, Village.STORM, "They build boats", "Cause: missed mornings. One completed block helps your island."),
            villageNote(ctx, Village.RAIN, "Ordinary days", "Your island has recovered."), villageNote(ctx, Village.GROW, "Your island has grown", "Day 48. New land and new houses."),
            backNote(ctx, Back.Offer(Back.Step.EASY, "Maths", 43, "yesterday at 4:10 pm")), backNote(ctx, Back.Offer(Back.Step.OTHER, "History", 43, null)), backNote(ctx, Back.Offer(Back.Step.WORDS, "Maths", 43, "yesterday at 4:10 pm")),
            widgetNote(ctx), lateNote(ctx, now, now + 296 * 60_000L), noAlarmNote(ctx, now + 296 * 60_000L), phoneOffNote(ctx, now - 3 * 3_600_000L), paymentNote(ctx, now + 2 * 86_400_000L, "₹299"), Attendance.sample(ctx), CheckIns.sample(ctx),
        )
        l.forEachIndexed { i, n -> post(ctx, TRY_ID + i, n) }
    }
}

/** The day's quiet moments ([Notes.daily]). */
class NotesReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext
        CheckIns.scope.launch {
            try { Notes.evening(app, intent.getBooleanExtra("story", false)) } catch (e: Exception) { VoiceLog.add("note:evening:${e.javaClass.simpleName}") } finally {
                Notes.daily(app)
                pending.finish()
            }
        }
    }
}
