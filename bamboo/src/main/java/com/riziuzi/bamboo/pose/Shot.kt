package com.riziuzi.bamboo.pose

import kotlin.math.abs
import kotlin.math.hypot

/**
 * Round 16 (your note: "pick the best picture as per the face of that person… the best face, a bit charming").
 * How good your face is in one camera frame, 0 to 1, read by the on-device face model: both eyes open, a smile,
 * looking at the phone (not turned, tipped or tilted), near enough, still (a moving face blurs) and lit. Closed eyes
 * never win. The whole push-up session is watched, and the best face is the one kept as a real photo.
 */
object Shot {
    /**
     * [smile] and the eyes are the model's chances, 0 to 1 (null: it couldn't tell). [yaw], [pitch] and [roll] are how
     * far the head is turned, tipped and tilted, in degrees. [faceW] and the centre are the face's box in a [w] x [h]
     * frame; [movePx] how far the face moved since the last look; [light] the frame's brightness, 0 to 255.
     */
    fun face(
        smile: Float?, leftEye: Float?, rightEye: Float?,
        yaw: Float, pitch: Float, roll: Float,
        faceW: Float, cx: Float, cy: Float, w: Float, h: Float,
        movePx: Float, light: Int,
    ): Float {
        val eyes = minOf(leftEye ?: 0.5f, rightEye ?: 0.5f)
        val open = ((eyes - 0.3f) / 0.5f).coerceIn(0f, 1f)
        val happy = (smile ?: 0.3f).coerceIn(0f, 1f)
        val facing = (1f - minOf(1f, abs(yaw) / 30f)) * (1f - minOf(1f, abs(pitch) / 25f)) * (1f - minOf(1f, abs(roll) / 25f))
        val frac = if (w > 0f) faceW / w else 0f
        val size = when {
            frac < 0.28f -> frac / 0.28f
            frac <= 0.55f -> 1f
            else -> (1f - (frac - 0.55f) / 0.3f).coerceIn(0f, 1f)
        }
        val centre = 1f - minOf(1f, hypot(cx - w / 2f, cy - 0.42f * h) / (0.5f * w))
        val still = 1f - minOf(1f, movePx / maxOf(faceW, 1f) / 0.15f)
        val score = 0.24f * open + 0.22f * happy + 0.22f * facing + 0.10f * size + 0.06f * centre + 0.08f * still + 0.08f * lit(light)
        return if (eyes < 0.3f) score * 0.4f else score
    }

    /** Light: too dark to see you is 0; a normal room is 1; blown out falls off again. */
    fun lit(light: Int): Float = when {
        light < 25 -> 0f
        light < 60 -> (light - 25) / 35f
        light <= 200 -> 1f
        else -> (1f - (light - 200) / 55f).coerceIn(0f, 1f)
    }
}
