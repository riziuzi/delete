package com.riziuzi.bamboo.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Round 15 (your note on logo 2): with the Woven background the app's icon is logo 2, and back on Paper it is logo 1
 * again. Paper is the default.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppIconTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    @After fun back() { Backdrop.set(ctx, Backdrop.Kind.PAPER) }

    private fun launchers(): List<String> =
        ctx.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(ctx.packageName), 0)
            .map { it.activityInfo.name }

    private fun state(name: String) = ctx.packageManager.getComponentEnabledSetting(ComponentName(ctx.packageName, name))

    @Test
    fun paperIsTheDefaultAndItsIconIsLogoOne() {
        Backdrop.start(ctx)
        assertEquals(Backdrop.Kind.PAPER, Backdrop.kind)
        assertFalse(AppIcon.isWoven(ctx))
        assertEquals(listOf(AppIcon.PAPER), launchers())
        // Nothing to change while it already matches.
        assertFalse(AppIcon.match(ctx, false))
    }

    @Test
    fun wovenMakesLogoTwoTheIconAndPaperBringsLogoOneBack() {
        Backdrop.set(ctx, Backdrop.Kind.WOVEN)
        assertTrue(AppIcon.match(ctx, Backdrop.woven))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, state(AppIcon.WOVEN))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, state(AppIcon.PAPER))
        assertEquals(listOf(AppIcon.WOVEN), launchers())
        assertFalse(AppIcon.match(ctx, true))

        Backdrop.set(ctx, Backdrop.Kind.PAPER)
        assertTrue(AppIcon.match(ctx, Backdrop.woven))
        assertEquals(listOf(AppIcon.PAPER), launchers())
    }

    @Test
    fun theChoiceIsKeptForNextTime() {
        Backdrop.set(ctx, Backdrop.Kind.WOVEN)
        Backdrop.kind = Backdrop.Kind.PAPER
        Backdrop.start(ctx)
        assertEquals(Backdrop.Kind.WOVEN, Backdrop.kind)
    }
}
