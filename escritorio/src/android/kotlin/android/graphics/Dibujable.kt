package android.graphics.drawable

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.RectF

/** Un dibujo hecho de una imagen (el icono de la app). */
class Drawable(private val b: Bitmap) {
    private var en = RectF(0f, 0f, 0f, 0f)
    fun setBounds(l: Int, t: Int, r: Int, a: Int) { en = RectF(l.toFloat(), t.toFloat(), r.toFloat(), a.toFloat()) }
    fun draw(c: Canvas) = c.drawBitmap(b, Rect(0, 0, b.width, b.height), en, null)
    fun toBitmap(ancho: Int, alto: Int): Bitmap = Bitmap.createScaledBitmap(b, ancho, alto, true)
}
