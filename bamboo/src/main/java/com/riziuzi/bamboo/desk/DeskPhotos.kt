package com.riziuzi.bamboo.desk

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * The desk check's photos, kept on the phone so the student can see each one: when it was taken, whether a face was
 * found and where. They stay in Bamboo's private folder (no gallery, no upload). Round 7: every photo is kept until
 * the student selects it and deletes it; nothing is removed by itself, and nothing goes to the cloud unless they sync.
 */
object DeskPhotos {

    /** One check: [result] is yes / no / dark / error; [face] is the face found, as fractions of the photo. */
    data class Photo(val timeMs: Long, val result: String, val blockId: String?, val file: File?, val face: RectF?)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("deskphotos", Context.MODE_PRIVATE)
    private fun dir(ctx: Context) = File(ctx.filesDir, "desk").apply { mkdirs() }

    /** Newest first. */
    fun all(ctx: Context): List<Photo> = runCatching {
        val a = JSONArray(prefs(ctx).getString("list", "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val f = o.optString("f").takeIf { it.isNotEmpty() }?.let { File(dir(ctx), it) }?.takeIf { it.exists() }
            val box = o.optJSONArray("b")?.let { RectF(it.getDouble(0).toFloat(), it.getDouble(1).toFloat(), it.getDouble(2).toFloat(), it.getDouble(3).toFloat()) }
            Photo(o.getLong("t"), o.getString("r"), o.optString("k").ifEmpty { null }, f, box)
        }.sortedByDescending { it.timeMs }
    }.getOrDefault(emptyList())

    /** Saves one check (call off the main thread: it writes a small JPEG). */
    fun save(ctx: Context, timeMs: Long, result: String, blockId: String?, photo: Bitmap?, face: RectF?) {
        val name = photo?.let { bmp ->
            val n = "$timeMs.jpg"
            runCatching { File(dir(ctx), n).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 72, it) } }.getOrNull()?.let { n }
        }
        val o = JSONObject().put("t", timeMs).put("r", result)
        if (blockId != null) o.put("k", blockId)
        if (name != null) o.put("f", name)
        if (face != null) o.put("b", JSONArray().put(face.left.toDouble()).put(face.top.toDouble()).put(face.right.toDouble()).put(face.bottom.toDouble()))
        synchronized(this) {
            val a = runCatching { JSONArray(prefs(ctx).getString("list", "[]")) }.getOrDefault(JSONArray())
            a.put(o)
            prefs(ctx).edit().putString("list", a.toString()).apply()
        }
    }

    /** Deletes the photos taken at [times] (the ones the student selected), and their files. */
    fun delete(ctx: Context, times: Set<Long>) {
        if (times.isEmpty()) return
        synchronized(this) {
            val a = runCatching { JSONArray(prefs(ctx).getString("list", "[]")) }.getOrDefault(JSONArray())
            val left = JSONArray()
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                if (o.getLong("t") in times) o.optString("f").takeIf { it.isNotEmpty() }?.let { File(dir(ctx), it).delete() } else left.put(o)
            }
            prefs(ctx).edit().putString("list", left.toString()).apply()
        }
    }

    /** Removes every photo now (the gallery's bin button). */
    fun clear(ctx: Context) {
        synchronized(this) {
            dir(ctx).listFiles()?.forEach { it.delete() }
            prefs(ctx).edit().putString("list", "[]").apply()
        }
    }
}
