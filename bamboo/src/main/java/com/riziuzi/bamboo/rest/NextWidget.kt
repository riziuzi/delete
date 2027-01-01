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
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.focus.CheckIns
import com.riziuzi.bamboo.focus.GoOnTap
import com.riziuzi.bamboo.focus.HelpRule
import com.riziuzi.bamboo.ui.AppLook
import com.riziuzi.bamboo.ui.MainActivity
import com.riziuzi.bamboo.web.Choices
import kotlinx.coroutines.launch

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
        CheckIns.scope.launch { try { if (off) Rest.off(app, Rest.morning(app)) else Rest.on(app) } finally { pending.finish() } }
    }

    companion object {
        private const val LATER = 4607
        private const val LID = "com.riziuzi.bamboo.LID"
        /** Settings › Test: shows one state, whatever the day is like. */
        const val TEST = "nexttest"

        fun ids(ctx: Context): IntArray = runCatching { AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, NextWidget::class.java)) }.getOrNull() ?: IntArray(0)

        fun refresh(ctx: Context) {
            val app = ctx.applicationContext
            OffTile.refresh(app)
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

        /** What is different while everything is off: the way into the app is closed. */
        private fun RemoteViews.sides(on: Boolean) {
            setViewVisibility(R.id.next_go, if (on) View.VISIBLE else View.GONE)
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

        private suspend fun draw(ctx: Context, m: AppWidgetManager, ids: IntArray) {
            val f = runCatching { NextRule.facts(ctx) }.getOrDefault(NextRule.Facts(AppLook.nowMinute().toInt()))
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
                NextKind.RUN -> NextRule.Facts(700, running = 24 to .6f, letter = "M")
                NextKind.SOON -> NextRule.Facts(700, next = 704, nextLetter = "M")
                NextKind.RED -> NextRule.Facts(1260, open = 1)
                NextKind.LOOK -> NextRule.Facts(700, badly = true)
                NextKind.STORY -> NextRule.Facts(1290, story = true)
                NextKind.PLAN -> NextRule.Facts(1290, empty = true, known = false)
                NextKind.NEXT -> NextRule.Facts(700, next = 900, nextLetter = "M")
                NextKind.SLEEP -> NextRule.Facts(1370, bed = 1380)
                NextKind.BACK -> NextRule.Facts(700, back = HelpRule.TEN to "help")
                NextKind.GO -> NextRule.Facts(700, go = 35 to .58f, letter = "M")
                NextKind.WAKE -> NextRule.Facts(360, ringing = true)
                NextKind.NIGHT -> NextRule.Facts(1400, night = 360)
                NextKind.DONE -> NextRule.Facts(1000, done = true)
                NextKind.FOCUS -> NextRule.Facts(1000, empty = true)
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
            val go = answer ?: if (up.route == NextUp.WAKE) com.riziuzi.bamboo.ui.PushupGateActivity.intent(ctx).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) else Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP).setAction("next:${up.route}").putExtra("open", up.route)
            val slides = Build.VERSION.SDK_INT >= 31 // before that it is a tap
            val said = (if (on) "On. ${if (slides) "Slide right" else "Tap"} to turn everything off." else "Off. ${if (slides) "Slide left" else "Tap"} to turn everything on.") + " $pct percent of today."
            return RemoteViews(ctx.packageName, R.layout.widget_next).apply {
                setImageViewBitmap(R.id.next_well, NextFace.well(ctx, 3f.coerceAtMost(d), up))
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
                // Continue and Resume are done at once, and no page opens.
                val act = when (up.route) { NextUp.DO_GO -> GoOnTap.GO; NextUp.DO_RESUME -> GoOnTap.RESUME; else -> null }
                setOnClickPendingIntent(R.id.next_go, if (act != null) GoOnTap.tap(ctx, act, 4609) else PendingIntent.getActivity(ctx, 4606, go, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            }
        }
    }
}
