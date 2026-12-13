package com.riziuzi.bamboo.island

import com.riziuzi.bamboo.world.WorldRules
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Where something stands on the island: [x] across (0 to [Island.WIDTH]), [y] its ground row counted from the
 * horizon (0) towards the viewer (up to [Island.DEPTH]), on terrace [level] (-1 is the sea).
 */
data class Spot(val x: Float, val y: Float, val level: Int)

enum class TreeKind { ROUND, PINE }

data class Tree(val spot: Spot, val kind: TreeKind, val autumn: Boolean)

/** A seeded random stream (SplitMix64): the same seed always gives the same numbers, on every phone. */
internal class Rng(seed: Long) {
    private var state = seed

    fun long(): Long {
        state += 1
        return WorldRules.mix(state)
    }

    /** A number from 0 up to (not including) 1. */
    fun float(): Float = (long() ushr 40).toFloat() / (1L shl 24).toFloat()

    /** A bell-curve number around 0 (Box–Muller). */
    fun normal(): Float {
        val u = float().coerceAtLeast(1e-6f)
        val v = float()
        return (sqrt(-2.0 * ln(u.toDouble())) * cos(2 * PI * v)).toFloat()
    }
}

/**
 * The island's ground: a grid of heights, cut into [Island.LEVELS] stacked terraces. Heights in between grid points
 * are blended from the four around them, so the terrace edges come out smooth.
 */
class Ground internal constructor(internal val h: FloatArray, val step: Float) {
    fun heightAt(x: Float, y: Float): Float {
        val gx = (x / Island.WIDTH * (Island.NX - 1)).coerceIn(0f, (Island.NX - 1).toFloat())
        val gy = (y / Island.DEPTH * (Island.NY - 1)).coerceIn(0f, (Island.NY - 1).toFloat())
        val x0 = min(gx.toInt(), Island.NX - 2)
        val y0 = min(gy.toInt(), Island.NY - 2)
        val fx = gx - x0
        val fy = gy - y0
        val i = y0 * Island.NX + x0
        val a = h[i] + (h[i + 1] - h[i]) * fx
        val b = h[i + Island.NX] + (h[i + Island.NX + 1] - h[i + Island.NX]) * fx
        return a + (b - a) * fy
    }

    /** The terrace a height belongs to: -1 for the sea, 0 for the beach, up to [Island.LEVELS] at the peak. */
    fun levelOf(v: Float): Int = if (v < Island.SEA) -1 else min(((v - Island.SEA) / step).toInt(), Island.LEVELS)

    fun levelAt(x: Float, y: Float): Int = levelOf(heightAt(x, y))

    /** How far up the screen a terrace is lifted, in world units. */
    fun lift(level: Int): Float = if (level < 0) 0f else level * Island.LIFT + Island.BEACH
}

/**
 * The student's island (handbook Ch 4): a terraced mountain made from the world's seed, with a river, forests, the
 * summit temple, a meadow kept for the village, and one plot for each day of the world, climbing terrace by terrace
 * from the shore towards the temple. Everything comes from the seed, so nothing of it needs saving.
 */
class Island internal constructor(
    val seed: Long,
    val capacity: Int,
    val ground: Ground,
    internal val levelMap: ByteArray,
    internal val visible: BooleanArray,
    internal val riverMask: ByteArray,
    val river: List<Spot>,
    val village: Spot,
    val summit: Spot,
    val plots: List<Spot>,
    val trees: List<Tree>,
) {
    fun lift(level: Int): Float = ground.lift(level)

    fun isRiver(x: Float, y: Float): Boolean {
        val xi = x.toInt()
        val yi = y.toInt()
        if (x < 0f || y < 0f || xi >= W || yi >= D) return false
        return riverMask[yi * W + xi].toInt() != 0
    }

    companion object {
        /** The height grid: [NX] across, [NY] front to back. */
        const val NX = 160
        const val NY = 272

        /** The ground in world units: [WIDTH] across and [DEPTH] from the horizon to the front (already tilted). */
        const val WIDTH = 1000f
        const val DEPTH = 1275f
        internal const val W = 1000
        internal const val D = 1275

        /** Terraces above the beach; the top ones are snow. */
        const val LEVELS = 16

        /** Each terrace is drawn this many world units higher than the one below; the beach a little above the sea. */
        const val LIFT = 21f
        const val BEACH = 4f

        /** Heights below this are sea. */
        const val SEA = 0.40f
    }
}

