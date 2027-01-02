package com.riziuzi.bamboo.web

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.SystemClock
import com.riziuzi.bamboo.voice.VoiceLog
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * The small sounds of the screens (one packed file, made by web/sfx.py; a build without it is silent). The screens ask for one by its name; the phone
 * plays it, because it answers at once and knows the silent switch. Nothing sounds on silent, in Do not disturb, or
 * with "Sounds of the app" off in Settings. They follow the media volume, never the one of the ringtone. The island mixes its own sounds (godsound.js) and asks here whether it may.
 */
internal class Sfx(ctx: Context) {
    private val app = ctx.applicationContext
    private val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    private val pool = SoundPool.Builder().setMaxStreams(8).setAudioAttributes(attrs).build()
    private val ids = ConcurrentHashMap<String, Int>()
    private val ready = ConcurrentHashMap.newKeySet<Int>()

    /** Asked for while the file was still loading: played when it is there, unless that took too long to matter. */
    private val waiting = ConcurrentHashMap<Int, Ask>()
    @Volatile private var quietAt = 0L
    @Volatile private var quiet = false

    private class Ask(val v: Float, val r: Float, val at: Long)

    /** Where each sound begins in the packed file, and how long it is. Above the start of the thread, which reads it. */
    private val places: JSONObject by lazy {
        runCatching { JSONObject(app.assets.open("web/sfx/pack.json").bufferedReader().use { it.readText() }) }.getOrDefault(JSONObject())
    }

    init {
        pool.setOnLoadCompleteListener { p, id, status ->
            if (status != 0) return@setOnLoadCompleteListener
            ready += id
            waiting.remove(id)?.let { if (SystemClock.uptimeMillis() - it.at < 220) p.play(id, it.v, it.v, 1, 0, it.r) }
        }
        Thread({ runCatching { FIRST.forEach(::load) } }, "sfx").start()
    }

    private fun file(k: String): AssetFileDescriptor? {
        val at = places.optJSONArray(k) ?: return null
        val pack = runCatching { app.assets.openFd("web/sfx/pack.ogg") }.getOrNull() ?: return null
        return AssetFileDescriptor(pack.parcelFileDescriptor, pack.startOffset + at.getLong(0), at.getLong(1))
    }

    private fun load(k: String): Int = ids[k] ?: synchronized(ids) {
        ids[k] ?: (file(k)?.use { pool.load(it, 1) } ?: 0).also { ids[k] = it }
    }

    /** Plays [k] at [volume] (1 is its own level) and [rate] (also how high it sounds). */
    fun play(k: String, volume: Float, rate: Float) {
        if (hushed()) return
        val v = volume.coerceIn(0f, 1f)
        val r = rate.coerceIn(0.5f, 2f)
        val id = load(k)
        if (id == 0) return
        if (id in ready) pool.play(id, v, v, 1, 0, r) else waiting[id] = Ask(v, r, SystemClock.uptimeMillis())
    }

    /** The silent switch, Do not disturb (unless only the running block switched it on) and the student's own switch (asked at most once a second). */
    fun hushed(): Boolean {
        val t = SystemClock.uptimeMillis()
        if (t - quietAt > 1_000L) {
            quiet = !Choices.on(app, "sfx") || runCatching {
                app.getSystemService(AudioManager::class.java).ringerMode != AudioManager.RINGER_MODE_NORMAL ||
                    com.riziuzi.bamboo.phone.Quiet.silent(app)
            }.getOrDefault(true)
            quietAt = t
        }
        return quiet
    }

    /** The switch in Settings was moved: hear it at once. */
    fun asked() { quietAt = 0L }

    fun release() = pool.release()

    private companion object {
        /** Needed within the first seconds; the others load when they are first asked for. */
        val FIRST = listOf("tap", "tick", "open", "close", "page", "menu", "pull", "snap", "lift", "drop", "on", "off", "no", "yes", "bubble", "v_pan")
    }
}
