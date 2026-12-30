package dev.arranque.musica.escena

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.arranque.musica.domain.EncajeImagen
import dev.arranque.musica.domain.Franjas

/** Una imagen que llena su sitio sin recortarla de más ([EncajeImagen]); lo que quede libre lo ocupa ella misma, desenfocada. */
@Composable
internal fun ImagenEncajada(b: Bitmap, modifier: Modifier) {
    val imagen = remember(b) { b.asImageBitmap() }
    val fondo = remember(b) { Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(b, 96, 96, true), 16, 16, true).asImageBitmap() }
    Canvas(modifier.clipToBounds()) { encajar(imagen, fondo) }
}

/** Dibuja `b` (sin sus `franjas`) encajada y, si no llena, `fondo` detrás: la misma imagen en muy pequeño, que al ampliarla sale desenfocada. */
internal fun DrawScope.encajar(b: ImageBitmap, fondo: ImageBitmap?, franjas: Franjas = Franjas.NINGUNA) {
    val x0 = b.width * franjas.ancho; val y0 = b.height * franjas.alto
    val w = b.width - 2 * x0; val h = b.height - 2 * y0
    val e = EncajeImagen.escala(w, h, size.width, size.height)
    // Lo que se ve de la imagen y dónde cae.
    val cw = minOf(w, size.width / e); val ch = minOf(h, size.height / e)
    val dw = cw * e; val dh = ch * e
    if (fondo != null && (dw < size.width - 1 || dh < size.height - 1)) {
        val f = maxOf(size.width / fondo.width, size.height / fondo.height)
        val fw = (size.width / f).toInt().coerceIn(1, fondo.width); val fh = (size.height / f).toInt().coerceIn(1, fondo.height)
        drawImage(
            fondo, IntOffset((fondo.width - fw) / 2, (fondo.height - fh) / 2), IntSize(fw, fh),
            dstSize = IntSize(size.width.toInt() + 1, size.height.toInt() + 1), filterQuality = FilterQuality.High,
        )
        drawRect(Color.Black, alpha = 0.4f)
    }
    drawImage(
        b, IntOffset((x0 + (w - cw) / 2).toInt(), (y0 + (h - ch) / 2).toInt()), IntSize(cw.toInt().coerceAtLeast(1), ch.toInt().coerceAtLeast(1)),
        IntOffset(((size.width - dw) / 2).toInt(), ((size.height - dh) / 2).toInt()), IntSize(dw.toInt() + 1, dh.toInt() + 1),
        // Al ampliar, la mejor; al reducir, la rápida basta.
        filterQuality = if (e > 1.05f) FilterQuality.High else FilterQuality.Low,
    )
}
