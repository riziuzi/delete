package com.riziuzi.bamboo.voice

/** Speech languages the shared voice code understands. Bamboo asks in English and accepts Hindi words too. */
enum class VoiceLang { MIX, HINDI, ENGLISH }

/** Voice settings. Bamboo always allows the phone's own recogniser as the last fallback, so a check-in never fails for lack of an engine. */
object VoicePrefs {
    @Volatile var googleVoice: Boolean = true
}
