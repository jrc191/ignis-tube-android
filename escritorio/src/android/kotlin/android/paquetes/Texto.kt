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
