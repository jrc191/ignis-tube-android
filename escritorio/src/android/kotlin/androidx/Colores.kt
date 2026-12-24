package androidx.core.graphics

import android.graphics.Color

object ColorUtils {
    fun blendARGB(a: Int, b: Int, t: Float): Int {
        fun m(x: Int, y: Int) = (x * (1 - t) + y * t).toInt()
        return Color.argb(m(Color.alpha(a), Color.alpha(b)), m(Color.red(a), Color.red(b)), m(Color.green(a), Color.green(b)), m(Color.blue(a), Color.blue(b)))
    }
    fun setAlphaComponent(c: Int, a: Int): Int = (c and 0xFFFFFF) or (a.coerceIn(0, 255) shl 24)
}
