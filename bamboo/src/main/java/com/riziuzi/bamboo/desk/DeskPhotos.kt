package com.riziuzi.bamboo.desk

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * The photos of the check-ins and of the mornings, kept on the phone so the student can look back at them: when each was
 * taken, whether a face was found and where. They stay in Bamboo's private folder (no gallery, no upload) until the student
 * deletes them: one under the large photo, or all of them above the calendar.
 */
object DeskPhotos {

    /** [result] is yes / no / dark / morning; [face] is the face found, as fractions of the photo; [index]: the number of its check-in, -1 without one. */
    data class Photo(val timeMs: Long, val result: String, val blockId: String?, val file: File?, val face: RectF?, val index: Int = -1) {
        /** The moment that decides the day: a check-in at midnight belongs to the evening before it. */
        val ofMs: Long get() = if (index >= 0) timeMs - 1 else timeMs
    }

    /** Goes up when a photo came or went, so that open pages look again. */
    val changed = MutableStateFlow(0)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("deskphotos", Context.MODE_PRIVATE)
    private fun dir(ctx: Context) = File(ctx.filesDir, "desk").apply { mkdirs() }
    private fun list(ctx: Context) = runCatching { JSONArray(prefs(ctx).getString("list", "[]")) }.getOrDefault(JSONArray()).let { a -> (0 until a.length()).map(a::getJSONObject) }
    private fun write(ctx: Context, l: List<JSONObject>) = prefs(ctx).edit().putString("list", JSONArray().apply { l.forEach { put(it) } }.toString()).apply()

    /** Newest first. */
    fun all(ctx: Context): List<Photo> = runCatching {
        list(ctx).map { o ->
            val f = o.optString("f").takeIf { it.isNotEmpty() }?.let { File(dir(ctx), it) }?.takeIf { it.exists() }
            val box = o.optJSONArray("b")?.let { RectF(it.getDouble(0).toFloat(), it.getDouble(1).toFloat(), it.getDouble(2).toFloat(), it.getDouble(3).toFloat()) }
            Photo(o.getLong("t"), o.getString("r"), o.optString("k").ifEmpty { null }, f, box, o.optInt("i", -1))
        }.sortedByDescending { it.timeMs }
    }.getOrDefault(emptyList())

    /** The photo of check-in [index] of a block. */
    fun of(ctx: Context, blockId: String, index: Int): Photo? = all(ctx).firstOrNull { it.blockId == blockId && it.index == index }

    /**
     * The photo beside one part of a block: the one of its own check-in. Photos from before had no number; for them it is
     * the first between the start and the end of the part.
     */
    fun beside(photos: List<Photo>, blockId: String, index: Int, from: Long, to: Long): Photo? {
        val mine = photos.filter { it.blockId == blockId }
        return mine.firstOrNull { it.index >= 0 && it.index == index } ?: mine.filter { it.index < 0 && it.timeMs in from..(to + 60_000L) }.minByOrNull { it.timeMs }
    }

    private fun drop(ctx: Context, gone: (JSONObject) -> Boolean): Unit = synchronized(this) {
        val (out, left) = list(ctx).partition(gone)
        if (out.isEmpty()) return
        out.forEach { o -> o.optString("f").takeIf { it.isNotEmpty() }?.let { File(dir(ctx), it).delete() } }
        write(ctx, left)
        changed.value++
    }

    /** The photos of a test block go with it. */
    fun drop(ctx: Context, blockId: String) = drop(ctx) { it.optString("k") == blockId }

    /** "Delete" under a large photo. Study minutes and coins stay. */
    fun delete(ctx: Context, p: Photo) = drop(ctx) { it.getLong("t") == p.timeMs && it.getString("r") == p.result && it.optString("k") == p.blockId.orEmpty() && it.optInt("i", -1) == p.index }

    /** "Delete all photos". */
    fun deleteAll(ctx: Context) = drop(ctx) { true }

    /** Saves one photo (call off the main thread: it writes a small JPEG). */
    fun save(ctx: Context, timeMs: Long, result: String, blockId: String?, photo: Bitmap?, face: RectF?, quality: Int = 72, index: Int = -1) {
        val name = photo?.let { bmp ->
            val n = if (index >= 0) "$timeMs-$index.jpg" else "$timeMs.jpg"
            runCatching { File(dir(ctx), n).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, quality, it) } }.getOrNull()?.let { n }
        }
        val o = JSONObject().put("t", timeMs).put("r", result)
        if (blockId != null) o.put("k", blockId)
        if (index >= 0) o.put("i", index)
        if (name != null) o.put("f", name)
        if (face != null) o.put("b", JSONArray().put(face.left.toDouble()).put(face.top.toDouble()).put(face.right.toDouble()).put(face.bottom.toDouble()))
        synchronized(this) { write(ctx, list(ctx) + o) }
    }
}
