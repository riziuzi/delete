@file:Suppress("UNUSED_PARAMETER", "unused")
package android.graphics
class Bitmap { val width = 1; val height = 1; enum class Config { ARGB_8888 }; enum class CompressFormat { JPEG }; fun compress(f: CompressFormat, q: Int, o: java.io.OutputStream): Boolean { o.write(1); return true }; fun recycle() {}; fun eraseColor(c: Int) {}; companion object { @JvmStatic fun createBitmap(w: Int, h: Int, c: Config) = Bitmap() } }
class BitmapFactory { class Options { var inScaled = false }; companion object { @JvmStatic fun decodeResource(r: Any?, i: Int, o: Options?): Bitmap = throw IllegalStateException("no pictures here") } }
class Rect(val l: Int, val t: Int, val r: Int, val b: Int); class RectF(val left: Float, val top: Float, val right: Float, val bottom: Float)
class Typeface { companion object { const val NORMAL = 0; const val BOLD = 1; @JvmStatic fun create(s: String?, i: Int) = Typeface() } }
class Paint(f: Int = 0) { var color = 0; var alpha = 0; var style: Style? = null; var strokeWidth = 0f; var strokeCap: Cap? = null; var textAlign: Align? = null; var typeface: Typeface? = null; var textSize = 0f; var isFakeBoldText = false; var letterSpacing = 0f; var shader: Any? = null
    fun descent() = 0f; fun ascent() = 0f; fun measureText(s: String) = 1f; fun setShadowLayer(a: Float, b: Float, c: Float, d: Int) {}
    enum class Style { STROKE, FILL }; enum class Cap { ROUND }; enum class Align { CENTER }; companion object { const val ANTI_ALIAS_FLAG = 1 } }
class Canvas(b: Bitmap) { fun drawBitmap(b: Bitmap, a: Rect?, c: Rect, p: Paint?) {}; fun drawCircle(a: Float, b: Float, c: Float, p: Paint) {}; fun drawArc(r: RectF, a: Float, b: Float, c: Boolean, p: Paint) {}; fun drawText(s: String, x: Float, y: Float, p: Paint) {}; fun drawRoundRect(r: RectF, a: Float, b: Float, p: Paint) {} }
object PixelFormat { const val TRANSLUCENT = 1 }
