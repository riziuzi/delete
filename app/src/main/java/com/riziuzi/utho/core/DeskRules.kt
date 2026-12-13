package com.riziuzi.utho.core

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Desk check (phone on a stand, facing you): what to do after each photo.
 * Seen: carry on; next check in 12 to 20 minutes (3 to 4 an hour).
 * Nobody once: no sound, look again in 5 minutes.
 * Nobody twice: stop the timer at the first miss (that time isn't counted) and keep looking every 8 minutes;
 * seen again within an hour: the timer goes on and the time away is a not-counted "away" gap.
 * Too dark to tell: nothing changes.
 */
object DeskRules {
    const val MIN_GAP_MIN = 12
    const val MAX_GAP_MIN = 20
    const val RECHECK_MIN = 5
    const val AWAY_CHECK_MIN = 8
    const val AWAY_GIVE_UP_MIN = 60
    const val FIRST_CHECK_SEC = 60

    data class State(val misses: Int = 0, val firstMissMs: Long = -1, val awaySince: Long = -1) {
        val away: Boolean get() = awaySince >= 0
    }

    enum class Act { CARRY_ON, LOOK_AGAIN, STOP_TIMER, RESUME, STILL_AWAY, GIVE_UP, NO_CHANGE }

    data class Decision(val act: Act, val state: State, val nextMs: Long?, val stopAtMs: Long? = null)

    /** [seen]: true = someone at the desk, false = nobody, null = too dark or the camera failed. [gapMs]: the normal wait. */
    fun after(state: State, seen: Boolean?, now: Long, gapMs: Long): Decision {
        val min = 60_000L
        return when {
            seen == null -> Decision(Act.NO_CHANGE, state, now + if (state.away) AWAY_CHECK_MIN * min else gapMs)
            seen && state.away -> Decision(Act.RESUME, State(), now + gapMs)
            seen -> Decision(Act.CARRY_ON, State(), now + gapMs)
            state.away && now - state.awaySince >= AWAY_GIVE_UP_MIN * min -> Decision(Act.GIVE_UP, state, null)
            state.away -> Decision(Act.STILL_AWAY, state, now + AWAY_CHECK_MIN * min)
            state.misses == 0 -> Decision(Act.LOOK_AGAIN, State(1, now), now + RECHECK_MIN * min)
            else -> Decision(Act.STOP_TIMER, State(state.misses + 1, state.firstMissMs, state.firstMissMs), now + AWAY_CHECK_MIN * min, stopAtMs = state.firstMissMs)
        }
    }

    /** A random wait between checks, from [r] in 0..1. */
    fun gapMs(r: Double): Long = ((MIN_GAP_MIN + r * (MAX_GAP_MIN - MIN_GAP_MIN)) * 60_000L).toLong()

    /** Head and shoulders in the picture: enough points of the upper body seen with confidence. */
    fun isPerson(likelihoods: Map<Joint, Float>, min: Float = 0.6f): Boolean {
        val head = listOf(Joint.NOSE).count { (likelihoods[it] ?: 0f) >= min }
        val shoulders = listOf(Joint.L_SHOULDER, Joint.R_SHOULDER).count { (likelihoods[it] ?: 0f) >= min }
        return head + shoulders >= 2
    }
}

/** One short reading of the motion sensor: lying still? face down? */
object MotionRules {
    data class Reading(val still: Boolean, val faceDown: Boolean, val faceUp: Boolean, val ok: Boolean = true)

    /** [samples]: accelerometer x, y, z in m/s². */
    fun evaluate(samples: List<FloatArray>): Reading {
        if (samples.size < 5) return Reading(still = true, faceDown = false, faceUp = false, ok = false)
        fun mean(i: Int) = samples.map { it[i] }.average()
        fun sd(i: Int): Double {
            val m = mean(i)
            return sqrt(samples.map { (it[i] - m) * (it[i] - m) }.average())
        }
        val z = mean(2)
        val shaky = (0..2).maxOf { sd(it) }
        val g = sqrt(mean(0) * mean(0) + mean(1) * mean(1) + z * z)
        // Still: hardly any shake, and gravity is all there is (not swinging in a pocket or a hand).
        val still = shaky < 0.25 && abs(g - 9.81) < 1.2
        return Reading(still, faceDown = z < -7.5, faceUp = z > 7.5)
    }
}
