package com.riziuzi.bamboo.ui

import android.graphics.Bitmap
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.riziuzi.bamboo.island.IslandFrame
import com.riziuzi.bamboo.island.IslandGen
import com.riziuzi.bamboo.island.IslandLook
import com.riziuzi.bamboo.island.PlantMinis
import com.riziuzi.bamboo.ui.plants.GrowingPlant
import com.riziuzi.bamboo.ui.plants.PlantSpecies
import com.riziuzi.bamboo.world.Plant
import com.riziuzi.bamboo.world.Plot
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Not a check: renders the growing plants' motion, and the island with every species on it, to PNG frames on the
 * PC, to look at them without a phone. Runs only when PLANT_FRAMES names an output folder:
 *   PLANT_FRAMES=C:/some/dir ./gradlew :bamboo:testDebugUnitTest --tests '*PlantFrames*' --rerun
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h480dp-xhdpi")
class PlantFrames {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun out(): File? = System.getenv("PLANT_FRAMES")?.let { File(it).apply { mkdirs() } }

    private fun shot(file: File) {
        // Drawn straight from the view: the wind never stops, so the test's "wait until idle" never returns.
        val view = rule.activity.findViewById<View>(android.R.id.content)
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun renderPlants() {
        val root = out()
        assumeTrue(root != null)
        val only = System.getenv("PLANT_ONLY")
        val list = (PlantSpecies.all + PlantSpecies.CHERRY_BLOSSOM).filter { only == null || it.key == only }
        var progress by mutableFloatStateOf(0f)
        var which by mutableIntStateOf(0)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            val s = list[which]
            Box(Modifier.size(360.dp, 480.dp).background(Brush.verticalGradient(PlantSpecies.sky(s)))) {
                GrowingPlant(s, progress, Modifier.fillMaxSize(), idleMotion = true)
            }
        }
        val frameMs = 33L
        for ((n, s) in list.withIndex()) {
            val dir = File(root, s.key).apply { mkdirs() }
            progress = 0f
            which = n
            rule.mainClock.advanceTimeBy(100L)

            // 1. "Grow 0 → 100" over 7 s, then settle.
            var ms = 0L
            var k = 0
            while (ms < 9500L) {
                progress = ((ms - 400L).coerceAtLeast(0L) / 7000f * 100f).coerceAtMost(100f)
                rule.mainClock.advanceTimeBy(frameMs)
                ms += frameMs
                shot(File(dir, "g%03d.png".format(k++)))
            }
            // 2. A tap: shake, jiggle, petals.
            val view = rule.activity.findViewById<View>(android.R.id.content)
            val x = view.width * 0.5f
            val y = view.height * 0.4f
            val t0 = SystemClock.uptimeMillis()
            view.dispatchTouchEvent(MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, x, y, 0))
            rule.mainClock.advanceTimeBy(40L)
            view.dispatchTouchEvent(MotionEvent.obtain(t0, t0 + 40, MotionEvent.ACTION_UP, x, y, 0))
            for (i in 0 until 90) {
                rule.mainClock.advanceTimeBy(frameMs)
                shot(File(dir, "t%03d.png".format(i)))
            }
            // 3. Settled stills, 0..100 by 10.
            for (p in 0..100 step 10) {
                progress = p.toFloat()
                rule.mainClock.advanceTimeBy(2500L)
                shot(File(dir, "v%03d.png".format(p)))
            }
        }
    }

    /** The island in Test mode: every species on the planted days, at the full view and zoomed in. */
    @Test
    fun renderIsland() {
        val root = out()
        assumeTrue(root != null)
        val island = IslandGen.make(20261214L, 105)
        val plots = PlantMinis.mixed(
            (0 until 60).map { i ->
                val shoots = 1 + (i * 5) % 4
                Plot(i, "d$i", listOf(Plant(true, i % 4)) + List(shoots) { Plant(false, (i + it) % 4) })
            },
        )
        val w = 1080
        val h = 2340
        val fit = IslandFrame.fit(w.toFloat(), h.toFloat())
        for ((name, look) in listOf("island-good" to IslandLook.GOOD, "island-frost" to IslandLook.FROST)) {
            IslandPictures.render(island, look, plots, 60, fit, w, h).asAndroidBitmap().let { b ->
                File(root, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        // Zoomed onto the first terraces, where the first days are.
        val spot = island.plots[3]
        val win = IslandFrame.window(fit, 3f, spot.x, spot.y - island.lift(spot.level))
        IslandPictures.render(island, IslandLook.GOOD, plots, 60, win, w, h).asAndroidBitmap().let { b ->
            File(root, "island-zoom.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
