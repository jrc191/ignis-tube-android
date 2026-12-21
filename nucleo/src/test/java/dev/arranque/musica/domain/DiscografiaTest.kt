package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscografiaTest {
    private fun a(id: String, anio: Int?) = AlbumEnLinea(id, "T$id", anio, null)

    @Test fun ultimoEsElDeAnioMasAlto() {
        val s = listOf(
            SeccionAlbumes("Álbumes", listOf(a("1", 2024), a("2", 2026))),
            SeccionAlbumes("Sencillos", listOf(a("3", 2026), a("4", 2025))),
        )
        assertEquals("2", Discografia.ultimoLanzamiento(s)?.id)
    }

    @Test fun ultimoSinAniosEsElPrimero() {
        assertEquals("1", Discografia.ultimoLanzamiento(listOf(SeccionAlbumes("x", listOf(a("1", null), a("2", null)))))?.id)
        assertEquals("2", Discografia.ultimoLanzamiento(listOf(SeccionAlbumes("x", listOf(a("1", null), a("2", 2000)))))?.id)
        assertNull(Discografia.ultimoLanzamiento(emptyList()))
    }

    @Test fun tipoEnEspanol() {
        assertEquals("Sencillo", Discografia.tipo("Single"))
        assertEquals("Sencillo", Discografia.tipo("Sencillo"))
        assertEquals("EP", Discografia.tipo("ep"))
        assertEquals("Álbum", Discografia.tipo("Album"))
        assertEquals("Álbum", Discografia.tipo("Álbum"))
        assertEquals("Mixtape", Discografia.tipo("Mixtape"))
        assertNull(Discografia.tipo("  "))
        assertNull(Discografia.tipo(null))
    }

    @Test fun detalle() {
        assertEquals("EP · 2026 · 5 pistas", Discografia.detalle("EP", 2026, 5))
        assertEquals("2026 · 1 pista", Discografia.detalle(null, 2026, 1))
        assertEquals("Sencillo", Discografia.detalle("Single", null, 0))
        assertEquals("", Discografia.detalle(null, null, null))
    }

    @Test fun paginasDeCinco() {
        assertEquals(listOf(5, 5, 2), Discografia.paginas((1..12).toList()).map { it.size })
        assertTrue(Discografia.paginas(emptyList<Int>()).isEmpty())
    }
}
