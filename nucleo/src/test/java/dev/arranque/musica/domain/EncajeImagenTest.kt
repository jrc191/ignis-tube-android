package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EncajeImagenTest {
    /** Qué parte del hueco se llena y qué parte de la imagen se ve, a lo ancho y a lo alto. */
    private fun ver(a: Float, h: Float, ha: Float, hh: Float): List<Float> = EncajeImagen.escala(a, h, ha, hh).let { e -> listOf(a * e / ha, h * e / hh) }

    @Test fun loNormalLlenaLaVentana() {
        for ((w, h) in listOf(1920f to 1080f, 1920f to 1000f, 1200f to 750f)) assertTrue("$w x $h", ver(1920f, 1080f, w, h).all { it >= 0.999f })
    }

    @Test fun nuncaSePierdeMasDeUnPoco() {
        // Antiguo (4:3), cuadrado, vertical, cine; y el vídeo normal en el cuadro de al lado y en una ventana muy ancha.
        val casos = listOf(listOf(640f, 480f, 1920f, 1000f), listOf(900f, 900f, 1920f, 1000f), listOf(608f, 1080f, 1920f, 1000f), listOf(1920f, 804f, 1400f, 900f), listOf(1920f, 1080f, 720f, 720f), listOf(1920f, 1080f, 2560f, 900f))
        for ((a, h, ha, hh) in casos) assertEquals("$a x $h", 1 / (1 - EncajeImagen.RECORTE), ver(a, h, ha, hh).max(), 0.001f)
    }

    @Test fun enVerticalLlenaComoEnElMovil() = assertTrue(ver(1920f, 1080f, 400f, 800f).all { it >= 0.999f })
}
