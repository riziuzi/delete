package com.riziuzi.bamboo.phone

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.ui.MainActivity
import com.riziuzi.bamboo.voice.VoiceLog
import com.riziuzi.bamboo.web.Choices
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.sin

/** How large Kuro is and what she does at a number of videos. Pure, tested in VideosTest. */
object KuroSize {
    /** Her height as a share of her full height (244 dp). At forty she covers the video. */
    fun of(n: Int): Float = when {
        n < 10 -> .3f
        n < 20 -> .42f + .14f * (n - 10) / 10f
        n < 30 -> .68f + .18f * (n - 20) / 10f
        n < 40 -> 1f + .22f * (n - 30) / 10f
        else -> 1.86f
    }

    fun act(n: Int): Int = when { n < 10 -> R.drawable.kuro_idle; n < 20 -> R.drawable.kuro_lie; n < 30 -> R.drawable.kuro_phone; n < 40 -> R.drawable.kuro_sleep; else -> R.drawable.kuro_lie }

    fun says(n: Int): String? = when (n) { 10 -> "That was 10 videos."; 20 -> "20 videos. I get bigger with every ten."; 30 -> "30 videos. I cover half of the screen now."; 40 -> "40 videos. That is enough for today."; else -> null }

    /** She stops the videos at forty, and after ten more again. */
    fun stops(n: Int) = n >= 40 && n % 10 == 0
}

