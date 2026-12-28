package com.riziuzi.bamboo.morning

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import com.riziuzi.bamboo.sleep.AlarmSounds
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/** One recording in the soft music: from [a] to [b] of the whole time, and how strong ([v]). */
data class Layer(val id: String, val a: Double, val b: Double, val v: Double)

/** Four ways to wake up. The recordings take over from each other while the whole slowly gets louder (js/soft.js). */
enum class SoftSet(val label: String, val lay: List<Layer>) {
    MINE("Water, birds and river", listOf(Layer("far", .0, .38, .55), Layer("birds", .35, .73, .7), Layer("sea", .5, 1.0, .7), Layer("river", .7, 1.0, 1.0))),
    RIVER("River and birds", listOf(Layer("far", .0, .38, .55), Layer("birds", .35, .73, .7), Layer("river", .7, 1.0, 1.0))),
    OCEAN("The sea", listOf(Layer("sea", .0, 1.0, 1.0))),
    DAWN("Birds at dawn", listOf(Layer("night", .0, .33, .6), Layer("birds", .3, .65, .85), Layer("forest", .62, 1.0, 1.0)));

    companion object { fun of(s: String) = entries.firstOrNull { it.name == s } ?: MINE }
}

/** How loud everything is at the part [p] of the music (0 the first second, 1 the alarm). Pure, in steps that feel equal. */
object SoftLevel {
    private const val LOW = -30.0

    fun part(l: Layer, p: Double, w: Double = .05): Double =
        (if (l.a <= 0) (p / .015).coerceIn(0.0, 1.0) else ((p - l.a) / w).coerceIn(0.0, 1.0)) * (if (l.b >= 1) 1.0 else ((l.b - p) / w).coerceIn(0.0, 1.0))

    /** From very quiet to its full loudness. [step]: 1 to 8, found by the ears. [calmer]: how often "Not yet" was touched. */
    fun all(set: List<Layer>, p: Double, step: Int, calmer: Int): Double {
        val n = max(1.0, set.sumOf { part(it, p) })
        return 10.0.pow((LOW * (1 - p.coerceIn(0.0, 1.0)) - (8 - step.coerceIn(1, 8)) * 2.2 - calmer * 3) / 20) / sqrt(n)
    }
}

/**
 * Plays the soft music before the alarm. The recordings lie in the private part of the app; without them (a build from the
 * public code) the alarm's own birds and its own water play the same way. It plays on the alarm's loudness, like the alarm.
 */
class SoftMusic(private val ctx: Context, private val set: SoftSet, @Volatile var step: Int) {
    private val main = Handler(Looper.getMainLooper())
    private val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private val own = runCatching { ctx.assets.list("soft").orEmpty().toSet() }.getOrDefault(emptySet())
    private val lay = if (set.lay.all { "${it.id}.ogg" in own }) set.lay else listOf(Layer("bed", .0, 1.0, .8), Layer("bird", .3, 1.0, .9))
    private val on = HashMap<Layer, MediaPlayer>()

    /** Where the music is, 0..1. Asked four times a second. */
    private var where: () -> Double = { 0.0 }
    private var gain = 0.0
    private var goal = 1.0
    private var rate = 1.0
    private var last = 0L

    /** How many times "Not yet" made it softer (four at the most). */
    var calmer = 0
        private set
    var playing = false
        private set

    fun start(where: () -> Double) {
        this.where = where
        goal = 1.0; rate = 1 / 1.2
        if (playing) return
        playing = true
        gain = 0.0
        last = SystemClock.elapsedRealtime()
        tick.run()
    }

    /** A phone call is going on: the music waits for its end. */
    @Volatile var call = false

    fun softer(): Int {
        if (calmer < 4) calmer++
        return calmer
    }

    /** Fades away in [ms]. */
    fun stop(ms: Long = 1_500) {
        if (!playing) return
        goal = 0.0
        rate = 1000.0 / ms.coerceAtLeast(1)
        if (ms <= 0) release()
    }

    fun release() {
        playing = false
        main.removeCallbacksAndMessages(null)
        on.values.forEach(::drop)
        on.clear()
    }

    private val tick: Runnable = object : Runnable {
        override fun run() {
            if (!playing) return
            val now = SystemClock.elapsedRealtime()
            val dt = (now - last) / 1000.0
            last = now
            gain = if (gain < goal) minOf(goal, gain + dt * rate) else maxOf(goal, gain - dt * rate)
            if (goal == 0.0 && gain <= 0.0) { release(); return }
            val p = where().coerceIn(0.0, 1.0)
            val v = if (call) 0.0 else SoftLevel.all(lay, p, step, calmer) * gain
            lay.forEach { l ->
                val w = SoftLevel.part(l, p)
                if (w <= 0) { on.remove(l)?.let(::drop); return@forEach }
                val m = on[l] ?: open(l)?.also { on[l] = it } ?: return@forEach
                val q = (w * l.v * v).coerceIn(0.0, 1.0).toFloat()
                runCatching { m.setVolume(q, q) }
            }
            main.postDelayed(this, 120)
        }
    }

    private fun open(l: Layer): MediaPlayer? = runCatching {
        MediaPlayer().apply {
            setAudioAttributes(attrs)
            setWakeMode(ctx.applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
            if ("${l.id}.ogg" in own) ctx.assets.openFd("soft/${l.id}.ogg").use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            else {
                val c = AlarmSounds.forMorning(ctx)
                ctx.resources.openRawResourceFd(if (l.id == "bird") c.bird.res else c.bed.res).use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            }
            isLooping = true
            setVolume(0f, 0f)
            prepare()
            start()
        }
    }.getOrNull()

    private fun drop(m: MediaPlayer) {
        runCatching { m.stop() }
        m.release()
    }

    companion object {
        /** The music of the reading: always the same soft loudness, fading in and out by itself. */
        fun tune(ctx: Context, file: String): MediaPlayer? = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                ctx.assets.openFd("soft/$file").use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                isLooping = true
                setVolume(0f, 0f)
                prepare()
                start()
            }
        }.getOrNull()
    }
}

/** A short listen in Settings and on "Your mornings": the last part of the music, at the volume that is set. */
object SoftTaste {
    private const val MS = 12_000L
    private var on: SoftMusic? = null

    fun play(ctx: Context, set: SoftSet, step: Int) {
        stop()
        val from = SystemClock.elapsedRealtime()
        val m = SoftMusic(ctx.applicationContext, set, step)
        on = m
        m.start { .7 + .3 * (SystemClock.elapsedRealtime() - from) / MS }
        Handler(Looper.getMainLooper()).postDelayed({ if (on === m) stop() }, MS)
    }

    fun stop() { on?.stop(900); on = null }
}
