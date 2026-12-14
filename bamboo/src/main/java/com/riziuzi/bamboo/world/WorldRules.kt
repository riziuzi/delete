package com.riziuzi.bamboo.world

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * One plant on a plot. The day's first session is the tall Mother Bamboo, later ones are baby shoots (Ch 4).
 * [species] is which plant it is (0 Jade Bamboo; the others are in island.PlantMinis). It is not saved yet: every
 * real plant is bamboo for now, and Test mode mixes the species in only to show them.
 */
data class Plant(val mother: Boolean, val variety: Int, val species: Int = 0)

/** One day's terraced plot. [index] 0 is the world's first day; [day] is its habit day (yyyy-mm-dd). */
data class Plot(val index: Int, val day: String, val plants: List<Plant>)

/**
 * Where a plot sits on the mountain: on terrace [level] (0 is the lowest, widest one), at [angle] radians around
 * the mountain, [ring] from the middle as a share of the mountain's base radius.
 */
data class PlotSpot(val level: Int, val angle: Float, val ring: Float)

/** A finished session, as the world needs it. [key] is "blockId#sessionIndex", the same on every phone. */
data class SessionMark(val key: String, val completedAtUtc: Long, val verified: Boolean)

/**
 * The world's rules (handbook Ch 4, 6 and 8), all pure functions so the cloud can later run exactly the same ones.
 *
 * A seed is one fixed starting number per world. Everything that "looks random" (where the spiral starts, plant
 * variety) is worked out from it, so the same seed always draws the same mountain and nothing of it needs saving.
 */
object WorldRules {
    /** Plots on a tier-1 mountain: about 3½ months, one per day (Ch 4: the mountain fills in 3–4 months). */
    const val TIER1_PLOTS = 105

    /** Terraces on the mountain, stacked like steps; the summit temple stands on top of the last one. */
    const val LEVELS = 6

    /** Plant varieties. 0–2 are tier-1 bamboo picked by the seed; 3 is golden, grown by camera-verified sessions. */
    const val EMERALD = 0
    const val MOSO = 1
    const val JADE = 2
    const val GOLDEN = 3
    val VARIETY_NAMES = listOf("Emerald bamboo", "Moso bamboo", "Jade bamboo", "Golden bamboo")

    fun capacity(islandTier: Int): Int = TIER1_PLOTS * islandTier.coerceAtLeast(1)

    fun newSeed(random: java.util.Random = java.security.SecureRandom()): Long = random.nextLong()

    /** SplitMix64: turns any number into a well-mixed one, the same on every phone. */
    fun mix(x: Long): Long {
        var z = x + -0x61c8864680b583ebL
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }

    /** FNV-1a: a fixed 64-bit number for a text such as a session key. */
    fun keyHash(s: String): Long {
        var h = -0x340d631b7bdddcdbL
        for (c in s) {
            h = h xor c.code.toLong()
            h *= 0x100000001b3L
        }
        return h
    }

    /** A number from 0 to [bound) for [salt], fixed by the seed. */
    private fun roll(seed: Long, salt: Long, bound: Int): Int = ((mix(seed xor mix(salt)) ushr 1) % bound).toInt()

    /**
     * The variety a session grows (Ch 8, example 1: hash of world seed and session). Camera-verified sessions grow
     * golden bamboo, the rarer plant the desk camera promises (Ch 8, example 5).
     */
    fun variety(seed: Long, sessionKey: String, verified: Boolean): Int {
        if (verified) return GOLDEN
        val r = roll(seed, keyHash(sessionKey), 100)
        return when {
            r < 55 -> EMERALD
            r < 85 -> MOSO
            else -> JADE
        }
    }

    /** A day's plants from its finished sessions: the first one finished is the Mother Bamboo. */
    fun plants(seed: Long, sessions: List<SessionMark>): List<Plant> =
        sessions.sortedWith(compareBy({ it.completedAtUtc }, { it.key }))
            .mapIndexed { i, s -> Plant(mother = i == 0, variety = variety(seed, s.key, s.verified)) }

    /** Plot number of [day] when the world's first plot is [firstDay] (can be negative or past the end). */
    fun dayIndex(firstDay: LocalDate, day: LocalDate): Int = ChronoUnit.DAYS.between(firstDay, day).toInt()

