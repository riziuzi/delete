package com.riziuzi.bamboo.desk

import com.riziuzi.bamboo.pose.Joint

/**
 * Utho's desk check rules (phone on a stand, facing you): what to do after each photo.
 * Seen: carry on; next check in 12 to 20 minutes (3 to 4 an hour).
 * Nobody once: no sound, look again in 5 minutes.
 * Nobody twice: away; keep looking every 8 minutes. Seen again: back. Away for an hour: the desk check turns off.
 * Too dark to tell: nothing changes.
 * In Bamboo the voice check-in still decides the block; the desk check only marks sessions camera-verified.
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

    enum class Act { CARRY_ON, LOOK_AGAIN, AWAY, RESUME, STILL_AWAY, GIVE_UP, NO_CHANGE }

    data class Decision(val act: Act, val state: State, val nextMs: Long?)

    /** [seen]: true = someone at the desk, false = nobody, null = too dark or the camera failed. [gapMs]: the normal wait. */
    fun after(state: State, seen: Boolean?, now: Long, gapMs: Long, recheckMs: Long = RECHECK_MIN * 60_000L, awayMs: Long = AWAY_CHECK_MIN * 60_000L): Decision {
        return when {
            seen == null -> Decision(Act.NO_CHANGE, state, now + if (state.away) awayMs else gapMs)
            seen && state.away -> Decision(Act.RESUME, State(), now + gapMs)
            seen -> Decision(Act.CARRY_ON, State(), now + gapMs)
            state.away && now - state.awaySince >= AWAY_GIVE_UP_MIN * 60_000L -> Decision(Act.GIVE_UP, state, null)
            state.away -> Decision(Act.STILL_AWAY, state, now + awayMs)
            state.misses == 0 -> Decision(Act.LOOK_AGAIN, State(1, now), now + recheckMs)
            else -> Decision(Act.AWAY, State(state.misses + 1, state.firstMissMs, state.firstMissMs), now + awayMs)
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
