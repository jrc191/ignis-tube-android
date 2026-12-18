package dev.arranque.musica.red

import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.cancionEnLinea
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MandoTest {
    @Test fun colaDaLasPosteriores() {
        val c = ColaOrdenes()
        c.poner(TipoOrden.ALTERNAR)
        c.poner(TipoOrden.SIGUIENTE)
        val r = c.respuesta(1)
        assertEquals(listOf(2L), r.ordenes.map { it.seq })
        assertEquals(2L, r.ultima)
        assertTrue(c.respuesta(2).ordenes.isEmpty())
    }

    @Test fun alArrancarNoRepiteLasViejas() {
        val c = ColaOrdenes()
        c.poner(TipoOrden.REPRODUCIR)
        val r = c.respuesta(-1)
        assertTrue(r.ordenes.isEmpty())
        assertEquals(1L, r.ultima)
    }

    @Test fun colaGuardaSoloLasUltimas() {
        val c = ColaOrdenes(max = 3)
        repeat(5) { c.poner(TipoOrden.ALTERNAR) }
        assertEquals(listOf(3L, 4L, 5L), c.respuesta(0).ordenes.map { it.seq })
    }

    @Test fun tipoDesconocido() {
        assertNull(OrdenRed(1, "VOLAR").tipoOrden)
        assertEquals(TipoOrden.BUSCAR, OrdenRed(1, "BUSCAR").tipoOrden)
    }

    @Test fun cancionDeYouTubeYDelMovil() {
        val yt = cancionEnLinea("dQw4w9WgXcQ", "T", listOf("A"), "Al", 1000)
        val m = CancionMando.de(yt)
        assertEquals("dQw4w9WgXcQ", m.videoId)
        assertEquals("yt://dQw4w9WgXcQ", m.aDominio(null)?.uri)

        val local = Cancion("abc", "content://x", "T", "A", "Al", 2000, 1, "flac", "", null)
        val l = CancionMando.de(local)
        assertNull(l.videoId)
        assertNull(l.aDominio(null))
        assertEquals("http://192.168.1.2:47321/v1/audio/abc", l.aDominio("http://192.168.1.2:47321")?.uri)
        assertEquals("abc", l.aDominio("http://h:1")?.id)
    }

    @Test fun viva() {
        assertTrue(teleViva(10_000, 15_000))
        assertFalse(teleViva(10_000, 30_000))
        assertFalse(teleViva(20_000, 10_000))
    }
}
