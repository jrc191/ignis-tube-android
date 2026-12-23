package dev.arranque.musica.red

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColaTeleTest {
    private fun cola(n: Int) = (0 until n).map { CancionMando("c$it", "Canción $it", "A") }

    @Test fun trozoAlrededorDeLaQueSuena() {
        val (t, i) = ColaTele.trozo(cola(1000), 500)
        assertEquals(ColaTele.ANTES + 1 + ColaTele.DESPUES, t.size)
        assertEquals("c500", t[i].id)
        assertEquals("c480", t.first().id)
    }

    @Test fun trozoEnLosBordes() {
        val (t, i) = ColaTele.trozo(cola(10), 2)
        assertEquals(10, t.size)
        assertEquals(2, i)
        val (fin, j) = ColaTele.trozo(cola(10), 9)
        assertEquals("c9", fin[j].id)
    }

    @Test fun sinNadaQueSuene() {
        assertTrue(ColaTele.trozo(cola(5), -1).first.isEmpty())
        assertEquals(-1, ColaTele.trozo(emptyList<CancionMando>(), 0).second)
    }

    @Test fun laFirmaCambiaConLaCola() {
        val a = ColaTele.trozo(cola(10), 0).first
        assertEquals(ColaTele.firma(a), ColaTele.firma(a.toList()))
        assertNotEquals(ColaTele.firma(a), ColaTele.firma(a.drop(1)))
    }
}
