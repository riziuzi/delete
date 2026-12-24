package com.riziuzi.bamboo.ui.looks

import android.graphics.Bitmap
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.island.IslandFrame
import com.riziuzi.bamboo.island.IslandGen
import com.riziuzi.bamboo.island.IslandLook
import com.riziuzi.bamboo.island.PlantMinis
import com.riziuzi.bamboo.ui.AppLook
import com.riziuzi.bamboo.ui.BambooTheme
import com.riziuzi.bamboo.ui.GatePurpose
import com.riziuzi.bamboo.ui.IslandPictures
import com.riziuzi.bamboo.ui.PermissionGate
import com.riziuzi.bamboo.ui.home.CoinGlyph
import com.riziuzi.bamboo.ui.home.NightRing
import com.riziuzi.bamboo.ui.home.PushupGlyph
import com.riziuzi.bamboo.ui.lanterns.LanternArt
import com.riziuzi.bamboo.ui.lanterns.LanternBlock
import com.riziuzi.bamboo.ui.lanterns.LanternDay
import com.riziuzi.bamboo.ui.lanterns.LanternKind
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
 * Not a check: exports the app's own art (plants at five ages, lanterns, coin, island) on a clear ground, so design
 * pages can use the real drawings, and films the screens LookFrames leaves out. Runs only when PLANT_FRAMES is set.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
class AssetFrames {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var n by mutableIntStateOf(0)
    private var at by mutableIntStateOf(0)
    private var isleNow by androidx.compose.runtime.mutableStateOf<Triple<com.riziuzi.bamboo.island.Island, List<Plot>, Int>?>(null)

