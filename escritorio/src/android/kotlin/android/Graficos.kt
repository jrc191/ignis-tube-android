@file:Suppress("unused", "UNUSED_PARAMETER")

package android.graphics

import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorInfo
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.PathDirection
import org.jetbrains.skia.RRect
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

private typealias SkBitmap = org.jetbrains.skia.Bitmap
private typealias SkCanvas = org.jetbrains.skia.Canvas

/** Las imágenes de Android sobre Skia, que es lo que hay debajo en los dos sitios. */
class Bitmap internal constructor(val skia: SkBitmap) {
    enum class Config { ARGB_8888, RGB_565 }
    enum class CompressFormat { JPEG, PNG }

    val width: Int get() = skia.width
    val height: Int get() = skia.height
    val byteCount: Int get() = skia.width * skia.height * 4
    fun recycle() {}

    fun getPixels(px: IntArray, desde: Int, paso: Int, x: Int, y: Int, ancho: Int, alto: Int) {
        val info = ImageInfo(ColorInfo(ColorType.BGRA_8888, ColorAlphaType.UNPREMUL, ColorSpace.sRGB), ancho, alto)
        val b = skia.readPixels(info, ancho * 4, x, y) ?: return
        val enteros = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer()
        for (f in 0 until alto) enteros.get(px, desde + f * paso, ancho)
    }
    fun getPixel(x: Int, y: Int): Int = skia.getColor(x, y)
    fun setPixels(px: IntArray, desde: Int, paso: Int, x: Int, y: Int, ancho: Int, alto: Int) {
        val b = ByteBuffer.allocate(ancho * alto * 4).order(ByteOrder.LITTLE_ENDIAN)
        b.asIntBuffer().let { e -> for (f in 0 until alto) e.put(px, desde + f * paso, ancho) }
        val img = Image.makeRaster(ImageInfo(ColorInfo(ColorType.BGRA_8888, ColorAlphaType.UNPREMUL, ColorSpace.sRGB), ancho, alto), b.array(), ancho * 4)
        SkCanvas(skia).use { c -> org.jetbrains.skia.Paint().use { p -> p.blendMode = org.jetbrains.skia.BlendMode.SRC; c.drawImage(img, x.toFloat(), y.toFloat(), p) } }
        img.close(); hecha = null
    }
    /** La misma imagen lista para dibujar: se copia una vez, no en cada fotograma. Solo para las que ya no cambian. */
    internal var hecha: Image? = null

    fun compress(formato: CompressFormat, calidad: Int, a: OutputStream): Boolean {
        val d = Image.makeFromBitmap(skia).use { it.encodeToData(if (formato == CompressFormat.PNG) EncodedImageFormat.PNG else EncodedImageFormat.JPEG, calidad) } ?: return false
        d.use { a.write(it.bytes) }
        return true
    }

    companion object {
        private val SUAVE = FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR)

        fun createBitmap(ancho: Int, alto: Int, c: Config): Bitmap = Bitmap(SkBitmap().apply { allocN32Pixels(ancho, alto); erase(0) })
        fun createBitmap(b: Bitmap, x: Int, y: Int, ancho: Int, alto: Int): Bitmap =
            if (x == 0 && y == 0 && ancho == b.width && alto == b.height) b else dibujar(b, org.jetbrains.skia.Rect.makeXYWH(x.toFloat(), y.toFloat(), ancho.toFloat(), alto.toFloat()), ancho, alto)
        fun createScaledBitmap(b: Bitmap, ancho: Int, alto: Int, filtro: Boolean): Bitmap =
            if (ancho == b.width && alto == b.height) b else dibujar(b, org.jetbrains.skia.Rect.makeWH(b.width.toFloat(), b.height.toFloat()), ancho.coerceAtLeast(1), alto.coerceAtLeast(1))

