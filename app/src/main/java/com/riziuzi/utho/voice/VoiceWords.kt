package com.riziuzi.utho.voice

import android.content.Context
import com.riziuzi.utho.core.Learning
import com.riziuzi.utho.core.TopicClassifier
import com.riziuzi.utho.data.Prefs
import com.riziuzi.utho.data.Store

/**
 * Words the phone's recogniser should expect (Android 13+ "biasing strings"): the student's subjects, the
 * built-in words for them (with NEET and JEE chapter names), and words learned from her own notes.
 * Only Latin-script words: the recogniser writes Hindi words in Devanagari by itself.
 */
object VoiceWords {
    const val EXTRA_BIASING_STRINGS = "android.speech.extra.BIASING_STRINGS"
    private const val MAX = 100

    fun list(ctx: Context): ArrayList<String> = runCatching {
        val subjects = Prefs(ctx).subjects
        val lex = TopicClassifier.LEXICON.filter { lx ->
            subjects.any { s -> lx.aliases.any { a -> a.equals(s, ignoreCase = true) || s.lowercase().startsWith(a.lowercase()) } }
        }
        val learned = Learning.learnedWords(Store.get(ctx).wordCounts).filterKeys { it in subjects }.values.flatten()
        val words = subjects + learned + lex.flatMap { it.keywords }
        ArrayList(words.filter { w -> w.any { it in 'a'..'z' || it in 'A'..'Z' } && w.length >= 3 }.distinctBy { it.lowercase() }.take(MAX))
    }.getOrDefault(ArrayList())
}
