package com.riziuzi.bamboo.rest

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.ui.Pal
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/** Draws the small widget: the opening, the sign of the next thing in it, and the lid. */
internal object NextFace {
    private const val GOLD = 0xFFFFD25E.toInt()

    private val TONE = mapOf(
        NextKind.ASK to (0xFFF0873C to 0xFFB85A18), NextKind.RUN to (0xFF219A6C to 0xFF146B4B), NextKind.SOON to (0xFF219A6C to 0xFF146B4B), NextKind.RED to (0xFFE2574C to 0xFFA8332A),
        NextKind.LOOK to (0xFF5B6085 to 0xFF3A3E5E), NextKind.STORY to (0xFF7A62B8 to 0xFF523E8C), NextKind.PLAN to (0xFF3E8FD0 to 0xFF22659E), NextKind.NEXT to (0xFF219A6C to 0xFF146B4B), NextKind.BACK to (0xFFE8953A to 0xFFA85F14),
        NextKind.SLEEP to (0xFF434F92 to 0xFF2A3268),
    )

    @Volatile private var face: Typeface? = null
    private fun type(ctx: Context) = face ?: runCatching { ResourcesCompat.getFont(ctx, R.font.nunito_800) }.getOrNull()?.also { face = it } ?: Typeface.DEFAULT_BOLD

