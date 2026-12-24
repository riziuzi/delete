package com.riziuzi.bamboo.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import com.riziuzi.bamboo.ui.lanterns.skyAt
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Round 15 (your note on Schedule look 7): the background of every section but the home. Paper is the default, as it
 * has always been; Woven, after Anni Albers's weavings, is the choice in Settings › Background. Choosing Woven also
 * makes logo 2 ("Drawn on 24 squares") the app's icon, and going back to Paper brings logo 1 back ([AppIcon]).
 */
object Backdrop {
    enum class Kind { PAPER, WOVEN }

    var kind by mutableStateOf(Kind.PAPER)
        internal set

    /** For films of the screens: the minute the weave and the windows are drawn at, in place of the clock. */
    internal var fixedMinute by mutableStateOf<Float?>(null)

    val woven: Boolean get() = kind == Kind.WOVEN

    /**
     * Design rounds only (round 19's grounds for Schedule and Today): a page drawn in place of paper, and the card
     * that closed stops sit on. Null in the app.
     */
    internal var trial by mutableStateOf<Trial?>(null)

    internal class Trial(val card: Color?, val cardNight: Color?, val draw: DrawScope.(night: Boolean) -> Unit)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE)

    /** Before an activity's first frame: the saved background, so nothing flashes. */
    fun start(ctx: Context) {
        kind = runCatching { Kind.valueOf(prefs(ctx).getString("backdrop", null) ?: "") }.getOrDefault(Kind.PAPER)
    }

    fun set(ctx: Context, k: Kind) {
        prefs(ctx).edit().putString("backdrop", k.name).apply()
        kind = k
    }

    fun minute(): Float = fixedMinute ?: AppLook.nowMinute()
}

/**
 * The launcher icon follows the background: logo 2 with Woven, logo 1 with Paper. Each is an activity-alias of
 * [MainActivity] with its own icon; only one is on at a time. Switched when Bamboo goes to the background
 * ([MainActivity.onStop]), so the screen you are on never closes under you.
 */
object AppIcon {
    const val PAPER = "com.riziuzi.bamboo.LauncherPaper"
    const val WOVEN = "com.riziuzi.bamboo.LauncherWoven"

