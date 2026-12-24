@file:Suppress("unused", "UNUSED_PARAMETER")

package android.graphics

import android.content.ContentResolver
import android.net.Uri

/** Abre una foto a la medida que se pida. */
class ImageDecoder private constructor() {
    class Source(internal val r: ContentResolver, internal val u: Uri)
    class Medidas(val width: Int, val height: Int)
    class ImageInfo(val size: Medidas)
    fun interface OnHeaderDecodedListener { fun onHeaderDecoded(d: ImageDecoder, i: ImageInfo, s: Source) }
    var allocator = 0
    private var ancho = 0; private var alto = 0
    fun setTargetSize(w: Int, h: Int) { ancho = w; alto = h }

    companion object {
        const val ALLOCATOR_SOFTWARE = 1
        fun createSource(r: ContentResolver, u: Uri) = Source(r, u)
        fun decodeBitmap(s: Source, f: OnHeaderDecodedListener): Bitmap {
            val b = BitmapFactory.decodeStream(s.r.openInputStream(s.u)) ?: throw java.io.IOException("No es una imagen")
            val d = ImageDecoder()
            f.onHeaderDecoded(d, ImageInfo(Medidas(b.width, b.height)), s)
            return if (d.ancho > 0) Bitmap.createScaledBitmap(b, d.ancho, d.alto, true) else b
        }
    }
}
