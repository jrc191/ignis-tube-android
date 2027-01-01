package dev.arranque.musica.escritorio

import dev.arranque.musica.escritorio.linux.Linux
import dev.arranque.musica.escritorio.motor.Mpv
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class LinuxTest {
    private val casa = File("/home/ana")

    @Test fun lasCarpetasConElNombreDeCadaIdioma() {
        val t = "# comentario\nXDG_MUSIC_DIR=\"\$HOME/Música\"\nXDG_VIDEOS_DIR=\"/datos/Vídeos\"\nXDG_PICTURES_DIR=\"\$HOME/\"\n"
        assertEquals(File("/home/ana/Música"), Linux.deUsuario(t, "MUSIC", casa))
        assertEquals(File("/datos/Vídeos"), Linux.deUsuario(t, "VIDEOS", casa))
        // Apuntar a la carpeta personal es la forma de decir que no hay.
        assertNull(Linux.deUsuario(t, "PICTURES", casa))
        assertNull(Linux.deUsuario("", "MUSIC", casa))
    }

    private interface Libc : com.sun.jna.Library { fun setlocale(categoria: Int, cual: String?): String? }

    /** Con los decimales con coma, como los deja Java en un sistema en español, mpv no arrancaba. */
    @Test fun mpvArrancaConElSistemaEnEspanol() {
        assumeTrue(Linux.es)
        val c = com.sun.jna.Native.load("c", Libc::class.java)
        assumeTrue("Falta el idioma es_ES.UTF-8", c.setlocale(6, "es_ES.UTF-8") != null)
        try { Mpv(mapOf("ao" to "null")) {}.use { assertEquals("0.500000", it.also { m -> m.poner("speed", "0.5") }.leer("speed")) } } finally { c.setlocale(6, "C") }
    }

    @Test fun laEscalaDelEscritorio() {
        assertEquals(1.25f, Linux.escalaDe("Xcursor.size:\t24\nXft.dpi:\t120\n"))
        assertEquals(1f, Linux.escalaDe(null))
        assertEquals(1f, Linux.escalaDe("Xft.dpi: 72"))
    }
}
