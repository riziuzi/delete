@file:Suppress("UNUSED_PARAMETER", "unused")
package androidx.core.content

import android.content.Context
import android.content.Intent

object ContextCompat {
    const val RECEIVER_EXPORTED = 1; const val RECEIVER_NOT_EXPORTED = 2
    @JvmStatic fun startForegroundService(c: Context, i: Intent) { c.startForegroundService(i) }
    @JvmStatic fun registerReceiver(c: Context, r: android.content.BroadcastReceiver?, f: android.content.IntentFilter, x: Int): Intent? = c.registerReceiver(r, f)
    @JvmStatic fun checkSelfPermission(c: Context, p: String) = c.checkSelfPermission(p)
    @JvmStatic fun getColor(c: Context, i: Int) = 0
    @JvmStatic fun getDrawable(c: Context, i: Int): Any? = null
}
