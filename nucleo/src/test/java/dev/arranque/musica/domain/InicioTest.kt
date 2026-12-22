package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InicioTest {
    private fun c(i: Int, artista: String, album: String) = Cancion("$i", "content://$i", "T$i", artista, album, 1000, 1, "mp3", "content://", null)
    private val todas = listOf(c(1, "Feid", "A"), c(2, "Feid", "A"), c(3, "Rema", "B"), c(4, "Quevedo", "Álbum desconocido"))
    private val favoritas = Mix("auto:favoritas", "Tus favoritas", "", todas)
    private val nuevas = Mix("auto:nuevas", "Recién añadidas", "", todas)

    private fun nombres(l: List<AccesoInicio>) = l.map {
        when (it) {
            is AccesoInicio.DeMix -> it.mix.titulo
            is AccesoInicio.DeLista -> it.lista.nombre
            is AccesoInicio.DeAlbum -> "disco ${it.nombre}"
            is AccesoInicio.DeArtista -> "de ${it.nombre}"
        }
    }

    @Test fun mezclaPorTurnosConLasFavoritasPrimero() {
        val r = ResumenEscucha(recientes = todas, topArtistas = listOf("Feid" to 9L, "Nadie" to 8L, "Rema" to 5L))
        val listas = listOf(ListaReproduccion(1, "Coche", 3), ListaReproduccion(2, "Vacía", 0))
        // «Vacía» no tiene canciones, «Nadie» no está en la biblioteca y el álbum desconocido no es un álbum.
        assertEquals(listOf("Tus favoritas", "Coche", "disco A", "de Feid", "disco B", "de Rema"), nombres(AccesosInicio.elegir(listOf(nuevas, favoritas), listas, r, todas)))
    }

    @Test fun completaConMixesYVaEnPares() {
        assertEquals(listOf("Tus favoritas", "Recién añadidas"), nombres(AccesosInicio.elegir(listOf(nuevas, favoritas), emptyList(), ResumenEscucha(), todas)))
        assertTrue(AccesosInicio.elegir(listOf(favoritas), emptyList(), ResumenEscucha(), todas).isEmpty())
        val muchas = (1L..20L).map { ListaReproduccion(it, "L$it", 1) }
        assertEquals(8, AccesosInicio.elegir(emptyList(), muchas, ResumenEscucha(), todas).size)
    }

    @Test fun elFiltroSeparaLoPropioDeYouTube() {
        assertTrue(SeccionInicio.entries.all { FiltroInicio.TODO.deja(it) })
        assertTrue(FiltroInicio.TU_MUSICA.deja(SeccionInicio.MIXES))
        assertFalse(FiltroInicio.TU_MUSICA.deja(SeccionInicio.RADIOS))
        assertFalse(FiltroInicio.DESCUBRIR.deja(SeccionInicio.ACCESOS))
    }
}
