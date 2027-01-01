package com.riziuzi.bamboo.rest

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.riziuzi.bamboo.R

/** Draws the small widget: one green, one word. Nothing on it moves. */
internal object NextFace {
    private const val GROUND = 0xFF14523C.toInt()
    private const val BUTTON = 0xFF2BA476.toInt()
    private const val GREY = 0xFF75837E.toInt()

    /** What belongs to a block of the plan: these show its lantern over the word. */
    private val BLOCKS = setOf(NextKind.RUN, NextKind.GO, NextKind.SOON, NextKind.NEXT)

    @Volatile private var face: Typeface? = null
    private fun type(ctx: Context) = face ?: runCatching { ResourcesCompat.getFont(ctx, R.font.nunito_800) }.getOrNull()?.also { face = it } ?: Typeface.DEFAULT_BOLD

    private fun fill(c: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c }
    private fun Canvas.box(x: Float, y: Float, w: Float, h: Float, r: Float, c: Int) = drawRoundRect(RectF(x, y, x + w, y + h), r, r, fill(c))
    private fun Canvas.line(c: Int, w: Float, x1: Float, y1: Float, x2: Float, y2: Float) =
        drawPath(Path().apply { moveTo(x1, y1); lineTo(x2, y2) }, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c; style = Paint.Style.STROKE; strokeWidth = w; strokeCap = Paint.Cap.ROUND })

    private fun Canvas.word(ctx: Context, s: String, x: Float, y: Float, size: Float, c: Int, max: Float) {
        val p = fill(c).apply { typeface = type(ctx); textSize = size; textAlign = Paint.Align.CENTER }
        val w = p.measureText(s)
        if (w > max) p.textSize = size * max / w
        drawText(s, x, y - (p.ascent() + p.descent()) / 2f, p)
    }

    /** The whole widget and the button in it, in dp. */
    const val WELL_W = 132f
    const val WELL_H = 58f
    const val LID_W = 63f
    const val LID_H = 52f
    /** The middle of the right side. */
    private const val X = WELL_W - 33.5f

    private fun bitmap(w: Float, h: Float, px: Float, draw: (Canvas) -> Unit): Bitmap =
        Bitmap.createBitmap(Math.round(w * px), Math.round(h * px), Bitmap.Config.ARGB_8888).also { draw(Canvas(it).apply { scale(px, px) }) }

    /** The ground with the next thing at its right: one word, and over it the lantern when it is about a block. */
    fun well(ctx: Context, px: Float, up: NextUp): Bitmap = bitmap(WELL_W, WELL_H, px) { c ->
        c.box(0f, 0f, WELL_W, WELL_H, WELL_H / 2f, GROUND)
        if (up.kind in BLOCKS) {
            lantern(ctx, c, up.letter)
            c.word(ctx, up.word, X, 43.5f, 15f, Color.WHITE, 54f)
        } else c.word(ctx, up.word, X, WELL_H / 2f, 19f, Color.WHITE, 54f)
    }

    /** The button: today's percent, or a grey "Off". */
    fun lid(ctx: Context, px: Float, pct: Int, on: Boolean): Bitmap = bitmap(LID_W, LID_H, px) { c ->
        c.box(0f, 0f, LID_W, LID_H, LID_H / 2f, if (on) BUTTON else GREY)
        c.word(ctx, if (on) "${pct.coerceIn(0, 100)}%" else "Off", LID_W / 2f, LID_H / 2f, 20f, Color.WHITE, 48f)
    }

    private fun lantern(ctx: Context, c: Canvas, letter: String) {
        c.line(Color.WHITE, 2f, X, 5.5f, X, 9f)
        c.box(X - 9.5f, 9f, 19f, 21f, 8f, Color.WHITE)
        c.line(Color.WHITE, 2f, X, 30f, X, 33f)
        if (letter.isNotBlank()) c.word(ctx, letter, X, 19.5f, 14f, GROUND, 15f)
    }
}
