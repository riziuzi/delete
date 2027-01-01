package com.riziuzi.bamboo.web

import androidx.activity.ComponentActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlertDialog

/** R-08: a phone whose browser part was never updated gets a message with the way to the update, not a broken page. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class OldWebTest {
    private fun named(v: Int) = "Mozilla/5.0 (Linux; Android 10; Phone; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/$v.0.3729.185 Mobile Safari/537.36"

    @Test fun onlyAVersionThatIsTooOldIsTold() {
        for (v in listOf(61, 74, 98)) assertTrue("$v", OldWeb.tooOld(named(v)))
        for (v in listOf(99, 113, 133)) assertFalse("$v", OldWeb.tooOld(named(v)))
        assertNull(OldWeb.version("unknown"))
        assertFalse("a name that cannot be read", OldWeb.tooOld("unknown") || OldWeb.tooOld(null))
    }

    @Test fun theMessageComesOnceAndLeadsToTheUpdate() {
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        OldWeb.tell(a, named(133))
        assertNull(ShadowAlertDialog.getLatestAlertDialog())
        OldWeb.tell(a, named(74))
        val d = ShadowAlertDialog.getLatestAlertDialog()!!
        d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals("details", org.robolectric.Shadows.shadowOf(a).nextStartedActivity.data?.host)
        ShadowAlertDialog.reset()
        OldWeb.tell(a, named(74))
        assertNull("once at each start", ShadowAlertDialog.getLatestAlertDialog())
    }
}
