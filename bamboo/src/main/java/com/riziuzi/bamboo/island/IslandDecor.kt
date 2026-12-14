package com.riziuzi.bamboo.island

import com.riziuzi.bamboo.world.Plant
import com.riziuzi.bamboo.world.Plot

/** Draws simple filled shapes in ARGB colours: Android's canvas in the app, Java's in previews and tests. */
interface Pen {
    fun oval(cx: Float, cy: Float, rx: Float, ry: Float, argb: Int)
    fun polygon(xs: FloatArray, ys: FloatArray, argb: Int)

    /** A straight stroke with round ends. */
    fun line(x0: Float, y0: Float, x1: Float, y1: Float, width: Float, argb: Int)

    /** A thin oval [length] long and [width] wide around ([cx], [cy]), turned by [degrees]. */
    fun leaf(cx: Float, cy: Float, length: Float, width: Float, degrees: Float, argb: Int)
}

/** One bamboo variety's colours (ARGB): stem, its shaded side, the rings on it, and the leaves. */
class Tone(val culm: Int, val shade: Int, val node: Int, val leaf: Int)

/** Where the island sits on screen: the whole island fits, with the sky above and a little sea below. */
object IslandFrame {
    /** World units across the screen at the normal zoom (a little less than the island, so it fills the width). */
    const val FIT_W = 780f

    fun fit(viewW: Float, viewH: Float): Window {
        val h = FIT_W * viewH / viewW
        return Window((Island.WIDTH - FIT_W) / 2f, 510f - h / 2f, FIT_W, h)
    }

    /** The window at [zoom] (1 = the whole island) centred on world point ([cx], [cy]). */
    fun window(fit: Window, zoom: Float, cx: Float, cy: Float): Window {
        val w = fit.w / zoom
        val h = fit.h / zoom
        return Window(cx - w / 2f, cy - h / 2f, w, h)
    }

    /**
     * The camera kept inside the island's frame: zoom between 1 and [maxZoom], and the centre where the view does
     * not slide past the frame. Never fails: at the full view the lowest and highest allowed centre are the same
     * number, and rounding can put "highest" a hair below "lowest" on some screen sizes (1216 x 2640 did), which
     * must not be an error.
     */
    fun clamp(fit: Window, zoom: Float, cx: Float, cy: Float, maxZoom: Float): Triple<Float, Float, Float> {
        val z = if (zoom.isNaN()) 1f else zoom.coerceIn(1f, maxZoom)
        val w = fit.w / z
        val h = fit.h / z
        val x = within(if (cx.isNaN()) fit.x0 + fit.w / 2f else cx, fit.x0 + w / 2f, fit.x0 + fit.w - w / 2f)
        val y = within(if (cy.isNaN()) fit.y0 + fit.h / 2f else cy, fit.y0 + h / 2f, fit.y0 + fit.h - h / 2f)
        return Triple(z, x, y)
    }

    private fun within(v: Float, lo: Float, hi: Float): Float = if (hi < lo) (lo + hi) / 2f else v.coerceIn(lo, hi)

    /** Screen x of a world x in [win] shown [viewW] pixels wide. */
    fun sx(x: Float, win: Window, viewW: Float): Float = (x - win.x0) * viewW / win.w

    /** Screen y of a spot standing on its terrace. */
    fun sy(island: Island, spot: Spot, win: Window, viewW: Float): Float = (spot.y - island.lift(spot.level) - win.y0) * viewW / win.w
}

/**
 * The things standing on the island, drawn from the back to the front so nearer ones cover farther ones: forests,
 * the summit temple, and the plots (a bamboo clump where sessions grew plants, bare tilled earth on a day with
 * none). Sizes are in "sprite units" of [K] world units, so everything grows and shrinks with the zoom.
 */
object IslandDecor {
    const val K = 1.44f

