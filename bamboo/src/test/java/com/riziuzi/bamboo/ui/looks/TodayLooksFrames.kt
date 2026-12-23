package com.riziuzi.bamboo.ui.looks

import android.graphics.Bitmap
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.riziuzi.bamboo.ui.AppLook
import com.riziuzi.bamboo.ui.BambooTheme
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Films the round-15 looks (only when PLANT_FRAMES names a folder): each design in the day and the night look, to
 * <PLANT_FRAMES>/looks/<name>-day.png and -night.png, for the design page.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class TodayLooksFrames {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var n by mutableIntStateOf(0)
    private var screen by mutableIntStateOf(0)

    @Test
    fun film() {
        val dir = System.getenv("PLANT_FRAMES")
        assumeTrue(!dir.isNullOrBlank())
        val root = File(dir!!, "looks").apply { mkdirs() }
        // Today's five in the day and night look; the Schedule's ten at four minutes each, in that minute's look.
        val looks: List<Triple<String, Float?, @Composable () -> Unit>> = TODAY_LOOKS.map { Triple(it.first, null, it.second) } +
            SCHEDULE_DESIGNS.flatMap { d -> SCHEDULE_TIMES.map { t -> val f: @Composable () -> Unit = { d.draw(t) }; Triple("${d.key}-${t.toInt()}", t, f) } }
        val only = System.getenv("LOOK_ONLY")?.split(',')?.map { it.trim() }
        rule.mainClock.autoAdvance = false
        rule.setContent { key(n) { BambooTheme { looks[screen].third() } } }
        looks.forEachIndexed { i, (name, minute, _) ->
            if (only != null && only.none { name.startsWith(it) }) return@forEachIndexed
            val passes = if (minute == null) listOf(0f, 1f) else listOf(com.riziuzi.bamboo.ui.lanterns.LanternDay.nightness(minute))
            for (k in passes) {
                AppLook.k = k
                val night = minute == null && k > 0.5f
                screen = i
                n++
                Snapshot.sendApplyNotifications()
                rule.mainClock.advanceTimeBy(1200L)
                val view = rule.activity.findViewById<View>(android.R.id.content)
                val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                view.draw(android.graphics.Canvas(bmp))
                File(root, if (minute != null) "$name.png" else "$name-${if (night) "night" else "day"}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        AppLook.night = false
    }
}
