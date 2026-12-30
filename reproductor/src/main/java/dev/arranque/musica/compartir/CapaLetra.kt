package dev.arranque.musica.compartir

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import androidx.annotation.OptIn
import androidx.media3.common.OverlaySettings
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.StaticOverlaySettings

/** [LetraTarjeta] encima del vídeo al montarlo, con su borde de arriba en `arriba` (puntos de la tarjeta). */
@OptIn(UnstableApi::class)
internal class CapaLetra(private val letra: LetraTarjeta, arriba: Float) : BitmapOverlay() {
    private val b = Bitmap.createBitmap(TarjetaCancion.ANCHO, LetraTarjeta.ALTO, Bitmap.Config.ARGB_8888)
    private val lienzo = Canvas(b)
    private var pintada: Int? = null
    // El eje va de -1 a 1, con la y hacia arriba; el centro de la banda, en su sitio.
    private val sitio = StaticOverlaySettings.Builder().setBackgroundFrameAnchor(0f, 1f - 2f * (arriba + LetraTarjeta.ALTO / 2f) / TarjetaCancion.ALTO).build()

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val ms = presentationTimeUs / 1_000
        val f = letra.firma(ms)
        if (f != pintada) {
            pintada = f
            lienzo.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            letra.pintar(lienzo, ms)
        }
        return b
    }

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings = sitio
}
