package com.riziuzi.bamboo.sleep

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import com.riziuzi.bamboo.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate

/**
 * The wake-up's sounds (round 6): real recordings, all CC0 from Freesound. Three layers play together: birds that
 * grow louder, a grove of bamboos that grows by one every 30 seconds, and a quiet sound under them. You pick one
 * of each in Settings (★); the ones listed are the ones you chose to keep.
 */
object AlarmSounds {
    /** A looping recording: birds, or the sound under the alarm. */
    data class Loop(val key: String, val name: String, val res: Int)

    /**
     * One kind of bamboo for the grove: its one-shots (played in turn), how high it sounds, and how far apart each
     * bamboo knocks (× the grove's own rhythm).
     */
    data class Kind(val key: String, val name: String, val shots: List<Int>, val rate: Float = 1f, val gap: Float = 1f)

    val birds = listOf(
        Loop("woodpigeon", "Wood pigeon and birds", R.raw.alarm_bird_woodpigeon),
        Loop("magpie_morning", "Magpie and morning birds", R.raw.alarm_bird_magpie_morning),
        Loop("garden", "Birds chirping, garden morning", R.raw.alarm_bird_garden),
        Loop("calm_spring", "Calm birds in the morning", R.raw.alarm_bird_calm_spring),
        Loop("goa", "Morning birds, calm", R.raw.alarm_bird_goa),
        Loop("north_india", "Bulbul, koel, crow, nightingale", R.raw.alarm_bird_north_india),
        Loop("koel", "Koel singing", R.raw.alarm_bird_koel),
        Loop("magpie_robin", "Magpie-robin in a rainforest", R.raw.alarm_bird_magpie_robin),
        Loop("dawn_chorus", "The dawn chorus, woodland", R.raw.alarm_bird_dawn_chorus),
        Loop("scotland", "Forest dawn chorus, Scotland", R.raw.alarm_bird_scotland),
        Loop("forest_wakes", "When the forest wakes, spring", R.raw.alarm_bird_forest_wakes),
    )

    val bamboos = listOf(
        Kind("chime_short", "Real bamboo chimes (short)", listOf(R.raw.alarm_chime_short_a, R.raw.alarm_chime_short_b), gap = 1.3f),
        Kind("knocker", "Bamboo knocker", listOf(R.raw.bamboo_knock)),
        Kind("chime_breeze", "Real bamboo chimes in the breeze", listOf(R.raw.alarm_chime_breeze_a, R.raw.alarm_chime_breeze_b), gap = 1.4f),
        Kind("chime_round", "Round bamboo chime", listOf(R.raw.alarm_chime_round_a, R.raw.alarm_chime_round_b), gap = 1.4f),
        Kind("chime_nordic", "Bamboo chimes, nordic forest", listOf(R.raw.alarm_chime_nordic_a, R.raw.alarm_chime_nordic_b), gap = 1.4f),
        Kind("chime_gentle", "Bamboo chimes, gentle", listOf(R.raw.alarm_chime_gentle_a, R.raw.alarm_chime_gentle_b), gap = 1.5f),
        Kind("chime_sleep", "Bamboo chimes for sleep", listOf(R.raw.alarm_chime_sleep_a, R.raw.alarm_chime_sleep_b), gap = 1.6f),
    )

    val beds = listOf(
        Loop("bamboo_birds", "Bamboo in the wind, with birds", R.raw.alarm_bed_bamboo_birds),
        Loop("stream_birdsong", "Forest stream with birdsong", R.raw.alarm_bed_stream_birdsong),
        Loop("quiet_stream", "Birds near a quiet stream", R.raw.alarm_bed_quiet_stream),
        Loop("mountain_stream", "Mountain stream, spring", R.raw.alarm_bed_mountain_stream),
        Loop("woodland_stream", "Woodland stream, fallen leaves", R.raw.alarm_bed_woodland_stream),
        Loop("woods_leaves", "Woods, birds, rustling leaves", R.raw.alarm_bed_woods_leaves),
    )

    /** The three layers of one morning. */
    data class Choice(val bird: Loop, val bamboo: Kind, val bed: Loop)

    /** What is starred (★) in Settings, and whether a different one of each plays every morning. */
    data class State(val bird: String, val bamboo: String, val bed: String, val everyMorning: Boolean = false)

    /** Round 7: the sound under the alarm is "Woods, birds, rustling leaves" by default. */
    val DEFAULT = State(bird = "woodpigeon", bamboo = "chime_short", bed = "woods_leaves")

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("alarmsounds", Context.MODE_PRIVATE)
    private val flow = MutableStateFlow<State?>(null)

    fun state(ctx: Context): StateFlow<State?> {
        if (flow.value == null) flow.value = read(ctx)
        return flow
    }

    fun now(ctx: Context): State = flow.value ?: read(ctx).also { flow.value = it }

