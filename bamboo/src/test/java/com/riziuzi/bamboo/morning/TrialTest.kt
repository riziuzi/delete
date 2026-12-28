package com.riziuzi.bamboo.morning

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** The tried alarm on the Test page: it learns as a real one does, and the real mornings never hear of it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TrialTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    @Before fun fresh() { listOf("trial", "morning").forEach { ctx.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit() } }

    /** Up nine minutes after the alarm: nobody touched the phone during the music, so the app has to ask. */
    private fun slept() = Trial.next(ctx).also { Trial.done(ctx, it, it.music + 9.0, 9.0, touched = false, given = 0.0) }

    @Test fun theAnswerNoMakesTheNextMusicLouder() {
        val first = slept()
        assertTrue(Trial.last(ctx)!!.ask)
        Trial.heard(ctx, false)
        assertFalse(Trial.last(ctx)!!.ask)
        assertTrue("${first.loud} -> ${Trial.next(ctx).loud}", Trial.next(ctx).loud > first.loud)
    }

    @Test fun theAnswerYesMakesItQuieter() {
        val first = slept()
        Trial.heard(ctx, true)
        assertTrue(Trial.next(ctx).loud < first.loud)
        assertEquals(true, Trial.last(ctx)!!.answer)
    }

    @Test fun aTouchDuringTheMusicNeedsNoQuestion() {
        val p = Trial.next(ctx)
        Trial.done(ctx, p, 6.0, -4.0, touched = true, given = 0.0)
        assertFalse(Trial.last(ctx)!!.ask)
    }

    @Test fun fullWeeksMoveTheMusicToTheTimeYouNeed() {
        val p = Trial.next(ctx)
        Trial.done(ctx, p, 20.0, 10.0, touched = false, given = 0.0)
        repeat(4) { Trial.week(ctx) }
        assertTrue("music ${p.music} -> ${Trial.next(ctx).music}", Trial.next(ctx).music > p.music)
    }

    @Test fun theRealMorningsStayAsTheyAre() {
        Morning.log(ctx, Past(LocalDate.now(), 12.0, 4, true, 0.0, 7.0), 540)
        val all = Morning.all(ctx); val learned = Morning.learning(ctx)
        slept(); Trial.heard(ctx, false); Trial.week(ctx)
        assertEquals(all, Morning.all(ctx)); assertEquals(learned, Morning.learning(ctx))
        assertNotEquals(learned, Trial.learning(ctx))
        Trial.reset(ctx)
        assertEquals(learned, Trial.learning(ctx)); assertNull(Trial.last(ctx))
    }

    @Test fun theSettingsAreTheSettingsOfTheTest() {
        com.riziuzi.bamboo.web.Choices.set(ctx, "soft", false)
        assertEquals(0, Trial.next(ctx).music)
        com.riziuzi.bamboo.web.Choices.set(ctx, "soft", true)
        Morning.setVolume(ctx, 7)
        assertEquals(7, Trial.next(ctx).loud)
        com.riziuzi.bamboo.sleep.WakePushups.set(ctx, 0)
        assertEquals(0, Trial.push(ctx))
        com.riziuzi.bamboo.sleep.WakePushups.set(ctx, 12)
        assertEquals(3, Trial.push(ctx))
        com.riziuzi.bamboo.web.Choices.setText(ctx, "trialfull", "1")
        assertEquals(12, Trial.push(ctx))
    }
}
