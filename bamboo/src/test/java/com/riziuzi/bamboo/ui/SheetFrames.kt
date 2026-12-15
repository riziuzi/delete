package com.riziuzi.bamboo.ui

import android.graphics.Bitmap
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.riziuzi.bamboo.ui.home.HomeArt
import com.riziuzi.bamboo.ui.home.HomeSettings
import com.riziuzi.bamboo.ui.home.PlantPicker
import com.riziuzi.bamboo.ui.home.SettingsScreen
import com.riziuzi.bamboo.ui.plants.PlantShop
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Not a check of looks: films the home's sheets and the Settings screen (the real composables, driven by taps) to
 * PNGs. Runs only when PLANT_FRAMES names a folder. It does check that the Settings choice is remembered.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class SheetFrames {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var page by mutableIntStateOf(0)
    private var shelf by mutableStateOf(PlantShop.Shelf(mapOf(0 to 2L, 3 to 1L), emptyMap(), 0, PlantShop.Sort.UNLOCKED))

    private fun shot(file: File) {
        val view = rule.activity.findViewById<View>(android.R.id.content)
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun settle(ms: Long = 1500L) {
        Snapshot.sendApplyNotifications()
        rule.mainClock.advanceTimeBy(ms)
    }

    /** A press, a moment, a release: a click inside a scrolling list waits to tell a tap from a scroll. */
    private fun tap(tag: String) {
        val n = rule.onNodeWithTag(tag, useUnmergedTree = true)
        n.performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(120L)
        n.performTouchInput { up() }
        rule.mainClock.advanceTimeBy(50L)
    }

    @Test
    fun renderSheets() {
        val root = System.getenv("PLANT_FRAMES")?.let { File(it, "home").apply { mkdirs() } }
        assumeTrue(root != null)
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        rule.mainClock.autoAdvance = false
        val slots = listOf(
            SlotChoice("a", "Maths", "9:00 – 10:30 am", "Jade Bamboo", Color(0xFF5B8FB9)),
            SlotChoice("b", "Polity", "11:00 am – 1:30 pm", "Fiddlehead Fern", Color(0xFFC9A227)),
            SlotChoice("c", "History", "4:00 – 5:00 pm", "Jade Bamboo", Color(0xFFB0607A)),
        )
        rule.setContent {
            Box(Modifier.fillMaxSize().background(HomeArt.ForestTop)) {
                when (page) {
                    0 -> SettingsScreen()
                    1 -> TagsSheet(true, "Maths", {}, {}, slots = slots, pickedSlot = "b", onPickSlot = {})
                    else -> PlantPicker(true, shelf, 140, {}, { shelf = shelf.copy(sort = it) }, {}, {})
                }
            }
        }

        settle(); shot(File(root, "settings-arc.png"))
        rule.onNodeWithTag("view-ring", useUnmergedTree = true).performClick()
        settle(); shot(File(root, "settings-ring.png"))
        assertEquals(HomeSettings.DayView.RING, HomeSettings.now(ctx).dayView)

        page = 1
        settle(2500L); shot(File(root, "tags-slots.png"))

        page = 2
        settle()
        tap("plant-1")
        settle(); shot(File(root, "picker-buy.png"))
        rule.onNodeWithTag("plant-buy-row", useUnmergedTree = true).assertExists()
        tap("plant-5")
        settle(); shot(File(root, "picker-buy-short.png"))
        // The sort menu is a popup (its own window, not in this snapshot): check it by using it.
        rule.onNodeWithTag("plant-sort", useUnmergedTree = true).performClick()
        settle()
        rule.onNodeWithTag("sort-released", useUnmergedTree = true).performClick()
        settle()
        assertEquals(PlantShop.Sort.RELEASED, shelf.sort)
    }
}
