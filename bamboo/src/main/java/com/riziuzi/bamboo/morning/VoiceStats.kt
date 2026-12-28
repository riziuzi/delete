package com.riziuzi.bamboo.morning

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.sqrt

/** The points of one reading, each 0..1, and all together 0..100. */
data class VoicePoints(
    /** How loud: from a whisper to a voice that fills the room. */
    val loud: Float,
    /** Do the sentences stay strong until the last word? */
    val steady: Float,
    /** Is it read in one breath, without long stops inside a sentence? */
    val flow: Float,
    /** Neither hurried nor very slow. */
    val pace: Float,
    /** Does the voice go down at the end? When it goes up, a sentence sounds like a question. */
    val ends: Float,
    val total: Float,
    /** About how loud it was where the phone is, in decibels. */
    val db: Float,
    val wordsPerMinute: Int,
)

/**
 * Listens to 20 milliseconds at a time and knows three things about each: how loud, how high, and whether somebody
 * speaks. It does not understand words. Loudness, speed and the melody at the end of a sentence are what listeners use to
 * judge how sure somebody sounds, so the points come from exactly these.
 */
class VoiceStats {
    private class Phrase(val db: ArrayList<Float> = ArrayList(), val pitch: ArrayList<Float> = ArrayList())

    private val phrases = ArrayList<Phrase>()
    private var now: Phrase? = null
    private val start = ArrayList<Float>()
    private var quiet = 0
    private var loudRun = 0
    private var gaps = 0
    private var gapFrames = 0
    private var spokenFrames = 0

    /** The sound of the room with the music in it, in decibels. */
    var floor = 200f
        private set
    var speaking = false
        private set
    /** Whether the frames count: only while a line stands on the screen. */
    var counting = false
    val spokenMs get() = spokenFrames * 20L

    /** [db]: the loudness of this frame. [pitch]: how high the voice is in hertz, or 0. */
    fun add(db: Float, pitch: Float) {
        if (!counting) {
            // before the first line: this is what the room sounds like
            start += db
            if (start.size > 60) start.removeAt(0)
            floor = start.sorted()[(start.size * 8) / 10]
            speaking = false
            return
        }
        if (floor == 200f) floor = db
        floor = if (db < floor) floor + (db - floor) * .06f else if (!speaking) floor + (db - floor) * .008f else floor
        val on = db > floor + (if (speaking) 6f else 9f)
        loudRun = if (on) loudRun + 1 else 0
        if (on) {
            if (!speaking && loudRun < 3) return
            speaking = true
            if (quiet in 45..400 && now != null) { gaps++; gapFrames += quiet }
            quiet = 0
            spokenFrames++
            val p = now ?: Phrase().also { now = it }
            p.db += db
            p.pitch += pitch
        } else {
            quiet++
            // a short stop between two words still belongs to the speaking
            if (quiet > 12) speaking = false else if (speaking) spokenFrames++
        }
    }

    /** The line on the screen is done. */
    fun endLine() {
        now?.let { if (it.db.size >= 20) phrases += it }
        now = null
        quiet = 0
    }

    fun points(words: Int): VoicePoints? {
        endLine()
        val all = phrases.flatMap { it.db }
        if (all.size < 100) return null
        val db = all.sorted()[all.size * 6 / 10]
        val loud = ramp(db, 50f, 72f)
        // compare the last quarter of each sentence with its first half
        val drop = phrases.map { p -> p.db.takeLast(p.db.size / 4 + 1).average() - p.db.take(p.db.size / 2 + 1).average() }.average().toFloat()
        val steady = ramp(drop, -11f, -3.5f)
        val flow = 1f - ramp(gapFrames * 20f / phrases.size, 350f, 2600f)
        val wpm = (words * 60_000L / (all.size * 20L + gapFrames * 20L).coerceAtLeast(1)).toInt()
        val pace = ramp(wpm.toFloat(), 55f, 105f) * ramp(wpm.toFloat(), 290f, 205f)
        val rises = phrases.mapNotNull { rise(it.pitch) }
        val ends = if (rises.isEmpty()) .6f else rises.map { ramp(it, 4f, -.5f) }.average().toFloat()
        val total = 100 * (.36f * loud + .2f * steady + .16f * flow + .1f * pace + .18f * ends)
        return VoicePoints(loud, steady, flow, pace, ends, total, db, wpm)
    }

    /** By how many half tones the end of a sentence is higher than its middle. */
    private fun rise(p: List<Float>): Float? {
        val v = p.filter { it > 0 }
        if (v.size < 14) return null
        val mid = v.sorted()[v.size / 2]
        val end = v.takeLast(maxOf(4, v.size / 7)).sorted().let { it[it.size / 2] }
        val r = 12 * ln(end / mid) / ln(2f)
        return if (abs(r) > 11) null else r
    }

    private fun ramp(v: Float, from: Float, to: Float) = ((v - from) / (to - from)).coerceIn(0f, 1f)

    companion object {
        const val RATE = 16_000
        const val FRAME = RATE / 50

        /**
         * About how loud a frame is at the phone, in decibels. Android asks every phone to give the value 2500 for a tone
         * of 90 decibels when the sound is recorded for speech recognition, so this is close to the same on all phones.
         */
        fun db(s: ShortArray, n: Int): Float {
            var q = 0.0
            for (i in 0 until n) q += s[i].toDouble() * s[i]
            return (90 + 20 * log10(sqrt(q / n.coerceAtLeast(1)).coerceAtLeast(1.0) / 2500)).toFloat()
        }

        /** How high the voice is, in hertz, or 0 when there is no clear tone. [s] holds two frames. */
        fun pitch(s: ShortArray): Float {
            val n = s.size
            val lo = RATE / 400
            val hi = RATE / 75
            var e0 = 0.0
            for (i in 0 until n - hi) e0 += s[i].toDouble() * s[i]
            if (e0 < 1e5) return 0f
            var best = 0.0
            var at = 0
            val r = DoubleArray(hi + 1)
            for (lag in lo..hi) {
                var c = 0.0
                var e = 0.0
                var i = 0
                while (i < n - hi) {
                    c += s[i].toDouble() * s[i + lag]
                    e += s[i + lag].toDouble() * s[i + lag]
                    i += 2
                }
                r[lag] = 2 * c / sqrt(e0 * 2 * e.coerceAtLeast(1.0))
                if (r[lag] > best) { best = r[lag]; at = lag }
            }
            if (best < .5) return 0f
            // the first strong peak, not one that is two or three times as long
            for (lag in lo + 1 until at) if (r[lag] > best * .88 && r[lag] >= r[lag - 1] && r[lag] >= r[lag + 1]) return RATE.toFloat() / lag
            return RATE.toFloat() / at
        }
    }
}
