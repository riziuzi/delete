package com.riziuzi.bamboo.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class VideosTest {
    /** One swipe: six events within 250 ms; the list steps from [i] to [i]+1 half way. */
    private fun SwipeCounter.swipe(i: Int, t: Long, known: Boolean = true) = (0..5).count { k -> on("reels", if (!known) -1 else if (k < 3) i else i + 1, t + k * 50L) }

    @Test fun `three swipes are three videos`() {
        val c = SwipeCounter()
        assertEquals(3, (0..2).sumOf { c.swipe(it, 1_000L + it * 2_000L) })
    }

    @Test fun `a list that does not say its item is counted by its bursts`() {
        val c = SwipeCounter()
        assertEquals(3, (0..2).sumOf { c.swipe(it, 1_000L + it * 2_000L, known = false) })
    }

    @Test fun `pulled a little and let go again is nothing, and going back is nothing`() {
        val c = SwipeCounter()
        c.swipe(0, 1_000)
        assertEquals(0, (0..5).count { c.on("reels", 1, 4_000L + it * 50L) })
        assertFalse(c.on("reels", 0, 6_000L))
        assertTrue(c.on("reels", 1, 8_000L))
    }

    @Test fun `only the lists of videos count`() {
        assertTrue(Videos.isVideoList("com.instagram.android", "com.instagram.android:id/clips_viewer_view_pager", 3, 3))
        assertFalse(Videos.isVideoList("com.instagram.android", "android:id/list", 3, 3))
        assertTrue(Videos.isVideoList("com.instagram.android", null, 3, 3))
        assertFalse(Videos.isVideoList("com.instagram.android", null, 3, 5))
        assertTrue(Videos.isVideoList("com.google.android.youtube", "com.google.android.youtube:id/reel_recycler", 0, 0))
        assertFalse(Videos.isVideoList("com.whatsapp", null, 3, 3))
    }

    @Test fun `the days are kept and read again`() {
        val m = mapOf(LocalDate.of(2026, 12, 27) to Videos.Day(40, 360_000, 1), LocalDate.of(2026, 12, 26) to Videos.Day(64, 600_000, 0))
        assertEquals(m, Videos.decode(Videos.encode(m)))
        assertTrue(Videos.decode("").isEmpty())
    }

    @Test fun `minutes won back need four days to compare with`() {
        val t = LocalDate.of(2026, 12, 27)
        val m = (2L..5L).associate { t.minusDays(it) to Videos.Day(100, 60 * 60_000L, 0) } + (t.minusDays(1) to Videos.Day(20, 15 * 60_000L, 0))
        assertEquals(45, Videos.won(m, t)!!.first)
        assertNull(Videos.won(m - t.minusDays(3), t))
        assertNull(Videos.won(m + (t.minusDays(1) to Videos.Day(100, 59 * 60_000L, 0)), t))
    }

    @Test fun `she grows, and stops at forty and fifty`() {
        assertTrue((1..45).all { KuroSize.of(it) >= KuroSize.of(it - 1) })
        assertEquals(listOf(40, 50), (1..55).filter(KuroSize::stops))
    }

    @Test fun `Kon needs the same way out four times`() {
        val c = (1..4).associate { "b$it" to listOf("chrome", "x$it", "youtube") } + ("b5" to listOf("instagram"))
        assertEquals("chrome" to "youtube", Traces.door(c, c.keys))
        assertNull(Traces.door(c, setOf("b1", "b2", "b3", "b5")))
        assertEquals(c, Traces.decode(Traces.encode(c)))
        assertFalse(Traces.real("com.sec.android.app.launcher"))
    }
}
