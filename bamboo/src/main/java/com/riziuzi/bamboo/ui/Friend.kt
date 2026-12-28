package com.riziuzi.bamboo.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.web.Choices

/**
 * The seven friends, for the phone's own pages. Each is a strip of [FRAMES] pictures drawn from the same friend as in
 * the screens (1.6 s of it). It is played once, held, played back, and then the friend stands still for a while: a film
 * that ran there and back without a stop looked like shaking. [jumps]: moves so far that two pictures are never mixed.
 */
enum class Pal(@DrawableRes val sheet: Int, val jumps: Boolean = false) {
    PAN_LOOK(R.drawable.f_pan_look), PAN_READ(R.drawable.f_pan_read), PAN_WAVE(R.drawable.f_pan_wave), PAN_CHEER(R.drawable.f_pan_cheer, true),
    PAN_TEA(R.drawable.f_pan_tea), PAN_SHRUG(R.drawable.f_pan_shrug), PAN_THINK(R.drawable.f_pan_think), PAN_LOVE(R.drawable.f_pan_love),
    TOKI_WHISTLE(R.drawable.f_toki_whistle), TOKI_JOYFUL(R.drawable.f_toki_joyful, true), TOKI_STRICT(R.drawable.f_toki_strict), TOKI_PUSH(R.drawable.f_toki_push, true),
    FUKU_SLEEP(R.drawable.f_fuku_sleep), FUKU_TEA(R.drawable.f_fuku_tea), KURO_LIE(R.drawable.f_kuro_lie), KURO_SHOCK(R.drawable.f_kuro_shock),
    KON_LEAD(R.drawable.f_kon_lead), KON_LOOK(R.drawable.f_kon_look), KON_READ(R.drawable.f_kon_read), KON_WAVE(R.drawable.f_kon_wave),
    KON_CHEER(R.drawable.f_kon_cheer, true), KON_TEA(R.drawable.f_kon_tea), KON_SHRUG(R.drawable.f_kon_shrug), KON_THINK(R.drawable.f_kon_think),
    POKO_LOOK(R.drawable.f_poko_look), YUZU_TEA(R.drawable.f_yuzu_tea), TOKI_SLEEP(R.drawable.f_toki_sleep);

    companion object {
        const val FRAMES = 16
        const val COLUMNS = 8
        const val STEP_MS = 100f
    }

    /** How long the end of the film is held, how long the friend rests afterwards, and how long one picture takes. */
    private val pace: Triple<Float, Float, Float> get() = when (this) {
        FUKU_SLEEP, TOKI_SLEEP, KURO_LIE -> Triple(300f, 500f, 190f)
        TOKI_PUSH -> Triple(0f, 0f, STEP_MS)
        PAN_CHEER, KON_CHEER, TOKI_JOYFUL -> Triple(0f, 2_400f, STEP_MS)
        PAN_WAVE, KON_WAVE, TOKI_WHISTLE -> Triple(0f, 2_800f, STEP_MS)
        PAN_TEA, KON_TEA, YUZU_TEA, FUKU_TEA -> Triple(2_200f, 4_200f, 130f)
        else -> Triple(1_600f, 3_000f, 130f)
    }

    /** Which picture is seen after [ms], with the share of the next one behind the comma. */
    fun frameAt(ms: Long): Float {
        val (hold, rest, step) = pace
        val run = (FRAMES - 1) * step
        val t = ms % (run * 2 + hold + rest)
        return when {
            t < run -> t / step
            t < run + hold -> FRAMES - 1f
            t < run * 2 + hold -> (run * 2 + hold - t) / step
            else -> 0f
        }
    }
}

/** A friend, alive in its place. Nothing at all when the friends are switched off in Settings. */
@Composable
fun Friend(pal: Pal, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val drawnOnly = LocalInspectionMode.current
    if (!drawnOnly && !remember { Choices.friends(ctx) }) return
    val sheet = ImageBitmap.imageResource(pal.sheet)
    val side = sheet.width / Pal.COLUMNS
    var ms by remember { mutableLongStateOf(0L) }
    if (!drawnOnly && !Motion.calm) LaunchedEffect(pal) {
        val t0 = withFrameNanos { it }
        while (true) withFrameNanos { ms = (it - t0) / 1_000_000L }
    }
    Canvas(modifier) {
        val at = pal.frameAt(ms)
        val d = size.minDimension.toInt()
        val place = IntOffset(((size.width - d) / 2f).toInt(), (size.height - d).toInt())
        fun draw(i: Int, alpha: Float) = drawImage(
            sheet, IntOffset(i % Pal.COLUMNS * side, i / Pal.COLUMNS * side), IntSize(side, side), place, IntSize(d, d), alpha, filterQuality = FilterQuality.Medium,
        )
        val i = at.toInt()
        // Between two pictures and while it stands still, a slow breath keeps it alive.
        scale(1f, 1f + .007f * kotlin.math.sin(ms / 620f), androidx.compose.ui.geometry.Offset(size.width / 2f, size.height)) {
            draw(i, 1f)
            if (!pal.jumps && at > i && i + 1 < Pal.FRAMES) draw(i + 1, at - i)
        }
    }
}

@Preview
@Composable
private fun FriendPreview() {
    Row { listOf(Pal.PAN_LOOK, Pal.TOKI_WHISTLE, Pal.KURO_LIE).forEach { Friend(it, Modifier.size(110.dp)) } }
}
