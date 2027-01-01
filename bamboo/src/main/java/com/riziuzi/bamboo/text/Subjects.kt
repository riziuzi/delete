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
 * The subject tags a check-in answer is filed under (the Tags sheet, handbook Ch 18.6). The list starts with
 * Utho's UPSC subjects; the student can add, rename, recolour and archive tags.
 */
object Subjects {
    val DEFAULT = listOf(
        "Polity", "History", "Geography", "Economy", "Environment", "Science & Tech",
        "Ethics", "Essay", "CSAT", "Current affairs",
    )

    /** Puts the starting tags in once (also for students who used Bamboo before tags existed). */
    suspend fun seedIfNew(ctx: Context) {
        val p = ctx.getSharedPreferences("tags", Context.MODE_PRIVATE)
        // In the first minutes the student names the first subject: see [first].
        if (p.getBoolean("seeded", false) || com.riziuzi.bamboo.plan.FirstDay.due(ctx)) return
        val dao = BambooDb.get(ctx).dao()
        if (dao.allTags().isEmpty()) {
            val now = System.currentTimeMillis()
            DEFAULT.forEachIndexed { i, name ->
                dao.putTag(com.riziuzi.bamboo.data.TagRow("seed-$i", name, i % 8, archived = false, sortOrder = i, createdAtUtc = now))
            }
        }
        p.edit().putBoolean("seeded", true).apply()
    }

    /** The first subject is the exam of the student. The ten subjects above belong to one exam, so only that one brings them. */
    suspend fun first(ctx: Context, exam: String) {
        val dao = BambooDb.get(ctx).dao()
        val now = System.currentTimeMillis()
        val names = listOf(exam.ifEmpty { "Study" }) + if (exam.equals("UPSC", ignoreCase = true)) DEFAULT else emptyList()
        if (dao.allTags().isEmpty()) names.forEachIndexed { i, n -> dao.putTag(com.riziuzi.bamboo.data.TagRow("seed-$i", n, i % 8, archived = false, sortOrder = i, createdAtUtc = now)) }
        ctx.getSharedPreferences("tags", Context.MODE_PRIVATE).edit().putBoolean("seeded", true).putString("chosen", names.first()).apply()
    }

    /** The active tag names, in the student's order. */
    suspend fun list(ctx: Context): List<String> {
        seedIfNew(ctx)
        return BambooDb.get(ctx).dao().activeTags().map { it.name }.ifEmpty { DEFAULT }
    }

    /** The tag the student picked on the grove; the check-in's guess when the answer names no subject. */
    fun chosen(ctx: Context): String? = ctx.getSharedPreferences("tags", Context.MODE_PRIVATE).getString("chosen", null)

    fun choose(ctx: Context, name: String?) {
        ctx.getSharedPreferences("tags", Context.MODE_PRIVATE).edit().putString("chosen", name).apply()
    }

    /**
     * Utho's classifier: word list + words learned from answers the student confirmed or fixed + the meaning
     * model. Only confirmed answers teach it, so a wrong guess that saved itself never reinforces itself.
     */
    /** Every word the check-ins have learned, most used first (☰ › Voice). */
    suspend fun learnedWords(ctx: Context): List<String> {
        val subjects = list(ctx)
        val counts = HashMap<String, HashMap<String, Int>>()
        BambooDb.get(ctx).dao().confirmedSessions().filter { it.subjectTag in subjects && !it.heardText.isNullOrBlank() }.forEach { s ->
            val m = counts.getOrPut(s.subjectTag!!) { HashMap() }
            Learning.contentWords(s.heardText!!).forEach { w -> m[w] = (m[w] ?: 0) + 1 }
        }
        val notWords = com.riziuzi.bamboo.voice.VoiceSettings.notWords(ctx)
        return Learning.learnedWords(counts).values.flatten().distinct().filter { it !in notWords }
    }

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
        val notWords = com.riziuzi.bamboo.voice.VoiceSettings.notWords(ctx)
        val learned = Learning.learnedWords(counts).mapValues { (_, v) -> v.filter { it !in notWords } }.filterValues { it.isNotEmpty() }
        return TopicClassifier(subjects, examples, MeaningModel.get(ctx), learned)
    }
}
