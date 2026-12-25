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
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.core.app.NotificationCompat
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.focus.Attendance
import com.riziuzi.bamboo.focus.CheckIns
import com.riziuzi.bamboo.focus.Notifications
import com.riziuzi.bamboo.phone.Touches
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.rest.Rest
import com.riziuzi.bamboo.ui.MainActivity
import com.riziuzi.bamboo.ui.Pal
import com.riziuzi.bamboo.ui.shown
import com.riziuzi.bamboo.voice.VoiceLog
import com.riziuzi.bamboo.web.Choices
import com.riziuzi.bamboo.web.Coaches
import com.riziuzi.bamboo.web.WebState
import com.riziuzi.bamboo.world.ClimateEngine
import com.riziuzi.bamboo.world.DayClimate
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
 * unless something has to be answered. None comes while Bamboo itself is on the screen, and never more than one from
 * the village in a day. Settings › Notifications turns each kind off. The running block and the alarm draw theirs in
 * their own services, with the pictures from here.
 */
object Notes {
    private const val PLAN = "plan_note"
    private const val END = "ended"
    private const val DAY = "day_note"
    private const val WORLD = "village"
    private const val APPS = "apps"

    private const val SOON_ID = 61
    private const val END_ID = 62
    private const val PASS_ID = 63
    private const val WORLD_ID = 64
    private const val STORY_ID = 65
    private const val MORNING_ID = 66
    private const val HOUSE_ID = 67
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

    private fun open(ctx: Context, where: String?, code: Int): PendingIntent = PendingIntent.getActivity(
        ctx, code, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP).apply { if (where != null) putExtra("open", where) },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun base(ctx: Context, ch: String, title: String, text: String, where: String?, code: Int): NotificationCompat.Builder {
        when (ch) {
            PLAN -> channel(ctx, PLAN, "Before a block", "Five minutes before a planned block starts by itself.", NotificationManager.IMPORTANCE_DEFAULT, buzz = true)
            END -> channel(ctx, END, "How a block ended", "One quiet note when a block is over.", NotificationManager.IMPORTANCE_LOW)
            DAY -> channel(ctx, DAY, "Morning and evening", "After you are up, and when your story is ready.", NotificationManager.IMPORTANCE_LOW)
            WORLD -> channel(ctx, WORLD, "The village", "When the villagers pray, and when the rain comes back.", NotificationManager.IMPORTANCE_LOW)
            APPS -> channel(ctx, APPS, "Closed apps", "The five minutes you took in a closed app.", NotificationManager.IMPORTANCE_LOW)
        }
        return NotificationCompat.Builder(ctx, ch).setSmallIcon(R.drawable.ic_stat_bamboo).setColor(0xFF2BA379.toInt()).setContentTitle(title).setContentText(text)
            .setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setContentIntent(open(ctx, where, code)).setGroup("$ch$code")
    }

