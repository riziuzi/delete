package com.riziuzi.bamboo.island

import com.riziuzi.bamboo.world.Plant
import com.riziuzi.bamboo.world.Plot
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The island-sized plants: a small, still version of each species (the same shapes and colours as the big
 * growing ones, in a few strokes), drawn with the island's [Pen]. Sizes are in sprite units of [k] pixels; the
 * plant stands on ([x], [y]); [s] is 1 for a day's main plant and smaller for the shoots around it.
 * Species numbers match ui.plants.PlantSpecies.all.
 */
object PlantMinis {
    const val JADE_BAMBOO = 0
    const val EMERALD_PUFF = 1
    const val MOONPETAL = 2
    const val FIDDLEHEAD_FERN = 3
    const val LANTERN_LILY = 4
    const val COUNT = 5

    /**
     * Test mode shows the species side by side: each planted day gets one species (all its plants), mixed by
     * day so neighbours differ, to see how the island looks with all of them.
     */
    fun mixed(plots: List<Plot>): List<Plot> = plots.map { p ->
        val sp = ((p.index * 7 + p.index / COUNT) % COUNT + COUNT) % COUNT
        p.copy(plants = p.plants.map { it.copy(species = sp) })
    }

    fun draw(pen: Pen, plant: Plant, x: Float, y: Float, k: Float, s: Float, look: IslandLook, tone: Tone, seed: Int) {
        when (plant.species) {
            EMERALD_PUFF -> tree(pen, x, y, k * s, look, seed)
            MOONPETAL -> moonpetal(pen, x, y, k * s, look, seed)
            FIDDLEHEAD_FERN -> fern(pen, x, y, k * s, look, seed)
            LANTERN_LILY -> lily(pen, x, y, k * s, look, seed)
            else -> bamboo(pen, x, y, k * s, look, tone, seed)
        }
    }

    private fun argb(a: Int, rgb: Int) = (a shl 24) or (rgb and 0xFFFFFF)
    private fun solid(rgb: Int) = argb(255, rgb)

    /** Foliage in frost or drought looks paler or straw-tinted, as the island's own trees do. */
    private fun foliage(rgb: Int, look: IslandLook): Int = solid(
        when (look) {
            IslandLook.FROST -> Rgb.mix(rgb, 0xFFFFFF, 0.45f)
            IslandLook.DROUGHT -> Rgb.mix(rgb, Rgb.of(200, 180, 110), 0.4f)
            else -> rgb
        },
    )

    private fun shadow(pen: Pen, x: Float, y: Float, k: Float, w: Float) = pen.oval(x + 2f * k, y + 0.5f * k, w * k, w * 0.3f * k, argb(80, Rgb.of(20, 40, 25)))

    // --- Jade Bamboo: three ringed stalks, fans of leaves at the joints, a crown of leaves at each top. ---------
    private fun bamboo(pen: Pen, x: Float, y: Float, k: Float, look: IslandLook, tone: Tone, seed: Int) {
        shadow(pen, x, y, k, 10f)
        pen.oval(x, y, 7.5f * k, 2.4f * k, argb(190, Rgb.of(70, 86, 50)))
        val leaf = foliage(tone.leaf and 0xFFFFFF, look)
        val leafDark = foliage(Rgb.scale(tone.leaf and 0xFFFFFF, 0.72f), look)
        culm(pen, x - 2.5f * k, y, 22f, -0.22f, 1.9f, k, tone, leaf, leafDark, 3, seed + 1)
        culm(pen, x + 2.6f * k, y, 18f, 0.24f, 1.7f, k, tone, leaf, leafDark, 2, seed + 2)
        culm(pen, x, y, 30f, 0.04f, 2.5f, k, tone, leaf, leafDark, 4, seed)
    }

