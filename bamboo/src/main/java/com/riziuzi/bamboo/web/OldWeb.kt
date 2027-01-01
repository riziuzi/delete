package com.riziuzi.bamboo.web

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.webkit.WebView
import com.riziuzi.bamboo.voice.VoiceLog

/**
 * Bamboo's pages are drawn by a part of Android that the Play Store updates, the "Android System WebView". On a phone where
 * it was never updated they fall apart or stay empty. Then Android's own plain message says so, with the way to the update.
 * The alarm, the check-ins and the blocks do not need it.
 */
internal object OldWeb {
    /** The first version that knows everything the pages draw with. */
    private const val NEEDED = 99
    private var told = false

    /** The version in the name the browser part gives itself; null where it cannot be read. */
    fun version(name: String?): Int? = Regex("Chrome/(\\d+)").find(name.orEmpty())?.groupValues?.get(1)?.toIntOrNull()

    fun tooOld(name: String?): Boolean = (version(name) ?: NEEDED) < NEEDED

    /** Once at each start of Bamboo, as long as it is too old. */
    fun tell(a: Activity, name: String?) {
        if (told || a.isFinishing || !tooOld(name)) return
        told = true
        VoiceLog.add("web:old:${version(name)}")
        AlertDialog.Builder(a)
            .setTitle("Update Android System WebView")
            .setMessage("It shows Bamboo’s pages, and the version on this phone is too old.")
            .setPositiveButton("Update") { _, _ -> update(a) }
            .setNegativeButton("Not now", null)
            .show()
    }

    private fun update(a: Activity) {
        val pkg = runCatching { WebView.getCurrentWebViewPackage()?.packageName }.getOrNull() ?: "com.google.android.webview"
        // A phone without the Play Store: the page of this app in the phone's settings.
        for (i in listOf(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")), Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null))))
            if (runCatching { a.startActivity(i) }.isSuccess) return
    }
}
