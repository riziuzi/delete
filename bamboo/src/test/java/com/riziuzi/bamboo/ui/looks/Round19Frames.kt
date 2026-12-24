package com.riziuzi.bamboo.ui.looks

import android.graphics.Bitmap
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.ui.AppLook
import com.riziuzi.bamboo.ui.Backdrop
import com.riziuzi.bamboo.ui.BambooTheme
import com.riziuzi.bamboo.ui.LocalFirst
import com.riziuzi.bamboo.ui.ScheduleScreen
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Round 19's films (only when PLANT_FRAMES names a folder), to <PLANT_FRAMES>/r19/<name>-<day|night>/0000.png …
 * (.jpg with LOOK_JPG), LOOK_FPS a second (30): "scheddrag", the real Schedule with a block held, pushed on the next
 * one, over it with a jiggle, and let go (the finger drawn as a soft dot). LOOK_ONLY (comma list) picks some.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-hdpi")
class Round19Frames {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var n by mutableIntStateOf(0)
    private var finger by mutableStateOf<Offset?>(null)
    private val jpg = System.getenv("LOOK_JPG") != null

    private fun shot(f: File) {
        val view = rule.activity.findViewById<View>(android.R.id.content)
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        val out = if (jpg) File(f.parentFile, f.name.removeSuffix(".png") + ".jpg") else f
        out.outputStream().use { bmp.compress(if (jpg) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG, if (jpg) 92 else 100, it) }
    }

    private fun seed() = runBlocking {
        val dao = BambooDb.get(rule.activity).dao()
        listOf(
            PlanItem("polity", BlockType.FOCUS.name, 540, 120, false, 0L, subject = "Polity"),
            PlanItem("maths", BlockType.FOCUS.name, 690, 90, false, 0L, subject = "Maths"),
            PlanItem("history", BlockType.FOCUS.name, 900, 90, false, 0L, subject = "History"),
            PlanItem("dsa", BlockType.FOCUS.name, 1080, 60, false, 0L, subject = "DSA"),
            PlanItem("sleep", BlockType.SLEEP_WAKE.name, 1380, 450, false, 0L),
        ).forEach { dao.putPlanItem(it) }
    }

    private fun ease(x: Float): Float { val k = x.coerceIn(0f, 1f); return k * k * (3f - 2f * k) }

    /** The finger's way down from Maths (dp below where it was held), [t] seconds in; null: not touching. */
    private fun path(t: Float): Float? = when {
        t < 0.5f -> null
        t < 1.2f -> 0f
        t < 2.2f -> 40f * ease((t - 1.2f) / 1.0f)
        t < 3.2f -> 40f + 40f * ease((t - 2.2f) / 1.0f)
        t < 3.6f -> 80f + 28f * ease((t - 3.2f) / 0.4f)
        t < 4.3f -> 108f
        else -> null
    }

