package com.riziuzi.bamboo.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Back from an explanation page (1 Jan 2027): that page is see-through, so Bamboo behind it is only paused. It must hear
 * that it is in front again all the same, or the first screens stand still. Boots Robolectric, so it runs on the PC.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OnSeenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun `it hears that it is back after a pause and after a real absence`() {
        val heard = mutableListOf<Boolean>()
        rule.setContent { OnSeen { heard += it } }
        rule.waitForIdle()
        assertEquals(listOf(true), heard)
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED) // a see-through page lies over it
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.waitForIdle()
        assertEquals(listOf(true, true), heard)
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED) // another app
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.waitForIdle()
        assertEquals(listOf(true, true, false, true), heard)
    }
}