/**
 * Kuro on top of the short videos: a small dark window at the top with the number of videos, and she grows with it. A tap
 * opens her menu, a push to the side makes her small, and at forty she lies on the whole video. Everything outside of her
 * stays touchable for the app below.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
object KuroOverlay {
    private val main = Handler(Looper.getMainLooper())
    private var box: Box? = null
    /** The videos of this sitting; a quarter of an hour away begins a new one. */
    private var n = 0
    private var last = 0L
    private var seenAt = 0L
    private var app = ""
    private var minutes = false
    private var test = false

    /** At how many minutes or videos the last sitting was stopped, for Kuro's page. */
    fun stoppedAt(ctx: Context) = Choices.text(ctx, "videostop")

    fun showing() = box != null

    /** A list of videos is in front: she sits down. */
    fun seen(ctx: Context, pkg: String) = main.post { app = pkg; test = false; minutes = false; seenAt = SystemClock.elapsedRealtime(); sit(ctx.applicationContext) }

    /** One video more. */
    fun count(ctx: Context, forTest: Boolean = false) = main.post {
        val c = ctx.applicationContext
        val now = System.currentTimeMillis()
        if (now - last > 15 * 60_000L && !forTest) n = 0
        val gap = if (last == 0L || now - last > 15 * 60_000L) 0L else Videos.watched(now - last)
        last = now
        n++
        if (!forTest) Videos.change(c) { it.copy(n = it.n + 1, ms = it.ms + gap) }
        box?.bump(n)
    }

    /** Settings › Test and the test feed: begins at [from], and nothing is written down. */
    fun practice(ctx: Context, from: Int) = main.post { test = true; minutes = false; app = ctx.packageName; n = from; seenAt = SystemClock.elapsedRealtime(); box?.close(); box = null; sit(ctx.applicationContext) }

    /** Without the strong permission: opened from her page, she shows only the minutes of this visit. */
    fun sitMinutes(ctx: Context, pkg: String) = main.post { app = pkg; test = false; minutes = true; n = 0; last = 0L; KuroSit.begin(); seenAt = SystemClock.elapsedRealtime(); box?.close(); box = null; sit(ctx.applicationContext) }

    fun leave() { if (box != null) main.post { box?.close(); box = null } }

    private fun sit(ctx: Context) {
        if (box != null || !Settings.canDrawOverlays(ctx)) return
        box = runCatching { Box(ctx, n, minutes).also { it.open() } }.onFailure { VoiceLog.add("videos:overlay-failed:${it.javaClass.simpleName}") }.getOrNull() ?: return
        main.removeCallbacks(watch)
        watchCtx = ctx
        gone = 0
        main.postDelayed(watch, 1_000L)
    }

    private var watchCtx: Context? = null
    private var gone = 0
    private var from = 0L

    /** Once a second while she sits: is the app still in front? In minutes, it also moves the number on. */
    private val watch = object : Runnable {
        private var front: String? = null
        override fun run() {
            val c = watchCtx ?: return
            val b = box ?: return
            // A dark or locked screen shows nobody a video.
            val lit = c.getSystemService(PowerManager::class.java)?.isInteractive == true && c.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != true
            if (!test && !lit) KuroSit.look(c, System.currentTimeMillis(), false) else if (!test) {
                val now = System.currentTimeMillis()
                front = VideoWatch.live?.front() ?: AppGuard.front(c, if (from == 0L) now - 60_000L else from - 5_000L, now, front)
                from = now
                val young = SystemClock.elapsedRealtime() - seenAt < 6_000L
                gone = if (front == null || front == app || (minutes && young) || front?.let(Traces::real) == false && !home(c, front)) 0 else gone + 1
                if (gone >= 2) { box = null; b.close(); return }
                if (minutes) {
                    KuroSit.look(c, now, front == app)
                    if (KuroSit.size > n) { n = KuroSit.size; b.minutes(KuroSit.minutes, n) }
                }
            }
            main.postDelayed(this, 1_000L)
        }
    }

    private fun home(ctx: Context, pkg: String?): Boolean {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return ctx.packageManager.resolveActivity(i, 0)?.activityInfo?.packageName == pkg
    }

    /** She was obeyed: Bamboo comes to the front and says at which number. */
    private fun back(ctx: Context) {
        Choices.setText(ctx, "videostop", KuroSit.told(minutes, n))
        if (!test) Videos.change(ctx) { it.copy(stopped = it.stopped + 1) }
        n = 0
        KuroWatch.obeyed()
        leave()
        runCatching { ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra("open", "videos/back")) }
    }

    /** The window itself: her picture and the number, a menu below her, and at forty the two buttons. */
    private class Box(private val ctx: Context, private var n: Int, private val minutes: Boolean) {
        private val wm = ctx.getSystemService(WindowManager::class.java)
        private val d = ctx.resources.displayMetrics.density
        private val face: Typeface = runCatching { ResourcesCompat.getFont(ctx, R.font.nunito_800) }.getOrNull() ?: Typeface.DEFAULT_BOLD
        private val root = FrameLayout(ctx)
        private val kuro = Kuro(ctx, face)
        private var menu: View? = null
        private var stop: View? = null
        private var said: TextView? = null
        private var small = false
        private var bars = 0
        private val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = (34 * d).toInt() }

        private val column = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }

        fun open() {
            column.addView(kuro)
            root.addView(column, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL))
            kuro.label = if (minutes) "1 min" else "$n"
            kuro.set(n, jump = true)
            touch()
            wm.addView(root, lp)
        }

        fun close() { kuro.stop(); runCatching { wm.removeView(root) } }

        fun bump(to: Int) {
            n = to
            kuro.label = "$n"
            kuro.set(n)
            if (n % 10 == 0) KuroSize.says(n)?.let(::say)
            if (KuroSize.stops(n)) stopHere()
        }

        fun minutes(m: Int, to: Int) {
            val stops = to / 10 != n / 10 && to >= 40
            n = to
            kuro.label = "${m.coerceAtLeast(1)} min"
            kuro.set(n)
            if (stops) { say("That is enough for today."); stopHere() }
        }

        private fun update() { runCatching { wm.updateViewLayout(root, lp) } }

        private fun touch() {
            var x0 = 0f; var y0 = 0f
            kuro.setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { x0 = e.rawX; y0 = e.rawY }
                    MotionEvent.ACTION_UP -> {
                        val dx = e.rawX - x0
                        when {
                            stop != null -> { kuro.poke(); say("I stay here for today.") }
                            abs(dx) > 36 * d -> shrink(!small)
                            small -> shrink(false)
                            else -> { kuro.poke(); menu(menu == null) }
                        }
                        v.performClick()
                    }
                }
                true
            }
        }

        private fun shrink(on: Boolean) {
            menu(false)
            small = on
            kuro.small = on
            kuro.set(n, jump = true)
            lp.gravity = Gravity.TOP or if (on) Gravity.END else Gravity.CENTER_HORIZONTAL
            lp.y = ((if (on) 150 else 34) * d).toInt()
            update()
        }

        private fun plate(color: Int, r: Float) = GradientDrawable().apply { setColor(color); cornerRadius = r * d }

        private fun word(t: String, size: Float, color: Int = 0xFFFFFFFF.toInt()) = TextView(ctx).apply { text = t; textSize = size; setTextColor(color); typeface = face; gravity = Gravity.CENTER; includeFontPadding = false }

        private fun button(t: String, color: Int, ink: Int, tap: () -> Unit) = word(t, 17f, ink).apply { background = plate(color, 18f); isClickable = true; setOnClickListener { tap() } }

        private fun gap(h: Int) = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (h * d).toInt())

        private fun menu(on: Boolean) {
            menu?.let { column.removeView(it) }
            menu = null
            if (!on) return
            val day = Videos.all(ctx)[LocalDate.now()] ?: Videos.Day()
            val m = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = plate(0xF0181428.toInt(), 26f)
                val p = (14 * d).toInt()
                setPadding(p, p, p, p)
                val min = (day.ms / 60_000L).toInt()
                addView(word(if (minutes) "Video apps today: $min min" else "${day.n} today, $min min", 18f), gap(40))
                addView(button("Make it small", 0x29FFFFFF, -1) { shrink(true) }, gap(48))
                addView(button("Stop counting for today", 0x29FFFFFF, -1) { KuroWatch.quiet(ctx) }, gap(48).apply { topMargin = (8 * d).toInt() })
            }
            menu = m
            column.addView(m, LinearLayout.LayoutParams((280 * d).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (8 * d).toInt() })
        }

        private fun say(t: String) {
            said?.let { column.removeView(it) }
            if (small) return
            val b = word(t, 17f, 0xFF1E2B26.toInt()).apply { background = plate(0xFFFFFFFF.toInt(), 20f); val p = (12 * d).toInt(); setPadding(p + p / 2, p, p + p / 2, p); maxWidth = (300 * d).toInt() }
            said = b
            column.addView(b, 1, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (8 * d).toInt() })
            main.postDelayed({ if (said === b) { column.removeView(b); said = null } }, 2_800L)
        }

        /** She lies on the whole video: nothing behind her can be touched until one of the two buttons is. */
        private fun stopHere() {
            if (stop != null) return
            menu(false)
            if (small) shrink(false)
            val s = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                addView(button("Back to my day", 0xFFFFC93F.toInt(), 0xFF3D2A05.toInt()) { back(ctx) }, gap(58))
                addView(button(if (minutes) "Four more minutes" else "Ten more videos", 0x40FFFFFF, -1) { if (minutes) KuroSit.more() else kuro.label = "30"; KuroOverlay.n = 30; n = 30; free(); kuro.set(30) }, gap(54).apply { topMargin = (10 * d).toInt() })
            }
            stop = s
            root.setBackgroundColor(0xB30A0818.toInt())
            root.isClickable = true
            lp.width = WindowManager.LayoutParams.MATCH_PARENT; lp.height = WindowManager.LayoutParams.MATCH_PARENT; lp.y = 0
            // The whole screen, also the strip at the bottom that Android keeps for its own line.
            if (Build.VERSION.SDK_INT >= 30) { bars = lp.fitInsetsTypes; lp.fitInsetsTypes = 0 }
            (column.layoutParams as FrameLayout.LayoutParams).topMargin = (50 * d).toInt()
            root.addView(s, FrameLayout.LayoutParams((320 * d).toInt(), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = ((if (Build.VERSION.SDK_INT >= 30) 88 else 64) * d).toInt() })
            update()
            if (!test) Videos.change(ctx) { it.copy(asked = it.asked + 1) }
            VoiceLog.add("videos:stopped:$n")
        }

        private fun free() {
            stop?.let { root.removeView(it) }
            stop = null
            root.background = null
            root.isClickable = false
            lp.width = WindowManager.LayoutParams.WRAP_CONTENT; lp.height = WindowManager.LayoutParams.WRAP_CONTENT; lp.y = (34 * d).toInt()
            if (Build.VERSION.SDK_INT >= 30) lp.fitInsetsTypes = bars
            (column.layoutParams as FrameLayout.LayoutParams).topMargin = 0
            update()
            say(if (minutes) "Four more minutes, and then we stop." else "Ten more, and then we stop.")
        }
    }

    /** Her moving picture (twelve frames, there and back) on the dark pill with the number. */
    internal class Kuro(ctx: Context, private val face: Typeface) : View(ctx) {
        private val d = resources.displayMetrics.density
        private var sheet = 0
        private var pic = BitmapFactory.decodeResource(resources, R.drawable.kuro_idle)
        private var s = .3f
        private var goal = .3f
        private var kick = 0f
        private var anim: ValueAnimator? = null
        var label = "0"
            set(v) { field = v; kick = 1f; invalidate() }
        var small = false
        private val born = SystemClock.uptimeMillis()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        fun set(n: Int, jump: Boolean = false) {
            val r = if (small) R.drawable.kuro_idle else KuroSize.act(n)
            if (r != sheet) { sheet = r; pic = BitmapFactory.decodeResource(resources, r) }
            goal = if (small) .27f else KuroSize.of(n)
            anim?.cancel()
            if (jump) { s = goal; requestLayout() } else anim = ValueAnimator.ofFloat(s, goal).apply { duration = 520; interpolator = android.view.animation.OvershootInterpolator(1.6f); addUpdateListener { s = it.animatedValue as Float; requestLayout() }; start() }
            tick()
        }

        fun poke() { kick = 1f; invalidate() }

        private val again = Runnable { tick() }
        private fun tick() { invalidate(); removeCallbacks(again); postDelayed(again, 80L) }
        fun stop() { removeCallbacks(again); anim?.cancel() }
        override fun onDetachedFromWindow() { stop(); super.onDetachedFromWindow() }

        private fun tall() = H * s * d
        private fun pill() = (46 + s * 12) * d * if (small) .55f else 1f

        override fun onMeasure(w: Int, h: Int) {
            val wide = maxOf(H * s * d * 1.0f, (70 + label.length * 13 + s * 60) * d)
            setMeasuredDimension(wide.toInt().coerceAtMost(resources.displayMetrics.widthPixels), (tall() + pill() + 8 * d).toInt())
        }

        override fun onDraw(c: Canvas) {
            kick = (kick - .12f).coerceAtLeast(0f)
            val f = ((SystemClock.uptimeMillis() - born) / 125L % 22L).toInt().let { if (it > 11) 22 - it else it }
            val fw = pic.width / 4
            val fh = pic.height / 3
            val k = tall() * 1.16f / fh
            val sq = 1f + sin(kick * 3.14f) * .07f
            val w = fw * k * sq
            val h = fh * k / sq
            val feet = tall() + 4 * d
            c.drawBitmap(pic, Rect(f % 4 * fw, f / 4 * fh, f % 4 * fw + fw, f / 4 * fh + fh), RectF(width / 2f - w / 2, feet + h * .035f - h, width / 2f + w / 2, feet + h * .035f), paint)
            val pw = if (small) (26 + label.length * 9) * d else (50 + label.length * 13 + s * 60) * d
            val y = tall()
            paint.color = 0xFF201A38.toInt()
            c.drawRoundRect(RectF(width / 2f - pw / 2, y, width / 2f + pw / 2, y + pill()), pill() / 2, pill() / 2, paint)
            paint.color = if (kick > .1f) 0xFFFFD25E.toInt() else -1
            paint.typeface = face
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = (if (small) 16f else 28 + s * 10) * d * (1 + .28f * kick)
            c.drawText(label, width / 2f, y + pill() / 2 - (paint.ascent() + paint.descent()) / 2, paint)
        }

        private companion object { const val H = 244f }
    }
}
