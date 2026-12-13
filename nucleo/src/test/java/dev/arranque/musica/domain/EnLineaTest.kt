package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** Uri `yt://` y origen de las canciones. */
class EnLineaTest {
    private fun cancion(uri: String) = Cancion("id", uri, "Título", "Artista", "Álbum", 180_000, 1, "flac", "carpeta", null)

    @Test fun idaYVuelta() {
        val uri = UriEnLinea.de("dQw4w9WgXcQ")
        assertEquals("yt://dQw4w9WgXcQ", uri)
        assertEquals("dQw4w9WgXcQ", UriEnLinea.videoId(uri))
    }

    @Test fun admiteGuionYGuionBajo() {
        assertEquals("a-b_c-d_e-f", UriEnLinea.videoId(UriEnLinea.de("a-b_c-d_e-f")))
    }

    @Test fun rechazaIdsNoValidos() {
        for (id in listOf("", "corto", "demasiado-largo", "con espacio", "dQw4w9WgXc/", "../../etc/p"))
            assertThrows(IllegalArgumentException::class.java) { UriEnLinea.de(id) }
        assertNull(UriEnLinea.videoId("yt://corto"))
        assertNull(UriEnLinea.videoId("yt://dQw4w9WgXcQ/otra"))
    }

    @Test fun lasUriLocalesNoTienenId() {
        assertNull(UriEnLinea.videoId("content://com.android.externalstorage.documents/tree/primary%3AMusica/a.flac"))
        assertNull(UriEnLinea.videoId("file:///sdcard/Music/a.mp3"))
    }

    @Test fun origenSegunLaUri() {
        assertEquals(Origen.LOCAL, cancion("content://com.android.externalstorage.documents/document/primary%3Aa.flac").origen)
        assertEquals(Origen.LOCAL, cancion("file:///sdcard/Music/a.mp3").origen)
        assertEquals(Origen.YOUTUBE, cancion("yt://dQw4w9WgXcQ").origen)
    }
}

/** Canciones del catálogo y trozos de las peticiones de audio. */
class AudioEnLineaTest {
    private fun audio(tamano: Long?, trozo: Long = 1000, caduca: Long? = null) =
        AudioEnLinea("dQw4w9WgXcQ", "https://x/y", emptyMap(), tamano, trozo, caduca, "audio/webm")

    @Test fun cancionDelCatalogo() {
        val c = cancionEnLinea("dQw4w9WgXcQ", "Canción", listOf("Uno", "", "Dos"), null, 213_000)
        assertEquals("yt-dQw4w9WgXcQ", c.id)
        assertEquals("yt://dQw4w9WgXcQ", c.uri)
        assertEquals("Uno, Dos", c.artista)
        assertEquals("", c.album)
        assertEquals(Origen.YOUTUBE, c.origen)
    }

    @Test fun trozosHastaElFinal() {
        val a = audio(tamano = 2500)
        assertEquals(999L, a.finTrozo(0))
        assertEquals(1999L, a.finTrozo(1000))
        assertEquals(2499L, a.finTrozo(2000))
        assertEquals(2499L, a.finTrozo(2400))
    }

    @Test fun trozoMasCortoSiSePideMenos() {
        assertEquals(109L, audio(tamano = 2500).finTrozo(100, pedidos = 10))
        assertEquals(1099L, audio(tamano = null).finTrozo(100))
    }

    @Test fun caducaConMargen() {
        val a = audio(tamano = 10, caduca = 100_000)
        assertEquals(true, a.vigente(39_999))
        assertEquals(false, a.vigente(40_000))
        assertEquals(true, audio(tamano = 10).vigente(Long.MAX_VALUE / 2))
    }

    @Test fun noEnseñaElEnlace() {
        assertEquals(false, audio(tamano = 10).toString().contains("https"))
    }
}
