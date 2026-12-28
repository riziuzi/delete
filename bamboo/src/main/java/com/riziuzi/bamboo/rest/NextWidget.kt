package com.riziuzi.bamboo.rest

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.focus.Attendance
import com.riziuzi.bamboo.focus.CheckIns
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.phone.Touches
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.ui.AppLook
import com.riziuzi.bamboo.ui.MainActivity
import com.riziuzi.bamboo.web.Choices
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId

/** What the right button of the widget can say, the most important thing first. */
enum class NextKind { ASK, RUN, SOON, BACK, RED, SLEEP, LOOK, STORY, PLAN, NEXT }

/** One thing: its sign, one word below it, how far a running thing is (0..1), and the page it opens. */
data class NextUp(val kind: NextKind, val word: String, val share: Float = 0f, val route: String)

/** Picks the one thing that matters now. Pure, tested in NextRuleTest. */
object NextRule {
    /** Everything it is chosen from. [minute]: now, after midnight. */
    data class Facts(
        val minute: Int,
        /** A check-in waits for its answer. */
        val asking: Boolean = false,
        /** Minutes left of the running block and its share done; null when none runs (0 minutes: a stopwatch). */
        val running: Pair<Int, Float>? = null,
        /** When the next focus block of today begins, after midnight. */
        val next: Int? = null,
        /** Half hours of the day that nobody has settled yet. */
        val open: Int = 0,
        /** Something goes badly today, and it was not looked at yet. */
        val badly: Boolean = false,
        /** A story of the day is ready and was not heard. */
        val story: Boolean = false,
        /** Nothing at all is planned. */
        val empty: Boolean = false,
        /** Somebody is offered a way back to work: the word, and the page it opens. */
        val back: Pair<String, String>? = null,
        /** The plan's name of the next block, so that a tap can start exactly this one. */
        val nextId: String = "",
        /** When the night of the plan begins, after midnight; null when there is none, or when the student sleeps already. */
        val bed: Int? = null,
    )

    const val SOON = 10
    const val EVENING = 20 * 60
    /** So many minutes before bedtime the widget leads to the page for the night. */
    const val BED = 30

    fun time(m: Int): String {
        val h = (m / 60 % 24).let { if (it % 12 == 0) 12 else it % 12 }
        return "$h" + (if (m % 60 == 0) "" else ":${(m % 60).toString().padStart(2, '0')}") + if (m / 60 % 24 < 12) " am" else " pm"
    }

    fun of(f: Facts): NextUp = when {
        f.asking -> NextUp(NextKind.ASK, "Answer", route = "home")
        f.running != null -> NextUp(NextKind.RUN, if (f.running.first > 0) "${f.running.first} min" else "Running", f.running.second, "home")
        f.next != null && f.next - f.minute in 0..SOON -> NextUp(NextKind.SOON, "Start", 1f - (f.next - f.minute) / SOON.toFloat(), "begin:${f.nextId}")
        f.back != null -> NextUp(NextKind.BACK, f.back.first, route = f.back.second)
        f.minute >= EVENING && f.open > 0 -> NextUp(NextKind.RED, "Answer ${f.open}", route = "today")
        f.bed != null && f.minute in (f.bed - BED)..(f.bed + 180) -> NextUp(NextKind.SLEEP, "Sleep", route = "home/evening")
        f.badly -> NextUp(NextKind.LOOK, "Phone", route = "coach/kuro")
        f.story -> NextUp(NextKind.STORY, "Story", route = "stories")
        f.next != null && f.next > f.minute -> NextUp(NextKind.NEXT, time(f.next), route = "schedule")
        // Nothing comes any more today, or nothing is planned at all: the plan is the next thing.
        else -> NextUp(NextKind.PLAN, "Plan", route = "schedule")
    }

    /** At which minute the answer can change by itself, so that the widget is drawn again then. */
    fun changesAt(f: Facts): Int = listOfNotNull(f.next?.minus(SOON), f.next?.plus(1), f.bed?.minus(BED), EVENING, 21 * 60, 24 * 60).filter { it > f.minute }.min()
}

