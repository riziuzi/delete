@file:Suppress("UNUSED_PARAMETER", "unused", "MemberVisibilityCanBePrivate", "ConstPropertyName", "FunctionName")
package android.content

import fake.Clock
import fake.Phone
import fake.Queue

// The small part of Android that Bamboo's plan, sleep and study code uses. It does nothing by itself: everything is written
// down in fake.Phone, where the tests look.

interface SharedPreferences {
    fun getString(k: String, d: String?): String?
    fun getInt(k: String, d: Int): Int
    fun getLong(k: String, d: Long): Long
    fun getFloat(k: String, d: Float): Float
    fun getBoolean(k: String, d: Boolean): Boolean
    fun getStringSet(k: String, d: Set<String>?): Set<String>?
    fun contains(k: String): Boolean
    val all: Map<String, *>
    fun edit(): Editor
    interface OnSharedPreferenceChangeListener { fun onSharedPreferenceChanged(p: SharedPreferences, k: String?) }
    fun registerOnSharedPreferenceChangeListener(l: OnSharedPreferenceChangeListener) {}
    fun unregisterOnSharedPreferenceChangeListener(l: OnSharedPreferenceChangeListener) {}
    interface Editor {
        fun putString(k: String, v: String?): Editor
        fun putInt(k: String, v: Int): Editor
        fun putLong(k: String, v: Long): Editor
        fun putFloat(k: String, v: Float): Editor
        fun putBoolean(k: String, v: Boolean): Editor
        fun putStringSet(k: String, v: Set<String>?): Editor
        fun remove(k: String): Editor
        fun clear(): Editor
        fun apply()
        fun commit(): Boolean
    }
}

class MapPrefs : SharedPreferences {
    private val m = java.util.concurrent.ConcurrentHashMap<String, Any>()
    override val all: Map<String, *> get() = m.toMap()
    override fun getString(k: String, d: String?) = m[k] as String? ?: d
    override fun getInt(k: String, d: Int) = m[k] as Int? ?: d
    override fun getLong(k: String, d: Long) = m[k] as Long? ?: d
    override fun getFloat(k: String, d: Float) = m[k] as Float? ?: d
    override fun getBoolean(k: String, d: Boolean) = m[k] as Boolean? ?: d
    @Suppress("UNCHECKED_CAST") override fun getStringSet(k: String, d: Set<String>?) = m[k] as Set<String>? ?: d
    override fun contains(k: String) = m.containsKey(k)
    override fun edit() = object : SharedPreferences.Editor {
        private val todo = ArrayList<() -> Unit>()
        private fun put(k: String, v: Any?) = apply { todo += { if (v == null) m.remove(k) else m[k] = v } }
        override fun putString(k: String, v: String?) = put(k, v)
        override fun putInt(k: String, v: Int) = put(k, v)
        override fun putLong(k: String, v: Long) = put(k, v)
        override fun putFloat(k: String, v: Float) = put(k, v)
        override fun putBoolean(k: String, v: Boolean) = put(k, v)
        override fun putStringSet(k: String, v: Set<String>?) = put(k, v)
        override fun remove(k: String) = put(k, null)
        override fun clear() = apply { todo.add(0) { m.clear() } }
        override fun apply() { todo.forEach { it() }; todo.clear() }
        override fun commit(): Boolean { apply(); return true }
    }
}

class ComponentName(val packageName: String, val className: String) {
    constructor(c: Context, k: Class<*>) : this(c.packageName, k.name)
    fun flattenToString() = "$packageName/$className"
}

open class Intent() {
    var action: String? = null
        private set
    var target: Class<*>? = null
    var data: android.net.Uri? = null
    var `package`: String? = null
    var flags = 0
    var component: ComponentName? = null
    val extras = LinkedHashMap<String, Any?>()
    constructor(a: String?) : this() { action = a }
    constructor(a: String?, u: android.net.Uri?) : this() { action = a; data = u }
    constructor(c: Context, k: Class<*>) : this() { target = k; component = ComponentName(c, k) }
    constructor(i: Intent) : this() { action = i.action; target = i.target; data = i.data; flags = i.flags; extras.putAll(i.extras) }
    fun setAction(a: String?) = apply { action = a }
    fun setData(u: android.net.Uri?) = apply { data = u }
    fun setPackage(p: String?) = apply { `package` = p }
    fun setType(p: String?) = this
    fun setClass(c: Context, k: Class<*>) = apply { target = k }
    fun addFlags(f: Int) = apply { flags = flags or f }
    fun setFlags(f: Int) = apply { flags = f }
    fun addCategory(c: String) = this
    fun putExtra(k: String, v: Any?) = apply { extras[k] = v }
    fun hasExtra(k: String) = k in extras
    fun removeExtra(k: String) { extras.remove(k) }
    fun getStringExtra(k: String) = extras[k] as? String
    fun getIntExtra(k: String, d: Int) = extras[k] as? Int ?: d
    fun getLongExtra(k: String, d: Long) = extras[k] as? Long ?: d
    fun getFloatExtra(k: String, d: Float) = extras[k] as? Float ?: d
    fun getDoubleExtra(k: String, d: Double) = extras[k] as? Double ?: d
    fun getBooleanExtra(k: String, d: Boolean) = extras[k] as? Boolean ?: d
    fun same(o: Intent) = action == o.action && target == o.target && data?.toString() == o.data?.toString()
    override fun toString() = "Intent(${target?.simpleName ?: ""} ${action ?: ""} $extras)"

