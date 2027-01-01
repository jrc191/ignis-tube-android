package dev.arranque.musica.red

import dev.arranque.musica.domain.Cancion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CopiasTest {
    private fun c(id: String, titulo: String, artista: String = "Vera", album: String = "Faro", ms: Long = 180_000) = Cancion(id, "u/$id", titulo, artista, album, ms, 1, "flac", "x", null)

    @Test fun laMismaCancionEnLosDosNoSeCopia() {
        val mias = listOf(c("a", "Marea"), c("b", "Intro", album = "Faro", ms = 40_000), c("d", "Pista 1", "Artista desconocido", ms = 200_000), c("e", "Sin duración", ms = 0))
        val suyas = listOf(
            c("1", "MAREA (feat. Nora)", ms = 181_500), c("2", "Intro", album = "Otro disco", ms = 42_000), c("3", "Pista 1", "Artista desconocido", ms = 202_000),
            c("4", "Pista 1", "Artista desconocido", ms = 200_300), c("5", "Marea", "Otra"), c("6", "Marea", ms = 240_000), c("7", "Sin duración", ms = 0),
        )
        assertEquals(mapOf("1" to "a", "4" to "d"), Copias.gemelas(mias, suyas).mapValues { it.value.id })
    }

    @Test fun laMismaAunqueCambienElDiscoLasEtiquetasOElNombre() {
        val mias = listOf(c("a", "Marea", album = "Marea - Single", ms = 181_000), c("b", "Vera - Orilla", "Artista desconocido", "Descargas", 200_000), c("d", "Sal", album = "Faro (En directo)"), c("e", "Marea", album = "Faro", ms = 183_500))
        val suyas = listOf(
            c("1", "Marea (Official Audio)", ms = 180_000),          // el single y la del disco: la de duración más parecida
            c("2", "Orilla", ms = 201_000),                          // aquí sin etiquetas
            c("3", "Sal", album = "Faro", ms = 181_500),             // la de estudio no es el directo
            c("4", "Orilla", "Artista desconocido", ms = 200_400), c("5", "Orilla", "Artista desconocido", ms = 201_500),
        )
        assertEquals(mapOf("1" to "a", "2" to "b", "4" to "b"), Copias.gemelas(mias, suyas).mapValues { it.value.id })
    }

    @Test fun nombresValidosEnWindows() {
        assertEquals("AC_DC", Copias.nombre("AC/DC")); assertEquals("_Quién_", Copias.nombre("¿Quién?".replace('¿', '?'))); assertEquals("Vol", Copias.nombre("Vol..."))
        assertEquals("_con", Copias.nombre("con")); assertEquals("_", Copias.nombre(" . ")); assertEquals("_.._.._x", Copias.nombre("/../../x"))
        val (artista, disco, archivo) = Copias.lugar(CancionRed("1", "A: B?", "Vera", "..", 1, 3, "alac"))
        assertEquals(Triple("Vera", "_", "03 A_ B_.m4a"), Triple(artista, disco, archivo))
        assertEquals("mp3", Copias.extension("../x"))
    }

    @Test fun loCopiadoNoSeLeeDosVeces() {
        assertTrue(Copias.esCopia("C:\\Música\\Ignis Tube (del móvil)\\A\\b.mp3")); assertTrue(Copias.esCopia("primary:Music/Ignis Tube (del PC)/A/b.mp3"))
        assertFalse(Copias.esCopia("/Música/Ignis Tube/a.mp3"))
    }
}