    @Composable
    private fun Lantern(name: String, tone: Color, lit: Float, glow: Float, sky: Float = 0f, night: Float = 0f) {
        val measure = rememberTextMeasurer()
        val u = LocalDensity.current.density
        val b = LanternBlock("x", name, name.take(1), tone, 600, 750, LanternKind.FOCUS)
        val mark = measure.measure(name.take(1), TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Medium))
        Canvas(Modifier.fillMaxSize()) {
            translate(size.width / 2f, 120f * u) {
                with(LanternArt) { paperLantern(b, 120f * u, 168f * u, 5, lit, glow, sky, 1f, 1f - sky, 1.2f, 2.6f * u, night, if (sky > 0f) null else mark, null, 0f) }
            }
        }
    }

    @Composable
    private fun Moon(glow: Float) = Canvas(Modifier.fillMaxSize()) {
        val u = density
        translate(size.width / 2f, 140f * u) {
            with(LanternArt) { moonLantern(LanternBlock("s", "Sleep", "", LanternDay.Moon, 1380, 1830, LanternKind.SLEEP), 110f * u, glow, 1f, 2.6f * u, 1f, 0f) }
        }
    }

    @Composable
    private fun Lotus(glow: Float) = Canvas(Modifier.fillMaxSize()) {
        val u = density
        translate(size.width / 2f, 140f * u) {
            with(LanternArt) { lotusLantern(LanternBlock("n", "Nap", "", LanternDay.Moon, 840, 860, LanternKind.NAP), 110f * u, glow, 1f, 2.6f * u, 1f) }
        }
    }

    private val tones = listOf("saffron" to LanternDay.Saffron, "sky" to LanternDay.Sky, "jade" to LanternDay.Jade, "rose" to LanternDay.Rose)

    private val items: List<Pair<String, @Composable () -> Unit>> = buildList {
        PlantSpecies.all.forEach { s -> listOf(12, 35, 60, 100).forEach { p -> add("plant-${s.key}-$p" to { GrowingPlant(s, p.toFloat(), Modifier.fillMaxSize(), settled = true, idleMotion = false) }) } }
        tones.forEach { (k, c) ->
            val m = mapOf("saffron" to "Maths", "sky" to "Polity", "jade" to "DSA", "rose" to "History").getValue(k)
            add("lantern-$k-off" to { Lantern(m, c, 0f, 0f) })
            add("lantern-$k-on" to { Lantern(m, c, 3f, 1f) })
        }
        add("lantern-sky-released" to { Lantern("Polity", LanternDay.Sky, 5f, 1f, sky = 1f) })
        add("lantern-moon-off" to { Moon(0f) }); add("lantern-moon-on" to { Moon(1f) })
        add("lantern-lotus-off" to { Lotus(0f) }); add("lantern-lotus-on" to { Lotus(1f) })
        add("coin" to { Box(Modifier.fillMaxSize(), Alignment.Center) { CoinGlyph(120.dp) } })
        add("pushup" to { Box(Modifier.fillMaxSize(), Alignment.Center) { PushupGlyph(160.dp) } })
    }

    private val screens: List<Pair<String, @Composable () -> Unit>> = listOf(
        "permissions" to { PermissionGate(GatePurpose.FOCUS, {}, {}) },
        "sleeping" to { Box(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) { NightRing(0.45f, 4 * 3_600_000L + 20 * 60_000L, "6:30 am", {}) } },
    )

    private fun shot(file: File) {
        val view = rule.activity.findViewById<View>(android.R.id.content)
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun renderAssets() {
        val root = System.getenv("PLANT_FRAMES")?.let { File(it, "assets").apply { mkdirs() } }
        assumeTrue(root != null)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            key(n) {
                val i = at
                val m = isleNow
                if (i < 0 && m != null) com.riziuzi.bamboo.ui.IslandView(island = m.first, look = IslandLook.GOOD, plots = m.second, today = 25, minuteOfDay = m.third, focusPlot = 25, bubble = null, onTap = {}, onTouch = {}, modifier = Modifier.fillMaxSize())
                else if (i < 0) Unit
                else if (i < items.size) items[i].second()
                else BambooTheme { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { screens[i - items.size].second() } }
            }
        }
        items.forEachIndexed { i, (name, _) ->
            at = i; n++
            Snapshot.sendApplyNotifications()
            rule.mainClock.advanceTimeBy(2500L)
            shot(File(root, "$name.png"))
        }
        screens.forEachIndexed { i, (name, _) ->
            for (night in listOf(false, true)) {
                AppLook.night = night
                at = items.size + i; n++
                Snapshot.sendApplyNotifications()
                rule.mainClock.advanceTimeBy(2500L)
                shot(File(root, "scr-$name-${if (night) "night" else "day"}.png"))
            }
        }
        AppLook.night = false
        // The mountain at noon and at 10 pm (its own light follows the clock, not the look).
        val isle = IslandGen.make(20261214L, 105)
        val days = PlantMinis.mixed((0 until 26).map { i -> Plot(i, "d$i", listOf(Plant(true, i % 4)) + List(1 + (i * 5) % 4) { Plant(false, (i + it) % 4) }) })
        for ((name, minute) in listOf("day" to 750, "night" to 1320)) {
            at = -minute; n++
            isleNow = Triple(isle, days, minute)
            Snapshot.sendApplyNotifications()
            repeat(8) {
                rule.mainClock.advanceTimeBy(1500L)
                Thread.sleep(900L)
                Snapshot.sendApplyNotifications()
            }
            shot(File(root, "scr-mountain-$name.png"))
        }
        val island = IslandGen.make(20261214L, 105)
        val plots = PlantMinis.mixed((0 until 60).map { i -> Plot(i, "d$i", listOf(Plant(true, i % 4)) + List(1 + (i * 5) % 4) { Plant(false, (i + it) % 4) }) })
        val w = 1200
        val h = 2580
        val fit = IslandFrame.fit(w.toFloat(), h.toFloat())
        IslandPictures.render(island, IslandLook.GOOD, plots, 60, fit, w, h).asAndroidBitmap().let { b ->
            File(root, "island.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