    fun draw(pen: Pen, island: Island, look: IslandLook, plots: List<Plot>, today: Int, win: Window, viewW: Float, tones: (Int) -> Tone) {
        val s = viewW / win.w
        val k = K * s
        val viewH = win.h * s
        val items = ArrayList<Pair<Float, () -> Unit>>(island.trees.size + plots.size + 1)
        fun place(spot: Spot, drawIt: (Float, Float) -> Unit) {
            val px = IslandFrame.sx(spot.x, win, viewW)
            val py = IslandFrame.sy(island, spot, win, viewW)
            if (px < -30f * k || px > viewW + 30f * k || py < -10f * k || py > viewH + 40f * k) return
            items += spot.y to { drawIt(px, py) }
        }
        for (t in island.trees) {
            val c = treeColor(look, t.spot.level, t.autumn, t.kind)
            place(t.spot) { x, y -> if (t.kind == TreeKind.PINE) pine(pen, x, y, k, c) else round(pen, x, y, k, c) }
        }
        place(island.summit) { x, y -> temple(pen, x, y, k) }
        for (plot in plots) {
            val spot = island.plots.getOrNull(plot.index) ?: continue
            when {
                plot.plants.isNotEmpty() -> place(spot) { x, y -> clump(pen, x, y, k, plot.plants, look, tones) }
                plot.index < today -> place(spot) { x, y -> bare(pen, x, y, k) }
            }
        }
        items.sortBy { it.first }
        for ((_, d) in items) d()
    }

    private fun argb(a: Int, rgb: Int) = (a shl 24) or (rgb and 0xFFFFFF)
    private fun solid(rgb: Int) = argb(255, rgb)

    internal fun treeColor(look: IslandLook, level: Int, autumn: Boolean, kind: TreeKind): Int = when (look) {
        IslandLook.GOOD -> if (autumn) Rgb.of(196, 150, 64) else if (level < 7) Rgb.of(78, 150, 66) else Rgb.of(60, 120, 70)
        IslandLook.RAIN -> if (autumn) Rgb.of(190, 146, 62) else if (level < 7) Rgb.of(64, 142, 60) else Rgb.of(50, 112, 64)
        IslandLook.FROST -> if (kind == TreeKind.PINE && level >= 5) Rgb.of(214, 226, 234) else Rgb.of(122, 156, 132)
        IslandLook.DROUGHT -> if (autumn) Rgb.of(186, 150, 80) else if (level < 7) Rgb.of(150, 150, 80) else Rgb.of(130, 136, 86)
        IslandLook.HEAT -> if (autumn) Rgb.of(200, 150, 70) else if (level < 7) Rgb.of(118, 156, 70) else Rgb.of(98, 128, 72)
    }

    private fun rect(pen: Pen, x0: Float, y0: Float, x1: Float, y1: Float, argb: Int) =
        pen.polygon(floatArrayOf(x0, x1, x1, x0), floatArrayOf(y0, y0, y1, y1), argb)

    private fun round(pen: Pen, x: Float, y: Float, k: Float, base: Int) {
        pen.oval(x + 4f * k, y, 9f * k, 3f * k, argb(80, Rgb.of(20, 40, 25)))
        rect(pen, x - 1f * k, y - 7f * k, x + 1f * k, y, solid(Rgb.of(110, 80, 52)))
        pen.oval(x, y - 12f * k, 7.5f * k, 7.5f * k, solid(Rgb.scale(base, 0.78f)))
        pen.oval(x - 1.5f * k, y - 14f * k, 5.5f * k, 5.5f * k, solid(base))
        pen.oval(x - 3f * k, y - 16f * k, 2.6f * k, 2.6f * k, solid(Rgb.scale(base, 1.25f)))
    }

    private fun pine(pen: Pen, x: Float, y: Float, k: Float, base: Int) {
        pen.oval(x + 4f * k, y, 8f * k, 2.6f * k, argb(80, Rgb.of(20, 40, 25)))
        rect(pen, x - 1f * k, y - 7f * k, x + 1f * k, y, solid(Rgb.of(110, 80, 52)))
        for ((yt, w) in listOf(16f to 4f, 21f to 6f, 26f to 8f)) {
            val top = y + (yt - 40f) * k
            val bottom = y + (yt - 30f) * k
            pen.polygon(floatArrayOf(x, x - w * k, x + w * k), floatArrayOf(top, bottom, bottom), solid(Rgb.scale(base, 0.8f)))
            pen.polygon(floatArrayOf(x, x - w * k, x), floatArrayOf(top, bottom, bottom), solid(Rgb.scale(base, 1.08f)))
        }
    }

