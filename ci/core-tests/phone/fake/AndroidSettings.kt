@file:Suppress("UNUSED_PARAMETER", "unused")
package android.provider

object Settings {
    const val ACTION_SETTINGS = "SETTINGS"; const val ACTION_APPLICATION_DETAILS_SETTINGS = "APP"; const val ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS = "BATTERY"; const val ACTION_MANAGE_OVERLAY_PERMISSION = "OVERLAY"
    const val ACTION_REQUEST_SCHEDULE_EXACT_ALARM = "EXACT"; const val ACTION_USAGE_ACCESS_SETTINGS = "USAGE"; const val ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS = "DND"; const val ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT = "FULL"
    const val ACTION_APP_NOTIFICATION_SETTINGS = "NOTES"; const val EXTRA_APP_PACKAGE = "p"; const val EXTRA_CHANNEL_ID = "c"; const val ACTION_CHANNEL_NOTIFICATION_SETTINGS = "CH"
    @JvmStatic fun canDrawOverlays(c: Any?) = fake.Phone.overlay
    object Global { @JvmStatic fun getInt(r: Any?, k: String, d: Int) = d; const val AIRPLANE_MODE_ON = "a" }
    object Secure { @JvmStatic fun getString(r: Any?, k: String): String? = null; const val ENABLED_ACCESSIBILITY_SERVICES = "acc" }
}
object ContactsContract { object Contacts { val CONTENT_URI = android.net.Uri.parse("contacts") } }
object AlarmClock { const val ACTION_SHOW_ALARMS = "ALARMS" }
object MediaStore { const val INTENT_ACTION_STILL_IMAGE_CAMERA = "CAM" }