    /** Turns on the icon that goes with [woven] and off the other. False when it already matched. */
    fun match(ctx: Context, woven: Boolean): Boolean {
        val pm = ctx.packageManager
        val on = ComponentName(ctx.packageName, if (woven) WOVEN else PAPER)
        val off = ComponentName(ctx.packageName, if (woven) PAPER else WOVEN)
        if (isOn(pm, on, byDefault = !woven) && !isOn(pm, off, byDefault = woven)) return false
        return runCatching {
            pm.setComponentEnabledSetting(on, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            pm.setComponentEnabledSetting(off, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
            true
        }.getOrDefault(false)
    }

    /** Which icon is on now (true: logo 2). */
    fun isWoven(ctx: Context): Boolean = isOn(ctx.packageManager, ComponentName(ctx.packageName, WOVEN), byDefault = false)

    private fun isOn(pm: PackageManager, c: ComponentName, byDefault: Boolean) = when (runCatching { pm.getComponentEnabledSetting(c) }.getOrNull()) {
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
        PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
        else -> byDefault
    }
}

/** The page of a section: plain paper ([plain]), or the weave when Woven is chosen. */
fun Modifier.backdrop(plain: Color? = null): Modifier = composed {
    Backdrop.trial?.let { t ->
        val night = AppLook.night
        return@composed drawBehind { t.draw(this, night) }
    }
    if (!Backdrop.woven) return@composed background(plain ?: Bamboo.Paper)
    val minute by produceState(Backdrop.minute(), Backdrop.fixedMinute) {
        value = Backdrop.minute()
        while (Backdrop.fixedMinute == null) {
            delay(5 * 60_000L)
            value = Backdrop.minute()
        }
    }
    val night = AppLook.night
    // Drawn once into a picture (again only when the size, the look or the quarter hour changes), not every frame.
    val build: CacheDrawScope.() -> DrawResult = remember(minute.toInt() / 15, night) {
        {
            val bmp = ImageBitmap(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
            CanvasDrawScope().draw(this, layoutDirection, androidx.compose.ui.graphics.Canvas(bmp), size) { weave(minute, night) }
            onDrawBehind { drawImage(bmp) }
        }
    }
    background(if (night) Color.Black else PAPER_DAY).drawWithCache(build)
}

private val PAPER_DAY = Color(0xFFF4F7F2)
private val NIGHT_GROUND = Color(0xFF0E1614)

private fun mix(a: Color, b: Color, t: Float) = lerp(a, b, t.coerceIn(0f, 1f))
private fun Color.darker(k: Float) = Color(red * (1 - k), green * (1 - k), blue * (1 - k), alpha)

/** Where [minute] sits on a page woven from 6 am at the top to midnight at the foot (after midnight: the foot). */
internal fun weaveY(minute: Float, height: Float): Float {
    val m = if (minute < 360f) minute + 1440f else minute
    return ((m - 360f) / 1080f).coerceIn(0f, 1f) * height
}

/**
 * Anni Albers's weaving (Six Prayers, 1966): weft threads dyed in the home's sky hour by hour, 6 am at the top to
 * midnight at the foot, the undyed warp coming over them every other place. The hour you are in ([minute], or [nowY]
 * on the page) is woven brighter.
 */
internal fun DrawScope.weave(minute: Float, night: Boolean, nowY: Float = weaveY(minute, size.height)) {
    val th = 5.dp.toPx()
    val step = 8.dp.toPx()
    val warpW = 2.6.dp.toPx()
    val warp = if (night) Color(0xFF3A403D) else Color(0xFFF4EEE2)
    val ground = if (night) NIGHT_GROUND else PAPER_DAY
    val rnd = java.util.Random(4)
    var y = 0f
    var row = 0
    val near = 44.dp.toPx()
    while (y < size.height) {
        val dye = skyAt(360f + (y / size.height) * 1080f).first
        // The hour you are in glows: full dye at now, fading out over [near] either side (no hard edge to read as a row).
        val glow = (1f - abs(y + th / 2 - nowY) / near).coerceIn(0f, 1f)
        // Round 16 (your note: the weave made Schedule and Today look noisy): every thread much paler, closer to the
        // ground, and the hour you are in only half dyed.
        var c = mix(mix(dye, ground, WEAVE_PALE), dye, 0.45f * glow * glow * (3 - 2 * glow))
        c = if (rnd.nextBoolean()) mix(c, Color.White, rnd.nextFloat() * 0.035f) else c.darker(rnd.nextFloat() * 0.03f)
        drawRect(c, Offset(0f, y), androidx.compose.ui.geometry.Size(size.width, th))
        // The thread's round: a light line along its top, a shade under it.
        drawLine(Color.White.copy(alpha = 0.07f), Offset(0f, y + th * 0.3f), Offset(size.width, y + th * 0.3f), 1f)
        drawLine(Color.Black.copy(alpha = 0.045f), Offset(0f, y + th - 0.5f), Offset(size.width, y + th - 0.5f), 1f)
        // The undyed warp over the weft, every other place, shifting each row.
        val from = if (row % 2 == 0) 0f else step / 2
        drawLine(
            warp.copy(alpha = 0.34f), Offset(from, y + th / 2), Offset(size.width + step, y + th / 2), th + 1f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(warpW, step - warpW)),
        )
        y += th
        row++
    }
    grain(0.06f)
}

/** How far each weft thread is mixed toward the ground (round 15: 0.4; round 16: paler, so the page stays quiet). */
internal const val WEAVE_PALE = 0.74f

/**
 * Round 16 (your note: make the main things in Schedule and Today stronger over the weave). A block's fill: on Paper as
 * before (its colour at [alpha] over paper); on Woven its colour twice as strong over a solid card, so it stands out.
 */
fun blockFill(tone: Color, alpha: Float): Color =
    if (Backdrop.woven) tone.copy(alpha = (alpha * 2f).coerceAtMost(1f)).compositeOver(Bamboo.Card) else tone.copy(alpha = alpha).compositeOver(Bamboo.Paper)

/** Behind a thing drawn only as an outline or text (a planned block, a closed stop): nothing on Paper, a card on Woven. */
fun restFill(): Color = Backdrop.trial?.let { t -> (if (AppLook.night) t.cardNight else t.card) } ?: if (Backdrop.woven) Bamboo.Card.copy(alpha = 0.9f) else Color.Transparent

// ------------------------------------------------------------------ texture, shared with the empty Schedule

private val noise: ImageBitmap by lazy {
    val n = 192
    val r = java.util.Random(3)
    val px = IntArray(n * n) { val v = 70 + r.nextInt(116); android.graphics.Color.argb(255, v, v, v) }
    android.graphics.Bitmap.createBitmap(px, n, n, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** Film grain over everything drawn so far. */
internal fun DrawScope.grain(alpha: Float) =
    drawRect(ShaderBrush(ImageShader(noise, TileMode.Repeated, TileMode.Repeated)), alpha = alpha, blendMode = BlendMode.Overlay)

/** Paper fibres: short soft curls scattered over the page. */
internal fun DrawScope.fibres(color: Color, n: Int, seed: Int, maxA: Float = 0.12f) {
    val r = java.util.Random(seed.toLong())
    repeat(n) {
        val x = r.nextFloat() * size.width
        val y = r.nextFloat() * size.height
        val len = (6 + r.nextFloat() * 22).dp.toPx()
        val a = r.nextFloat() * 2f * PI.toFloat()
        val p = Path().apply {
            moveTo(x, y)
            quadraticTo(x + cos(a + 0.6f) * len * 0.5f, y + sin(a + 0.6f) * len * 0.5f, x + cos(a) * len, y + sin(a) * len)
        }
        drawPath(p, color.copy(alpha = 0.03f + r.nextFloat() * maxA), style = Stroke(0.5.dp.toPx() + r.nextFloat() * 0.6.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** A small swatch of the weave, for the Background row in Settings. */
@Composable
internal fun WovenSwatch(modifier: Modifier, night: Boolean = AppLook.night) {
    Canvas(modifier) { weave(1020f, night, nowY = size.height * 0.55f) }
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 360, heightDp = 640)
@Composable
private fun BackdropWovenPreview() {
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) { weave(750f, night = false) }
        Row(Modifier.padding(16.dp).clip(RoundedCornerShape(16.dp)).background(Color.White).padding(16.dp)) {
            Text("A card on the weave", color = Color(0xFF1E2B26))
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 80, heightDp = 80)
@Composable
private fun WovenSwatchPreview() {
    WovenSwatch(Modifier.size(80.dp), night = false)
}
