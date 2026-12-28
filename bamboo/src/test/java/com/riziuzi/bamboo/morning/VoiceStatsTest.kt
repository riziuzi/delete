package com.riziuzi.bamboo.morning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class VoiceStatsTest {
    private fun room(s: VoiceStats, db: Float = 38f) { repeat(80) { s.add(db + it % 3, 0f) }; s.counting = true }

    /** Six lines of three seconds. */
    private fun read(s: VoiceStats, db: Float, drop: Float = 2f, stop: Int = 0, end: Float = -2f) = repeat(6) {
        repeat(150) { i ->
            if (stop > 0 && i == 70) repeat(stop) { s.add(39f, 0f) }
            s.add(db - (if (i > 105) drop else 0f) + i % 4, 130f * Math.pow(2.0, (if (i > 128) end else 0f) / 12.0).toFloat())
        }
        repeat(20) { s.add(39f, 0f) }
        s.endLine()
    }

    private fun points(db: Float, drop: Float = 2f, stop: Int = 0, end: Float = -2f, words: Int = 42) = VoiceStats().let { s -> room(s); read(s, db, drop, stop, end); s.points(words)!! }

    @Test fun aLoudSteadyVoiceGetsManyPoints() = points(72f).let { assertTrue("$it", it.total > 88) }
    @Test fun aWhisperGetsFewerPoints() = points(54f).let { assertTrue("$it", it.total < points(72f).total - 20) }
    @Test fun gettingQuietAtTheEndIsHeard() = points(72f, drop = 12f).let { assertTrue("$it", it.steady < .4f); assertTrue(VoiceTips.next(it).contains("quieter")) }
    @Test fun stoppingInsideALineIsHeard() = points(72f, stop = 130).let { assertTrue("$it", it.flow < .4f); assertTrue(VoiceTips.next(it).contains("breath")) }
    @Test fun goingUpAtTheEndSoundsLikeAQuestion() = points(72f, end = 5f).let { assertTrue("$it", it.ends < .3f); assertTrue(VoiceTips.next(it).contains("question")) }
    @Test fun aQuietRoomIsNotAVoice() = VoiceStats().let { s -> room(s); repeat(600) { s.add(39f + it % 3, 0f) }; assertFalse(s.speaking); assertNull(s.points(40)) }

    @Test fun musicInTheRoomDoesNotCountAsAVoice() = VoiceStats().let { s -> repeat(100) { s.add(48f + 5 * sin(it / 9f), 0f) }; s.counting = true; repeat(1000) { s.add(48f + 5 * sin(it / 9f), 0f) }; assertTrue("${s.spokenMs}", s.spokenMs < 300) }

    @Test fun theHeightOfAToneIsFound() = listOf(95f, 130f, 210f, 300f).forEach { f ->
        val s = ShortArray(VoiceStats.FRAME * 2) { i -> (6000 * sin(2 * PI * f * i / VoiceStats.RATE) + 2500 * sin(4 * PI * f * i / VoiceStats.RATE)).toInt().toShort() }
        assertEquals(f, VoiceStats.pitch(s), f * .04f)
    }

    @Test fun ninetyDecibelsAreThe2500OfAndroid() = assertEquals(90f, VoiceStats.db(ShortArray(320) { if (it % 2 == 0) 2500 else -2500 }, 320), .1f)

    @Test fun noTextTakesLongerThanTwoMinutes() = (0L..6L).map { MorningText.of(DayFacts(java.time.LocalDateTime.of(2026, 12, 28, 6, 31).plusDays(it))) }.forEach { r -> assertTrue(r.from, r.lines.sumOf { l -> wordsOf(l).sumOf { wordMs(it) } + 900 } < 110_000) }
}
