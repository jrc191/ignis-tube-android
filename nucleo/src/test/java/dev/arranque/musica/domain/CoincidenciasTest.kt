package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoincidenciasTest {
    private fun local(titulo: String, artista: String, duracionMs: Long) =
        Cancion("l-$titulo", "content://musica/$titulo", titulo, artista, "", duracionMs, 0, "flac", "", null)

    private fun enLinea(titulo: String, artistas: List<String>, duracionMs: Long) =
        cancionEnLinea("abcdefghijk", titulo, artistas, null, duracionMs)

    @Test fun normalizarQuitaAcentosMayusculasYSignos() {
        assertEquals("rosalia", NombresMusica.normalizar("ROSALÍA"))
        assertEquals("despecha", NombresMusica.normalizar("Despechá!"))
        assertEquals("ac dc", NombresMusica.normalizar("AC/DC"))
        assertEquals("nino", NombresMusica.normalizar("  Niño  "))
    }

    @Test fun normalizarQuitaColaboraciones() {
        assertEquals("bad bunny", NombresMusica.normalizar("Bad Bunny feat. Jhay Cortez"))
        assertEquals("bad bunny", NombresMusica.normalizar("Bad Bunny ft. Jhay Cortez"))
        assertEquals("bad bunny", NombresMusica.normalizar("Bad Bunny featuring Jhay Cortez"))
        assertEquals("tusa", NombresMusica.normalizar("Tusa (feat. Nicki Minaj)"))
        assertEquals("tusa", NombresMusica.normalizar("Tusa [ft. Nicki Minaj]"))
        assertEquals("tusa", NombresMusica.normalizar("Tusa (with Nicki Minaj)"))
    }

    @Test fun normalizarNoCortaPalabrasQueEmpiezanIgual() {
        assertEquals("feather", NombresMusica.normalizar("Feather"))
        assertEquals("the weeknd", NombresMusica.normalizar("The Weeknd"))
    }

    @Test fun mismoArtista() {
        assertTrue(NombresMusica.mismoArtista("Rosalía", "ROSALIA"))
        assertTrue(NombresMusica.mismoArtista("Bad Bunny", "Bad Bunny feat. Drake"))
        assertFalse(NombresMusica.mismoArtista("Bad Bunny", "Bad Gyal"))
        assertFalse(NombresMusica.mismoArtista("", ""))
        assertFalse(NombresMusica.mismoArtista("!!", "??"))
    }

    @Test fun mismaCancionConDuracionCercana() {
        val l = local("Despechá", "Rosalía", 157_000)
        assertTrue(CoincidenciasEnLinea.mismaCancion(l, enLinea("DESPECHA", listOf("ROSALÍA"), 159_000)))
        assertTrue(CoincidenciasEnLinea.mismaCancion(l, enLinea("Despechá", listOf("Rosalía"), 160_000)))
        assertFalse(CoincidenciasEnLinea.mismaCancion(l, enLinea("Despechá", listOf("Rosalía"), 160_001)))
        assertFalse(CoincidenciasEnLinea.mismaCancion(l, enLinea("Despechá", listOf("Rosalía"), 200_000)))
    }

    @Test fun mismaCancionConUnArtistaEnComun() {
        val l = local("Tusa (feat. Nicki Minaj)", "Karol G, Nicki Minaj", 200_000)
        assertTrue(CoincidenciasEnLinea.mismaCancion(l, enLinea("Tusa", listOf("KAROL G"), 201_000)))
        assertTrue(CoincidenciasEnLinea.mismaCancion(l, enLinea("Tusa", listOf("Nicki Minaj", "Karol G"), 199_000)))
        assertFalse(CoincidenciasEnLinea.mismaCancion(l, enLinea("Tusa", listOf("Otro"), 200_000)))
    }

    @Test fun otroTituloNoCoincide() {
        val l = local("Hentai", "Rosalía", 160_000)
        assertFalse(CoincidenciasEnLinea.mismaCancion(l, enLinea("Despechá", listOf("Rosalía"), 160_000)))
        assertFalse(CoincidenciasEnLinea.mismaCancion(local("", "Rosalía", 0), enLinea("", listOf("Rosalía"), 0)))
    }

    @Test fun sinDuracionBastanTituloYArtista() {
        assertTrue(CoincidenciasEnLinea.mismaCancion(local("Hentai", "Rosalía", 0), enLinea("Hentai", listOf("Rosalía"), 160_000)))
        assertTrue(CoincidenciasEnLinea.mismaCancion(local("Hentai", "Rosalía", 160_000), enLinea("Hentai", listOf("Rosalía"), 0)))
    }

    @Test fun sinDuplicadosConservaElOrden() {
        val locales = listOf(local("Hentai", "Rosalía", 160_000))
        val yt = listOf(
            enLinea("Despechá", listOf("Rosalía"), 157_000),
            enLinea("HENTAI", listOf("ROSALÍA"), 161_000),
            enLinea("Saoko", listOf("Rosalía"), 137_000),
        )
        assertEquals(listOf("Despechá", "Saoko"), CoincidenciasEnLinea.sinDuplicados(locales, yt).map { it.titulo })
        assertEquals(yt, CoincidenciasEnLinea.sinDuplicados(emptyList(), yt))
    }

    @Test fun equivalentePrefiereLaMismaCancion() {
        val l = local("Hentai", "Rosalía", 160_000)
        val yt = listOf(
            enLinea("Hentai", listOf("Rosalía"), 170_000),   // vídeo: dura más
            enLinea("HENTAI", listOf("ROSALÍA"), 161_000),
        )
        assertEquals(161_000L, CoincidenciasEnLinea.equivalente(l, yt)?.duracionMs)
    }

    @Test fun equivalenteAceptaUnVideoQueDuraUnPocoMas() {
        val l = local("0 Sentimientos (Remix) [feat. Baby Rasta]", "Jon Z, Noriel", 335_000)
        val yt = listOf(enLinea("Otra", listOf("Jon Z"), 335_000), enLinea("0 Sentimientos (Remix)", listOf("Jon Z"), 345_000))
        assertEquals("0 Sentimientos (Remix)", CoincidenciasEnLinea.equivalente(l, yt)?.titulo)
    }

    @Test fun equivalenteNoPoneOtraCancion() {
        val l = local("Hentai", "Rosalía", 160_000)
        assertNull(CoincidenciasEnLinea.equivalente(l, listOf(enLinea("Hentai", listOf("Otro"), 160_000))))
        assertNull(CoincidenciasEnLinea.equivalente(l, listOf(enLinea("Despechá", listOf("Rosalía"), 160_000))))
        assertNull(CoincidenciasEnLinea.equivalente(l, listOf(enLinea("Hentai", listOf("Rosalía"), 200_000))))
        assertNull(CoincidenciasEnLinea.equivalente(l, emptyList()))
    }
}
