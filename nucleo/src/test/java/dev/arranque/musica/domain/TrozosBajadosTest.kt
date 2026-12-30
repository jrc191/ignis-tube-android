package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrozosBajadosTest {
    @Test fun seJuntanLleguenComoLleguen() {
        val t = TrozosBajados(100)
        t.anadir(50, 60); t.anadir(0, 10); t.anadir(80, 100)
        assertEquals(listOf(10L, 5L, 0L, 0L, 1L), listOf(0L, 5L, 10L, 49L, 99L).map(t::seguidos))
        assertEquals(listOf(50L, 80L, 80L, 100L), listOf(0L, 50L, 70L, 80L).map(t::siguiente))
        assertFalse(t.entero)
        t.anadir(10, 50); assertEquals(60L, t.seguidos(0))
        t.anadir(55, 85); assertTrue(t.entero)
        assertEquals(100L, t.seguidos(0))
        t.anadir(20, 30); t.anadir(5, 5); assertTrue(t.entero)
    }

    @Test fun todoAlAzarSaleIgualQueUnaListaDeBytes() {
        val r = java.util.Random(7)
        repeat(200) {
            val n = 40; val b = BooleanArray(n); val t = TrozosBajados(n.toLong())
            repeat(12) {
                val a = r.nextInt(n); val z = a + r.nextInt(n - a + 1)
                for (i in a until z) b[i] = true
                t.anadir(a.toLong(), z.toLong())
                for (i in 0 until n) {
                    var s = 0; while (i + s < n && b[i + s]) s++
                    assertEquals(s.toLong(), t.seguidos(i.toLong()))
                }
                assertEquals(b.all { x -> x }, t.entero)
            }
        }
    }

    @Test fun cuandoSeAdelanta() {
        assertTrue(ReglasCache.adelanta(ModoAdelanto.SIEMPRE, 512, ahorro = false, dePago = true))
        assertFalse(ReglasCache.adelanta(ModoAdelanto.SIEMPRE, 512, ahorro = true, dePago = false))
        assertFalse(ReglasCache.adelanta(ModoAdelanto.CON_WIFI, 512, ahorro = false, dePago = true))
        assertFalse(ReglasCache.adelanta(ModoAdelanto.SIEMPRE, 0, ahorro = false, dePago = false))
        assertFalse(ReglasCache.adelanta(ModoAdelanto.NUNCA, 512, ahorro = false, dePago = false))
        // Guardada con menos calidad: vale con ahorro o sin conexión.
        assertEquals(listOf(true, false, true, true), listOf(ReglasCache.sirve(false, false, true), ReglasCache.sirve(true, false, true), ReglasCache.sirve(true, true, true), ReglasCache.sirve(true, false, false)))
    }

    @Test fun seBorranLasQueHaceMasQueNoSuenan() {
        val a = listOf(Triple("nueva", 40L, 30L), Triple("vieja", 40L, 10L), Triple("media", 40L, 20L))
        assertEquals(emptyList<String>(), ReglasCache.sobran(a, 120))
        assertEquals(listOf("vieja"), ReglasCache.sobran(a, 119))
        assertEquals(listOf("vieja", "media"), ReglasCache.sobran(a, 60))
        assertEquals(listOf("vieja", "media", "nueva"), ReglasCache.sobran(a, 0))
    }
}
