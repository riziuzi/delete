package com.riziuzi.bamboo.ui.looks

import android.graphics.Bitmap
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.riziuzi.bamboo.ui.AppLook
import com.riziuzi.bamboo.ui.BambooTheme
import com.riziuzi.bamboo.ui.home.HoldToEnd
import com.riziuzi.bamboo.ui.home.MoonGlyph
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The sleep screen as it is now (round 16's "before"): black, a moon at 14 %, the hold-to-end ✕ at 35 %. */
@Composable
internal fun NightBefore() {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        MoonGlyph(22.dp, Color(0xFFC8D2E6).copy(alpha = 0.14f), Modifier.align(Alignment.Center).offset(y = (-60).dp))
        PickUpsChip(2, Color(0xFFC8D2E6), Modifier.align(Alignment.TopCenter).padding(top = 42.dp))
        HoldToEnd({}, Modifier.align(Alignment.BottomCenter).padding(bottom = 44.dp), alpha = 0.35f)
    }
}

/**
 * Films the round-16 looks (only when PLANT_FRAMES names a folder), to <PLANT_FRAMES>/r16/<name>-day.png and -night.png:
 * the sleep screen (the day pass shows a nap, the night pass a night), app blocking, and onboarding's five steps.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class Round16Frames {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var n by mutableIntStateOf(0)
    private var screen by mutableIntStateOf(0)
    private var nightPass = false

    @Test
    fun film() {
        val dir = System.getenv("PLANT_FRAMES")
        assumeTrue(!dir.isNullOrBlank())
        val root = File(dir!!, "r16").apply { mkdirs() }
        val looks: List<Pair<String, @Composable () -> Unit>> =
            listOf<Pair<String, @Composable () -> Unit>>("night0" to { NightBefore() }) +
                NIGHT_LOOKS.map { (k, f) -> k to @Composable { f(!nightPass) } } +
                BLOCK_LOOKS +
                ONBOARD_LOOKS.flatMap { (k, f) -> (0 until OB_STEPS).map { s -> "$k-$s" to @Composable { f(s) } } }
        val only = System.getenv("LOOK_ONLY")?.split(',')?.map { it.trim() }
        rule.mainClock.autoAdvance = false
        rule.setContent { key(n) { BambooTheme { looks[screen].second() } } }
        looks.forEachIndexed { i, (name, _) ->
            if (only != null && only.none { name.startsWith(it) }) return@forEachIndexed
            for (k in listOf(0f, 1f)) {
                AppLook.k = k
                nightPass = k > 0.5f
                screen = i
                n++
                Snapshot.sendApplyNotifications()
                rule.mainClock.advanceTimeBy(1200L)
                val view = rule.activity.findViewById<View>(android.R.id.content)
                val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                view.draw(android.graphics.Canvas(bmp))
                File(root, "$name-${if (nightPass) "night" else "day"}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        AppLook.k = 0f
    }
}