    /** Outer radius of terrace [level]'s flat top, as a share of the base radius (level [LEVELS] is the summit). */
    fun levelRadius(level: Int): Float = 1f - 0.8f * level / LEVELS

    /** The middle of terrace [level]'s flat ring, where its plots sit. */
    fun ringRadius(level: Int): Float = (levelRadius(level) + levelRadius(level + 1)) / 2f

    /** How many plots each terrace holds: wider terraces hold more (shares of [capacity] by ring length). */
    fun perLevel(capacity: Int): IntArray {
        val weights = FloatArray(LEVELS) { ringRadius(it) }
        val total = weights.sum()
        val exact = FloatArray(LEVELS) { capacity * weights[it] / total }
        val counts = IntArray(LEVELS) { exact[it].toInt() }
        var left = capacity - counts.sum()
        val order = (0 until LEVELS).sortedWith(compareBy({ -(exact[it] - counts[it]) }, { it }))
        for (i in order) {
            if (left <= 0) break
            counts[i]++
            left--
        }
        return counts
    }

    /**
     * Where each plot sits: the path starts at a seed-chosen point at the foot of the mountain, goes once round
     * each terrace and steps up to the next, so the days climb in a spiral towards the summit temple (Ch 4).
     * Each plot is nudged a little, by the seed, so the path looks grown rather than drawn with a ruler.
     */
    fun layout(seed: Long, capacity: Int): List<PlotSpot> {
        val counts = perLevel(capacity)
        val twoPi = (2 * Math.PI).toFloat()
        var angle = roll(seed, 1L, 6283) / 1000f
        val spots = ArrayList<PlotSpot>(capacity)
        var n = 0
        for (level in 0 until LEVELS) {
            val step = twoPi / counts[level].coerceAtLeast(1)
            for (k in 0 until counts[level]) {
                val nudge = (roll(seed, 1000L + n, 1000) / 1000f - 0.5f) * 0.3f * step
                spots += PlotSpot(level, angle + nudge, ringRadius(level))
                angle += step
                n++
            }
            angle -= step * 0.5f // step up half a plot later, so the climb reads as one path
        }
        return spots
    }
}

/**
 * The world's save point (Ch 8: checkpoint plus the newer log). It holds the plants of days that can no longer
 * change, so the mountain opens at once however old the world is; only newer days are read from the sessions.
 * [sessions] is how many sessions the saved days held, so a change to them (for example sessions restored from
 * the cloud later) is noticed and those days are read again.
 * Stored as short text: "v1;<last saved day>;<sessions>;<plot>=<plants>,…" where each plant is M (mother) or
 * s (shoot) followed by its variety, for example "v1;2026-12-09;4;0=M0s1s2,3=M3".
 */
object Checkpoint {
    data class Saved(val throughDay: String?, val sessions: Int, val plots: Map<Int, List<Plant>>)

    val EMPTY = Saved(null, 0, emptyMap())

    fun encode(s: Saved): String = "v1;" + (s.throughDay ?: "") + ";" + s.sessions + ";" +
        s.plots.entries.filter { it.value.isNotEmpty() }.sortedBy { it.key }.joinToString(",") { (i, plants) ->
            "$i=" + plants.joinToString("") { (if (it.mother) "M" else "s") + it.variety }
        }

    /** Reads a save point; anything it can't read counts as no save point (the days are then read again). */
    fun decode(text: String?): Saved {
        val parts = text?.split(";") ?: return EMPTY
        if (parts.size != 4 || parts[0] != "v1") return EMPTY
        return runCatching {
            val plots = HashMap<Int, List<Plant>>()
            if (parts[3].isNotEmpty()) {
                for (entry in parts[3].split(",")) {
                    val (idx, code) = entry.split("=")
                    require(code.length % 2 == 0)
                    plots[idx.toInt()] = code.chunked(2).map { p ->
                        require(p[0] == 'M' || p[0] == 's')
                        Plant(p[0] == 'M', p[1].digitToInt())
                    }
                }
            }
            Saved(parts[1].ifEmpty { null }, parts[2].toInt(), plots)
        }.getOrDefault(EMPTY)
    }
}