        private fun dibujar(b: Bitmap, de: org.jetbrains.skia.Rect, ancho: Int, alto: Int): Bitmap {
            val r = SkBitmap().apply { allocN32Pixels(ancho, alto); erase(0) }
            Image.makeFromBitmap(b.skia).use { img -> SkCanvas(r).use { it.drawImageRect(img, de, org.jetbrains.skia.Rect.makeWH(ancho.toFloat(), alto.toFloat()), SUAVE, null, true) } }
            r.setImmutable()
            return Bitmap(r)
        }

        fun de(img: Image): Bitmap = Bitmap(SkBitmap.makeFromImage(img).apply { setImmutable() })
    }
}

object BitmapFactory {
    class Options {
        var inJustDecodeBounds = false
        var inSampleSize = 1
        var inPreferredConfig = Bitmap.Config.ARGB_8888
        var outWidth = -1
        var outHeight = -1
    }

    fun decodeByteArray(b: ByteArray, desde: Int, n: Int, o: Options? = null): Bitmap? = try {
        Image.makeFromEncoded(if (desde == 0 && n == b.size) b else b.copyOfRange(desde, desde + n)).use { img ->
            o?.outWidth = img.width; o?.outHeight = img.height
            if (o?.inJustDecodeBounds == true) null else {
                val x = Bitmap.de(img)
                val m = o?.inSampleSize ?: 1
                if (m > 1) Bitmap.createScaledBitmap(x, (img.width / m).coerceAtLeast(1), (img.height / m).coerceAtLeast(1), true) else x
            }
        }
    } catch (_: Exception) { null }

    fun decodeStream(s: InputStream?, margen: Any? = null, o: Options? = null): Bitmap? = s?.readBytes()?.let { decodeByteArray(it, 0, it.size, o) }
    fun decodeFile(ruta: String, o: Options? = null): Bitmap? = File(ruta).takeIf { it.isFile }?.readBytes()?.let { decodeByteArray(it, 0, it.size, o) }
}

object Color {
    const val BLACK = 0xFF000000.toInt()
    const val WHITE = 0xFFFFFFFF.toInt()
    const val TRANSPARENT = 0
    fun red(c: Int) = c shr 16 and 0xFF
    fun green(c: Int) = c shr 8 and 0xFF
    fun blue(c: Int) = c and 0xFF
    fun alpha(c: Int) = c ushr 24
    fun argb(a: Int, r: Int, g: Int, b: Int) = (a shl 24) or (r shl 16) or (g shl 8) or b
    fun rgb(r: Int, g: Int, b: Int) = argb(255, r, g, b)

    fun colorToHSV(c: Int, hsv: FloatArray) {
        val r = red(c) / 255f; val g = green(c) / 255f; val b = blue(c) / 255f
        val max = maxOf(r, g, b); val d = max - minOf(r, g, b)
        hsv[0] = when { d == 0f -> 0f; max == r -> 60f * (((g - b) / d + 6f) % 6f); max == g -> 60f * ((b - r) / d + 2f); else -> 60f * ((r - g) / d + 4f) }
        hsv[1] = if (max == 0f) 0f else d / max
        hsv[2] = max
    }

    fun HSVToColor(hsv: FloatArray): Int {
        val h = ((hsv[0] % 360f + 360f) % 360f) / 60f; val s = hsv[1].coerceIn(0f, 1f); val v = hsv[2].coerceIn(0f, 1f)
        val c = v * s; val x = c * (1 - kotlin.math.abs(h % 2 - 1)); val m = v - c
        val (r, g, b) = when (h.toInt()) { 0 -> Triple(c, x, 0f); 1 -> Triple(x, c, 0f); 2 -> Triple(0f, c, x); 3 -> Triple(0f, x, c); 4 -> Triple(x, 0f, c); else -> Triple(c, 0f, x) }
        fun n(k: Float) = ((k + m) * 255 + 0.5f).toInt()
        return rgb(n(r), n(g), n(b))
    }
}