/**
 * The 2 × 1 widget: on the right a button that always leads to the next thing, on the left "On" with today's share. A finger
 * pushes the left side over the right one: everything is off until tomorrow, or until it is pushed back. No page opens for that.
 */
class NextWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        CheckIns.scope.launch { try { draw(context.applicationContext, manager, ids) } finally { pending.finish() } }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != LID) { super.onReceive(context, intent); return }
        val app = context.applicationContext
        // The switch says itself on which side it is now; the tap before Android 12 says it in the intent.
        val off = intent.getBooleanExtra(RemoteViews.EXTRA_CHECKED, intent.getBooleanExtra("off", false))
        // The home screen has turned the button already. What the app shows changes now, and what takes long comes after it.
        val until = if (off) Rest.nextMorning(System.currentTimeMillis()) else 0L
        Rest.mark(app, until)
        turned(app)
        val pending = goAsync()
        CheckIns.scope.launch { try { if (off) Rest.off(app, until) else Rest.on(app) } finally { pending.finish() } }
    }

    companion object {
        private const val LATER = 4607
        private const val LID = "com.riziuzi.bamboo.LID"
        /** Settings › Test: shows one state, whatever the day is like. */
        const val TEST = "nexttest"

        fun ids(ctx: Context): IntArray = runCatching { AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, NextWidget::class.java)) }.getOrNull() ?: IntArray(0)

        fun refresh(ctx: Context) {
            val app = ctx.applicationContext
            val m = AppWidgetManager.getInstance(app) ?: return
            val ids = ids(app)
            if (ids.isEmpty()) return
            CheckIns.scope.launch { runCatching { draw(app, m, ids) } }
        }

        /** Right after a turn: only the few things that change with it, without looking anything up. */
        private fun turned(ctx: Context) {
            val m = AppWidgetManager.getInstance(ctx) ?: return
            val v = RemoteViews(ctx.packageName, R.layout.widget_next).apply { sides(!Rest.resting(ctx)) }
            ids(ctx).forEach { runCatching { m.partiallyUpdateAppWidget(it, v) } }
        }

        /** What is different while everything is off: the way into the app is closed, and nothing moves. */
        private fun RemoteViews.sides(on: Boolean) {
            setViewVisibility(R.id.next_go, if (on) View.VISIBLE else View.GONE)
            setInt(R.id.next_film, "setFlipInterval", if (on) 110 else 3_600_000)
            if (Build.VERSION.SDK_INT < 31) {
                setViewVisibility(R.id.next_lid_on, if (on) View.VISIBLE else View.GONE)
                setViewVisibility(R.id.next_lid_off, if (on) View.GONE else View.VISIBLE)
            }
        }

        /** The button with [pct] on it: one picture for On and one for Off, so that the home screen can change them by itself. */
        fun button(ctx: Context, pct: Int): Int = ctx.resources.obtainTypedArray(R.array.widget_buttons).let { a -> a.getResourceId(pct.coerceIn(0, 100), 0).also { a.recycle() } }

        /** Settings › Test: the placed widget shows [kind] for ten minutes; null shows the real one again. */
        fun show(ctx: Context, kind: NextKind?) {
            Choices.setText(ctx, TEST, kind?.name.orEmpty())
            Choices.setTime(ctx, TEST, if (kind == null) 0L else System.currentTimeMillis())
            refresh(ctx)
        }

        /** Offers to put it on the home screen; Android asks the person itself. False: this launcher cannot. */
        fun offer(ctx: Context): Boolean {
            val m = AppWidgetManager.getInstance(ctx) ?: return false
            return runCatching { m.isRequestPinAppWidgetSupported && m.requestPinAppWidget(ComponentName(ctx, NextWidget::class.java), null, null) }.getOrDefault(false)
        }

        fun canOffer(ctx: Context): Boolean = runCatching { AppWidgetManager.getInstance(ctx).isRequestPinAppWidgetSupported }.getOrDefault(false) && ids(ctx).isEmpty()

        suspend fun facts(ctx: Context, now: Long = System.currentTimeMillis()): NextRule.Facts {
            val dao = BambooDb.get(ctx).dao()
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val minute = AppLook.nowMinute().toInt()
            val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
            val active = dao.active()
            val run = dao.runningBlockOf(BlockType.FOCUS.name)
            val plan = DayPlan.real(ctx, dao.plan())
            val skipped = DayPlan.skippedToday(ctx, plan, zone)
            val soon = DayPlan.upcoming(ctx, plan.filter { it.blockType == BlockType.FOCUS.name && it.id !in skipped }, now, zone)
            val next = soon?.startUtc?.let { ((it - start) / 60_000L).toInt() }?.takeIf { it in minute until 1440 }
            val blocks = dao.blocksSince(today.minusDays(7).toString()).first().filter { it.blockType == BlockType.FOCUS.name && it.endedAtUtc != null && it.status != BlockStatus.MISSED.name }
            val touches = Touches.all(ctx)
            fun picks(d: LocalDate) = blocks.filter { it.habitDay == d.toString() }.takeIf { it.isNotEmpty() }?.sumOf { Touches.between(touches, it.startedAtUtc, it.endedAtUtc!!).size }
            val usual = (1L..7L).mapNotNull { picks(today.minusDays(it)) }
            val mine = picks(today) ?: 0
            val seen = runCatching { JSONObject(Choices.text(ctx, "storyseenat", "{}")).optString("evening") }.getOrDefault("")
            return NextRule.Facts(
                minute, asking = active?.awaitingVoiceReply == true,
                running = run?.let { b ->
                    val ms = FocusEngine.focusedMs(b, active, FocusEngine.pauseState(ctx).value, now)
                    if (b.plannedMinutes <= 0) 0 to 0f else ((b.plannedMinutes - ms / 60_000L).toInt().coerceAtLeast(1) to (ms / (b.plannedMinutes * 60_000f)).coerceIn(0f, 1f))
                },
                next = next, open = Attendance.open(ctx, now).count { it.fromMs >= start },
                // Once a day: more pick-ups than on any usual day.
                badly = usual.size >= 3 && mine >= 5 && mine > usual.average() * 1.5 && Choices.text(ctx, "badseen") != today.toString(),
                story = blocks.any { it.habitDay == today.toString() && it.completedSessions > 0 } && (next == null || minute >= 21 * 60) && seen != today.toString(),
                empty = plan.none { it.blockType == BlockType.FOCUS.name }, nextId = if (next == null) "" else soon?.item?.id.orEmpty(),
                bed = if (dao.runningBlockOf(BlockType.SLEEP_WAKE.name) != null) null else plan.firstOrNull { it.blockType == BlockType.SLEEP_WAKE.name && !it.nap && it.id !in skipped }?.startMinute,
                back = if (run != null) null else runCatching { com.riziuzi.bamboo.focus.Help.look(ctx, com.riziuzi.bamboo.web.WebState.input(ctx, now)) }.getOrNull()?.let { it.m.short to "help" },
            )
        }

        private suspend fun draw(ctx: Context, m: AppWidgetManager, ids: IntArray) {
            val f = runCatching { facts(ctx) }.getOrDefault(NextRule.Facts(AppLook.nowMinute().toInt()))
            val shown = test(ctx) ?: NextRule.of(f)
            val waiting = if (shown.kind == NextKind.ASK) BambooDb.get(ctx).dao().active()?.takeIf { it.awaitingVoiceReply } else null
            val v = views(ctx, runCatching { DayShare.today(ctx) }.getOrDefault(0), shown, waiting?.let { CheckIns.page(ctx, it.blockId, it.sessionIndex) })
            ids.forEach { runCatching { m.updateAppWidget(it, v) } }
            later(ctx, if (f.running != null) 1 else NextRule.changesAt(f) - f.minute)
        }

        /** The state a test asked for, for ten minutes. */
        private fun test(ctx: Context): NextUp? {
            if (System.currentTimeMillis() - Choices.time(ctx, TEST) > 10 * 60_000L) return null
            return sample(runCatching { NextKind.valueOf(Choices.text(ctx, TEST)) }.getOrNull() ?: return null)
        }

        fun sample(k: NextKind): NextUp = NextRule.of(
            when (k) {
                NextKind.ASK -> NextRule.Facts(700, asking = true)
                NextKind.RUN -> NextRule.Facts(700, running = 24 to .6f)
                NextKind.SOON -> NextRule.Facts(700, next = 704)
                NextKind.RED -> NextRule.Facts(1260, open = 1)
                NextKind.LOOK -> NextRule.Facts(700, badly = true)
                NextKind.STORY -> NextRule.Facts(1290, story = true)
                NextKind.PLAN -> NextRule.Facts(1290, empty = true)
                NextKind.NEXT -> NextRule.Facts(700, next = 900)
                NextKind.SLEEP -> NextRule.Facts(1370, bed = 1380)
                NextKind.BACK -> NextRule.Facts(700, back = "10 min" to "help")
            },
        )

        /** Drawn again after [minutes], without waking the phone for it. */
        private fun later(ctx: Context, minutes: Int) {
            val am = ctx.getSystemService(AlarmManager::class.java) ?: return
            val p = PendingIntent.getBroadcast(
                ctx, LATER, Intent(ctx, NextWidget::class.java).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids(ctx)),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            runCatching { am.set(AlarmManager.RTC, System.currentTimeMillis() + minutes.coerceAtLeast(1) * 60_000L, p) }
        }

        fun views(ctx: Context, pct: Int, up: NextUp, answer: Intent? = null): RemoteViews {
            val on = !Rest.resting(ctx)
            val d = ctx.resources.displayMetrics.density
            val go = answer ?: Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP).setAction("next:${up.route}").putExtra("open", up.route)
            val said = (if (on) "On. Slide right to turn everything off." else "Off. Slide left to turn everything on.") + " $pct percent of today."
            return RemoteViews(ctx.packageName, R.layout.widget_next).apply {
                setImageViewBitmap(R.id.next_well, NextFace.well(ctx, 3f.coerceAtMost(d), up, still = false))
                // A widget cannot run a program, but it can turn over pictures by itself.
                removeAllViews(R.id.next_film)
                NextFace.film(ctx, 2.5f.coerceAtMost(d), up).forEach { p -> addView(R.id.next_film, RemoteViews(ctx.packageName, R.layout.widget_picture).apply { setImageViewBitmap(R.id.picture, p) }) }
                if (Build.VERSION.SDK_INT >= 31) {
                    // Both faces lie in one drawable, chosen by the switch itself. A picture sent from here would only change
                    // after the app has answered, and that was the long wait after every push.
                    setIcon(R.id.next_lid, "setThumbIcon", Icon.createWithResource(ctx, button(ctx, pct)))
                    setCompoundButtonChecked(R.id.next_lid, !on)
                    setContentDescription(R.id.next_lid, said)
                    val p = PendingIntent.getBroadcast(ctx, 4605, Intent(ctx, NextWidget::class.java).setAction(LID).addFlags(Intent.FLAG_RECEIVER_FOREGROUND), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
                    setOnCheckedChangeResponse(R.id.next_lid, RemoteViews.RemoteResponse.fromPendingIntent(p))
                } else {
                    for ((id, side) in listOf(R.id.next_lid_on to true, R.id.next_lid_off to false)) {
                        setImageViewBitmap(id, NextFace.lid(ctx, 3f.coerceAtMost(d), pct, side))
                        setContentDescription(id, said)
                        setOnClickPendingIntent(id, PendingIntent.getBroadcast(ctx, if (side) 4605 else 4608, Intent(ctx, NextWidget::class.java).setAction(LID).addFlags(Intent.FLAG_RECEIVER_FOREGROUND).putExtra("off", side), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                    }
                }
                sides(on)
                setContentDescription(R.id.next_go, up.word)
                setOnClickPendingIntent(R.id.next_go, PendingIntent.getActivity(ctx, 4606, go, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            }
        }
    }
}
