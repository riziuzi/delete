@file:Suppress("UNUSED_PARAMETER", "unused")
package android.content.res

class Resources { fun getBoolean(id: Int) = false; fun getString(id: Int) = "text"; val displayMetrics = DisplayMetrics(); val configuration = Configuration(); fun openRawResourceFd(id: Int): AssetFileDescriptor = AssetFileDescriptor(); fun getDimensionPixelSize(i: Int) = 1 }
class DisplayMetrics { val density = 3f; val widthPixels = 1080; val heightPixels = 2400 }
class Configuration { val uiMode = 0; companion object { const val UI_MODE_NIGHT_MASK = 48; const val UI_MODE_NIGHT_YES = 32 } }
class AssetFileDescriptor : java.io.Closeable { val fileDescriptor: Any? = null; val startOffset = 0L; val length = 0L; override fun close() {} }
class AssetManager { fun list(s: String): Array<String>? = emptyArray(); fun open(s: String): java.io.InputStream = "".byteInputStream(); fun openFd(s: String) = AssetFileDescriptor() }
