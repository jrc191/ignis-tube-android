package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OrigenColaTest {
    private fun c(id: String, titulo: String = id, artista: String = "Feid", album: String = "") =
        Cancion(id, "content://$id", titulo, artista, album, 1000, 0, "mp3", "", null)

    @Test fun elAlbumDesconocidoNoEsUnAlbum() {
        assertNull(c("a", album = "Álbum desconocido").albumConocido)
        assertNull(c("a", album = "<unknown>").albumConocido)
        assertNull(c("a", album = "  ").albumConocido)
        assertEquals("FERXXOCALIPSIS", c("a", album = "FERXXOCALIPSIS").albumConocido)
    }

    @Test fun sinEtiquetarNuncaDiceAlbum() {
        val sola = OrigenCola.de(listOf(c("a", album = "Álbum desconocido")), 0, "Cola 1")
        assertEquals(OrigenCola(TipoOrigen.COLA, "Cola 1"), sola)
        val varias = listOf(c("a", album = "Álbum desconocido"), c("b", artista = "Otro", album = "Álbum desconocido"))
        assertEquals(TipoOrigen.COLA, OrigenCola.de(varias, 0, "Cola 1").tipo)
    }

    @Test fun albumSiLaVecinaEsDelMismo() {
        val cola = listOf(c("a", album = "X"), c("b", album = "X"), c("z", artista = "Otro", album = "Y"))
        assertEquals(OrigenCola(TipoOrigen.ALBUM, "X"), OrigenCola.de(cola, 0, "Cola 1"))
        assertEquals(TipoOrigen.COLA, OrigenCola.de(cola, 2, "Cola 1").tipo)
    }

    @Test fun sencilloSiElAlbumSeLlamaComoLaCancion() {
        assertEquals(TipoOrigen.SENCILLO, OrigenCola.de(listOf(c("a", titulo = "LUNA", album = "Luna")), 0, "Cola 1").tipo)
    }

    @Test fun artistaSiLasDeAlLadoSonSuyas() {
        val cola = listOf(c("a", album = "X"), c("b", artista = "Alvaro Diaz, Feid", album = "Y"))
        assertEquals(OrigenCola(TipoOrigen.ARTISTA, "Feid"), OrigenCola.de(cola, 0, "Cola 1"))
    }

    @Test fun mandaLoElegidoSiLaCancionEsDeAhi() {
        val lista = listOf(c("a", album = "X"), c("b", album = "X"))
        val elegido = OrigenElegido(OrigenCola(TipoOrigen.LISTA, "Verano"), lista)
        assertEquals("Verano", OrigenCola.de(lista, 0, "Cola 1", elegido).nombre)
        // Al acabar la lista entra la radio: esa canción ya no es de la lista.
        assertEquals(TipoOrigen.COLA, OrigenCola.de(lista + c("r", artista = "Otro"), 2, "Cola 1", elegido).tipo)
    }

    @Test fun indiceFueraDeLaCola() = assertEquals(TipoOrigen.COLA, OrigenCola.de(emptyList(), -1, "Cola 1").tipo)
}
