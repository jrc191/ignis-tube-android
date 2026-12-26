package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EncuadreTest {
    private val vertical = Encuadre.entero(411f, 918f, 9f / 16)
    private val apaisado = Encuadre.entero(918f, 411f, 9f / 16)

    @Test fun enteroCabeEnLosDosSentidos() {
        assertEquals(411f, vertical.ancho, 0.1f)
        assertEquals(411f, apaisado.alto, 0.1f)
    }

    @Test fun enfocarLlenaSinCortar() {
        val e = apaisado.enfocar(0.115f, 0.315f, 0.885f, 0.558f)
        assertTrue(e.ancho * 0.77f * e.escala <= 918.1f && e.alto * 0.243f * e.escala <= 411.1f)
        assertTrue(e.escala > 3f)
        // La parte enfocada queda en el centro.
        assertEquals(0f, ((0.315f + 0.558f) / 2 - 0.5f) * e.alto * e.escala + e.y, 1f)
    }

    @Test fun elPuntoEntreLosDedosNoSeMueve() {
        val a = vertical.copy(escala = 2f)
        val b = a.mover(1.5f, 0f, 0f, 50f, -80f)
        assertEquals((50f - a.x) / a.escala, (50f - b.x) / b.escala, 0.01f)
        assertEquals((-80f - a.y) / a.escala, (-80f - b.y) / b.escala, 0.01f)
    }

    @Test fun noSeSaleDeLosBordesNiDeLosLimites() {
        assertEquals(0f, vertical.mover(1f, 500f, 500f, 0f, 0f).x, 0f)
        assertEquals(411f / 2, vertical.mover(2f, 9_000f, 0f, 0f, 0f).x, 0.1f)
        assertEquals(1f, vertical.mover(0.1f, 0f, 0f, 0f, 0f).escala, 0f)
        assertEquals(Encuadre.MAXIMA, vertical.mover(99f, 0f, 0f, 0f, 0f).escala, 0f)
    }
}
