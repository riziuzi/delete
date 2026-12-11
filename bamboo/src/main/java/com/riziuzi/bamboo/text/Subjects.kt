package com.riziuzi.bamboo.text

import android.content.Context
import com.riziuzi.bamboo.data.BambooDb

/** Loads Utho's on-device meaning table from the app's assets once (about 10 MB, a fraction of a second). */
object MeaningModel {
    @Volatile private var loaded: Meaning? = null
    @Volatile private var failed = false

    fun get(ctx: Context): Meaning? {
        loaded?.let { return it }
        if (failed) return null
        synchronized(this) {
            loaded?.let { return it }
            loaded = runCatching {
                ctx.assets.open("meaning/words.txt").use { w ->
                    ctx.assets.open("meaning/vectors.bin").use { v -> Meaning.load(w, v) }
                }
            }.onFailure { failed = true }.getOrNull()
            return loaded
        }
    }

    /** Start loading in the background so it's ready by the time an answer is finished. */
    fun preload(ctx: Context) {
        if (loaded == null && !failed) Thread { get(ctx.applicationContext) }.apply { isDaemon = true }.start()
    }
}

/**
 * The subject tags a check-in answer is filed under. Until the tag screen is built (handbook Ch 18.6), these
 * are Utho's UPSC starting subjects.
 */
object Subjects {
    val DEFAULT = listOf(
        "Polity", "History", "Geography", "Economy", "Environment", "Science & Tech",
        "Ethics", "Essay", "CSAT", "Current affairs",
    )

    fun list(@Suppress("UNUSED_PARAMETER") ctx: Context): List<String> = DEFAULT

    /**
     * Utho's classifier: word list + words learned from answers the student confirmed or fixed + the meaning
     * model. Only confirmed answers teach it, so a wrong guess that saved itself never reinforces itself.
     */
    suspend fun classifier(ctx: Context): TopicClassifier {
        val subjects = list(ctx)
        val confirmed = BambooDb.get(ctx).dao().confirmedSessions()
            .filter { it.subjectTag in subjects && !it.heardText.isNullOrBlank() }
        val examples = confirmed.groupBy { it.subjectTag!! }.mapValues { (_, v) -> v.take(30).map { it.heardText!! } }
        val counts = HashMap<String, HashMap<String, Int>>()
        confirmed.forEach { s ->
            val m = counts.getOrPut(s.subjectTag!!) { HashMap() }
            Learning.contentWords(s.heardText!!).forEach { w -> m[w] = (m[w] ?: 0) + 1 }
        }
        return TopicClassifier(subjects, examples, MeaningModel.get(ctx), Learning.learnedWords(counts))
    }
}