    private fun temple(pen: Pen, x: Float, y: Float, k: Float) {
        pen.oval(x + 6f * k, y, 14f * k, 4f * k, argb(70, Rgb.of(20, 30, 20)))
        rect(pen, x - 10f * k, y - 12f * k, x + 10f * k, y, solid(Rgb.of(244, 236, 220)))
        for (dx in listOf(-8f, -3f, 2f, 7f)) rect(pen, x + dx * k, y - 10f * k, x + (dx + 1.5f) * k, y, solid(Rgb.of(214, 204, 186)))
        pen.polygon(floatArrayOf(x - 13f * k, x, x + 13f * k), floatArrayOf(y - 11f * k, y - 21f * k, y - 11f * k), solid(Rgb.of(200, 150, 70)))
        pen.polygon(floatArrayOf(x - 13f * k, x, x), floatArrayOf(y - 11f * k, y - 21f * k, y - 11f * k), solid(Rgb.of(214, 168, 86)))
        pen.oval(x, y - 23f * k, 2f * k, 2f * k, solid(Rgb.of(250, 214, 110)))
    }

    private fun bare(pen: Pen, x: Float, y: Float, k: Float) {
        pen.oval(x, y, 6f * k, 2f * k, argb(150, Rgb.of(150, 115, 80)))
        pen.line(x - 4f * k, y - 0.5f * k, x + 4f * k, y - 0.5f * k, 0.5f * k, argb(170, Rgb.of(110, 84, 58)))
        pen.line(x - 3.5f * k, y + 0.7f * k, x + 3.5f * k, y + 0.7f * k, 0.5f * k, argb(170, Rgb.of(110, 84, 58)))
    }

    private val shootX = floatArrayOf(-4.5f, 4f, -2.5f, 5.5f, -6f, 2.5f, -3.5f, 4.8f)

    /**
     * A day's plants: the tall main plant (the Mother Bamboo) in the middle and the smaller shoots around it. Bamboo
     * keeps its own look; the other species are drawn by [PlantMinis].
     */
    private fun clump(pen: Pen, x: Float, y: Float, k: Float, plants: List<Plant>, look: IslandLook, tones: (Int) -> Tone) {
        pen.oval(x + 2f * k, y + 0.5f * k, 10f * k, 3.2f * k, argb(80, Rgb.of(20, 40, 25)))
        pen.oval(x, y, 8.5f * k, 2.8f * k, argb(190, Rgb.of(124, 94, 62)))
        var j = 0
        for (p in plants) {
            if (p.mother) continue
            val dx = shootX[j % shootX.size]
            if (p.species == PlantMinis.JADE_BAMBOO) {
                val h = 12f + (j * 3 % 7)
                culm(pen, x + dx * k, y + 0.4f * k, h, if (dx < 0) -0.08f else 0.08f, 1.7f, k, tones(p.variety), look, 2)
            } else {
                PlantMinis.draw(pen, p, x + dx * k, y + 0.4f * k, k, 0.45f + (j % 3) * 0.06f, look, tones(p.variety), j)
            }
            j++
        }
        plants.firstOrNull { it.mother }?.let { m -> PlantMinis.draw(pen, m, x, y, k, 1f, look, tones(m.variety), 0) }
    }

    private fun culm(pen: Pen, bx: Float, by: Float, h: Float, lean: Float, w: Float, k: Float, tone: Tone, look: IslandLook, leaves: Int) {
        val tx = bx + lean * h * k
        val ty = by - h * k
        pen.line(bx, by, tx, ty, w * k, tone.culm)
        pen.line(bx + 0.3f * w * k, by, tx + 0.3f * w * k, ty, 0.4f * w * k, tone.shade)
        var n = 5f
        while (n < h - 1f) {
            val t = n / h
            val nx = bx + (tx - bx) * t
            val ny = by + (ty - by) * t
            pen.line(nx - 0.6f * w * k, ny, nx + 0.6f * w * k, ny, 0.45f * k, tone.node)
            n += 5f
        }
        val leaf = when (look) {
            IslandLook.FROST -> Rgb.mix(tone.leaf and 0xFFFFFF, 0xFFFFFF, 0.45f) or (0xFF shl 24)
            IslandLook.DROUGHT -> Rgb.mix(tone.leaf and 0xFFFFFF, Rgb.of(200, 180, 110), 0.4f) or (0xFF shl 24)
            else -> tone.leaf
        }
        for (li in 0 until leaves) {
            val t = 1f - li * 0.17f
            val lx = bx + (tx - bx) * t
            val ly = by + (ty - by) * t
            pen.leaf(lx - 3f * k, ly + 0.6f * k, 6.5f * k, 1.8f * k, -30f + li * 6f, leaf)
            pen.leaf(lx + 3f * k, ly + 1.4f * k, 6.5f * k, 1.8f * k, 30f - li * 6f, leaf)
        }
    }
}
