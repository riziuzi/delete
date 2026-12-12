package com.riziuzi.bamboo.island

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** How the island looks today, from the weather the student's habits made (handbook Ch 5). */
enum class IslandLook { GOOD, RAIN, FROST, DROUGHT, HEAT }

/** The part of the world shown: [x0], [y0] is its top-left corner in world units (the sky is above y = 0). */
data class Window(val x0: Float, val y0: Float, val w: Float, val h: Float)

/** Colours as 0xRRGGBB numbers. */
internal object Rgb {
    fun of(r: Int, g: Int, b: Int): Int = (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
    fun r(c: Int) = (c shr 16) and 0xFF
    fun g(c: Int) = (c shr 8) and 0xFF
    fun b(c: Int) = c and 0xFF
    fun mix(c1: Int, c2: Int, t: Float): Int {
        val u = t.coerceIn(0f, 1f)
        return of(
            (r(c1) + (r(c2) - r(c1)) * u).toInt(),
            (g(c1) + (g(c2) - g(c1)) * u).toInt(),
            (b(c1) + (b(c2) - b(c1)) * u).toInt(),
        )
    }
    fun scale(c: Int, f: Float): Int = of((r(c) * f).toInt(), (g(c) * f).toInt(), (b(c) * f).toInt())
}

/** One look's colours: terrace tops from the beach to the peak, sky, sea, shallow water and river. */
internal class Palette(
    val tops: IntArray,
    val skyTop: Int,
    val skyLow: Int,
    val seaFar: Int,
    val seaNear: Int,
    val shallow: Int,
    val river: Int,
    /** From this terrace up, cliffs are snowy blue-grey. */
    val snowFrom: Int,
) {
    fun top(level: Int): Int = tops[level.coerceIn(0, tops.size - 1)]

    fun side(level: Int): Int {
        val earth = when {
            level >= snowFrom -> Rgb.of(170, 184, 204)
            level < 10 -> Rgb.of(126, 92, 66)
            else -> Rgb.of(112, 106, 100)
        }
        val t = top(level)
        return Rgb.of(
            (Rgb.r(t) * 0.279f + Rgb.r(earth) * 0.55f).toInt(),
            (Rgb.g(t) * 0.279f + Rgb.g(earth) * 0.55f).toInt(),
            (Rgb.b(t) * 0.279f + Rgb.b(earth) * 0.55f).toInt(),
        )
    }
}

/** Small fixed noise tables for grass texture, foam and waves (the same on every phone). */
internal object Tex {
    private const val N = 64
    private val a = table(7L)
    private val b = table(19L)

    private fun table(seed: Long): FloatArray {
        val rng = Rng(seed)
        val raw = FloatArray(N * N) { rng.float() }
        // Soften once so neighbouring cells blend.
        val out = FloatArray(N * N)
        for (y in 0 until N) for (x in 0 until N) {
            var s = 0f
            for (j in -1..1) for (i in -1..1) s += raw[((y + j + N) % N) * N + (x + i + N) % N]
            out[y * N + x] = s / 9f
        }
        // Stretch to 0..1.
        val lo = out.min()
        val hi = out.max()
        for (i in out.indices) out[i] = (out[i] - lo) / (hi - lo)
        return out
    }

    private fun at(t: FloatArray, x: Float, y: Float): Float {
        val fx = floor(x)
        val fy = floor(y)
        val x0 = ((fx.toInt() % N) + N) % N
        val y0 = ((fy.toInt() % N) + N) % N
        val x1 = (x0 + 1) % N
        val y1 = (y0 + 1) % N
        val u = x - fx
        val v = y - fy
        val p = t[y0 * N + x0] + (t[y0 * N + x1] - t[y0 * N + x0]) * u
        val q = t[y1 * N + x0] + (t[y1 * N + x1] - t[y1 * N + x0]) * u
        return p + (q - p) * v
    }

    fun fine(x: Float, y: Float) = at(a, x / 7f, y / 7f)
    fun broad(x: Float, y: Float) = at(b, x / 40f, y / 40f)
    fun foam(x: Float, y: Float) = at(a, x / 14f + 17f, y / 14f + 5f)
    fun wave(x: Float, y: Float) = at(b, x / 90f + 3f, y / 10f)
}

/**
 * Paints the island into pixels, one screen column at a time from the front to the back, keeping the highest
 * point drawn so far; land further back shows only where it rises above what is in front (the way old voxel games
 * drew landscapes). Each terrace has a flat top, a light edge along its front, a brown cliff below it and a soft
 * shadow from the terrace above; the river and its waterfalls and the foam along the coast are part of the ground.
 */
object IslandPaint {
    private const val SKY_SPAN = 450f
    private const val FOAM = 0xF6FAFA
    private const val FOAM2 = 0xECF6F8
    private const val FALL = 0xD6EEFA

