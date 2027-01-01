@file:Suppress("UNUSED_PARAMETER", "unused")
package com.riziuzi.bamboo.desk

import android.content.Context

/** No camera on the pretended phone; a test can say what it would have seen. */
object DeskCheck {
    data class Entry(val timeMs: Long, val result: String)
    var on = false
    var seen = false
    fun wanted(c: Context) = on
    fun setWanted(c: Context, b: Boolean) { on = b }
    fun hasCamera(c: Context) = true
    fun blockId(c: Context): String? = null
    fun log(c: Context): List<Entry> = emptyList()
    fun start(c: Context, id: String, firstMs: Long? = null) = true
    fun stop(c: Context) {}
    fun stopFor(c: Context, id: String) {}
    fun rest(c: Context, id: String) {}
    fun goOn(c: Context, id: String) {}
    fun sessionVerdict(c: Context, id: String) = seen
}
object DeskRules { enum class Act { CARRY_ON, LOOK_AGAIN, AWAY, RESUME, STILL_AWAY, GIVE_UP, NO_CHANGE } }
object DeskPhotos {
    class Photo(val timeMs: Long, val result: String, val blockId: String?, val file: java.io.File?)
    fun all(c: Context) = emptyList<Photo>()
    fun drop(c: Context, id: String) {}
}
