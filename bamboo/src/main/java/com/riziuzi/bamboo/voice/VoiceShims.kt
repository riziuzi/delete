package com.riziuzi.bamboo.voice

/** Speech languages the shared voice code understands. Bamboo asks in English and accepts Hindi words too. */
enum class VoiceLang { MIX, HINDI, ENGLISH }

/**
 * Voice settings, as in Utho: only the silent on-device engines are used, so the phone's regular recogniser
 * (which opens the mic itself and plays its own beeps) stays off. With no silent engine the check-in offers typing.
 */
object VoicePrefs {
    @Volatile var googleVoice: Boolean = false
}
