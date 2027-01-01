@file:Suppress("UNUSED_PARAMETER", "unused", "PropertyName")
package android.content.pm

import android.content.Intent
import fake.Phone

open class ApplicationInfo { var packageName = ""; var flags = 0; companion object { const val FLAG_SYSTEM = 1; const val FLAG_DEBUGGABLE = 2 } }
private fun noIntent(): Intent = (null as Intent?) as Intent
class ActivityInfo { var packageName = "" }
class ResolveInfo(p: String) { val activityInfo = ActivityInfo().apply { packageName = p } }
class ServiceInfo { companion object { const val FOREGROUND_SERVICE_TYPE_SPECIAL_USE = 1; const val FOREGROUND_SERVICE_TYPE_CAMERA = 2; const val FOREGROUND_SERVICE_TYPE_MICROPHONE = 4 } }
class PackageManager {
    fun getApplicationInfo(p: String, f: Int): ApplicationInfo = if (p in Phone.apps) ApplicationInfo().apply { packageName = p } else throw NameNotFoundException()
    fun getApplicationLabel(a: ApplicationInfo): CharSequence = Phone.apps[a.packageName]!!
    /** The services that stand in the manifest of a build for the Play Store. */
    fun getServiceInfo(c: android.content.ComponentName, f: Int): Any? = if (c.className.endsWith("KuroWatch")) Any() else throw NameNotFoundException()
    fun getApplicationIcon(p: String): Any = Any()
    fun getLaunchIntentForPackage(p: String): Intent = if (p in Phone.apps) Intent(p) else noIntent()
    fun queryIntentActivities(i: Intent, f: Int): List<ResolveInfo> = if (i.action == Intent.ACTION_MAIN) listOf(ResolveInfo("com.android.launcher")) else emptyList()
    fun resolveActivity(i: Intent, f: Int): ResolveInfo? = when (i.action) { Intent.ACTION_DIAL -> ResolveInfo("com.android.dialer"); else -> null }
    fun hasSystemFeature(s: String) = true
    class NameNotFoundException : Exception()
    companion object { const val PERMISSION_GRANTED = 0; const val PERMISSION_DENIED = -1; const val MATCH_DEFAULT_ONLY = 1; const val FEATURE_CAMERA_ANY = "cam" }
}