/** Makes islands from seeds. The last two are kept, so the Mountain opens at once the second time. */
object IslandGen {
    private val cache = object : LinkedHashMap<String, Island>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Island>?): Boolean = size > 2
    }

    fun cached(seed: Long, capacity: Int): Island? = synchronized(cache) { cache["$seed/$capacity"] }

    fun get(seed: Long, capacity: Int): Island {
        cached(seed, capacity)?.let { return it }
        val made = make(seed, capacity)
        synchronized(cache) { cache["$seed/$capacity"] = made }
        return made
    }

    private const val NX = Island.NX
    private const val NY = Island.NY
    private const val W = Island.W
    private const val D = Island.D

    fun make(seed: Long, capacity: Int): Island {
        val rng = Rng(seed)
        val h = heights(rng)
        var top = -1f
        for (v in h) if (v > top) top = v
        val step = (top - Island.SEA) / (Island.LEVELS + 0.6f)
        val g = Ground(h, step)

        // The terrace of every world unit, and which of them can be seen from the front.
        val levelMap = ByteArray(W * D)
        for (yi in 0 until D) {
            val y = yi + 0.5f
            for (xi in 0 until W) levelMap[yi * W + xi] = (g.levelAt(xi + 0.5f, y) + 1).toByte()
        }
        val visible = BooleanArray(W * D)
        for (xi in 0 until W) {
            var minY = Float.MAX_VALUE
            for (yi in D - 1 downTo 0) {
                val ys = yi - g.lift(levelMap[yi * W + xi] - 1)
                if (ys < minY) {
                    visible[yi * W + xi] = true
                    minY = ys
                }
            }
        }
        val maps = Maps(levelMap, visible, ByteArray(W * D))

        val summit = summit(g)
        val river = river(rng, g, h, step, maps, summit)
        val village = village(maps)
        val plots = plots(capacity, maps, village)
        val trees = trees(rng, maps, village, plots)
        return Island(seed, capacity, g, levelMap, visible, maps.wet, river, village, summit, plots, trees)
    }

    private class Maps(val level: ByteArray, val seen: BooleanArray, val wet: ByteArray) {
        fun lv(x: Int, y: Int): Int = if (x < 0 || y < 0 || x >= W || y >= D) -1 else level[y * W + x] - 1
        fun seen(x: Int, y: Int): Boolean = x in 0 until W && y in 0 until D && seen[y * W + x]
        fun wet(x: Int, y: Int): Boolean = x in 0 until W && y in 0 until D && wet[y * W + x].toInt() != 0

        /** River water anywhere within [r] of the point (checked at the middle and eight points around it). */
        fun nearRiver(x: Float, y: Float, r: Float): Boolean {
            if (wet(x.toInt(), y.toInt())) return true
            for (k in 0 until 8) {
                val a = k * PI.toFloat() / 4f
                if (wet((x + cos(a) * r).toInt(), (y + sin(a) * r).toInt())) return true
            }
            return false
        }
    }

    // ---------------------------------------------------------------- heights

    private fun heights(rng: Rng): FloatArray {
        val n = NX * NY
        fun fbm(g0: Int, octaves: Int): FloatArray {
            val acc = FloatArray(n)
            var amp = 1f
            var total = 0f
            for (o in 0 until octaves) {
                val v = valueNoise(rng, g0 shl o)
                for (i in 0 until n) acc[i] += v[i] * amp
                total += amp
                amp *= 0.5f
            }
            for (i in 0 until n) acc[i] /= total
            return acc
        }
        val wx = fbm(3, 3)
        val wy = fbm(3, 3)
        val base = fbm(3, 5)
        val coastNoise = fbm(4, 4)
        // The seed also moves the peak a little and puts the lower ridge on the left or the right.
        val peakU = 0.12f + (rng.float() - 0.5f) * 0.3f
        val ridgeU = if (rng.float() < 0.5f) -0.45f else 0.45f
        val h = FloatArray(n)
        for (y in 0 until NY) for (x in 0 until NX) {
            val i = y * NX + x
            val mx = x + (wx[i] - 0.5f) * NX * 0.22f
            val my = y + (wy[i] - 0.5f) * NY * 0.22f
            val warped = sample(base, mx, my)
            val coast = sample(coastNoise, mx, my)
            val u = x.toFloat() / NX * 2f - 1f
            val v = (y.toFloat() / NY * 2f - 1f) * 1.7f
            val d = sqrt((u / 1.04f) * (u / 1.04f) + (v / 1.72f) * (v / 1.72f)) + (coast - 0.5f) * 0.40f
            val island = 1f - smooth(0.58f, 1.06f, d)
            val pu = (u - peakU) / 0.40f
            val pv = (v + 0.62f) / 0.46f
            val peak = exp(-(pu * pu + pv * pv)).pow(1.15f) * 0.95f
            val ru = (u - ridgeU) / 0.3f
            val rv = (v + 0.15f) / 0.5f
            val ridge = exp(-(ru * ru + rv * rv)) * 0.28f
            h[i] = island * (0.42f + 0.34f * warped) + (peak + ridge) * island.pow(0.6f) * (0.8f + 0.4f * warped)
        }
        return blur(h, 0.9f)
    }

    private fun smooth(e0: Float, e1: Float, x: Float): Float {
        val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** Smooth random hills: a coarse grid of random numbers, blown up to the height grid with smooth curves. */
    private fun valueNoise(rng: Rng, g: Int): FloatArray {
        val gy = max(2, (g * NY.toFloat() / NX).roundToInt())
        val sw = g + 1
        val sh = gy + 1
        val r = FloatArray(sw * sh) { rng.float() }
        val rows = FloatArray(NX * sh)
        for (yy in 0 until sh) for (x in 0 until NX) {
            val sx = (x + 0.5f) * sw / NX - 0.5f
            rows[yy * NX + x] = cubic(r, yy * sw, sw, 1, sx)
        }
        val out = FloatArray(NX * NY)
        for (y in 0 until NY) {
            val sy = (y + 0.5f) * sh / NY - 0.5f
            for (x in 0 until NX) out[y * NX + x] = cubic(rows, x, sh, NX, sy)
        }
        return out
    }

    /** Catmull–Rom curve through four neighbouring values of a row or column. */
    private fun cubic(a: FloatArray, off: Int, len: Int, stride: Int, t: Float): Float {
        val i = floor(t).toInt()
        val f = t - i
        val p0 = a[off + (i - 1).coerceIn(0, len - 1) * stride]
        val p1 = a[off + i.coerceIn(0, len - 1) * stride]
        val p2 = a[off + (i + 1).coerceIn(0, len - 1) * stride]
        val p3 = a[off + (i + 2).coerceIn(0, len - 1) * stride]
        return p1 + 0.5f * f * (p2 - p0 + f * (2f * p0 - 5f * p1 + 4f * p2 - p3 + f * (3f * (p1 - p2) + p3 - p0)))
    }

    private fun reflect(v: Float, n: Int): Float {
        val m = (n - 1).toFloat()
        var x = v
        if (x < 0f) x = -x
        if (x > m) x = 2f * m - x
        return x.coerceIn(0f, m)
    }

    /** A grid value between grid points (mirrored at the edges). */
    internal fun sample(a: FloatArray, x: Float, y: Float): Float {
        val gx = reflect(x, NX)
        val gy = reflect(y, NY)
        val x0 = min(gx.toInt(), NX - 2)
        val y0 = min(gy.toInt(), NY - 2)
        val fx = gx - x0
        val fy = gy - y0
        val i = y0 * NX + x0
        val t = a[i] + (a[i + 1] - a[i]) * fx
        val b = a[i + NX] + (a[i + NX + 1] - a[i + NX]) * fx
        return t + (b - t) * fy
    }

    private fun blur(a: FloatArray, sigma: Float): FloatArray {
        val r = max(1, (sigma * 3f).toInt())
        val k = FloatArray(2 * r + 1) { exp(-((it - r) * (it - r)).toFloat() / (2f * sigma * sigma)) }
        val ks = k.sum()
        for (i in k.indices) k[i] /= ks
        val tmp = FloatArray(a.size)
        val out = FloatArray(a.size)
        for (y in 0 until NY) for (x in 0 until NX) {
            var s = 0f
            for (j in -r..r) s += a[y * NX + (x + j).coerceIn(0, NX - 1)] * k[j + r]
            tmp[y * NX + x] = s
        }
        for (y in 0 until NY) for (x in 0 until NX) {
            var s = 0f
            for (j in -r..r) s += tmp[(y + j).coerceIn(0, NY - 1) * NX + x] * k[j + r]
            out[y * NX + x] = s
        }
        return out
    }

    // ---------------------------------------------------------------- places

    /** The highest point: the summit temple stands here. */
    private fun summit(g: Ground): Spot {
        var best = -1f
        var bx = Island.WIDTH / 2
        var by = Island.DEPTH / 3
        var y = 0f
        while (y < Island.DEPTH) {
            var x = 0f
            while (x < Island.WIDTH) {
                val v = g.heightAt(x, y)
                if (v > best) {
                    best = v
                    bx = x
                    by = y
                }
                x += 2f
            }
            y += 2f
        }
        return Spot(bx, by, g.levelOf(best))
    }

    /**
     * The river: from a spring high on the mountain it runs downhill to the sea in front, wandering a little, so it
     * crosses the terraces with a waterfall at every step.
     */
    private fun river(rng: Rng, g: Ground, h: FloatArray, step: Float, maps: Maps, summit: Spot): List<Spot> {
        val springLevel = Island.LEVELS - 3
        var spring: Spot? = null
        var bestScore = Float.MAX_VALUE
        var y = 0
        while (y < D) {
            var x = 0
            while (x < W) {
                if (maps.lv(x, y) == springLevel) {
                    val score = abs(x - 0.42f * W) + abs(y - 0.35f * D)
                    if (score < bestScore) {
                        bestScore = score
                        spring = Spot(x + 0.5f, y + 0.5f, springLevel)
                    }
                }
                x += 4
            }
            y += 4
        }
        val start = spring ?: summit
        val slope = Ground(blur(h, 3f), step)
        val tx = 0.30f * Island.WIDTH
        val ty = 0.97f * Island.DEPTH
        var px = start.x
        var py = start.y
        var wobble = 0f
        val path = ArrayList<Spot>()
        for (n in 0 until 6000) {
            path += Spot(px, py, g.levelAt(px, py))
            if (g.heightAt(px, py) < Island.SEA - 0.02f || py >= Island.DEPTH - 2f) break
            val e = 6f
            var gx = -(slope.heightAt(px + e, py) - slope.heightAt(px - e, py))
            var gy = -(slope.heightAt(px, py + e) - slope.heightAt(px, py - e))
            val gl = hypot(gx, gy)
            if (gl > 1e-9f) {
                gx /= gl
                gy /= gl
            } else {
                gx = 0f
                gy = 0f
            }
            var dx = tx - px
            var dy = ty - py
            val dl = hypot(dx, dy).coerceAtLeast(1e-6f)
            dx /= dl
            dy /= dl
            wobble = wobble * 0.96f + rng.normal() * 0.12f
            var mx = gx * 0.45f + dx * 0.55f - dy * wobble
            var my = gy * 0.45f + dy * 0.55f + dx * wobble
            val ml = hypot(mx, my).coerceAtLeast(1e-6f)
            mx /= ml
            my /= ml
            px = (px + mx * 1.7f).coerceIn(1f, Island.WIDTH - 2f)
            py = (py + my * 1.7f).coerceIn(1f, Island.DEPTH - 2f)
        }
        // The water itself: a band a few units wide that widens as it goes down.
        for ((n, p) in path.withIndex()) {
            val r = (2f + min(3, n / 60)) * 1.1f
            val rr = ceil(r).toInt()
            val cx = p.x.toInt()
            val cy = p.y.toInt()
            for (dy in -rr..rr) for (dx in -rr..rr) {
                if (dx * dx + dy * dy > r * r) continue
                val x = cx + dx
                val yy = cy + dy
                if (x in 0 until W && yy in 0 until D) maps.wet[yy * W + x] = 1
            }
        }
        return path
    }

    /** The village meadow: the widest flat terrace near the front, away from the river (the village comes later). */
    private fun village(maps: Maps): Spot {
        var best = -1
        var spot: Spot? = null
        var y = (D * 0.45f).toInt()
        while (y < D - 40) {
            var x = 40
            while (x < W - 40) {
                val l = maps.lv(x, y)
                if (l in 2..4 && maps.seen(x, y) && !maps.nearRiver(x.toFloat(), y.toFloat(), 30f)) {
                    var r = 0
                    for (rad in 10..90 step 10) {
                        var ok = true
                        for (k in 0 until 16) {
                            val a = k * PI.toFloat() / 8f
                            val qx = (x + cos(a) * rad).toInt()
                            val qy = (y + sin(a) * rad * 0.8f).toInt()
                            if (maps.lv(qx, qy) != l || !maps.seen(qx, qy)) {
                                ok = false
                                break
                            }
                        }
                        if (!ok) break
                        r = rad
                    }
                    if (r > best || (r == best && spot != null && y > spot.y)) {
                        best = r
                        spot = Spot(x + 0.5f, y + 0.5f, l)
                    }
                }
                x += 8
            }
            y += 8
        }
        return spot ?: Spot(Island.WIDTH / 2, Island.DEPTH * 0.7f, 2)
    }

    private fun nearVillage(x: Float, y: Float, v: Spot, r: Float): Boolean = hypot(x - v.x, (y - v.y) / 0.75f) < r

    /**
     * One plot per day (handbook Ch 4): along the first terrace from left to right, then back along the next one up,
     * and so on, so the days climb towards the temple. Each terrace gets plots in proportion to how much of it shows.
     */
    private fun plots(capacity: Int, maps: Maps, village: Spot): List<Spot> {
        val top = Island.LEVELS - 4
        val bands = Array(top + 1) { ArrayList<Spot>() }
        val bestRun = IntArray(Island.LEVELS + 2)
        val bestEnd = IntArray(Island.LEVELS + 2)
        // Plots stay well inside the screen's width at the normal zoom, so no day sits half off the edge.
        val margin = ((Island.WIDTH - IslandFrame.FIT_W) / 2f + 34f).toInt()
        var x = margin
        while (x < W - margin) {
            bestRun.fill(0)
            var runLevel = -99
            var run = 0
            for (y in 0 until D) {
                val key = if (maps.seen(x, y)) maps.lv(x, y) else -99
                if (key == runLevel) run++ else {
                    runLevel = key
                    run = 1
                }
                if (key in 1..top && run > bestRun[key]) {
                    bestRun[key] = run
                    bestEnd[key] = y
                }
            }
            for (l in 1..top) {
                if (bestRun[l] < 8) continue
                val m = bestEnd[l] - bestRun[l] / 2
                val ok = maps.lv(x - 6, m) == l && maps.lv(x + 6, m) == l && maps.lv(x, m - 3) == l && maps.lv(x, m + 3) == l &&
                    !maps.nearRiver(x.toFloat(), m.toFloat(), 9f) && !nearVillage(x.toFloat(), m.toFloat(), village, 70f)
                if (ok) bands[l] += Spot(x + 0.5f, m + 0.5f, l)
            }
            x += 2
        }
        // How many plots each terrace holds: in proportion to its width, at least 14 units apart.
        val widths = IntArray(top + 1) { bands[it].size }
        val totalWidth = widths.sum().coerceAtLeast(1)
        var most = IntArray(top + 1) { bands[it].size / 7 }
        if (most.sum() < capacity) most = IntArray(top + 1) { bands[it].size }
        val count = IntArray(top + 1) { l -> min(most[l], (capacity.toLong() * widths[l] / totalWidth).toInt()) }
        var left = capacity - count.sum()
        while (left > 0) {
            var pick = -1
            var bestShare = -1f
            for (l in 1..top) {
                if (count[l] >= most[l]) continue
                val share = widths[l].toFloat() / (count[l] + 1)
                if (share > bestShare) {
                    bestShare = share
                    pick = l
                }
            }
            if (pick < 0) break
            count[pick]++
            left--
        }
        val out = ArrayList<Spot>(capacity)
        var band = 0
        for (l in 1..top) {
            val cols = bands[l]
            val n = count[l]
            if (n == 0 || cols.isEmpty()) continue
            val picks = (0 until n).map { k -> cols[min(cols.size - 1, ((k + 0.5f) * cols.size / n).toInt())] }
            out += if (band % 2 == 0) picks else picks.reversed()
            band++
        }
        // Only if the land ran out (it does not on a real island): the last plots share the highest place.
        while (out.size < capacity) {
            val last = out.lastOrNull() ?: Spot(Island.WIDTH / 2, Island.DEPTH / 2, 1)
            out += last.copy(x = last.x + 0.5f)
        }
        return out.take(capacity)
    }

    /** Forests on the terraces: round trees low down, pines higher up; none on plots, the river or the meadow. */
    private fun trees(rng: Rng, maps: Maps, village: Spot, plots: List<Spot>): List<Tree> {
        val forestNoise = run {
            val n = NX * NY
            val acc = FloatArray(n)
            var amp = 1f
            var total = 0f
            for (o in 0 until 3) {
                val v = valueNoise(rng, 6 shl o)
                for (i in 0 until n) acc[i] += v[i] * amp
                total += amp
                amp *= 0.5f
            }
            for (i in 0 until n) acc[i] /= total
            acc
        }
        val cells = HashMap<Long, MutableList<Spot>>()
        fun key(cx: Int, cy: Int) = (cx.toLong() shl 32) or (cy.toLong() and 0xFFFFFFFFL)
        val out = ArrayList<Tree>()
        var tries = 0
        while (out.size < 320 && tries < 25_000) {
            tries++
            val x = 10f + rng.float() * (Island.WIDTH - 20f)
            val y = 10f + rng.float() * (Island.DEPTH - 20f)
            val xi = x.toInt()
            val yi = y.toInt()
            val l = maps.lv(xi, yi)
            if (l < 1 || l > Island.LEVELS - 3) continue
            val f = sample(forestNoise, x / Island.WIDTH * NX, y / Island.DEPTH * NY)
            if (f < 0.47f && rng.float() > 0.08f) continue
            if (!maps.seen(xi, yi)) continue
            if (maps.lv(xi - 4, yi) != l || maps.lv(xi + 4, yi) != l || maps.lv(xi, yi - 3) != l || maps.lv(xi, yi + 3) != l) continue
            if (maps.nearRiver(x, y, 6f) || nearVillage(x, y, village, 80f)) continue
            if (plots.any { hypot(it.x - x, it.y - y) < 16f }) continue
            val cx = (x / 8f).toInt()
            val cy = (y / 6f).toInt()
            var crowded = false
            for (a in -1..1) for (b in -1..1) {
                cells[key(cx + a, cy + b)]?.forEach { t -> if (abs(t.x - x) < 8f && abs(t.y - y) < 6f) crowded = true }
            }
            if (crowded) continue
            val spot = Spot(x, y, l)
            cells.getOrPut(key(cx, cy)) { ArrayList() } += spot
            out += Tree(spot, if (l >= 6) TreeKind.PINE else TreeKind.ROUND, rng.float() < 0.12f)
        }
        return out
    }
}
