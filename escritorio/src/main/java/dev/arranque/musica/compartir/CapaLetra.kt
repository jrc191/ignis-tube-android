package dev.arranque.musica.compartir

import android.graphics.Bitmap
import android.graphics.Canvas
import java.io.ByteArrayOutputStream
import java.io.File

/** [LetraTarjeta] encima del vídeo al montarlo, con su borde de arriba en `arriba` (puntos de la tarjeta). */
internal class CapaLetra(private val letra: LetraTarjeta, val arriba: Float) {
    /** Un PNG detrás de otro en el mismo archivo, uno por fotograma: mpv lo lee como un vídeo transparente. */
    fun escribir(f: File, duracionMs: Long) = f.outputStream().buffered().use { salida ->
        val b = Bitmap.createBitmap(TarjetaCancion.ANCHO, LetraTarjeta.ALTO, Bitmap.Config.ARGB_8888)
        val lienzo = Canvas(b)
        var pintada: Int? = null
        var png = ByteArray(0)
        for (n in 0..duracionMs * POR_SEGUNDO / 1_000) {
            val ms = n * 1_000 / POR_SEGUNDO
            val firma = letra.firma(ms)
            // Casi todos son iguales que el anterior: solo se dibuja al cambiar de verso o de palabra.
            if (firma != pintada) {
                pintada = firma
                lienzo.skia.clear(0)
                letra.pintar(lienzo, ms)
                png = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
            }
            salida.write(png)
        }
    }

    companion object { const val POR_SEGUNDO = 30 }
}

/** El lienzo de Compose en el PC es el de Skia. */
internal fun LetraTarjeta.pintar(c: org.jetbrains.skia.Canvas, ms: Long) = pintar(Canvas(c), ms)