class Rect(var left: Int, var top: Int, var right: Int, var bottom: Int) { constructor() : this(0, 0, 0, 0); fun width() = right - left; fun height() = bottom - top }
class RectF(var left: Float, var top: Float, var right: Float, var bottom: Float) {
    constructor(r: RectF) : this(r.left, r.top, r.right, r.bottom)
    fun width() = right - left
    fun height() = bottom - top
    internal val sk get() = org.jetbrains.skia.Rect.makeLTRB(left, top, right, bottom)
}

class Path {
    enum class Direction { CW, CCW }
    internal val sk = org.jetbrains.skia.PathBuilder()
    fun addRect(l: Float, t: Float, r: Float, b: Float, d: Direction) { sk.addRect(org.jetbrains.skia.Rect.makeLTRB(l, t, r, b), PathDirection.CLOCKWISE) }
    fun rewind() { sk.reset() }
    fun addCircle(x: Float, y: Float, r: Float, d: Direction) { sk.addCircle(x, y, r, PathDirection.CLOCKWISE) }
    fun addRoundRect(r: RectF, rx: Float, ry: Float, d: Direction) { sk.addRRect(RRect.makeLTRB(r.left, r.top, r.right, r.bottom, rx, ry), PathDirection.CLOCKWISE) }
    fun moveTo(x: Float, y: Float) { sk.moveTo(x, y) }
    fun lineTo(x: Float, y: Float) { sk.lineTo(x, y) }
    fun close() { sk.closePath() }
}

open class Shader(private val base: org.jetbrains.skia.Shader) {
    enum class TileMode { CLAMP }
    internal var sk = base
        private set
    fun setLocalMatrix(m: Matrix) { sk = base.makeWithLocalMatrix(m.sk) }
}
class LinearGradient(x0: Float, y0: Float, x1: Float, y1: Float, c: IntArray, donde: FloatArray?, m: Shader.TileMode) :
    Shader(org.jetbrains.skia.Shader.makeLinearGradient(x0, y0, x1, y1, tonos(c, donde))) {
    constructor(x0: Float, y0: Float, x1: Float, y1: Float, a: Int, b: Int, m: TileMode) : this(x0, y0, x1, y1, intArrayOf(a, b), null, m)
}
class RadialGradient(x: Float, y: Float, r: Float, c: IntArray, donde: FloatArray?, m: Shader.TileMode) : Shader(org.jetbrains.skia.Shader.makeRadialGradient(x, y, r, tonos(c, donde))) {
    constructor(x: Float, y: Float, r: Float, a: Int, b: Int, m: TileMode) : this(x, y, r, intArrayOf(a, b), null, m)
}
private fun tonos(c: IntArray, donde: FloatArray?) = org.jetbrains.skia.Gradient(org.jetbrains.skia.Gradient.Colors(Array(c.size) { org.jetbrains.skia.Color4f(c[it]) }, donde, org.jetbrains.skia.FilterTileMode.CLAMP))

/** Escalar y mover, que es lo que se usa. */
class Matrix {
    internal var sk = org.jetbrains.skia.Matrix33.IDENTITY
    fun setScale(x: Float, y: Float) { sk = org.jetbrains.skia.Matrix33.makeScale(x, y) }
    fun postTranslate(x: Float, y: Float): Boolean { sk = org.jetbrains.skia.Matrix33.makeTranslate(x, y).makeConcat(sk); return true }
}

object PorterDuff { enum class Mode { CLEAR } }
class PorterDuffXfermode(val modo: PorterDuff.Mode)

class Typeface(internal val sk: org.jetbrains.skia.Typeface?) {
    companion object {
        const val NORMAL = 0
        const val BOLD = 1
        val SANS_SERIF = create("sans-serif", NORMAL)
        fun create(familia: String, estilo: Int): Typeface {
            val e = if (estilo == BOLD) org.jetbrains.skia.FontStyle.BOLD else org.jetbrains.skia.FontStyle.NORMAL
            val m = org.jetbrains.skia.FontMgr.default
            return Typeface(listOf("Segoe UI", "Inter", "DejaVu Sans", null).firstNotNullOfOrNull { m.matchFamilyStyle(it, e) })
        }
    }
}

