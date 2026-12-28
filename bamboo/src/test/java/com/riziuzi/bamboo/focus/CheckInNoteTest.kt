package com.riziuzi.bamboo.focus

import android.app.Application
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import com.riziuzi.bamboo.ui.Pal
import com.riziuzi.bamboo.web.Choices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings

/** 25 Dec 2026: the check-in's note said "I am listening" on a phone that had not let the check-in open. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CheckInNoteTest {
    private val ctx = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun theNoteNeverSaysThatItListens() {
        val e = CheckIns.sample(ctx).extras
        val said = "${e.getCharSequence(Notification.EXTRA_TITLE)} ${e.getCharSequence(Notification.EXTRA_TEXT)} ${e.getCharSequence(Notification.EXTRA_BIG_TEXT)}"
        assertFalse(said, said.contains("listening"))
        assertTrue(said, said.contains("Tap, then speak"))
    }

    @Test
    fun inUseOnlyTheOverlaySwitchLetsItOpen() {
        ShadowSettings.setCanDrawOverlays(false)
        assertFalse(CheckIns.opensItself(ctx))
        ShadowSettings.setCanDrawOverlays(true)
        assertTrue(CheckIns.opensItself(ctx))
        assertTrue("a tap needs more time", CheckIns.TAP_GRACE_MS > CheckIns.GRACE_MS)
    }

    /** 28 Dec 2026: with the phone in the hand the note popped up over the page that was opening anyway. */
    @Test
    fun theNoteStaysAwayWhenThePageOpensInTheHand() {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val keys = shadowOf(ctx.getSystemService(KeyguardManager::class.java))
        shadowOf(ctx.getSystemService(PowerManager::class.java)).turnScreenOn(true)
        fun notes(): Int { nm.cancelAll(); CheckIns.open(ctx, "b", 0, 1); return nm.activeNotifications.size }
        ShadowSettings.setCanDrawOverlays(true)
        keys.setKeyguardLocked(false); assertEquals(0, notes())
        keys.setKeyguardLocked(true); assertEquals("locked: the note opens the page", 1, notes())
        ShadowSettings.setCanDrawOverlays(false)
        keys.setKeyguardLocked(false); assertEquals("no permission: a note to tap", 1, notes())
    }

    @Test
    fun itListensAtOnceUnlessAskingAloudIsSwitchedOn() {
        assertFalse(Choices.on(ctx, "aloud"))
        assertTrue(Choices.on(ctx, "nplan"))
    }

    @Test
    fun theLanternFriendLooksAfterTheBlocks() = assertEquals(8, Pal.entries.count { it.name.startsWith("KON_") })
}
