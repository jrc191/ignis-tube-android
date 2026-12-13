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