open class Paint(banderas: Int = 0) {
    enum class Align { LEFT, CENTER, RIGHT }
    enum class Style { FILL, STROKE }
    enum class Cap { BUTT, ROUND }
    var color = Color.BLACK
    var alpha: Int
        get() = color ushr 24
        set(v) { color = (color and 0xFFFFFF) or (v.coerceIn(0, 255) shl 24) }
    var style = Style.FILL
    var strokeWidth = 0f
    var strokeCap = Cap.BUTT
    private var conShader: Shader? = null
    /** Como en Android: se lee sin comprobar, porque quien lo lee lo ha puesto. */
    var shader: Shader
        get() = conShader!!
        set(v) { conShader = v }
    var xfermode: PorterDuffXfermode? = null
    var textSize = 12f
    var textAlign = Align.LEFT
    var typeface: Typeface? = null
    var letterSpacing = 0f
    /** «'wght' 800»: el eje de las fuentes variables. */
    var fontVariationSettings: String? = null

    internal var sombra: org.jetbrains.skia.paragraph.Shadow? = null
    fun setShadowLayer(radio: Float, x: Float, y: Float, c: Int) { sombra = org.jetbrains.skia.paragraph.Shadow(c, x, y, radio * 0.57735 + 0.5) }

    internal fun <T> usar(f: (org.jetbrains.skia.Paint) -> T): T = org.jetbrains.skia.Paint().use { p ->
        p.isAntiAlias = true
        p.color = this.color
        p.shader = conShader?.sk
        if (style == Style.STROKE) {
            p.mode = org.jetbrains.skia.PaintMode.STROKE; p.strokeWidth = strokeWidth
            p.strokeCap = if (strokeCap == Cap.ROUND) org.jetbrains.skia.PaintStrokeCap.ROUND else org.jetbrains.skia.PaintStrokeCap.BUTT
        }
        if (xfermode != null) p.blendMode = org.jetbrains.skia.BlendMode.CLEAR
        f(p)
    }

    internal fun fuente(): org.jetbrains.skia.Font {
        val peso = fontVariationSettings?.substringAfterLast(' ')?.toFloatOrNull()
        val t = typeface?.sk?.let { if (peso != null) it.makeClone(org.jetbrains.skia.FontVariation("wght", peso)) else it }
        return org.jetbrains.skia.Font(t, textSize).apply { isSubpixel = true }
    }

    /** Letra a letra si hay espaciado, que Skia no da hecho. */
    fun measureText(s: String): Float = fuente().use { it.measureTextWidth(s) } + letterSpacing * textSize * s.length

    companion object { const val ANTI_ALIAS_FLAG = 1; const val FILTER_BITMAP_FLAG = 2; const val DITHER_FLAG = 4; const val SUBPIXEL_TEXT_FLAG = 128 }
}

