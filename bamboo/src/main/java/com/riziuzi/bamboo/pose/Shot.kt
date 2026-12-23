package com.riziuzi.bamboo.pose

import kotlin.math.abs

/**
 * Round 15 (your note: "take the best photo", not the first frame that shows a face). How good one frame of the
 * morning photo is, 0 to 1: your face in the middle and a little above it, close enough, shoulders level, still
 * (a moving face blurs), the picture sharp, and lit well enough to see you.
 */
object Shot {
    fun score(nose: Pt, lShoulder: Pt?, rShoulder: Pt?, movePx: Float, w: Float, h: Float, sharp: Float, light: Int): Float {
        val center = 1f - minOf(1f, abs(nose.x - w / 2f) / (w * 0.5f))
        val upright = 1f - minOf(1f, abs(nose.y - 0.38f * h) / (0.4f * h))
        val shoulders = if (lShoulder != null && rShoulder != null) Geo.dist(lShoulder, rShoulder) else 0f
        val size = if (shoulders > 0f) (shoulders / w / 0.45f).coerceIn(0f, 1f) else 0.3f
        val level = if (lShoulder != null && rShoulder != null) 1f - minOf(1f, Geo.tilt(lShoulder, rShoulder).toFloat() / 20f) else 0.5f
        val still = 1f - minOf(1f, movePx / maxOf(shoulders, 0.25f * w) / 0.08f)
        val crisp = (sharp / 120f).coerceIn(0f, 1f)
        val lit = when {
            light < 25 -> 0f
            light < 60 -> (light - 25) / 35f
            light <= 200 -> 1f
            else -> (1f - (light - 200) / 55f).coerceIn(0f, 1f)
        }
        return 0.18f * center + 0.10f * upright + 0.12f * size + 0.10f * level + 0.20f * still + 0.20f * crisp + 0.10f * lit
    }

    /** How sharp a small grey picture is: the spread of its edges (the variance of its Laplacian). */
    fun sharpness(gray: IntArray, w: Int, h: Int): Float {
        if (w < 3 || h < 3) return 0f
        var sum = 0.0
        var sq = 0.0
        var n = 0
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            val l = (4 * gray[i] - gray[i - 1] - gray[i + 1] - gray[i - w] - gray[i + w]).toDouble()
            sum += l; sq += l * l; n++
        }
        val mean = sum / n
        return (sq / n - mean * mean).toFloat()
    }

    /** The mean brightness of a grey picture, 0 to 255. */
    fun light(gray: IntArray): Int = if (gray.isEmpty()) 0 else (gray.sumOf { it.toLong() } / gray.size).toInt()
}
