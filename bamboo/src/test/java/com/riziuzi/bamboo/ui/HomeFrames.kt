package com.riziuzi.bamboo.ui

import android.graphics.Bitmap
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.ui.home.CoinChip
import com.riziuzi.bamboo.ui.home.GiveUpDialog
import com.riziuzi.bamboo.ui.home.HomeStage
import com.riziuzi.bamboo.ui.home.PlantPicker
import com.riziuzi.bamboo.ui.home.ResultView
import com.riziuzi.bamboo.ui.lanterns.LanternArt.smooth
import com.riziuzi.bamboo.ui.lanterns.LanternBlock
import com.riziuzi.bamboo.ui.lanterns.LanternDay
import com.riziuzi.bamboo.ui.plants.PlantShop
import com.riziuzi.bamboo.ui.plants.PlantSpecies
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Not a check: films the final home on a phone-sized screen to PNGs, built from the real home pieces (the stage,
 * the top bar, the timer, the focus controls, the dialog and the result). Runs only when PLANT_FRAMES names a folder.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class HomeFrames {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private class Scene(
        val minute: Float = 680f,
        val ring: Boolean = false,
        val dive: Float = 0f,
        val night: Float = 0f,
        val species: Int = 0,
        val progress: Float = 100f,
        val withered: Boolean = false,
        val focus: LanternBlock? = null,
        val focusLit: Float = 0f,
        val mode: String = BlockType.FOCUS.name,
        val minutes: Int = 25,
        val hud: Boolean = false,
        val grace: Int = 0,
        val paused: Boolean = false,
        val dialog: Boolean = false,
        val result: Boolean? = null,
        val picker: Boolean = false,
        val title: String? = null,
        val tag: String? = "Maths",
    )

    private var scene by mutableStateOf(Scene())
    private var n by mutableIntStateOf(0)
    private var dive by mutableFloatStateOf(0f)

    private fun shot(file: File) {
        val view = rule.activity.findViewById<View>(android.R.id.content)
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun show(s: Scene, settle: Long = 2500L) {
        scene = s
        dive = s.dive
        n++
        Snapshot.sendApplyNotifications()
        rule.mainClock.advanceTimeBy(settle)
    }

    /** Presses on [tag], slides by [dx] px in steps, and (unless [hold]) lets go. */
    private fun slide(tag: String, dx: Float, hold: Boolean) {
        val b = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val view = rule.activity.findViewById<View>(android.R.id.content)
        val t0 = SystemClock.uptimeMillis()
        val x0 = b.center.x
        val y = b.center.y
        view.dispatchTouchEvent(MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, x0, y, 0))
        rule.mainClock.advanceTimeBy(30L)
        val steps = 16
        for (i in 1..steps) {
            view.dispatchTouchEvent(MotionEvent.obtain(t0, t0 + 30L + i * 16L, MotionEvent.ACTION_MOVE, x0 + dx * i / steps, y, 0))
            rule.mainClock.advanceTimeBy(16L)
        }
        if (!hold) {
            view.dispatchTouchEvent(MotionEvent.obtain(t0, t0 + 400L, MotionEvent.ACTION_UP, x0 + dx, y, 0))
        }
        rule.mainClock.advanceTimeBy(120L)
    }

    @Composable
    private fun Home(s: Scene, d: Float) {
        val chrome = 1f - smooth(0f, 0.25f, d)
        val forest = smooth(0.55f, 1f, d)
        var minutes by androidx.compose.runtime.remember { mutableIntStateOf(s.minutes) }
        Box(Modifier.fillMaxSize()) {
            HomeStage(
                s.minute, LanternDay.sample, s.ring, d, s.night, PlantSpecies.of(s.species), s.progress,
                withered = s.withered, focus = s.focus, focusLit = s.focusLit, onPlantTap = {},
                // An unanswered check-in at 8:30–9:00 am: red on the arc and the ring.
                missed = if (s.dive < 0.01f && s.minute in 600f..1400f) listOf(510f to 540f) else emptyList(),
            )
            if (chrome > 0.01f) {
                Box(Modifier.fillMaxSize().alpha(chrome)) {
                    IdleTopBar(
                        s.tag, Color(0xFF5B8FB9), {}, s.title ?: "", {}, 1240, showTag = s.mode == BlockType.FOCUS.name,
                        menu = { MenuButton(tint = Color.White) }, badge = {}, modifier = Modifier.align(Alignment.TopCenter),
                    )
                    IdleBottom(
                        s.mode, {}, SleepPlan(false, 390, 30), todayAtMs(s.minute), minutes, { minutes = it }, {}, {}, {}, {},
                        Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 14.dp),
                    )
                }
            }
            if (s.hud && forest > 0.01f) {
                FocusHud(
                    forest, s.tag, Color(0xFF5B8FB9), s.title, sessions = if (s.focus != null) 5 else 4, sessionsDone = 1, stopwatch = s.minutes <= 0,
                    time = if (s.minutes <= 0) "12:41" else "1:47:10", voiceDue = 0.4f,
                    cam = if (s.focus != null) com.riziuzi.bamboo.ui.home.CamMark.SEEN else null, pausedLeft = if (s.paused) "09:12" else null,
                    listening = false, onListen = {}, graceLeft = s.grace, paused = s.paused, soundOn = false,
                    onCancel = {}, onStop = {}, onPause = {}, onResume = {}, onSound = {}, onSoundChange = {},
                )
            }
            if (s.result != null) {
                ResultView(
                    s.result, PlantSpecies.of(s.species).name, if (s.result) "1 h 30 min" else "12 min", if (s.result) 30 else 0,
                    if (s.result) "New plant · Fiddlehead Fern" else null, {}, Modifier.alpha(forest),
                )
            }
            GiveUpDialog(s.dialog, "Give up this session?", "There will be 1 withered plant in your grove.", "No", "Give up", {}, {})
            PlantPicker(
                s.picker, PlantShop.Shelf(mapOf(0 to 2L, 3 to 1L), emptyMap(), 0, PlantShop.Sort.UNLOCKED), 140, {}, {}, {}, {},
            )
        }
    }

    private fun todayAtMs(minute: Float): Long = com.riziuzi.bamboo.ui.lanterns.todayAt(0) + (minute * 60_000).toLong()

    @Test
    fun renderHome() {
        val root = System.getenv("PLANT_FRAMES")?.let { File(it, "home").apply { mkdirs() } }
        assumeTrue(root != null)
        rule.mainClock.autoAdvance = false
        rule.setContent { key(n) { Home(scene, dive) } }

        val polity = LanternDay.sample[1]
        // Idle through the day (the arc), and the ring.
        for ((name, minute) in listOf("1-morning" to 520f, "2-noon" to 680f, "3-afternoon" to 935f, "4-golden" to 1090f, "5-night" to 1360f)) {
            show(Scene(minute = minute))
            shot(File(root, "idle-$name.png"))
        }
        show(Scene(minute = 680f, ring = true)); shot(File(root, "ring-noon.png"))
        show(Scene(minute = 1360f, ring = true)); shot(File(root, "ring-night.png"))
        show(Scene(minute = 680f, species = 3, tag = null)); shot(File(root, "idle-fern-no-tag.png"))
        show(Scene(minute = 680f, mode = BlockType.SLEEP_WAKE.name, night = 1f)); shot(File(root, "idle-sleep.png"))

        // The timer: press and slide (left = shorter, then the stopwatch).
        show(Scene(minute = 680f, minutes = 45))
        slide("planned-length", 90f, hold = true); shot(File(root, "dial-1-drag-right.png"))
        val view = rule.activity.findViewById<View>(android.R.id.content)
        view.dispatchTouchEvent(MotionEvent.obtain(0, SystemClock.uptimeMillis(), MotionEvent.ACTION_CANCEL, 0f, 0f, 0))
        rule.mainClock.advanceTimeBy(800L)
        show(Scene(minute = 680f, minutes = 15))
        slide("planned-length", -140f, hold = true); shot(File(root, "dial-2-drag-to-stopwatch.png"))
        view.dispatchTouchEvent(MotionEvent.obtain(0, SystemClock.uptimeMillis(), MotionEvent.ACTION_CANCEL, 0f, 0f, 0))
        rule.mainClock.advanceTimeBy(800L)
        show(Scene(minute = 680f, minutes = 0)); shot(File(root, "dial-3-stopwatch.png"))

        // The plant sheet.
        show(Scene(minute = 680f, picker = true)); shot(File(root, "picker.png"))

        // The dive, a scheduled block (its lantern glides down), 100 ms a frame.
        val tr = File(root, "dive").apply { mkdirs() }
        show(Scene(minute = 680f, focus = polity, focusLit = 1f, hud = true, grace = 9, progress = 2f, title = "Fundamental rights"), settle = 600L)
        for (i in 0..12) {
            dive = (i / 11f).coerceAtMost(1f)
            Snapshot.sendApplyNotifications()
            rule.mainClock.advanceTimeBy(100L)
            shot(File(tr, "in-%02d.png".format(i)))
        }
        for (i in 0..10) {
            dive = 1f - (i / 9f).coerceAtMost(1f)
            Snapshot.sendApplyNotifications()
            rule.mainClock.advanceTimeBy(100L)
            shot(File(tr, "out-%02d.png".format(i)))
        }

        // Focus screens.
        show(Scene(minute = 680f, dive = 1f, focus = polity, focusLit = 1f, hud = true, grace = 7, progress = 4f, title = "Fundamental rights"))
        shot(File(root, "focus-1-scheduled-cancel.png"))
        show(Scene(minute = 700f, dive = 1f, focus = polity, focusLit = 2f, hud = true, progress = 38f, title = "Fundamental rights"))
        shot(File(root, "focus-2-scheduled-running.png"))
        show(Scene(minute = 700f, dive = 1f, hud = true, progress = 55f, species = 3, tag = "Revision"))
        shot(File(root, "focus-3-unscheduled.png"))
        show(Scene(minute = 700f, dive = 1f, hud = true, progress = 55f, species = 3, tag = "Revision", paused = true))
        shot(File(root, "focus-4-paused.png"))
        show(Scene(minute = 1340f, dive = 1f, hud = true, progress = 70f, species = 0, tag = "Maths", minutes = 0))
        shot(File(root, "focus-5-night-stopwatch.png"))
        show(Scene(minute = 700f, dive = 1f, focus = polity, focusLit = 2f, hud = true, progress = 38f, dialog = true))
        shot(File(root, "focus-6-give-up.png"))
        show(Scene(minute = 760f, dive = 1f, progress = 100f, result = true, species = 0))
        shot(File(root, "result-grown.png"))
        show(Scene(minute = 760f, dive = 1f, progress = 30f, withered = true, result = false, species = 0))
        shot(File(root, "result-withered.png"))
    }
}
