package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LectorLrcTest {
    private fun <T> hay(x: T?): T { assertNotNull(x); return x!! }

    @Test
    fun lrcNormalSinPalabras() {
        val l = hay(LectorLrc.leer("[00:01.00] Hola mundo\n[00:03.50] Adiós"))
        assertTrue(l.sincronizada)
        assertFalse(l.porPalabras)
        assertEquals(listOf(1000L, 3500L), l.lineas.map { it.ms })
        assertEquals("Hola mundo", l.lineas[0].texto)
        assertTrue(l.lineas[0].palabras.isEmpty())
    }

    @Test
    fun lrcMejoradoLimpiaElTextoYGuardaLasPalabras() {
        val l = hay(LectorLrc.leer("[00:12.00] <00:12.00> Hola <00:12.50> mundo <00:13.20>\n[00:14.00]<00:14.00>Otra <00:14.40>línea"))
        assertTrue(l.porPalabras)
        val v = l.lineas[0]
        assertEquals("Hola mundo", v.texto)
        assertEquals(listOf(12_000L, 12_500L), v.palabras.map { it.ms })
        assertEquals("Hola mundo", v.palabras.joinToString("") { it.texto })
        assertEquals("Otra línea", l.lineas[1].texto)
    }

    @Test
    fun palabrasSonadasSegunLaPosicion() {
        val l = hay(LectorLrc.leer("[00:12.00] <00:12.00> Hola <00:12.50> mundo <00:13.00> otra"))
        val v = l.lineas[0]
        assertEquals(0, l.palabrasSonadas(v, 11_999))
        assertEquals(1, l.palabrasSonadas(v, 12_100))
        assertEquals(2, l.palabrasSonadas(v, 12_500))
        assertEquals(3, l.palabrasSonadas(v, 20_000))
    }

    @Test
    fun elDesfaseTambienMueveLasPalabras() {
        val l = hay(LectorLrc.leer("[offset:+500]\n[00:01.00] <00:01.00> a <00:01.50> b"))
        assertEquals(1500L, l.lineas[0].ms)
        assertEquals(listOf(1500L, 2000L), l.lineas[0].palabras.map { it.ms })
    }
}
