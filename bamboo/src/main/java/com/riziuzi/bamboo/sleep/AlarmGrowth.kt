package com.riziuzi.bamboo.sleep

/**
 * How loud the alarm is at each moment; [Sounds] plays it. It grows for about three minutes. A face in the camera, the
 * bubbles and a pause make it quieter for a while, and after each of them it is as loud as before and goes on growing.
 * [now]: milliseconds of a clock that only goes forward.
 */
class AlarmGrowth(private val now: () -> Long) {
    /** Another bamboo joins after this long. */
    var joinMs = JOIN_MS
    var running = false; private set
    private var startedAt = 0L

    /** How far the alarm had got when a pause began. */
    private var got = 0L

    /** Somebody's face is seen: a whisper of birds is left. */
    var hushed = false; private set

    private var loudFrom = 1f
    private var loudTo = 1f
    private var loudAt = 0L
    private var loudMs = 1L
    private var dimFrom = 1f
    private var dimAt = 0L
    private var dimMs = 1L
    /** The bubbles: how much of the alarm they leave, 1 to 0. */
    var dimTo = 1f; private set

    val elapsed get() = if (running) now() - startedAt else got
    fun voices(most: Int) = (1 + elapsed / joinMs).toInt().coerceIn(1, most)

    /** The alarm begins, or goes on after the phone had closed Bamboo: [since] is how long it has rung already. */
    fun start(since: Long = 0L) {
        running = true
        startedAt = now() - since.coerceAtLeast(0L)
        fixed(if (hushed) 0f else 1f)
    }

    /** A pause begins. [since]: as in [start], when nothing rang in this process yet. */
    fun pause(since: Long = 0L) {
        got = if (running) now() - startedAt else maxOf(got, since)
        running = false
    }

    /**
     * After a pause: at least three bamboos further than at the beginning. What made it quieter before the pause does not
     * count any more; if the camera still sees the face, the page says so again.
     */
    fun resume() {
        running = true
        startedAt = now() - maxOf(got, 3 * joinMs)
        hushed = false
        fixed(1f)
        dimFrom = 1f; dimTo = 1f; dimAt = 0L; dimMs = 1L
    }

    fun stop() {
        running = false
        got = 0L
        hushed = false
        fixed(1f)
        dimFrom = 1f; dimTo = 1f; dimAt = 0L; dimMs = 1L
    }

    private fun fixed(v: Float) { loudFrom = v; loudTo = v; loudAt = 0L; loudMs = 1L }

    fun hush(ms: Long) { hushed = true; towards(0f, ms) }
    fun unhush(ms: Long) { hushed = false; towards(1f, ms) }
    private fun towards(to: Float, ms: Long) {
        if (!running) return fixed(to)
        loudFrom = loud(); loudTo = to; loudAt = now(); loudMs = ms.coerceAtLeast(1)
    }

    fun dim(to: Float) {
        val was = dimmed()
        dimFrom = was
        dimTo = to.coerceIn(0f, 1f)
        dimAt = now()
        dimMs = if (dimTo > was) 8_000L else 500L
    }

    fun loud(): Float {
        val k = ((now() - loudAt) / loudMs.toFloat()).coerceIn(0f, 1f)
        return loudFrom + (loudTo - loudFrom) * k * k * (3f - 2f * k)
    }

    fun dimmed(): Float = dimFrom + (dimTo - dimFrom) * ((now() - dimAt) / dimMs.toFloat()).coerceIn(0f, 1f)

    /** The level is still on its way to another one. */
    val loudMoves get() = now() - loudAt < loudMs
    val dimMoves get() = now() - dimAt < dimMs + 100

    /** The birds, 0 to 1: they grow until four more bamboos have joined. */
    fun birds(): Float {
        if (!running) return 0f
        val t = (elapsed / (4f * joinMs)).coerceIn(0f, 1f)
        return (WHISPER + (0.22f + 0.78f * t - WHISPER) * loud()) * dimmed()
    }

    companion object {
        /** Another bamboo joins every 30 seconds, unless the night was short. */
        const val JOIN_MS = 30_000L

        /** The birds while a face is seen. */
        const val WHISPER = 0.08f
    }
}
