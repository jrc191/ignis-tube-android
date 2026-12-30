package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionesLocalesTest {
    private fun local(id: String, titulo: String, artista: String, duracionMs: Long, formato: String = "mp3", album: String = "") =
        Cancion(id, "content://$id", titulo, artista, album, duracionMs, 0, formato, "", null)

    private fun yt(id: String, titulo: String, artista: String, duracionMs: Long, album: String? = null) =
        cancionEnLinea(id.padEnd(11, '0'), titulo, Artistas.separar(artista), album, duracionMs)

    private val luces = local("1", "Luces de Colores", "Omar Courtz", 180_000, "flac")
    private val mias = VersionesLocales(listOf(luces, local("2", "Normal", "Feid", 170_000)))

    @Test fun tuCopiaEnLugarDeLaDeYouTube() {
        assertEquals(luces, mias.de(yt("a", "LUCES DE COLORES", "Omar Courtz", 181_000)))
        assertEquals(luces, mias.de(yt("b", "Luces de colores (Video Oficial)", "Omar Courtz", 205_000)))
        // Las populares de un artista vienen sin duración.
        assertEquals(luces, mias.de(yt("c", "Luces de Colores", "Omar Courtz", 0)))
        assertEquals(luces, mias.de(yt("d", "Luces de Colores (feat. Alguien)", "Omar Courtz, Alguien", 180_000)))
    }

    @Test fun loQueNoEsLaMismaSigueEnYouTube() {
        assertNull(mias.de(yt("a", "Luces de Colores", "Otro", 180_000)))
        assertNull(mias.de(yt("b", "Luces de Colores (Remix)", "Omar Courtz", 180_000)))
        assertNull(mias.de(yt("c", "Luces de Colores (En Vivo)", "Omar Courtz", 180_000)))
        assertNull(mias.de(yt("d", "Luces de Colores", "Omar Courtz", 3_600_000)))
        assertNull(mias.de(luces))
        assertNull(VersionesLocales().de(yt("e", "Normal", "Feid", 170_000)))
    }

    @Test fun unDiscoEnDirectoEsOtraVersion() {
        val estudio = VersionesLocales(listOf(local("1", "Normal", "Feid", 170_000, album = "Mor")))
        assertNull(estudio.de(yt("a", "Normal", "Feid", 175_000, "Feid en vivo")))
        assertEquals("1", estudio.de(yt("b", "Normal", "Feid", 170_000, "Mor (Deluxe)"))?.id)
    }

    @Test fun archivoSinEtiquetas() {
        val v = VersionesLocales(listOf(local("1", "Omar Courtz - Luces de Colores", "Artista desconocido", 180_000)))
        assertEquals("1", v.de(yt("a", "Luces de Colores", "Omar Courtz", 180_000))?.id)
        assertNull(v.de(yt("b", "Luces de Colores", "Otro", 180_000)))
    }

    @Test fun conVariasCopiasLaMejor() {
        val v = VersionesLocales(
            listOf(
                local("mp3", "Normal", "Feid", 170_000), local("flac", "Normal", "Feid", 171_000, "flac"),
                local("larga", "Normal", "Feid", 200_000, "flac"),
            ),
        )
        assertEquals("flac", v.de(yt("a", "Normal", "Feid", 170_000))?.id)
        assertEquals("larga", v.de(yt("b", "Normal", "Feid", 200_000))?.id)
    }

    @Test fun suenaTambienConTuCopia() {
        val enYouTube = yt("a", "Luces de colores", "Omar Courtz", 180_000)
        assertTrue(mias.suena(enYouTube, "1"))
        assertTrue(mias.suena(enYouTube, enYouTube.id))
        assertFalse(mias.suena(enYouTube, "2"))
        assertFalse(mias.suena(enYouTube, null))
    }

    @Test fun alCambiarLaListaSigueLaQueSePulso() {
        val audio = yt("a", "Luces de colores", "Omar Courtz", 180_000)
        val otra = yt("o", "Otra", "Omar Courtz", 200_000)
        val clip = yt("v", "Luces de colores (Video Oficial)", "Omar Courtz", 200_000)
        val cambiar = { l: List<Cancion>, i: Int -> VersionesLocales.cambiar(l, i) { mias.de(it) ?: it } }
        assertEquals(listOf(luces, otra) to 0, cambiar(listOf(audio, otra, clip), 0))
        assertEquals(listOf(otra, luces) to 1, cambiar(listOf(audio, otra, clip), 2))
        assertEquals(listOf(luces, otra) to 1, cambiar(listOf(audio, clip, otra), 2))
        // Sin nada que cambiar, la lista queda igual, con sus repetidas.
        assertEquals(listOf(otra, otra) to 1, cambiar(listOf(otra, otra), 1))
        assertEquals(emptyList<Cancion>() to 0, cambiar(emptyList(), 0))
    }

    @Test fun loElegidoAManoManda() {
        val enLinea = yt("a", "Luces de Colores", "Omar Courtz", 180_000)
        // Siempre la de YouTube, aunque tengas una que encaja.
        assertNull(mias.con(mapOf(enLinea.id to null)).de(enLinea))
        assertFalse(mias.con(mapOf(enLinea.id to null)).suena(enLinea, "1"))
        // Un archivo que no se parece en nada.
        val conOtra = mias.con(mapOf(enLinea.id to "2"))
        assertEquals("2", conOtra.de(enLinea)?.id)
        assertEquals("1", conOtra.automatica(enLinea)?.id)
        // Ese archivo ya no está: otra vez lo automático. Y no afecta a las demás.
        assertEquals("1", mias.con(mapOf(enLinea.id to "borrado")).de(enLinea)?.id)
        assertEquals("1", conOtra.de(yt("b", "Luces de Colores", "Omar Courtz", 180_000))?.id)
        assertEquals("a0000000000", conOtra.videoElegido("2"))
        assertNull(conOtra.videoElegido("1"))
    }

    @Test fun candidatasParaElegir() {
        val v = VersionesLocales(
            listOf(
                local("vivo", "Normal (En Vivo)", "Feid", 260_000), local("otro", "Normal", "Otro", 170_000), local("nada", "Distinta", "Feid", 170_000),
                local("larga", "Normal", "Feid", 400_000), local("nombre", "Feid - Normal", "Artista desconocido", 170_000),
            ),
        )
        val enLinea = yt("a", "NORMAL", "Feid", 171_000)
        assertEquals("nombre", v.automatica(enLinea)?.id)
        assertEquals(listOf("larga", "nombre", "vivo", "otro"), v.candidatas(enLinea).map { it.id })
        assertEquals(listOf("larga"), v.candidatas(enLinea, 1).map { it.id })
        assertEquals(listOf("vivo"), v.buscar("feid VIVO").map { it.id })
        assertEquals(emptyList<Cancion>(), v.buscar("  "))
    }

    @Test fun loElegidoAquiYEnElMovil() {
        val f = VersionesLocales::juntarElegidas
        // Primera vez: lo del móvil y lo de aquí.
        assertEquals(mapOf("a" to "1", "b" to null), f(mapOf("a" to "1"), emptyMap(), mapOf("b" to null)))
        // Lo elegido aquí no lo pisa el móvil; lo que venía de él, sí cambia y se quita.
        assertEquals(mapOf("a" to "1"), f(mapOf("a" to "1"), emptyMap(), mapOf("a" to "9")))
        assertEquals(mapOf("b" to "2"), f(mapOf("b" to null), mapOf("b" to null), mapOf("b" to "2")))
        assertEquals(emptyMap<String, String?>(), f(mapOf("b" to null), mapOf("b" to null), emptyMap()))
        // Quitado aquí: no vuelve mientras el móvil no diga otra cosa.
        assertEquals(emptyMap<String, String?>(), f(emptyMap(), mapOf("b" to "2"), mapOf("b" to "2")))
    }
}