    internal fun palette(look: IslandLook): Palette = when (look) {
        IslandLook.GOOD -> Palette(
            rgbs(
                236, 218, 166, 182, 210, 112, 168, 202, 102, 152, 194, 94, 138, 186, 88, 124, 178, 82, 112, 168, 78,
                100, 156, 74, 92, 144, 72, 108, 138, 86, 136, 134, 112, 152, 146, 128, 166, 162, 150, 182, 180, 174,
                238, 242, 248, 246, 248, 252, 252, 252, 255,
            ),
            Rgb.of(120, 178, 232), Rgb.of(252, 226, 196), Rgb.of(110, 170, 205), Rgb.of(34, 96, 150),
            Rgb.of(96, 198, 206), Rgb.of(96, 170, 214), 14,
        )
        IslandLook.RAIN -> Palette(
            rgbs(
                220, 204, 156, 132, 192, 96, 118, 186, 88, 104, 178, 82, 92, 170, 76, 82, 160, 72, 74, 150, 68,
                66, 140, 64, 62, 130, 62, 84, 128, 76, 120, 124, 104, 140, 136, 122, 158, 156, 148, 176, 176, 172,
                228, 232, 238, 238, 240, 246, 246, 248, 252,
            ),
            Rgb.of(116, 128, 146), Rgb.of(178, 186, 196), Rgb.of(98, 132, 150), Rgb.of(40, 80, 110),
            Rgb.of(90, 176, 186), Rgb.of(84, 150, 200), 14,
        )
        IslandLook.FROST -> {
            val base = palette(IslandLook.GOOD).tops
            val t = IntArray(17) { k ->
                val c = when {
                    k < 4 -> base[k]
                    k == 4 -> Rgb.of(150, 176, 150)
                    k == 5 -> Rgb.of(170, 190, 176)
                    else -> Rgb.of(236, 242, 248)
                }
                Rgb.mix(c, 0xFFFFFF, 0.1f)
            }
            Palette(
                t, Rgb.of(176, 196, 220), Rgb.of(226, 232, 240), Rgb.of(110, 160, 195), Rgb.of(40, 92, 140),
                Rgb.of(120, 196, 210), Rgb.of(200, 222, 240), 7,
            )
        }
        IslandLook.DROUGHT -> Palette(
            rgbs(
                238, 214, 160, 214, 196, 120, 206, 186, 110, 198, 176, 104, 186, 166, 98, 174, 156, 94, 160, 146, 92,
                156, 140, 100, 160, 146, 120, 168, 156, 138, 178, 170, 160, 190, 186, 180, 200, 196, 190, 212, 206, 198,
                224, 220, 214, 232, 228, 222, 238, 236, 232,
            ),
            Rgb.of(176, 196, 214), Rgb.of(252, 222, 170), Rgb.of(118, 168, 196), Rgb.of(44, 100, 146),
            Rgb.of(120, 196, 196), Rgb.of(130, 168, 176), 99,
        )
        IslandLook.HEAT -> Palette(
            rgbs(
                240, 216, 160, 196, 206, 110, 184, 198, 100, 172, 190, 94, 160, 182, 88, 148, 172, 84, 136, 162, 80,
                124, 150, 76, 116, 140, 76, 128, 136, 92, 150, 140, 116, 164, 152, 132, 176, 168, 156, 190, 184, 176,
                230, 228, 224, 238, 236, 232, 244, 242, 238,
            ),
            Rgb.of(236, 206, 168), Rgb.of(255, 214, 160), Rgb.of(110, 170, 200), Rgb.of(34, 96, 150),
            Rgb.of(110, 200, 200), Rgb.of(100, 172, 210), 14,
        )
    }

    private fun rgbs(vararg v: Int): IntArray = IntArray(v.size / 3) { Rgb.of(v[it * 3], v[it * 3 + 1], v[it * 3 + 2]) }

    internal fun sky(p: Palette, y: Float): Int = Rgb.mix(p.skyTop, p.skyLow, (y + SKY_SPAN) / SKY_SPAN)

    internal fun sea(p: Palette, x: Float, y: Float): Int {
        val t = (y / (Island.DEPTH + 400f)).coerceIn(0f, 1f).pow(0.7f)
        return Rgb.scale(Rgb.mix(p.seaFar, p.seaNear, t), 0.93f + 0.12f * Tex.wave(x, y))
    }

    /** Sky above the horizon, sea below it: what shows wherever there is no island. */
    internal fun background(p: Palette, x: Float, y: Float): Int = if (y < 0f) sky(p, y) else sea(p, x, y)