    private fun post(ctx: Context, id: Int, n: Notification) {
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(id, n) }.onFailure { VoiceLog.add("note:$id:${it.javaClass.simpleName}") }
    }

    private fun hide(ctx: Context, id: Int) { runCatching { ctx.getSystemService(NotificationManager::class.java).cancel(id) } }

    // ------------------------------------------------------------------ what each one says

    private fun soonNote(ctx: Context, name: String, sleep: Boolean, at: Long): Notification {
        // Something is still off that the block needs: say it now, while there is time to turn it on.
        val ready = com.riziuzi.bamboo.ui.gateReady(ctx, if (sleep) com.riziuzi.bamboo.ui.GatePurpose.SLEEP else com.riziuzi.bamboo.ui.GatePurpose.PLANNED)
        val text = if (!ready) (if (sleep) "I can not wake you yet. Tap me, one switch is missing." else "I can not ask you by myself yet. Tap me, one switch is missing.")
        else if (sleep) "Lay me face down. I wake you." else "Put me on the table. I start by myself."
        return base(ctx, PLAN, if (sleep) "Bed in ${DayPlan.REMIND_MINUTES} minutes" else "$name in ${DayPlan.REMIND_MINUTES} minutes", text, if (ready) null else if (sleep) "gate_sleep" else "gate_plan", SOON_ID)
            .dressed(ctx, if (sleep) Pal.FUKU_TEA else Pal.KON_WAVE, if (sleep) R.drawable.n_sleep else R.drawable.n_soon, text)
            .setWhen(at).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true).setTimeoutAfter((at - System.currentTimeMillis()).coerceIn(1_000L, 600_000L)).build()
    }

    private fun skippedNote(ctx: Context, name: String): Notification {
        val text = "Another block was still running. Pull its lantern when you want it."
        return base(ctx, PLAN, "$name did not start", text, "home", SOON_ID).dressed(ctx, Pal.KON_SHRUG, null, text).build()
    }

    /** How a block ended. Null: nothing worth a note (stopped by hand, or in its first seconds). */
    internal fun endWords(reason: String?, complete: Boolean, name: String, minutes: Int, coins: Int, touches: Int): Pair<String, String>? = when {
        complete -> "$name, ${Coaches.span(minutes)}" to (if (touches == 0) "You never touched the phone. $coins coins." else "$coins coins, and the plant is grown.")
        reason == "NO_VOICE_REPLY" -> "Nobody answered" to "So I stopped $name. We look at it tonight."
        reason == "APP_STOPPED" -> "Your phone closed me" to "$name stopped there. What you did is kept."
        else -> null
    }

    private fun endNote(ctx: Context, words: Pair<String, String>, complete: Boolean): Notification =
        base(ctx, END, words.first, words.second, "home", END_ID).dressed(ctx, if (complete) Pal.KON_CHEER else Pal.KON_TEA, if (complete) R.drawable.n_end else R.drawable.n_early, words.second).build()

    private fun passNote(ctx: Context, app: String, until: Long): Notification = base(ctx, APPS, "$app is open", "Then I lie on it again.", null, PASS_ID)
        .dressed(ctx, Pal.KURO_LIE, R.drawable.n_kuro, "Then I lie on it again.").setOngoing(true).setAutoCancel(false).setOnlyAlertOnce(true)
        .setWhen(until).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true).setTimeoutAfter((until - System.currentTimeMillis()).coerceAtLeast(1_000L)).build()

    private fun morningNote(ctx: Context, delay: Int, next: String): Notification =
        base(ctx, DAY, "Up in ${Notifications.delayText(delay)}", next, "home", MORNING_ID).dressed(ctx, Pal.TOKI_JOYFUL, R.drawable.n_morning, next).build()

    private fun storyNote(ctx: Context, week: Boolean): Notification = "It is two minutes long.".let { t ->
        base(ctx, DAY, if (week) "Your week is a story now" else "Your day is a story now", "Tap to watch it.", "stories", STORY_ID).dressed(ctx, Pal.PAN_LOVE, R.drawable.n_story, "Tap to watch it.").build()
    }

    private fun houseNote(ctx: Context): Notification = "Three days with me. Come and meet the others.".let { t ->
        base(ctx, DAY, "Your seven friends", t, "house", HOUSE_ID).dressed(ctx, Pal.PAN_WAVE, R.drawable.n_house, t).build()
    }

    internal enum class Village { PRAY, STORM, RAIN, GROW }

    private fun villageNote(ctx: Context, v: Village, line: String): Notification {
        val (t, pic) = when (v) {
            Village.PRAY -> "They pray for you" to R.drawable.n_pray
            Village.STORM -> "Storm over the village" to R.drawable.n_storm
            Village.RAIN -> "The rain is back" to R.drawable.n_rain
            Village.GROW -> "The village grew" to R.drawable.n_grow
        }
        return base(ctx, WORLD, t, line, "world", WORLD_ID).dressed(ctx, Pal.POKO_LOOK, pic, line).build()
    }

    // ------------------------------------------------------------------ when each one comes

    /** Five minutes before a planned block. */
    fun soon(ctx: Context, name: String, sleep: Boolean, at: Long) {
        if (Choices.on(ctx, "nplan") && !shown) post(ctx, SOON_ID, soonNote(ctx, name, sleep, at))
    }

    fun skipped(ctx: Context, name: String) { if (Choices.on(ctx, "nplan") && !shown) post(ctx, SOON_ID, skippedNote(ctx, name)) }

    /** The block has started: its reminder is over. */
    fun hideSoon(ctx: Context) = hide(ctx, SOON_ID)

    /** A block or a sleep is over. */
    fun ended(ctx: Context, b: BlockRow) {
        val app = ctx.applicationContext
        if (com.riziuzi.bamboo.focus.FocusEngine.isTest(app, b.clientEventId)) return
        CheckIns.scope.launch {
            if (b.blockType == BlockType.SLEEP_WAKE.name) {
                if (b.endReason != "PUSHUPS_DONE" || !Choices.on(app, "nday")) return@launch
                val n = DayPlan.upcoming(app, BambooDb.get(app).dao().plan(), System.currentTimeMillis())?.takeIf { it.item.blockType == BlockType.FOCUS.name }
                val next = n?.let { "First: ${WebState.name(it.item)} at ${DayPlan.label(it.item.startMinute)}." } ?: "Good morning!"
                post(app, MORNING_ID, morningNote(app, b.wakeDelaySeconds ?: 0, next))
                return@launch
            }
            if (!Choices.on(app, "nend") || shown) return@launch
            val dao = BambooDb.get(app).dao()
            val ui = app.getSharedPreferences("ui", Context.MODE_PRIVATE)
            val ss = dao.sessionsOf(b.clientEventId)
            val name = WebState.itemOf(b) { ui.getString("slot:$it", null) }?.let { dao.planItem(it) }?.let(WebState::name)
                ?: b.title?.takeIf { it.isNotBlank() } ?: ss.firstNotNullOfOrNull { it.subjectTag } ?: "Focus"
            val end = b.endedAtUtc ?: System.currentTimeMillis()
            val done = b.status == BlockStatus.COMPLETED.name
            val words = endWords(b.endReason, done, name, if (b.plannedMinutes > 0) b.plannedMinutes else ((end - b.startedAtUtc) / 60_000L).toInt(), ss.sumOf { it.coinsAwarded }, Touches.between(Touches.all(app), b.startedAtUtc, end).size)
            if (words != null) post(app, END_ID, endNote(app, words, done))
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
    internal fun village(days: List<DayClimate>, dayNumber: Int, worked: Boolean): Pair<Village, String>? {
        fun level(d: DayClimate?) = d?.stress?.let { maxOf(it.cold, it.dry, it.heat) } ?: 0
        val today = days.lastOrNull()
        val l = level(today)
        val before = level(days.getOrNull(days.size - 2))
        return when {
            l > before && l >= 2 -> Village.STORM to "People climb to the temple. One block helps them."
            l > before -> Village.PRAY to (today?.let(WebState::worst)?.let(WebState::tale) ?: "The village waits for you.")
            before > 0 && l == 0 -> Village.RAIN to "You worked, and it is over. They dance."
            worked && dayNumber in setOf(5, 12, 24, 48, 105, 180, 240) -> Village.GROW to "Day $dayNumber. New land, new houses."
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
        val worked = input.sessionsOn(today).isNotEmpty()
        if (story) {
            if (Choices.on(ctx, "nday") && worked) post(ctx, STORY_ID, storyNote(ctx, today.dayOfWeek == DayOfWeek.SUNDAY))
            return
        }
        val began = Choices.time(ctx, "onboarded")
        if (began > 0 && now - began > 2 * 86_400_000L && !Choices.flag(ctx, "pro") && !Choices.flag(ctx, "houseshown")) {
            Choices.setFlag(ctx, "houseshown", true)
            post(ctx, HOUSE_ID, houseNote(ctx))
            return
        }
        if (!Choices.on(ctx, "nworld") || Choices.text(ctx, "villageday") == today.toString()) return
        // Before the first finished block nobody lives there yet.
        if (input.blocks.none { it.completedSessions > 0 }) return
        val days = withTimeoutOrNull(5_000) { ClimateEngine.flow(ctx).first() }?.days.orEmpty()
        val first = LocalDate.parse(com.riziuzi.bamboo.world.WorldEngine.ensure(ctx).firstDay)
        val (v, line) = village(days, com.riziuzi.bamboo.world.WorldRules.dayIndex(first, today) + 1, worked) ?: return
        Choices.setText(ctx, "villageday", today.toString())
        post(ctx, WORLD_ID, villageNote(ctx, v, line))
    }

    /** Test › All notifications: every one at once, with made-up words. */
    fun all(ctx: Context) {
        val now = System.currentTimeMillis()
        val l = listOf(
            soonNote(ctx, "Polity", false, now + 300_000L), soonNote(ctx, "Sleep", true, now + 300_000L), skippedNote(ctx, "Maths"),
            endNote(ctx, endWords(null, true, "Polity", 150, 50, 0)!!, true), endNote(ctx, endWords("NO_VOICE_REPLY", false, "Maths", 60, 0, 2)!!, false),
            passNote(ctx, "Instagram", now + 300_000L), morningNote(ctx, 130, "First: Maths at 9:00 AM."), storyNote(ctx, false), houseNote(ctx),
            villageNote(ctx, Village.PRAY, "Blocks were missed, and the fields are dry."), villageNote(ctx, Village.STORM, "People climb to the temple. One block helps them."),
            villageNote(ctx, Village.RAIN, "You worked, and it is over. They dance."), villageNote(ctx, Village.GROW, "Day 48. New land, new houses."),
            Attendance.sample(ctx), CheckIns.sample(ctx),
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