    companion object {
        const val FLAG_ACTIVITY_NEW_TASK = 1; const val FLAG_ACTIVITY_SINGLE_TOP = 2; const val FLAG_ACTIVITY_CLEAR_TOP = 4
        const val FLAG_ACTIVITY_NO_USER_ACTION = 8; const val FLAG_ACTIVITY_CLEAR_TASK = 16; const val FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS = 32
        const val FLAG_ACTIVITY_NO_ANIMATION = 64; const val FLAG_ACTIVITY_REORDER_TO_FRONT = 128; const val FLAG_ACTIVITY_MULTIPLE_TASK = 256
        const val ACTION_MAIN = "MAIN"; const val ACTION_VIEW = "VIEW"; const val ACTION_DIAL = "DIAL"; const val ACTION_SCREEN_ON = "SCREEN_ON"
        const val ACTION_SCREEN_OFF = "SCREEN_OFF"; const val ACTION_USER_PRESENT = "USER_PRESENT"; const val ACTION_USER_UNLOCKED = "USER_UNLOCKED"
        const val ACTION_BOOT_COMPLETED = "BOOT_COMPLETED"; const val ACTION_LOCKED_BOOT_COMPLETED = "LOCKED_BOOT"; const val ACTION_MY_PACKAGE_REPLACED = "REPLACED"
        const val ACTION_TIME_CHANGED = "android.intent.action.TIME_SET"; const val ACTION_TIMEZONE_CHANGED = "android.intent.action.TIMEZONE_CHANGED"; const val ACTION_DATE_CHANGED = "DATE_CHANGED"; const val ACTION_BATTERY_CHANGED = "BATTERY_CHANGED"
        const val CATEGORY_HOME = "HOME"; const val CATEGORY_LAUNCHER = "LAUNCHER"; const val CATEGORY_APP_CALCULATOR = "CALC"; const val CATEGORY_BROWSABLE = "B"; const val CATEGORY_DEFAULT = "D"
        const val EXTRA_TEXT = "text"
    }
}

class IntentFilter(vararg a: String) { val actions = a.toMutableSet(); fun addAction(a: String) { actions += a } }

abstract class BroadcastReceiver {
    abstract fun onReceive(context: Context, intent: Intent)
    class PendingResult { fun finish() {} }
    fun goAsync() = PendingResult()
}

open class ContextWrapper(var baseContext: Context?) : Context() {
    override val applicationContext: Context get() = Phone.app
}

abstract class Context {
    open val applicationContext: Context get() = Phone.app
    val packageName = "com.riziuzi.bamboo"
    val applicationInfo = android.content.pm.ApplicationInfo()
    val packageManager = android.content.pm.PackageManager()
    val resources = android.content.res.Resources()
    val assets = android.content.res.AssetManager()
    val contentResolver = ContentResolver()
    val filesDir: java.io.File get() = java.io.File(System.getProperty("java.io.tmpdir"), "phone")
    val cacheDir: java.io.File get() = filesDir
    fun getSharedPreferences(n: String, m: Int): SharedPreferences = Phone.prefs.getOrPut(n) { MapPrefs() }
    fun createDeviceProtectedStorageContext(): Context = this
    @Suppress("UNCHECKED_CAST") fun <T> getSystemService(c: Class<T>): T = Phone.service(c) as T
    fun getString(id: Int, vararg a: Any?) = "text$id"
    fun startActivity(i: Intent) { Phone.opened(i) }
    fun startActivity(i: Intent, o: android.os.Bundle?) { Phone.opened(i) }
    fun startService(i: Intent): ComponentName? { Phone.startService(i, false); return null }
    fun startForegroundService(i: Intent): ComponentName? { Phone.startService(i, true); return null }
    fun stopService(i: Intent): Boolean = Phone.stopService(i.target!!)
    fun sendBroadcast(i: Intent) { Phone.broadcast(i) }
    fun registerReceiver(r: BroadcastReceiver?, f: IntentFilter): Intent? = Phone.register(r, f)
    fun unregisterReceiver(r: BroadcastReceiver) { Phone.unregister(r) }
    fun checkSelfPermission(p: String) = if (p in Phone.denied) -1 else 0

    companion object { const val MODE_PRIVATE = 0; const val BIND_AUTO_CREATE = 1; const val NOTIFICATION_SERVICE = "n" }
}
class ContentResolver
class ActivityNotFoundException : RuntimeException()
