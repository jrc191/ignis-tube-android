package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class FranjasVideoTest {
    private val w = 160; private val h = 90
    private fun imagen(semilla: Int, arriba: Int = 0, abajo: Int = 0, lados: Int = 0) = IntArray(w * h) { i ->
        val y = i / w; val x = i % w
        if (y < arriba || y >= h - abajo || x < lados || x >= w - lados) (i * 7) % 16 else 60 + (i * semilla) % 150
    }

    @Test fun formatoDeCine() { val f = FranjasVideo.medir(listOf(imagen(3, 10, 10), imagen(5, 10, 10), imagen(7, 11, 10)), w, h); assertEquals(11f / h, f.alto, 0.001f); assertEquals(0f, f.ancho, 0f) }
    @Test fun aLosLados() { val f = FranjasVideo.medir(listOf(imagen(3, lados = 20), imagen(5, lados = 20)), w, h); assertEquals(21f / w, f.ancho, 0.001f); assertEquals(0f, f.alto, 0f) }
    @Test fun sinFranjas() = assertEquals(Franjas.NINGUNA, FranjasVideo.medir(listOf(imagen(3), imagen(5), imagen(7)), w, h))
    @Test fun unaEscenaOscuraNoEsUnaFranja() {
        assertEquals("solo arriba", Franjas.NINGUNA, FranjasVideo.medir(listOf(imagen(3, 20), imagen(5, 20)), w, h))
        assertEquals("solo en una", Franjas.NINGUNA, FranjasVideo.medir(listOf(imagen(3, 10, 10), imagen(5)), w, h))
        assertEquals("todo negro menos una", Franjas.NINGUNA, FranjasVideo.medir(listOf(IntArray(w * h), IntArray(w * h), imagen(3, 10, 10)), w, h))
    }
}