    private fun culm(pen: Pen, bx: Float, by: Float, h: Float, lean: Float, w: Float, k: Float, tone: Tone, leaf: Int, leafDark: Int, sprays: Int, seed: Int) {
        val tx = bx + lean * h * k
        val ty = by - h * k
        pen.line(bx, by, tx, ty, w * k, tone.culm)
        pen.line(bx + 0.3f * w * k, by, tx + 0.3f * w * k, ty, 0.4f * w * k, tone.shade)
        var n = 4.5f
        while (n < h - 1f) {
            val t = n / h
            val nx = bx + (tx - bx) * t
            val ny = by + (ty - by) * t
            pen.line(nx - 0.6f * w * k, ny, nx + 0.6f * w * k, ny, 0.45f * k, tone.node)
            n += 4.5f
        }
        // Fans at the upper joints, alternating sides.
        for (j in 0 until sprays) {
            val t = 0.5f + j * (0.42f / sprays)
            val nx = bx + (tx - bx) * t
            val ny = by + (ty - by) * t
            val side = if ((j + seed) % 2 == 0) 1f else -1f
            for (l in 0 until 3) {
                val a = (if (side > 0) 12f else 168f) + side * (-18f + l * 16f)
                val len = 6.2f * k
                val r = a * PI.toFloat() / 180f
                pen.leaf(nx + cos(r) * len * 0.55f, ny + sin(r) * len * 0.55f, len, 1.6f * k, a, if (l == 1) leaf else leafDark)
            }
        }
        // The crown.
        for (l in 0 until 5) {
            val a = -160f + l * 35f
            val len = 7f * k
            val r = a * PI.toFloat() / 180f
            pen.leaf(tx + cos(r) * len * 0.5f, ty + sin(r) * len * 0.5f + 0.5f * k, len, 1.8f * k, a, if (l % 2 == 0) leaf else leafDark)
        }
    }

    // --- Emerald Puff: a curved trunk under a cluster of green puffs. -------------------------------------------
    private fun tree(pen: Pen, x: Float, y: Float, k: Float, look: IslandLook, seed: Int) {
        shadow(pen, x, y, k, 11f)
        val bark = solid(Rgb.of(74, 48, 36))
        pen.polygon(floatArrayOf(x - 1.8f * k, x - 0.6f * k, x + 0.8f * k, x + 1.6f * k), floatArrayOf(y, y - 16f * k, y - 16f * k, y), bark)
        pen.line(x + 0.4f * k, y - 11f * k, x + 5f * k, y - 15f * k, 1f * k, bark)
        val dark = foliage(Rgb.of(27, 110, 55), look)
        val mid = foliage(Rgb.of(44, 154, 71), look)
        val light = foliage(Rgb.of(106, 211, 95), look)
        val glint = foliage(Rgb.of(166, 234, 116), look)
        pen.oval(x + 1f * k, y - 17f * k, 10.5f * k, 6.5f * k, solid(Rgb.of(22, 48, 28)))
        for ((dx, dy, r) in listOf(Triple(0f, -24f, 8f), Triple(-6f, -19f, 6.5f), Triple(6.5f, -18f, 7f), Triple(-2f, -28f, 6f))) {
            pen.oval(x + (dx + 0.8f) * k, y + (dy + 1f) * k, r * k, r * 0.92f * k, dark)
            pen.oval(x + dx * k, y + dy * k, r * 0.9f * k, r * 0.84f * k, mid)
            pen.oval(x + (dx - r * 0.25f) * k, y + (dy - r * 0.25f) * k, r * 0.5f * k, r * 0.46f * k, light)
            pen.oval(x + (dx - r * 0.38f) * k, y + (dy - r * 0.4f) * k, r * 0.18f * k, r * 0.16f * k, glint)
        }
    }

    // --- Moonpetal: glowing blue paddles and pink sprigs in a pool of light. ----------------------------------
    private fun moonpetal(pen: Pen, x: Float, y: Float, k: Float, look: IslandLook, seed: Int) {
        pen.oval(x, y - 9f * k, 13f * k, 12f * k, argb(46, Rgb.of(111, 134, 255)))
        pen.oval(x, y, 11f * k, 2.6f * k, argb(120, Rgb.of(242, 182, 230)))
        // Pink sprigs behind.
        for ((a, l) in listOf(-24f to 17f, 28f to 15f)) {
            val r = (a - 90f) * PI.toFloat() / 180f
            val tx = x + cos(r) * l * k
            val ty = y + sin(r) * l * k
            pen.line(x, y, tx, ty, 0.5f * k, solid(Rgb.of(227, 141, 184)))
            for (j in 1..4) {
                val t = j / 4.6f
                val px = x + (tx - x) * t
                val py = y + (ty - y) * t
                pen.leaf(px - 1.1f * k, py, 2.2f * k, 1f * k, a - 40f, solid(Rgb.of(255, 208, 230)))
                pen.leaf(px + 1.1f * k, py, 2.2f * k, 1f * k, a + 40f, solid(Rgb.of(255, 208, 230)))
            }
        }
        val base = foliage(Rgb.of(26, 35, 112), look)
        val mid = foliage(Rgb.of(59, 95, 216), look)
        val tip = foliage(Rgb.of(169, 193, 255), look)
        for ((a, l, w) in listOf(Triple(-52f, 12f, 5f), Triple(54f, 11f, 5f), Triple(-28f, 16f, 6f), Triple(32f, 15f, 6f), Triple(-6f, 20f, 7f), Triple(16f, 18f, 6.5f))) {
            val r = (a - 90f) * PI.toFloat() / 180f
            val cx = x + cos(r) * l * 0.5f * k
            val cy = y + sin(r) * l * 0.5f * k
            pen.leaf(cx, cy, l * k, w * k, a - 90f, base)
            pen.leaf(cx + cos(r) * 1.2f * k, cy + sin(r) * 1.2f * k, l * 0.78f * k, w * 0.74f * k, a - 90f, mid)
            pen.leaf(cx + cos(r) * l * 0.3f * k, cy + sin(r) * l * 0.3f * k, l * 0.3f * k, w * 0.4f * k, a - 90f, tip)
        }
    }

