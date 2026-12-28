package com.riziuzi.bamboo.world

import android.content.Context
import com.riziuzi.bamboo.web.Choices
import com.riziuzi.bamboo.voice.VoiceLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** What the phone may take as a new book of thoughts. Kept apart from the phone, so that a test can ask it. */
object BookRules {
    const val MOST = 512 * 1024
    private val NUMBER = Regex("""^\uFEFF?// Bamboo, the book of thoughts\. Number (\d{1,6})\s""")

    /** The number in the first line, or 0 if this is no book at all (an error page, a cut-off file, something else). */
    fun number(text: String): Int {
        if (text.length > MOST) return 0
        val n = NUMBER.find(text)?.groupValues?.get(1)?.toIntOrNull() ?: return 0
        return if (text.lineSequence().count { it.startsWith("#") } >= 20) n else 0
    }

    /** Asked for at most once in [hours] hours, unless somebody asks for it by hand. */
    fun due(last: Long, now: Long, hours: Int = 20) = now - last > hours * 3_600_000L || last > now
}

/**
 * The thoughts of the people on the island. A first book comes with the app (assets/web/book/thoughts.txt). A newer one is fetched
 * once a day when Bamboo is opened and the phone is online, so new thoughts need no new version of the app. The request says
 * nothing about the student. Without internet, or when the answer is not a newer book, the old one stays.
 */
object Book {
    private const val FROM = "https://raw.githubusercontent.com/riziuzi/delete/master/book/thoughts.txt"

    private fun file(ctx: Context) = File(ctx.filesDir, "thoughts.txt")

    /** The fetched book, or nothing; the screens compare its number with the one that came along. */
    fun text(ctx: Context): String = runCatching { file(ctx).takeIf { it.exists() }?.readText() }.getOrNull().orEmpty()

    /** Looks for a newer book. The answer says in one sentence what came of it. */
    suspend fun refresh(ctx: Context, now: Boolean = false): String = withContext(Dispatchers.IO) {
        if (!now && !BookRules.due(Choices.time(ctx, "book"), System.currentTimeMillis())) return@withContext ""
        runCatching {
            val c = URL(FROM).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 8_000
                c.readTimeout = 15_000
                Choices.text(ctx, "booktag").takeIf { it.isNotEmpty() && file(ctx).exists() }?.let { c.setRequestProperty("If-None-Match", it) }
                when (c.responseCode) {
                    304 -> { Choices.setTime(ctx, "book", System.currentTimeMillis()); "You already have the newest book." }
                    200 -> {
                        val text = c.inputStream.bufferedReader().use { r -> CharArray(BookRules.MOST + 1).let { b -> var n = 0; while (n < b.size) { val k = r.read(b, n, b.size - n); if (k < 0) break; n += k }; String(b, 0, n) } }
                        Choices.setTime(ctx, "book", System.currentTimeMillis())
                        val n = BookRules.number(text)
                        if (n == 0) "What came was not a book, so nothing has changed."
                        else {
                            val new = File(ctx.filesDir, "thoughts.new")
                            new.writeText(text)
                            if (!new.renameTo(file(ctx))) { file(ctx).writeText(text); new.delete() }
                            Choices.setText(ctx, "booktag", c.getHeaderField("ETag").orEmpty())
                            "Book number $n is here."
                        }
                    }
                    404 -> { Choices.setTime(ctx, "book", System.currentTimeMillis()); "There is no book on the internet yet." }
                    else -> "The internet did not answer."
                }
            } finally { c.disconnect() }
        }.onFailure { VoiceLog.add("book:${it.javaClass.simpleName}") }.getOrDefault("The internet did not answer.")
    }
}
