package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EfectosTest {
    @Test
    fun sinEspacioElEstereoNoCambia() {
        val (l, r) = Efectos.ensanchar(0.4, -0.2, 0f)
        assertEquals(0.4, l, 1e-9)
        assertEquals(-0.2, r, 1e-9)
    }

    @Test
    fun elEspacioNoTocaLoQueEstaEnElCentro() {
        // Una voz en el centro (L = R) no tiene parte lateral: solo se compensa el nivel.
        val (l, r) = Efectos.ensanchar(0.5, 0.5, 1f)
        assertEquals(l, r, 1e-9)
    }

    @Test
    fun elEspacioAbreLaDiferenciaEntreCanales() {
        val (l, r) = Efectos.ensanchar(0.5, 0.1, 1f)
        val antes = 0.5 - 0.1
        assertTrue("con espacio, la diferencia entre canales debe crecer", l - r > antes)
    }

    @Test
    fun elRefuerzoDeGravesDejaMargen() {
        assertEquals(-3f, Efectos.margenGravesDb(6f), 1e-6f)
        assertEquals(-Efectos.MAX_GRAVES / 2f, Efectos.margenGravesDb(40f), 1e-6f)
        assertEquals(0f, Efectos.margenGravesDb(0f), 1e-6f)
    }

    @Test
    fun losEfectosViajanConElPerfilDeCadaSalida() {
        val a = AjustesAudio(eqPorSalida = true, graves = 6f, crossfeed = true, salidaActual = TipoSalida.CABLE)
        val enAltavoz = a.cambiarSalida(TipoSalida.ALTAVOZ).copy(graves = 0f, crossfeed = false)
        val deVuelta = enAltavoz.cambiarSalida(TipoSalida.CABLE)
        assertEquals(6f, deVuelta.graves, 1e-6f)
        assertEquals(true, deVuelta.crossfeed)
    }
}