    private fun read(ctx: Context): State {
        val p = prefs(ctx)
        // Round 7: the old default under-sound was saved along with any other ★, so move it to the new default once.
        if (!p.getBoolean("bed7", false)) {
            val e = p.edit().putBoolean("bed7", true)
            if (p.getString("bed", null) == "bamboo_birds") e.putString("bed", DEFAULT.bed)
            e.apply()
        }
        return State(
            bird = p.getString("bird", null)?.takeIf { k -> birds.any { it.key == k } } ?: DEFAULT.bird,
            bamboo = p.getString("bamboo", null)?.takeIf { k -> bamboos.any { it.key == k } } ?: DEFAULT.bamboo,
            bed = p.getString("bed", null)?.takeIf { k -> beds.any { it.key == k } } ?: DEFAULT.bed,
            everyMorning = p.getBoolean("everyMorning", false),
        )
    }

    fun set(ctx: Context, change: (State) -> State) {
        val s = change(now(ctx))
        prefs(ctx).edit().putString("bird", s.bird).putString("bamboo", s.bamboo).putString("bed", s.bed)
            .putBoolean("everyMorning", s.everyMorning).apply()
        flow.value = s
    }

    /** The chosen sounds, also for the place that is readable before the first PIN ([LockedWake]). */
    internal fun copy(from: Context, to: Context) {
        val s = now(from)
        prefs(to).edit().putBoolean("bed7", true).putString("bird", s.bird).putString("bamboo", s.bamboo).putString("bed", s.bed).putBoolean("everyMorning", s.everyMorning).apply()
    }

    /** This morning's three: the starred ones, or (every morning different) the next of each list by the date. */
    fun forMorning(ctx: Context, day: LocalDate = LocalDate.now()): Choice {
        val s = now(ctx)
        fun <T> starred(list: List<T>, key: String, keyOf: (T) -> String): T {
            val at = list.indexOfFirst { keyOf(it) == key }.coerceAtLeast(0)
            return if (!s.everyMorning) list[at] else list[((at + day.toEpochDay()) % list.size).toInt()]
        }
        return Choice(starred(birds, s.bird) { it.key }, starred(bamboos, s.bamboo) { it.key }, starred(beds, s.bed) { it.key })
    }

    fun bird(key: String) = birds.firstOrNull { it.key == key } ?: birds[0]
    fun bamboo(key: String) = bamboos.firstOrNull { it.key == key } ?: bamboos[0]
    fun bed(key: String) = beds.firstOrNull { it.key == key } ?: beds[0]
}

/**
 * Listening to one sound in Settings (▶): a loop plays for a few seconds, a bamboo knocks a few times at different
 * pitches. Only one plays at a time; [playing] is its key, or null.
 */
object AlarmPreview {
    private const val LOOP_MS = 9_000L
    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private val main = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var pool: SoundPool? = null
    private val _playing = MutableStateFlow<String?>(null)
    val playing: StateFlow<String?> = _playing

    fun loop(ctx: Context, loop: AlarmSounds.Loop) {
        if (_playing.value == loop.key) return stop()
        stop()
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(attrs)
                val fd = ctx.resources.openRawResourceFd(loop.res)
                setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                fd.close()
                isLooping = true
                setVolume(0.9f, 0.9f)
                prepare()
                start()
            }
        }.getOrNull() ?: return
        _playing.value = loop.key
        main.postDelayed({ stop() }, LOOP_MS)
    }

    fun bamboo(ctx: Context, kind: AlarmSounds.Kind) {
        if (_playing.value == kind.key) return stop()
        stop()
        val p = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(attrs).build()
        pool = p
        _playing.value = kind.key
        val ids = kind.shots.map { p.load(ctx.applicationContext, it, 1) }
        // Three bamboos of the grove: their pitches and sides, a little apart.
        val hits = listOf(Triple(1.00f, 0.0f, 0L), Triple(0.84f, -0.6f, 1_300L), Triple(1.19f, 0.6f, 2_400L), Triple(1.0f, -0.2f, 3_800L))
        var loaded = 0
        p.setOnLoadCompleteListener { _, _, _ ->
            if (++loaded < ids.size) return@setOnLoadCompleteListener
            hits.forEachIndexed { n, (r, pan, at) ->
                val delay = (at * kind.gap).toLong()
                main.postDelayed({
                    val id = ids[n % ids.size]
                    p.play(id, 0.9f * (1f - pan.coerceAtLeast(0f)), 0.9f * (1f + pan.coerceAtMost(0f)), 1, 0, (r * kind.rate).coerceIn(0.5f, 2f))
                }, delay)
            }
            main.postDelayed({ stop() }, (3_800L * kind.gap).toLong() + 3_000L)
        }
    }

    fun stop() {
        main.removeCallbacksAndMessages(null)
        player?.run { runCatching { stop() }; release() }
        player = null
        pool?.release()
        pool = null
        _playing.value = null
    }
}