    private fun fill(c: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c }
    private fun pen(c: Int, w: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c; style = Paint.Style.STROKE; strokeWidth = w; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private fun Canvas.box(x: Float, y: Float, w: Float, h: Float, r: Float, c: Int) = drawRoundRect(RectF(x, y, x + w, y + h), r, r, fill(c))
    private fun Canvas.line(c: Int, w: Float, vararg p: Float) { val l = Path().apply { moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1]) }; drawPath(l, pen(c, w)) }

    private fun Canvas.word(ctx: Context, s: String, x: Float, y: Float, size: Float, c: Int, max: Float) {
        val p = fill(c).apply { typeface = type(ctx); textSize = size; textAlign = Paint.Align.CENTER }
        val w = p.measureText(s)
        if (w > max) p.textSize = size * max / w
        drawText(s, x, y - (p.ascent() + p.descent()) / 2f, p)
    }

    // ------------------------------------------------------------------ the lid and the opening under it

    /** The whole widget and the lid in it, in dp. */
    const val WELL_W = 132f
    const val WELL_H = 58f
    const val LID_W = 63f
    const val LID_H = 52f

    private fun bitmap(w: Float, h: Float, px: Float, draw: (Canvas) -> Unit): Bitmap =
        Bitmap.createBitmap(Math.round(w * px), Math.round(h * px), Bitmap.Config.ARGB_8888).also { draw(Canvas(it).apply { scale(px, px) }) }

    /** One picture of the film: its size and its middle in the well, in dp, the number of pictures, and how long one round takes. */
    const val FILM_W = 44f
    const val FILM_H = 42f
    private const val FILM_X = WELL_W - 34f
    private const val FILM_Y = 23f
    const val PICTURES = 18
    const val ROUND = 2f

    /** The moving sign of [up], as pictures that the widget shows one after the other. */
    fun film(ctx: Context, px: Float, up: NextUp): List<Bitmap> = List(PICTURES) { i ->
        bitmap(FILM_W, FILM_H, px) { c -> c.translate(FILM_W / 2f, FILM_Y - 1f); c.scale(.46f, .46f); sign(ctx, c, up, TONE.getValue(up.kind).first.toInt(), i * ROUND / PICTURES) }
    }

    /**
     * The opening: a dark hollow with the next thing glowing at its right, and two small arrows at its left that show the way
     * back. The button always covers one of the two, so the same picture serves On and Off.
     * [still]: with the sign in it, for a place where nothing moves.
     */
    fun well(ctx: Context, px: Float, up: NextUp, still: Boolean = true): Bitmap = bitmap(WELL_W, WELL_H, px) { c ->
        val (a, b) = TONE.getValue(up.kind)
        val r = WELL_H / 2f
        val body = RectF(0f, 0f, WELL_W, WELL_H)
        c.drawRoundRect(body, r, r, fill(0xFF0E1D18.toInt()))
        c.save()
        c.clipPath(Path().apply { addRoundRect(body, r, r, Path.Direction.CW) })
        val x = WELL_W - 34f
        c.drawCircle(x, r, 60f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.RadialGradient(x, r, 60f, intArrayOf(a.toInt(), b.toInt(), 0x000E1D18), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
        })
        // To the left it goes out, so that nothing glows beside the button while everything is off.
        c.drawRect(0f, 0f, 82f, WELL_H, Paint().apply { shader = LinearGradient(58f, 0f, 82f, 0f, 0xFF0E1D18.toInt(), 0x000E1D18, Shader.TileMode.CLAMP) })
        // The edge throws a shadow inwards, so that it looks deep.
        c.drawRoundRect(RectF(-2f, -2f, WELL_W + 2f, WELL_H + 6f), r + 2f, r + 2f, pen(0x40000000, 5f))
        c.drawRoundRect(RectF(.6f, .6f, WELL_W - .6f, WELL_H - .6f), r, r, pen(0x2EFFFFFF, 1.2f))
        c.restore()
        if (still) { c.save(); c.translate(FILM_X, FILM_Y); c.scale(.46f, .46f); sign(ctx, c, up, a.toInt()); c.restore() }
        c.word(ctx, up.word, x, 45.5f, 11.5f, Color.WHITE, 46f)
        for (i in 0..1) c.line(if (i == 0) 0x66FFFFFF else 0x33FFFFFF, 2.6f, 36f - i * 10f, 22f, 29f - i * 10f, 29f, 36f - i * 10f, 36f)
    }

    /** The lid: how much of today is done, in a ring; grey and "Off" while it closes the opening. */
    fun lid(ctx: Context, px: Float, pct: Int, on: Boolean): Bitmap = bitmap(LID_W, LID_H, px) { c ->
        val r = LID_H / 2f
        val o = RectF(0f, 0f, LID_W, LID_H - 1.5f)
        c.drawRoundRect(RectF(0f, 1.5f, LID_W, LID_H), r, r, fill(if (on) 0xFF14704D.toInt() else 0xFF3E4945.toInt()))
        c.drawRoundRect(o, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, LID_H, if (on) 0xFF3CC590.toInt() else 0xFF82908B.toInt(), if (on) 0xFF1F9A6B.toInt() else 0xFF5E6B66.toInt(), Shader.TileMode.CLAMP)
        })
        c.drawRoundRect(RectF(1f, 1f, LID_W - 1f, LID_H - 2.5f), r - 1f, r - 1f, pen(0x4DFFFFFF, 1.2f))
        val x = if (on) 27f else LID_W / 2f
        val y = (LID_H - 1.5f) / 2f
        if (!on) { c.word(ctx, "Off", x, y, 19f, Color.WHITE, 44f); return@bitmap }
        val ring = RectF(x - 18f, y - 18f, x + 18f, y + 18f)
        c.drawCircle(x, y, 18f, fill(0x26000000))
        c.drawArc(ring, 0f, 360f, false, pen(0x40FFFFFF, 3.6f))
        if (pct > 0) c.drawArc(ring, -90f, 3.6f * pct.coerceIn(0, 100), false, pen(GOLD, 3.6f))
        c.word(ctx, "$pct", x, y, 15.5f, Color.WHITE, 27f)
        // Two lines to put the finger on.
        c.line(0x8CFFFFFF.toInt(), 2.2f, 51f, 19f, 51f, 31.5f); c.line(0x8CFFFFFF.toInt(), 2.2f, 55.5f, 21f, 55.5f, 29.5f)
    }

    private fun lamp(c: Canvas, s: Float) {
        c.save(); c.scale(s, s)
        c.line(Color.WHITE, 3f, 0f, -25f, 0f, -17f)
        c.box(-13f, -17f, 26f, 34f, 12f, Color.WHITE)
        c.box(-8f, -19f, 16f, 5f, 2f, 0xFFF4D9A8.toInt()); c.box(-8f, 14f, 16f, 5f, 2f, 0xFFF4D9A8.toInt())
        c.line(0xBFF0873C.toInt(), 2.4f, -12f, -6f, 12f, -6f); c.line(0xBFF0873C.toInt(), 2.4f, -12f, 3f, 12f, 3f)
        c.line(Color.WHITE, 3f, 0f, 19f, 0f, 26f)
        c.restore()
    }

    private fun ring(c: Canvas, share: Float) {
        val o = RectF(-33f, -33f, 33f, 33f)
        c.drawArc(o, 0f, 360f, false, pen(0x59FFFFFF, 4f))
        if (share > 0f) c.drawArc(o, -90f, 360f * share, false, pen(GOLD, 4.6f))
    }

    /** From 0 to 1 and back, [n] times in one round. */
    private fun up(t: Float, n: Int = 1) = abs(sin(t * PI.toFloat() * n / ROUND))
    private fun sway(t: Float, n: Int = 1) = sin(t * 2f * PI.toFloat() * n / ROUND)

    /** The sign: always a thing that the place itself is made of. [t]: seconds of its film. */
    private fun sign(ctx: Context, c: Canvas, up: NextUp, tone: Int, t: Float = 0f) {
        when (up.kind) {
            NextKind.ASK -> {
                c.box(-31f, -20f, 62f, 36f, 9f, Color.WHITE)
                c.drawPath(Path().apply { moveTo(-16f, 14f); lineTo(-15f, 27f); lineTo(-3f, 14f); close() }, fill(Color.WHITE))
                // The bars of a voice.
                listOf(6f, 11f, 14f, 9f, 6f).forEachIndexed { i, q -> val h = if (t == 0f) q else 5f + 13f * up(t + i * .27f, 3); c.line(tone, 4.4f, -16f + i * 8f, -2f - h / 2f, -16f + i * 8f, -2f + h / 2f) }
            }
            NextKind.RUN, NextKind.SOON -> { ring(c, up.share); c.rotate(13f * sway(t), 0f, -23f); lamp(c, .92f) }
            NextKind.RED -> {
                c.rotate(10f * sway(t, 2), 0f, -31f)
                c.line(Color.WHITE, 3.4f, 0f, -31f, 0f, -22f); c.box(-20f, -23f, 40f, 46f, 17f, Color.WHITE); c.line(Color.WHITE, 3.4f, 0f, 24f, 0f, 31f)
                c.word(ctx, "?", 0f, 1f, 34f, tone, 40f)
            }
            NextKind.LOOK -> {
                c.rotate(if (t in .9f..1.5f) 7f * sin(t * 42f) else 0f)
                c.box(-17f, -29f, 34f, 58f, 8f, Color.WHITE); c.box(-12f, -23f, 24f, 46f, 4f, 0xFFC8D0F0.toInt())
                c.drawPath(Path().apply { moveTo(-6f, -8f); lineTo(9f, 0f); lineTo(-6f, 8f); close() }, fill(tone))
                // The arrow climbs all the time: more than on other days.
                c.translate(0f, 6f - 12f * up(t, 2))
                c.line(GOLD, 5.5f, -30f, 14f, -30f, -16f); c.line(GOLD, 5.5f, -37f, -9f, -30f, -17f, -23f, -9f)
            }
            NextKind.STORY -> {
                for (i in 0 until 4) c.drawArc(RectF(-32f, -32f, 32f, 32f), -82f + i * 90f + t / ROUND * 360f, 74f, false, pen(if (i == 0) GOLD else 0x73FFFFFF, 5f))
                c.save()
                c.clipPath(Path().apply { addCircle(0f, 0f, 25f, Path.Direction.CW) })
                c.drawColor(0xFFFFE1C2.toInt())
                // Kon's face: a square out of the first picture of the strip.
                runCatching { BitmapFactory.decodeResource(ctx.resources, Pal.KON_WAVE.sheet, BitmapFactory.Options().apply { inScaled = false }) }.getOrNull()?.let { b ->
                    val a = b.width / Pal.COLUMNS / 224f
                    c.drawBitmap(b, Rect((28 * a).toInt(), (68 * a).toInt(), (152 * a).toInt(), (192 * a).toInt()), RectF(-25f, -25f, 25f, 25f), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
                }
                c.restore()
            }
            NextKind.PLAN -> {
                (1f + .12f * up(t)).let { c.scale(it, it) }
                c.box(-26f, -22f, 52f, 48f, 10f, Color.WHITE); c.box(-26f, -22f, 52f, 14f, 7f, 0xFFBFE0F7.toInt())
                c.line(Color.WHITE, 5f, -13f, -28f, -13f, -18f); c.line(Color.WHITE, 5f, 13f, -28f, 13f, -18f)
                c.line(tone, 6f, -10f, 9f, 10f, 9f); c.line(tone, 6f, 0f, -1f, 0f, 19f)
            }
            NextKind.NEXT -> { c.rotate(13f * sway(t), 0f, -26f); lamp(c, 1.06f) }
            // The moon of the night button on Home, and two stars.
            NextKind.SLEEP -> {
                listOf(Triple(24f, -20f, 0f), Triple(35f, 0f, 1f)).forEach { (x, y, o) -> c.drawCircle(x, y, 2.6f + 1.8f * up(t + o), fill(((90 + 165 * up(t + o)).toInt() shl 24) or 0xFFFFFF)) }
                c.rotate(7f * sway(t))
                c.drawPath(Path().apply { moveTo(7f, -27f); cubicTo(-25f, -22f, -27f, 12f, -5f, 24f); cubicTo(10f, 31f, 25f, 19f, 27f, 7f); cubicTo(7f, 15f, -8f, -5f, 7f, -27f); close() }, fill(Color.WHITE))
            }
            // A sand glass: the sand runs down, then the glass is turned over and it begins again.
            NextKind.BACK -> {
                c.rotate(((t - 1.45f) / .55f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) } * 180f)
                c.line(Color.WHITE, 5f, -17f, -27f, 17f, -27f); c.line(Color.WHITE, 5f, -17f, 27f, 17f, 27f)
                c.drawPath(Path().apply { moveTo(-13f, -25f); lineTo(13f, -25f); lineTo(3f, 0f); lineTo(13f, 25f); lineTo(-13f, 25f); lineTo(-3f, 0f); close() }, pen(Color.WHITE, 4f))
                val down = (t / 1.45f).coerceIn(0f, 1f)
                val above = sqrt(1f - down)
                val below = sqrt(down)
                c.drawPath(Path().apply { moveTo(-9.5f * above, -3f - 20f * above); lineTo(9.5f * above, -3f - 20f * above); lineTo(0f, -3f); close() }, fill(GOLD))
                c.drawPath(Path().apply { moveTo(-9.5f * below, 23f); lineTo(9.5f * below, 23f); lineTo(0f, 23f - 20f * below); close() }, fill(GOLD))
                if (down < 1f) c.line(GOLD, 2.4f, 0f, -4f, 0f, 22f - 20f * below)
            }
        }
    }
}
