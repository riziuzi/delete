package com.riziuzi.bamboo.desk

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.RectF
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.phone.AskFirst
import com.riziuzi.bamboo.phone.What
import com.riziuzi.bamboo.voice.VoiceLog

/**
 * "Photo at check-ins": one photo with the front camera when the page of a check-in is open, and never at another time. It
 * belongs to its check-in by the number of it, so it stands beside the minutes that have just ended, however late the page
 * opened. The check-in never waits for it. A photo without a face takes nothing away; it is only shown.
 */
object CheckPhoto {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("desk", Context.MODE_PRIVATE)

    /** The switch. It is on only after "Agree" on its page, also for somebody who had the older desk camera on. */
    fun wanted(ctx: Context) = prefs(ctx).getBoolean("wanted", false) && AskFirst.agreed(ctx, What.PHOTO)
    fun setWanted(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("wanted", on).apply()

    fun hasCamera(ctx: Context) = ctx.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    /** What the switch shows: with the camera switched off in the phone's settings no photo is taken. */
    fun on(ctx: Context) = wanted(ctx) && hasCamera(ctx)

    /** Settings › Test: this one block takes its photo although the switch is off. */
    fun test(ctx: Context, blockId: String) = prefs(ctx).edit().putString("test", blockId).apply()

    /** Check-ins that take their photo now, or were cancelled: no second one starts. */
    private val closed = HashSet<String>()
    private fun key(blockId: String, index: Int) = "$blockId#$index"

    /** Whether the open page of check-in [index] takes a photo: true once, and only then a camera may start. */
    @Synchronized fun begin(ctx: Context, blockId: String, index: Int): Boolean {
        if (!(wanted(ctx) || prefs(ctx).getString("test", null) == blockId) || !hasCamera(ctx)) return false
        if (key(blockId, index) in closed || DeskPhotos.of(ctx, blockId, index) != null) return false
        closed += key(blockId, index)
        return true
    }

    /** The camera gave nothing (or the page closed before it did): nothing is kept, and a page that opens again may try once more. */
    @Synchronized fun failed(blockId: String, index: Int, why: String) {
        if (closed.remove(key(blockId, index))) VoiceLog.add("photo:none:$why")
    }

    /** The photo is there. [checkInMs]: the time of its check-in, [result]: yes, no or dark. Off the main thread. */
    suspend fun taken(ctx: Context, blockId: String, index: Int, checkInMs: Long, result: String, photo: Bitmap, face: RectF?) {
        synchronized(this) {
            // Cancelled meanwhile: it is not kept.
            if (!closed.remove(key(blockId, index))) return
            DeskPhotos.save(ctx, checkInMs, result, blockId, photo, face, index = index)
        }
        VoiceLog.add("photo:$result")
        // The answer may have been saved before the photo was examined.
        if (result == "yes") BambooDb.get(ctx).dao().markSeen(blockId, index)
        DeskPhotos.changed.value++
        // A test that was closed meanwhile takes its photo along.
        if (FocusEngine.isTest(blockId) && BambooDb.get(ctx).dao().block(blockId) == null) DeskPhotos.drop(ctx, blockId)
    }

    /** Whether somebody is in the photo of this check-in. */
    fun seen(ctx: Context, blockId: String, index: Int) = DeskPhotos.of(ctx, blockId, index)?.result == "yes"

    /** "Cancel the check-in": it does not count, so its photo goes, also one that is taken at this moment. */
    @Synchronized fun cancelled(ctx: Context, blockId: String, index: Int) {
        closed -= key(blockId, index)
        DeskPhotos.of(ctx, blockId, index)?.let { DeskPhotos.delete(ctx, it) }
    }
}
