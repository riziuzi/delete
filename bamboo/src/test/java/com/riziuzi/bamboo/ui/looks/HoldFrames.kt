package com.riziuzi.bamboo.ui.looks

import android.graphics.Bitmap
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.ui.AppLook
import com.riziuzi.bamboo.ui.BambooTheme
import com.riziuzi.bamboo.ui.home.NightMoonlight
import com.riziuzi.bamboo.ui.home.NightRing
import com.riziuzi.bamboo.ui.home.PushupGlyph
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The sleep screen as built for APK 72 (round 16's night ring, brighter), at 2:10 am with 4 h 20 m left. */
@Composable
internal fun NightBuilt(nap: Boolean) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val left = if (nap) 30 * 60_000L else (4 * 60 + 20) * 60_000L
        NightRing(if (nap) 0.25f else 0.45f, left, if (nap) "2:50 pm" else "6:30 am", {}, Modifier.align(Alignment.Center).offset(y = (-24).dp))
        if (!nap) PickUpsChip(2, NightMoonlight, Modifier.align(Alignment.TopCenter).padding(top = 46.dp))
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            PushupGlyph(32.dp, NightMoonlight.copy(alpha = 0.7f)); Spacer(Modifier.width(4.dp)); T("×10", 14.sp, NightMoonlight.copy(alpha = 0.7f))
        }
    }
}

/**
 * Films round 17's hold-to-think looks as frames (only when PLANT_FRAMES names a folder), 12 a second, to
 * <PLANT_FRAMES>/r17/<name>-day/0000.png and -night/; and stills: the built night ring (r17/night72-day.png and
 * -night.png) and the ten Schedule looks in their three states (r17/sched1-empty-day.png …).
 * LOOK_ONLY (comma list of name prefixes) films some of them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-hdpi")
class HoldFrames {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var n by mutableIntStateOf(0)
    private var screen by mutableIntStateOf(0)
    private var t by mutableFloatStateOf(0f)

    private fun shot(f: File) {
        val view = rule.activity.findViewById<View>(android.R.id.content)
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun film() {
        val dir = System.getenv("PLANT_FRAMES")
        assumeTrue(!dir.isNullOrBlank())
        val root = File(dir!!, "r17").apply { mkdirs() }
        val only = System.getenv("LOOK_ONLY")?.split(',')?.map { it.trim() }
        val fps = (System.getenv("LOOK_FPS") ?: "12").toInt()
        var nightPass = false
        val states = listOf("empty", "starter", "full")
        val stills: List<Pair<String, @Composable () -> Unit>> =
            listOf<Pair<String, @Composable () -> Unit>>("night72" to { NightBuilt(!nightPass) }) +
                SCHED_LOOKS.flatMap { (k, f) -> states.mapIndexed { si, st -> "$k-$st" to @Composable { f(si) } } }
        val looks: List<Pair<String, @Composable () -> Unit>> = stills + HOLD_LOOKS.map { (k, f) -> k to @Composable { f(t) } }
        rule.mainClock.autoAdvance = false
        rule.setContent { key(n) { BambooTheme { looks[screen].second() } } }
        looks.forEachIndexed { i, (name, _) ->
            if (only != null && only.none { name == it || (it.endsWith("*") && name.startsWith(it.dropLast(1))) }) return@forEachIndexed
            for (k in listOf(0f, 1f)) {
                AppLook.k = k
                nightPass = k > 0.5f
                val theme = if (nightPass) "night" else "day"
                t = 0f
                screen = i
                n++
                Snapshot.sendApplyNotifications()
                rule.mainClock.advanceTimeBy(1500L)
                if (i < stills.size) { shot(File(root, "$name-$theme.png")); continue }
                val out = File(root, "$name-$theme").apply { mkdirs() }
                val frames = (HOLD_END * fps).toInt()
                for (f in 0 until frames) {
                    t = f / fps.toFloat()
                    Snapshot.sendApplyNotifications()
                    rule.mainClock.advanceTimeBy(16L)
                    shot(File(out, "%04d.png".format(f)))
                }
            }
        }
        AppLook.k = 0f
    }
}
