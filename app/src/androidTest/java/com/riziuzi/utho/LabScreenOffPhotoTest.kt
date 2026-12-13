package com.riziuzi.utho

import android.Manifest
import android.os.Build
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.riziuzi.utho.camera.PhotoTest
import com.riziuzi.utho.ui.MainActivity
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Settings > Lab on the emulator: start the photo test from the open app, switch the screen off,
 * and check that the photo still gets taken. Saves the result and photo next to the tour screenshots.
 */
@RunWith(AndroidJUnit4::class)
class LabScreenOffPhotoTest {

    @get:Rule
    val permissions: GrantPermissionRule = if (Build.VERSION.SDK_INT >= 33) {
        GrantPermissionRule.grant(Manifest.permission.CAMERA, Manifest.permission.POST_NOTIFICATIONS)
    } else {
        GrantPermissionRule.grant(Manifest.permission.CAMERA)
    }

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val instr get() = InstrumentationRegistry.getInstrumentation()

    private fun shell(cmd: String) {
        instr.uiAutomation.executeShellCommand(cmd).close()
    }

    @Test
    fun photoIsTakenWithTheScreenOff() {
        val ctx = instr.targetContext
        PhotoTest.clear(ctx)
        rule.waitForIdle()
        rule.runOnUiThread { PhotoTest.start(rule.activity, 4) }
        Thread.sleep(1200)
        shell("input keyevent KEYCODE_SLEEP")

        var r = PhotoTest.read(ctx)
        val end = System.currentTimeMillis() + 35_000
        while (r.running && System.currentTimeMillis() < end) {
            Thread.sleep(500)
            r = PhotoTest.read(ctx)
        }

        shell("input keyevent KEYCODE_WAKEUP")
        Thread.sleep(800)
        shell("wm dismiss-keyguard")
        Thread.sleep(1500)

        val dir = File(ctx.getExternalFilesDir(null), "screens").apply { mkdirs() }
        File(dir, "lab-photo-test.txt").writeText(r.toString())
        r.file?.let { File(it).copyTo(File(dir, "lab-photo-test.jpg"), overwrite = true) }
        PhotoTest.clear(ctx)

        assertTrue("photo test result: $r", r.ok)
        assertTrue("the screen should have been off at the photo: $r", r.screenOff)
    }
}
