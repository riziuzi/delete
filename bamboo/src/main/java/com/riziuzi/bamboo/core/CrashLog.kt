package com.riziuzi.bamboo.core

import android.content.Context
import android.util.Log
import java.io.File
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * If Bamboo ever closes by itself, the reason is written to a small file on the phone before it closes, so it can
 * be read and copied from Test the next time (there is no laptop to read the phone's logs). Only the error and
 * where in Bamboo it happened are kept, never anything the student wrote or said.
 */
object CrashLog {
    private const val FILE = "last-crash.txt"
    private const val PREFS = "crash"

    fun install(ctx: Context) {
        val app = ctx.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runCatching {
                val build = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull()
                val text = buildString {
                    append("When: ").append(ZonedDateTime.now().format(DateTimeFormatter.ofPattern("EEE d MMM, HH:mm:ss", Locale.ENGLISH))).append('\n')
                    append("Build: ").append(build ?: "?").append('\n')
                    append("Phone: ").append(android.os.Build.MANUFACTURER).append(' ').append(android.os.Build.MODEL)
                        .append(", Android ").append(android.os.Build.VERSION.RELEASE).append('\n')
                    append("Thread: ").append(thread.name).append('\n')
                    append(Log.getStackTraceString(e))
                }
                File(app.filesDir, FILE).writeText(text.take(20_000))
                app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("told", false).commit()
            }
            previous?.uncaughtException(thread, e)
        }
    }

    /** The last crash's details, or null if Bamboo has not closed by itself since they were cleared. */
    fun read(ctx: Context): String? = runCatching { File(ctx.filesDir, FILE).takeIf { it.exists() }?.readText() }.getOrNull()

    fun clear(ctx: Context) {
        runCatching { File(ctx.filesDir, FILE).delete() }
    }

    /** True once per crash: whether to say on the next start that Bamboo closed last time. */
    fun shouldTell(ctx: Context): Boolean {
        if (read(ctx) == null) return false
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (p.getBoolean("told", false)) return false
        p.edit().putBoolean("told", true).apply()
        return true
    }
}