    /** Shallow water and foam near the coast; 0 means plain sea (the background shows). */
    private fun shore(p: Palette, x: Float, y: Float, hv: Float): Int {
        val t = ((hv - (Island.SEA - 0.07f)) / 0.07f).coerceIn(0f, 1f)
        if (t <= 0f) return 0
        var c = Rgb.mix(sea(p, x, y), p.shallow, t.pow(1.6f) * 0.85f)
        val fn = Tex.foam(x, y)
        val f1 = 1f - abs(hv - (Island.SEA - 0.012f)) / 0.010f
        if (f1 > 0f && fn > 0.42f) c = Rgb.mix(c, FOAM, 0.8f * f1)
        val f2 = 1f - abs(hv - (Island.SEA - 0.035f)) / 0.006f
        if (f2 > 0f && fn > 0.55f) c = Rgb.mix(c, FOAM2, 0.45f * f2)
        return c
    }

    private fun land(p: Palette, g: Ground, level: Int, x: Float, y: Float): Int {
        var f = (0.94f + 0.10f * Tex.fine(x, y)) * (0.97f + 0.06f * Tex.broad(x, y))
        // A soft shadow where a higher terrace stands just behind and to the left (the sun is up on the left).
        if (g.levelAt(x - 7f, y - 6f) > level) f *= 0.86f
        if (g.levelAt(x - 14f, y - 12f) > level) f *= 0.93f
        return Rgb.scale(p.top(level), f)
    }

    private fun water(p: Palette, x: Float, y: Float): Int = Rgb.mix(p.river, 0xFFFFFF, 0.08f + 0.14f * Tex.fine(x * 2f, y))

    private fun fall(x: Float, py: Int): Int = Rgb.mix(FALL, 0xFFFFFF, 0.35f * Tex.fine(x * 3f, py * 0.7f))

    /**
     * The island seen through [win], painted into an [outW] by [outH] picture (opaque colours, row by row). It
     * needs no Android: the same seed and window always give the same pixels.
     */
    fun paint(island: Island, look: IslandLook, win: Window, outW: Int, outH: Int, keepGoing: () -> Boolean = { true }): IntArray {
        val p = palette(look)
        val g = island.ground
        val px = IntArray(outW * outH)
        val s = outW / win.w
        for (py in 0 until outH) {
            val wy = win.y0 + (py + 0.5f) / s
            if (wy < 0f) {
                val c = sky(p, wy) or OPAQUE
                px.fill(c, py * outW, py * outW + outW)
            } else {
                for (col in 0 until outW) px[py * outW + col] = sea(p, win.x0 + (col + 0.5f) / s, wy) or OPAQUE
            }
        }
        val maxLift = g.lift(Island.LEVELS)
        val rowStep = 1f / s
        for (col in 0 until outW) {
            // A picture no longer wanted (the view moved on) stops early instead of finishing for nothing.
            if (col % 32 == 0 && !keepGoing()) return px
            val wx = win.x0 + (col + 0.5f) / s
            if (wx < 0f || wx >= Island.WIDTH) continue
            var ybuf = outH
            var gy = min(Island.DEPTH - 0.5f, win.y0 + win.h + maxLift)
            val end = max(0f, win.y0)
            var prevLevel = -1
            var prevLift = 0f
            while (gy >= end) {
                val hv = g.heightAt(wx, gy)
                val level = g.levelOf(hv)
                val lift = g.lift(level)
                val ys = floor((gy - lift - win.y0) * s).toInt()
                if (ys < ybuf) {
                    val from = max(ys, 0)
                    val to = min(ybuf, outH)
                    if (from < to) {
                        if (level < 0) {
                            val c = shore(p, wx, gy, hv)
                            if (c != 0) for (y in from until to) px[y * outW + col] = c or OPAQUE
                        } else {
                            val wet = island.isRiver(wx, gy)
                            val cliff = if (level > prevLevel) ceil((lift - prevLift) * s).toInt() else 0
                            val topC = if (wet) water(p, wx, gy) else land(p, g, level, wx, gy)
                            for (y in from until to) {
                                val d = y - ys
                                val c = when {
                                    cliff > 0 && d == 0 -> Rgb.mix(topC, 0xFFFFFF, 0.16f)
                                    cliff > 0 && d <= cliff ->
                                        if (wet) fall(wx, y) else Rgb.scale(p.side(level), 0.78f + 0.32f * (1f - (d - 1f) / cliff))
                                    else -> topC
                                }
                                px[y * outW + col] = c or OPAQUE
                            }
                        }
                    }
                    ybuf = ys
                    if (ybuf <= 0) break
                }
                prevLevel = level
                prevLift = lift
                gy -= rowStep
            }
        }
        return px
    }

    private const val OPAQUE = -0x1000000 // 0xFF000000
}
