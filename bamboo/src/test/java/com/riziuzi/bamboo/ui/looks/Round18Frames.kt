package com.riziuzi.bamboo.ui.looks

import android.graphics.Bitmap
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.riziuzi.bamboo.ui.AppLook
import com.riziuzi.bamboo.ui.BambooTheme
import com.riziuzi.bamboo.ui.analytics.StoriesReelFrame
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Round 18's films and stills (only when PLANT_FRAMES names a folder), to <PLANT_FRAMES>/r18/:
 * stills: the stories as built (the first day's welcome, and the one line of bars), <name>-<day|night>.png;
 * films: the ten onboarding looks with Pan, Petals again (clouds, slide and hold), and the editable Schedule windows,
 * <name>-<theme>/0000.png … (.jpg with LOOK_JPG), LOOK_FPS a second (15);
 * the Schedule windows also as stills (empty, starter, full).
 * LOOK_ONLY (comma list of names, `prefix*` allowed) picks some; LOOK_AT (comma list of seconds) takes only stills at
 * those times, <name>-<theme>-<sec>.png, to check a look quickly.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-hdpi")
class Round18Frames {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var n by mutableIntStateOf(0)
    private var screen by mutableIntStateOf(0)
    private var t by mutableFloatStateOf(0f)

    private val jpg = System.getenv("LOOK_JPG") != null

    private fun shot(f: File) {
        val view = rule.activity.findViewById<View>(android.R.id.content)
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        val out = if (jpg && f.name.endsWith(".png")) File(f.parentFile, f.name.removeSuffix(".png") + ".jpg") else f
        out.outputStream().use { bmp.compress(if (out.name.endsWith(".jpg")) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG, if (out.name.endsWith(".jpg")) 92 else 100, it) }
    }

    @Test
    fun film() {
        val dir = System.getenv("PLANT_FRAMES")
        assumeTrue(!dir.isNullOrBlank())
        val root = File(dir!!, "r18").apply { mkdirs() }
        val only = System.getenv("LOOK_ONLY")?.split(',')?.map { it.trim() }
        val at = System.getenv("LOOK_AT")?.split(',')?.map { it.trim().toFloat() }
        val fps = (System.getenv("LOOK_FPS") ?: "15").toInt()
        val stills: List<Pair<String, @Composable () -> Unit>> = listOf(
            "stories-welcome" to { StoriesReelFrame(newUser = true, firstDay = true) },
            "stories-bars" to { StoriesReelFrame(story = 1, k = 0) },
            "schedit-empty" to { SchedEditStill(0) },
            "schedit-starter" to { SchedEditStill(1) },
            "schedit-full" to { SchedEditStill(2) },
        )
        val holdclouds: @Composable (Float) -> Unit = { HoldClouds(it) }
        val schedit: @Composable (Float) -> Unit = { SchedEditFilm(it) }
        val films: List<Triple<String, Float, @Composable (Float) -> Unit>> = OB_LOOKS.map { (k, f) -> Triple(k, Ob.END, f) } +
            listOf(Triple("holdclouds", SL_END, holdclouds), Triple("schedit", SE_END, schedit))
        val looks: List<Pair<String, @Composable () -> Unit>> = stills + films.map { (k, _, f) -> k to @Composable { f(t) } }
        rule.mainClock.autoAdvance = false
        rule.setContent { key(n) { BambooTheme { looks[screen].second() } } }
        val step = 1000L / fps
        looks.forEachIndexed { i, (name, _) ->
            if (only != null && only.none { name == it || (it.endsWith("*") && name.startsWith(it.dropLast(1))) }) return@forEachIndexed
            for (k in listOf(0f, 1f)) {
                AppLook.k = k
                val theme = if (k > 0.5f) "night" else "day"
                t = 0f
                screen = i
                n++
                Snapshot.sendApplyNotifications()
                rule.mainClock.advanceTimeBy(1500L)
                if (i < stills.size) { shot(File(root, "$name-$theme.png")); continue }
                val end = films[i - stills.size].second
                val frames = (end * fps).toInt()
                val out = File(root, "$name-$theme").apply { if (at == null) mkdirs() }
                val want = at?.map { (it * fps).toInt() }?.toSet()
                for (f in 0 until frames) {
                    if (want != null && f > (want.maxOrNull() ?: 0)) break
                    t = f / fps.toFloat()
                    Snapshot.sendApplyNotifications()
                    rule.mainClock.advanceTimeBy(step)
                    if (want == null) shot(File(out, "%04d.png".format(f)))
                    else if (f in want) {
                        // One more frame, so the finger's targets (laid out last frame) are in place.
                        rule.mainClock.advanceTimeBy(1L)
                        shot(File(root, "$name-$theme-%05.1f.png".format(t)))
                    }
                }
            }
        }
        AppLook.k = 0f
    }
}