    // --- Fiddlehead Fern: arching fronds lined with leaflets, from a mossy mound. -----------------------------
    private fun fern(pen: Pen, x: Float, y: Float, k: Float, look: IslandLook, seed: Int) {
        shadow(pen, x, y, k, 12f)
        pen.oval(x, y - 0.5f * k, 7f * k, 2.6f * k, solid(Rgb.of(47, 94, 51)))
        val leaf = foliage(Rgb.of(62, 159, 75), look)
        val dark = foliage(Rgb.of(42, 122, 58), look)
        val stem = solid(Rgb.of(79, 122, 51))
        for ((a0, len) in listOf(-4f to 22f, -40f to 18f, 38f to 18f, -66f to 14f, 64f to 15f)) {
            val side = if (a0 >= 0f) 1f else -1f
            var a = (a0 - 90f) * PI.toFloat() / 180f
            var px = x
            var py = y - 1f * k
            val seg = len / 7f * k
            for (i in 0 until 7) {
                a += side * (0.06f + 0.05f * i)
                val nx = px + cos(a) * seg
                val ny = py + sin(a) * seg
                pen.line(px, py, nx, ny, 0.45f * k, stem)
                if (i >= 1) {
                    val ll = (if (i < 5) 3.2f else 2.2f) * k
                    val deg = a * 180f / PI.toFloat()
                    pen.leaf(nx + cos(a - 1.1f) * ll * 0.5f, ny + sin(a - 1.1f) * ll * 0.5f, ll, 1.1f * k, deg - 63f, dark)
                    pen.leaf(nx + cos(a + 1.1f) * ll * 0.5f, ny + sin(a + 1.1f) * ll * 0.5f, ll, 1.1f * k, deg + 63f, leaf)
                }
                px = nx
                py = ny
            }
        }
        // A baby fiddlehead.
        pen.line(x + 3f * k, y, x + 3.5f * k, y - 5f * k, 0.6f * k, solid(Rgb.of(154, 203, 78)))
        pen.oval(x + 4.2f * k, y - 5.6f * k, 1.2f * k, 1.2f * k, solid(Rgb.of(154, 203, 78)))
    }

    // --- Lantern Lily: strap leaves, bowed stems, warm lanterns with a glow. ----------------------------------
    private fun lily(pen: Pen, x: Float, y: Float, k: Float, look: IslandLook, seed: Int) {
        shadow(pen, x, y, k, 10f)
        val leaf = foliage(Rgb.of(47, 133, 80), look)
        val dark = foliage(Rgb.of(34, 94, 59), look)
        for ((a, l) in listOf(-58f to 13f, 56f to 12f, -30f to 15f, 32f to 14f)) {
            val r = (a - 90f) * PI.toFloat() / 180f
            pen.leaf(x + cos(r) * l * 0.5f * k, y + sin(r) * l * 0.5f * k, l * k, 2.6f * k, a - 90f, if (a < 0) dark else leaf)
        }
        val stem = solid(Rgb.of(62, 122, 71))
        for ((side, h) in listOf(-1f to 24f, 1f to 21f)) {
            val topX = x + side * 5f * k
            val topY = y - h * k
            pen.line(x, y, x + side * 1.5f * k, y - h * 0.6f * k, 0.6f * k, stem)
            pen.line(x + side * 1.5f * k, y - h * 0.6f * k, topX, topY, 0.6f * k, stem)
            pen.line(topX, topY, topX + side * 4f * k, topY + 3f * k, 0.6f * k, stem)
            for (j in 0 until 3) {
                val lx = topX + side * (0.5f + j * 1.7f) * k
                val ly = topY + (2.5f + j * 1.1f) * k
                pen.oval(lx, ly, 3.4f * k, 3.4f * k, argb(70, Rgb.of(255, 197, 110)))
                pen.oval(lx, ly, 1.5f * k, 1.9f * k, solid(Rgb.of(255, 142, 79)))
                pen.oval(lx - 0.3f * k, ly + 0.2f * k, 0.7f * k, 1f * k, solid(Rgb.of(255, 241, 176)))
            }
        }
    }
}
