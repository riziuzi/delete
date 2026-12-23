package com.riziuzi.bamboo.pose

/** What the push-up screen tells the student. */
enum class Hint { NOT_VISIBLE, GET_IN_POSITION, STRAIGHTEN_ARMS, GO_DOWN, PUSH_UP }

/** [count] = reps done; [progress] = 0..1 how deep the current rep is; [reached] = bottom reached. */
data class CounterState(val count: Int, val progress: Float, val reached: Boolean, val hint: Hint)

enum class Level { EASY, NORMAL, STRICT }

private enum class Phase { UNKNOWN, TOP, DOWN, UP }

/** Light smoothing so quick reps keep their depth but one shaky frame can't count. */
private const val ALPHA = 0.85f

private fun smooth(prev: Float?, raw: Float) = prev?.let { ALPHA * raw + (1 - ALPHA) * it } ?: raw

/**
 * Push-ups from the skeleton: the elbow angle the pose model sees, never a line on the screen.
 *
 * Round 15 (your note: quick reps didn't count, you had to stop at a point): it used to want the arms nearly straight
 * at the top (over 140°) and well bent at the bottom (under 120°). Done quickly, the arms don't lock out and the
 * camera's frames soften the turn, so quick reps fell short of one end or the other until you paused there. Now a
 * rep is one clear bend and straighten, however fast: the elbow bends by at least [range] from where it was, past
 * [bend] (so it is clearly a push-up, not a wobble), turns, and opens again by [range]. It counts the moment it is
 * back up, without waiting for a full lock-out. Works side-on or facing the phone. Frames where the person is
 * standing (long upright torso) are ignored.
 */
class PushUpCounter(level: Level = Level.EASY, startAt: Int = 0) {
    /** How far the elbow must bend and open again, in degrees. */
    val range: Float
    /** The bottom must be at least this bent. */
    val bend: Float
    /** Straight enough to begin. */
    val start: Float

    init {
        val (r, b, s) = when (level) {
            Level.EASY -> Triple(22f, 140f, 135f)
            Level.NORMAL -> Triple(32f, 125f, 145f)
            Level.STRICT -> Triple(50f, 100f, 155f)
        }
        range = r
        bend = b
        start = s
    }

    /** [startAt]: push-ups already done (round 16: the screen was left and opened again). */
    var count = startAt
        private set
    private var phase = Phase.UNKNOWN
    private var smoothed: Float? = null
    /** The highest angle since the last bottom (the top of this rep) and the lowest since that top. */
    private var top = 180f
    private var low = 180f
    /** The depth seen on the last counted rep, so the shown depth fills to the bottom you actually reach. */
    private var lastDepth = 45f

    fun update(body: Body?, timeMs: Long): CounterState {
        val b = body ?: return CounterState(count, 0f, phase == Phase.UP, Hint.NOT_VISIBLE)
        val sides = b.sides { listOf(it.shoulder, it.elbow, it.wrist) }
        if (sides.isEmpty()) return CounterState(count, 0f, phase == Phase.UP, Hint.NOT_VISIBLE)

        if (sides.any { s -> b[s.hip]?.let { hip -> isStanding(b.p(s.shoulder), b.p(s.elbow), b.p(s.wrist), hip) } == true }) {
            phase = Phase.UNKNOWN
            smoothed = null
            return CounterState(count, 0f, false, Hint.GET_IN_POSITION)
        }

        val raw = sides.map { Geo.angle(b.p(it.shoulder), b.p(it.elbow), b.p(it.wrist)) }.average().toFloat()
        val a = smooth(smoothed, raw)
        smoothed = a
        // A turn: the angle has come back this far from its lowest (or highest) point.
        val turn = maxOf(8f, range * 0.4f)
        when (phase) {
            Phase.UNKNOWN -> if (a > start) { phase = Phase.TOP; top = a }
            Phase.TOP -> {
                top = maxOf(top, a)
                if (a < top - turn) { phase = Phase.DOWN; low = a }
            }
            Phase.DOWN -> {
                low = minOf(low, a)
                val deep = low <= bend && top - low >= range
                when {
                    // Turned at a real bottom: on the way up.
                    deep && a > low + turn -> phase = Phase.UP
                    // Came back up from a wobble: still at the top.
                    !deep && a > low + turn -> { phase = Phase.TOP; top = maxOf(a, low + turn) }
                }
            }
            Phase.UP -> {
                if (a < low) { low = a; phase = Phase.DOWN }
                else if (a >= low + range && a >= minOf(start, top - 4f)) {
                    count++
                    lastDepth = (top - low).coerceAtLeast(range)
                    phase = Phase.TOP
                    top = a
                }
            }
        }
        val ref = if (phase == Phase.UNKNOWN) start else top
        val progress = ((ref - a) / lastDepth).coerceIn(0f, 1f)
        val hint = when (phase) {
            Phase.UNKNOWN -> Hint.STRAIGHTEN_ARMS
            Phase.TOP, Phase.DOWN -> Hint.GO_DOWN
            Phase.UP -> Hint.PUSH_UP
        }
        return CounterState(count, progress, phase == Phase.UP, hint)
    }

    companion object {
        /** Upright AND long torso = standing. Facing the phone in a plank the torso looks short. */
        fun isStanding(shoulder: Pt, elbow: Pt, wrist: Pt, hip: Pt): Boolean {
            val torsoLen = Geo.dist(shoulder, hip)
            val armLen = Geo.dist(shoulder, elbow) + Geo.dist(elbow, wrist)
            return Geo.tilt(shoulder, hip) > 60.0 && torsoLen > 0.8f * armLen
        }
    }
}