    @Test
    fun film() {
        val dir = System.getenv("PLANT_FRAMES")
        assumeTrue(!dir.isNullOrBlank())
        val root = File(dir!!, "r19").apply { mkdirs() }
        val only = System.getenv("LOOK_ONLY")?.split(',')?.map { it.trim() }
        val fps = (System.getenv("LOOK_FPS") ?: "30").toInt()
        if (only != null && "scheddrag" !in only) return
        rule.mainClock.autoAdvance = false
        Backdrop.fixedMinute = 600f
        rule.setContent {
            key(n) {
                BambooTheme {
                    Box(Modifier.fillMaxSize()) {
                        ScheduleScreen()
                        Canvas(Modifier.fillMaxSize()) {
                            finger?.let {
                                drawCircle(Color(0x33808A86), 22.dp.toPx(), it)
                                drawCircle(Color(0xAAFFFFFF), 22.dp.toPx(), it, style = Stroke(2.dp.toPx()))
                            }
                        }
                    }
                }
            }
        }
        val step = 1000L / fps
        val d = rule.density.density
        for (k in listOf(0f, 1f)) {
            AppLook.k = k
            val theme = if (k > 0.5f) "night" else "day"
            LocalFirst.reset()
            seed()
            n++
            Snapshot.sendApplyNotifications()
            rule.mainClock.advanceTimeBy(1500L)
            rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("plan-maths")).fetchSemanticsNodes().isNotEmpty() }
            rule.mainClock.advanceTimeBy(600L)
            val b = rule.onNodeWithTag("plan-maths").getBoundsInRoot()
            val p0 = Offset((b.left.value + 220f) * d, (b.top.value + b.bottom.value) / 2f * d)
            val out = File(root, "scheddrag-$theme").apply { mkdirs() }
            var down = false
            for (f in 0 until (6.0f * fps).toInt()) {
                val t = f / fps.toFloat()
                val y = path(t)
                when {
                    y != null && !down -> { rule.onRoot().performTouchInput { down(p0) }; down = true }
                    y != null -> rule.onRoot().performTouchInput { moveTo(Offset(p0.x, p0.y + y * d)) }
                    down -> { rule.onRoot().performTouchInput { up() }; down = false }
                }
                finger = y?.let { Offset(p0.x, p0.y + it * d) }
                Snapshot.sendApplyNotifications()
                rule.mainClock.advanceTimeBy(step)
                shot(File(out, "%04d.png".format(f)))
            }
        }
        AppLook.k = 0f
        Backdrop.fixedMinute = null
    }

    /** The Schedule and Today on each ground ([Grounds]), and on Woven: ground-<name>-<schedule|today>-<day|night>.png. */
    @Test
    fun grounds() {
        val dir = System.getenv("PLANT_FRAMES")
        assumeTrue(!dir.isNullOrBlank())
        val only = System.getenv("LOOK_ONLY")?.split(',')?.map { it.trim() }
        if (only != null && "grounds" !in only) return
        val root = File(dir!!, "r19").apply { mkdirs() }
        runBlocking {
            val dao = BambooDb.get(rule.activity).dao()
            val now = System.currentTimeMillis()
            listOf("Polity" to 0, "Maths" to 1, "History" to 2, "DSA" to 3).forEachIndexed { i, (name, c) ->
                runCatching { dao.putTag(com.riziuzi.bamboo.data.TagRow("t$i", name, c, false, i, now)) }
            }
            listOf(
                PlanItem("p1", BlockType.FOCUS.name, 540, 90, false, now, "Polity", 0),
                PlanItem("p2", BlockType.FOCUS.name, 660, 90, false, now, "Maths", 1),
                PlanItem("p3", BlockType.SLEEP_WAKE.name, 840, 30, true, now),
                PlanItem("p4", BlockType.FOCUS.name, 900, 90, false, now, "History", 3),
                PlanItem("p5", BlockType.FOCUS.name, 1080, 60, false, now, "DSA", 2),
                PlanItem("p6", BlockType.SLEEP_WAKE.name, 1380, 450, false, now),
            ).forEach { dao.putPlanItem(it) }
        }
        var screen by mutableIntStateOf(0)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            key(n) {
                BambooTheme {
                    if (screen == 0) ScheduleScreen()
                    else {
                        val m = androidx.compose.runtime.remember {
                            Class.forName("com.riziuzi.bamboo.ui.TodayScreenKt").declaredMethods.first { it.name == "TodayContentPreview" }.apply { isAccessible = true }
                        }
                        m.invoke(null, androidx.compose.runtime.currentComposer, 0)
                    }
                }
            }
        }
        val all = Grounds.ALL + ("woven" to null)
        all.forEach { (name, trial) ->
            for (s in 0..1) for (k in listOf(0f, 1f)) {
                Backdrop.trial = trial
                Backdrop.kind = if (name == "woven") Backdrop.Kind.WOVEN else Backdrop.Kind.PAPER
                Backdrop.fixedMinute = if (k > 0.5f) 1320f else 750f
                AppLook.k = k
                screen = s
                n++
                Snapshot.sendApplyNotifications()
                rule.mainClock.advanceTimeBy(1500L)
                shot(File(root, "ground-$name-${if (s == 0) "schedule" else "today"}-${if (k > 0.5f) "night" else "day"}.png"))
            }
        }
        Backdrop.trial = null
        Backdrop.kind = Backdrop.Kind.PAPER
        Backdrop.fixedMinute = null
        AppLook.k = 0f
    }

    private var look by mutableIntStateOf(0)
    private var night by mutableStateOf(false)

    /** The notification looks ([NotifyPhone]): notify-<name>-<day|night>.png, the shade by day, the lock screen by night. */
    @Test
    fun notes() {
        val dir = System.getenv("PLANT_FRAMES")
        assumeTrue(!dir.isNullOrBlank())
        val only = System.getenv("LOOK_ONLY")?.split(',')?.map { it.trim() }
        if (only != null && "notify" !in only) return
        val root = File(dir!!, "r19").apply { mkdirs() }
        rule.mainClock.autoAdvance = false
        rule.setContent { key(n) { BambooTheme { NotifyPhone(look, night) } } }
        Nt.NAMES.forEachIndexed { i, name ->
            for (k in listOf(false, true)) {
                look = i
                night = k
                n++
                Snapshot.sendApplyNotifications()
                rule.mainClock.advanceTimeBy(600L)
                shot(File(root, "notify-$name-${if (k) "night" else "day"}.png"))
            }
        }
    }
}
