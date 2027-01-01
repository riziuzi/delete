package com.riziuzi.bamboo.voice

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Voice settings (round 3, ☰ › Voice), kept on the phone. English (India) is the default language, so a check-in no
 * longer goes through the Hindi model. The mic sound is real water drops unless changed. "Listen for" feeds
 * [com.riziuzi.bamboo.focus.FocusTiming]. (The check-in interval stays 30 min: the block rules are built on it.)
 */
object VoiceSettings {
    data class State(
        val lang: VoiceLang = VoiceLang.ENGLISH,
        val googleVoice: Boolean = false,
        val hinglishWriting: Boolean = true,
        val soundAlikes: Boolean = true,
        val punctuation: Boolean = true,
        val commands: Boolean = true,
        val earcon: String = Earcons.DEFAULT,
        val listenSec: Int = 10,
    )

    /** Round 7: real recordings only. Water drops, one bird, a soft woodblock, a bamboo flute, a singing bowl. */
    val EARCONS = listOf("water", "bird", "wood", "flute", "bowl", "none")
    val LISTEN = 6..30

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("voice_settings", Context.MODE_PRIVATE)
    private var flow: MutableStateFlow<State>? = null

    fun now(ctx: Context): State = state(ctx).value

    fun state(ctx: Context): StateFlow<State> = synchronized(this) {
        flow ?: MutableStateFlow(read(ctx)).also { flow = it; VoicePrefs.googleVoice = it.value.googleVoice }
    }

    private fun read(ctx: Context): State = prefs(ctx).let { p ->
        State(
            lang = runCatching { VoiceLang.valueOf(p.getString("lang", null) ?: "ENGLISH") }.getOrDefault(VoiceLang.ENGLISH),
            // Sound that leaves the phone is not part of the build for the Play Store.
            googleVoice = p.getBoolean("google", false) && !com.riziuzi.bamboo.web.Choices.store(ctx),
            hinglishWriting = p.getBoolean("hinglish", true),
            soundAlikes = p.getBoolean("alikes", true),
            punctuation = p.getBoolean("punct", true),
            commands = p.getBoolean("commands", true),
            // Round 7: the bamboo chime and the made-up sounds are gone, so a sound saved before moves once to the
            // default (a saved "none" stays).
            earcon = p.getString("earcon", null)?.takeIf { it in EARCONS && (it == "none" || p.getBoolean("earcon7", false)) }
                ?: Earcons.DEFAULT,
            // 28 Dec 2026: ten seconds to answer. A time that was saved before with the old 25 moves to it once.
            listenSec = (if (p.getBoolean("listen10", false)) p.getInt("listen", 10) else 10).coerceIn(LISTEN),
        )
    }

    fun set(ctx: Context, change: (State) -> State) {
        val s = change(now(ctx))
        prefs(ctx).edit()
            .putString("lang", s.lang.name).putBoolean("google", s.googleVoice).putBoolean("hinglish", s.hinglishWriting)
            .putBoolean("alikes", s.soundAlikes).putBoolean("punct", s.punctuation).putBoolean("commands", s.commands)
            .putString("earcon", s.earcon).putBoolean("earcon7", true).putInt("listen", s.listenSec).putBoolean("listen10", true)
            .apply()
        VoicePrefs.googleVoice = s.googleVoice
        flow?.value = s
    }

    /** One note from the pieces heard, written the way the Writing switches say (Hinglish letters, punctuation). */
    fun note(ctx: Context, pieces: List<String>): String {
        val s = now(ctx)
        val joined = pieces.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")
        val text = if (s.hinglishWriting) com.riziuzi.bamboo.text.Hinglish.convert(joined) else joined
        return if (s.punctuation) com.riziuzi.bamboo.text.Punctuator.sentence(text) else text
    }

    /** Words the student said ✕ to under "Tune it": never learned. */
    fun notWords(ctx: Context): Set<String> = prefs(ctx).getStringSet("not", emptySet()) ?: emptySet()

    /** Tune it: [word] was right (kept, asked no more) or wrong (dropped from the learned words). */
    fun tune(ctx: Context, word: String, right: Boolean) {
        val key = if (right) "sure" else "not"
        val set = (prefs(ctx).getStringSet(key, emptySet()) ?: emptySet()) + word
        prefs(ctx).edit().putStringSet(key, set).apply()
    }

    /** Words already answered under Tune it. */
    fun tuned(ctx: Context): Set<String> = notWords(ctx) + (prefs(ctx).getStringSet("sure", emptySet()) ?: emptySet())

    /** The language a check-in listens in. */
    fun lang(ctx: Context) = now(ctx).lang

    /** The mic on / off sound's key for [Earcons.play] ("none" plays nothing). */
    fun earcon(ctx: Context) = now(ctx).earcon
}
