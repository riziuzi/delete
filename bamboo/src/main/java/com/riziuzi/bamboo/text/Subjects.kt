package com.riziuzi.bamboo.text

import android.content.Context
import com.riziuzi.bamboo.data.BambooDb

/**
 * The subjects a block can have (the Tags sheet, handbook Ch 18.6). The list starts with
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

    /** The subject the student picked on Home; a free block has it. */
    fun chosen(ctx: Context): String? = ctx.getSharedPreferences("tags", Context.MODE_PRIVATE).getString("chosen", null)

    fun choose(ctx: Context, name: String?) {
        ctx.getSharedPreferences("tags", Context.MODE_PRIVATE).edit().putString("chosen", name).apply()
    }
}
