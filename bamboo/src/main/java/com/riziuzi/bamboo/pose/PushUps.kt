package com.riziuzi.bamboo.pose

/** What the push-up screen tells the student. */
enum class Hint { NOT_VISIBLE, GET_IN_POSITION, STRAIGHTEN_ARMS, GO_DOWN, PUSH_UP }

/** [count] = reps done; [progress] = 0..1 how deep the current rep is; [reached] = bottom reached. */
data class CounterState(val count: Int, val progress: Float, val reached: Boolean, val hint: Hint)

enum class Level { EASY, NORMAL, STRICT }

private enum class Phase { UNKNOWN, START, BOTTOM }

/** Light smoothing so reps register quickly but jitter does not double count. */
private const val ALPHA = 0.75f

private fun smooth(prev: Float?, raw: Float) = prev?.let { ALPHA * raw + (1 - ALPHA) * it } ?: raw

/**
 * Push-ups from the elbow angle: straight (> up) -> bent (< down) -> straight = 1 rep.
 * Works side-on or facing the phone. Frames where the person is standing (long upright torso) are ignored.
 */
class PushUpCounter(level: Level = Level.EASY) {
    val up: Float
    val down: Float

    init {
        val (u, d) = when (level) {
            Level.EASY -> 140f to 120f
            Level.NORMAL -> 150f to 105f
            Level.STRICT -> 160f to 90f
        }
        up = u
        down = d
    }

    var count = 0
        private set
    private var phase = Phase.UNKNOWN
    private var smoothed: Float? = null

    fun update(body: Body?, timeMs: Long): CounterState {
        val b = body ?: return CounterState(count, 0f, phase == Phase.BOTTOM, Hint.NOT_VISIBLE)
        val sides = b.sides { listOf(it.shoulder, it.elbow, it.wrist) }
        if (sides.isEmpty()) return CounterState(count, 0f, phase == Phase.BOTTOM, Hint.NOT_VISIBLE)

        if (sides.any { s -> b[s.hip]?.let { hip -> isStanding(b.p(s.shoulder), b.p(s.elbow), b.p(s.wrist), hip) } == true }) {
            phase = Phase.UNKNOWN
            smoothed = null
            return CounterState(count, 0f, false, Hint.GET_IN_POSITION)
        }

        val raw = sides.map { Geo.angle(b.p(it.shoulder), b.p(it.elbow), b.p(it.wrist)) }.average().toFloat()
        val s = smooth(smoothed, raw)
        smoothed = s
        when (phase) {
            Phase.UNKNOWN -> if (s > up) phase = Phase.START
            Phase.START -> if (s < down) phase = Phase.BOTTOM
            Phase.BOTTOM -> if (s > up) {
                phase = Phase.START
                count++
            }
        }
        val progress = ((up - s) / (up - down)).coerceIn(0f, 1f)
        val hint = when (phase) {
            Phase.UNKNOWN -> Hint.STRAIGHTEN_ARMS
            Phase.START -> Hint.GO_DOWN
            Phase.BOTTOM -> Hint.PUSH_UP
        }
        return CounterState(count, progress, phase == Phase.BOTTOM, hint)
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

