@file:Suppress("UNUSED_PARAMETER", "unused")
package android.media

import fake.Phone

class AudioManager {
    private val vol = HashMap<Int, Int>().apply { put(STREAM_ALARM, 10); put(STREAM_MUSIC, 8); put(STREAM_RING, 8) }
    var mode: Int = MODE_NORMAL
    fun getStreamVolume(s: Int) = vol[s] ?: 5
    fun getStreamMaxVolume(s: Int) = 16
    fun setStreamVolume(s: Int, v: Int, f: Int) { vol[s] = v; Phone.log("volume:$s:$v") }
    fun isStreamMute(s: Int) = false
    fun adjustStreamVolume(s: Int, a: Int, f: Int) {}
    fun generateAudioSessionId() = 1
    var ringerMode = 2
    companion object {
        const val STREAM_ALARM = 4; const val STREAM_MUSIC = 3; const val STREAM_RING = 2; const val ADJUST_MUTE = -100; const val ADJUST_UNMUTE = 100
        const val MODE_NORMAL = 0; const val MODE_RINGTONE = 1; const val MODE_IN_CALL = 2; const val MODE_IN_COMMUNICATION = 3; const val RINGER_MODE_SILENT = 0; const val RINGER_MODE_VIBRATE = 1; const val RINGER_MODE_NORMAL = 2
    }
}
class AudioAttributes { class Builder { fun setUsage(i: Int) = this; fun setContentType(i: Int) = this; fun build() = AudioAttributes() }
    companion object { const val USAGE_ALARM = 1; const val USAGE_NOTIFICATION = 5; const val CONTENT_TYPE_MUSIC = 1; const val CONTENT_TYPE_SONIFICATION = 2; const val USAGE_MEDIA = 3 } }
class MediaPlayer {
    var isLooping = false; var isPlaying = false
    fun setAudioAttributes(a: AudioAttributes) {}; fun setWakeMode(c: Any?, m: Int) {}; fun setDataSource(d: Any?, a: Long, b: Long) {}; fun setVolume(a: Float, b: Float) {}
    fun prepare() {}; fun start() { isPlaying = true }; fun stop() { isPlaying = false }; fun release() {}; fun setOnCompletionListener(f: (MediaPlayer) -> Unit) {}
}
class SoundPool { class Builder { fun setMaxStreams(i: Int) = this; fun setAudioAttributes(a: AudioAttributes) = this; fun build() = SoundPool() }; fun load(c: Any?, i: Int, p: Int) = 1; fun play(a: Int, b: Float, c: Float, d: Int, e: Int, f: Float) = 1; fun release() {}; fun setOnLoadCompleteListener(f: (SoundPool, Int, Int) -> Unit) {}; fun autoPause() {} }
