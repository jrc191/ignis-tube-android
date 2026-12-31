package dev.arranque.musica.escritorio

import dev.arranque.musica.escritorio.linux.Linux
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    @Test fun laEscalaDelEscritorio() {
        assertEquals(1.25f, Linux.escalaDe("Xcursor.size:\t24\nXft.dpi:\t120\n"))
        assertEquals(1f, Linux.escalaDe(null))
        assertEquals(1f, Linux.escalaDe("Xft.dpi: 72"))
    }
}