class Canvas(private val sk: SkCanvas) {
    constructor(b: Bitmap) : this(SkCanvas(b.skia))
    val skia: SkCanvas get() = sk
    fun scale(x: Float, y: Float) { sk.scale(x, y) }
    fun translate(x: Float, y: Float) { sk.translate(x, y) }
    fun clipRect(l: Float, t: Float, r: Float, b: Float) { sk.clipRect(org.jetbrains.skia.Rect.makeLTRB(l, t, r, b)) }
    fun clipOutPath(p: Path) { sk.clipPath(p.sk.snapshot(), org.jetbrains.skia.ClipMode.DIFFERENCE, true) }
    fun drawLine(x0: Float, y0: Float, x1: Float, y1: Float, p: Paint) { p.usar { sk.drawLine(x0, y0, x1, y1, it) } }
    fun drawLines(l: FloatArray, desde: Int, n: Int, p: Paint) { p.usar { sk.drawLines(if (desde == 0 && n == l.size) l else l.copyOfRange(desde, desde + n), it) } }
    fun save() = sk.save()
    fun restore() { sk.restore() }
    fun saveLayerAlpha(r: RectF, alfa: Int): Int = org.jetbrains.skia.Paint().use { p -> p.alpha = alfa; sk.saveLayer(r.sk, p) }
    fun clipPath(p: Path) { sk.clipPath(p.sk.snapshot(), true) }
    fun drawColor(c: Int) { sk.drawPaint(org.jetbrains.skia.Paint().apply { color = c }) }
    fun drawCircle(x: Float, y: Float, r: Float, p: Paint) { p.usar { sk.drawCircle(x, y, r, it) } }
    fun drawRect(r: RectF, p: Paint) { p.usar { sk.drawRect(r.sk, it) } }
    fun drawRect(l: Float, t: Float, r: Float, b: Float, p: Paint) = drawRect(RectF(l, t, r, b), p)
    fun drawRoundRect(r: RectF, rx: Float, ry: Float, p: Paint) { p.usar { sk.drawRRect(RRect.makeLTRB(r.left, r.top, r.right, r.bottom, rx, ry), it) } }
    fun drawPath(q: Path, p: Paint) { p.usar { sk.drawPath(q.sk.snapshot(), it) } }
    fun drawBitmap(b: Bitmap, de: Rect?, a: RectF, p: Paint?) {
        val img = b.hecha ?: Image.makeFromBitmap(b.skia).also { b.hecha = it }
        val zona = if (de == null) org.jetbrains.skia.Rect.makeWH(b.width.toFloat(), b.height.toFloat()) else org.jetbrains.skia.Rect.makeLTRB(de.left.toFloat(), de.top.toFloat(), de.right.toFloat(), de.bottom.toFloat())
        fun poner(q: org.jetbrains.skia.Paint?) = sk.drawImageRect(img, zona, a.sk, FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), q, true)
        if (p == null) poner(null) else p.usar { poner(it) }
    }
    fun drawText(s: String, x: Float, y: Float, p: Paint) {
        val ancho = p.measureText(s)
        var x0 = when (p.textAlign) { Paint.Align.LEFT -> x; Paint.Align.CENTER -> x - ancho / 2; Paint.Align.RIGHT -> x - ancho }
        p.fuente().use { f -> p.usar { q ->
            if (p.letterSpacing == 0f) sk.drawString(s, x0, y, f, q)
            else for (c in s) { sk.drawString(c.toString(), x0, y, f, q); x0 += f.measureTextWidth(c.toString()) + p.letterSpacing * p.textSize }
        } }
    }
}

// ---------- Efectos ----------

class RuntimeShader(sksl: String) {
    internal val constructor = org.jetbrains.skia.RuntimeShaderBuilder(org.jetbrains.skia.RuntimeEffect.makeForShader(sksl))
    fun setFloatUniform(n: String, a: Float) = constructor.uniform(n, a)
    fun setFloatUniform(n: String, a: Float, b: Float) = constructor.uniform(n, a, b)
}

class RenderEffect internal constructor(val sk: org.jetbrains.skia.ImageFilter) {
    companion object {
        fun createRuntimeShaderEffect(s: RuntimeShader, contenido: String) = RenderEffect(org.jetbrains.skia.ImageFilter.makeRuntimeShader(s.constructor, contenido, null))
        fun createBlurEffect(x: Float, y: Float, m: Shader.TileMode) = RenderEffect(org.jetbrains.skia.ImageFilter.makeBlur(x / 2 + 0.5f, y / 2 + 0.5f, org.jetbrains.skia.FilterTileMode.CLAMP))
        fun createChainEffect(fuera: RenderEffect, dentro: RenderEffect) = RenderEffect(org.jetbrains.skia.ImageFilter.makeCompose(fuera.sk, dentro.sk))
    }
}
