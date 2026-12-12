package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VersoEnTrozosTest {
    private val largo = "Los videos en hidden, te doy contenido pa' que no te olvides de mí"

    @Test
    fun versoCortoNoSeParte() {
        assertEquals(listOf("Hola, ¿qué tal?"), trozosDeVerso("  Hola,   ¿qué tal? ", 34))
    }

    @Test
    fun versoLargoSeParteEntrePalabrasYSinPerderNada() {
        val trozos = trozosDeVerso(largo, 34)
        assertTrue(trozos.size >= 2)
        assertTrue(trozos.all { it.length <= 34 })
        assertEquals(largo, trozos.joinToString(" "))
        // Repartidos: el último no se queda en una o dos palabras.
        assertEquals(listOf("Los videos en hidden,", "te doy contenido pa'", "que no te olvides de mí"), trozos)
    }

    @Test
    fun sinTiemposPorPalabraAvanzaConElTiempoDelVerso() {
        val letra = Letra(listOf(LineaLetra(10_000, largo), LineaLetra(16_000, "Siguiente")), sincronizada = true)
        val alPrincipio = letra.trozoQueSuena(0, 10_200, 34)!!
        val alFinal = letra.trozoQueSuena(0, 15_000, 34)!!
        assertTrue(alPrincipio, alPrincipio.startsWith("Los videos") && alPrincipio.endsWith("…"))
        assertTrue(alFinal, alFinal.startsWith("…") && alFinal.endsWith("de mí"))
    }

    @Test
    fun conTiemposPorPalabraMandaLaPalabraQueSuena() {
        val palabras = largo.split(' ').mapIndexed { i, p -> PalabraLetra(10_000L + i * 400, if (i < 13) "$p " else p) }
        val letra = Letra(listOf(LineaLetra(10_000, largo, palabras)), sincronizada = true)
        assertTrue(letra.trozoQueSuena(0, 10_100, 34)!!.startsWith("Los videos"))
        // La última palabra («mí») suena a partir de 10 000 + 13·400 ms.
        assertTrue(letra.trozoQueSuena(0, 15_300, 34)!!.endsWith("de mí"))
    }
}
