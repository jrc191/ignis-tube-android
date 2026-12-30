@file:Suppress("unused")

package android.text

class TextPaint(b: Int = 0) : android.graphics.Paint(b)
object TextUtils {
    enum class TruncateAt { END }
    fun ellipsize(s: CharSequence, p: TextPaint, ancho: Float, donde: TruncateAt): CharSequence {
        if (p.measureText(s.toString()) <= ancho) return s
        var n = s.length
        while (n > 0 && p.measureText(s.substring(0, n) + "…") > ancho) n--
        return s.substring(0, n).trimEnd() + "…"
    }
}

interface Spanned : CharSequence { companion object { const val SPAN_EXCLUSIVE_EXCLUSIVE = 33 } }
class SpannableString(private val s: CharSequence) : Spanned, CharSequence by s {
    internal val tramos = ArrayList<Triple<android.text.style.ForegroundColorSpan, Int, Int>>()
    fun setSpan(que: android.text.style.ForegroundColorSpan, desde: Int, hasta: Int, modo: Int) { tramos += Triple(que, desde, hasta) }
    override fun toString() = s.toString()
}

interface Layout {
    enum class Alignment { ALIGN_CENTER }
    companion object { const val BREAK_STRATEGY_BALANCED = 2 }
}

/** Texto centrado en varias líneas; lo compone Skia, que también encuentra fuente para otros alfabetos y emojis. */
class StaticLayout private constructor(private val p: org.jetbrains.skia.paragraph.Paragraph, private val x: Float) : Layout {
    val height: Int = kotlin.math.ceil(p.height).toInt()
    val lineCount: Int = p.lineNumber.toInt()
    fun draw(c: android.graphics.Canvas) = p.paint(c.skia, x, 0f)

    class Builder private constructor(private val texto: CharSequence, private val pincel: TextPaint, private val ancho: Int) {
        private var lineas = Int.MAX_VALUE
        private var repartido = false
        fun setAlignment(a: Layout.Alignment) = this
        fun setIncludePad(v: Boolean) = this
        fun setBreakStrategy(n: Int) = apply { repartido = n == Layout.BREAK_STRATEGY_BALANCED }
        fun setMaxLines(n: Int) = apply { lineas = n }
        fun setEllipsize(d: TextUtils.TruncateAt) = this

        private fun parrafo(): org.jetbrains.skia.paragraph.Paragraph {
            fun estilo(color: Int) = org.jetbrains.skia.paragraph.TextStyle().also { e ->
                e.setFontFamilies(arrayOf(FAMILIA)); e.fontSize = pincel.textSize; e.color = color; e.letterSpacing = pincel.letterSpacing * pincel.textSize
                pincel.sombra?.let { e.addShadow(it) }
            }
            val letras = org.jetbrains.skia.paragraph.TypefaceFontProvider()
            pincel.fuente().typeface?.let { letras.registerTypeface(it, FAMILIA) }
            val fuentes = org.jetbrains.skia.paragraph.FontCollection().setAssetFontManager(letras).setDefaultFontManager(org.jetbrains.skia.FontMgr.default)
            val forma = org.jetbrains.skia.paragraph.ParagraphStyle().apply {
                alignment = org.jetbrains.skia.paragraph.Alignment.CENTER
                if (lineas != Int.MAX_VALUE) { maxLinesCount = lineas; ellipsis = "…" }
                textStyle = estilo(pincel.color)
            }
            val b = org.jetbrains.skia.paragraph.ParagraphBuilder(forma, fuentes)
            val t = texto.toString()
            var i = 0
            for ((color, desde, hasta) in (texto as? SpannableString)?.tramos.orEmpty()) {
                if (desde > i) b.addText(t.substring(i, desde))
                b.pushStyle(estilo(color.color)).addText(t.substring(desde, hasta)).popStyle()
                i = hasta
            }
            if (i < t.length) b.addText(t.substring(i))
            return b.build()
        }

        fun build(): StaticLayout {
            val p = parrafo().layout(ancho.toFloat())
            if (!repartido || p.lineNumber < 2 || p.didExceedMaxLines()) return StaticLayout(p, 0f)
            // Líneas de largo parecido: lo más estrecho que se puede sin que salga otra línea.
            val n = p.lineNumber
            var no = ancho / 2; var si = ancho
            while (si - no > 8) { val m = (no + si) / 2; if (p.layout(m.toFloat()).lineNumber <= n) si = m else no = m }
            p.layout(si.toFloat())
            return StaticLayout(p, (ancho - si) / 2f)
        }

        companion object {
            private const val FAMILIA = "letra"
            fun obtain(t: CharSequence, desde: Int, hasta: Int, p: TextPaint, ancho: Int) = Builder(t, p, ancho)
        }
    }
}
