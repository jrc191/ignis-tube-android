package dev.arranque.musica.escritorio

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ActualizadorTest {
    @Test fun lasRutasConComillasNoRompenElGuion() {
        val g = Actualizador.guion(File("/C/Users/D'Angelo/Ignis Tube.exe"), File("/C/Users/D'Angelo/nueva.msi"), File("/r.txt"), sonando = true)
        assertTrue(g, "'/C/Users/D''Angelo/Ignis Tube.exe'".replace('/', File.separatorChar) in g)
        assertTrue(g, "/i \"/C/Users/D''Angelo/nueva.msi\" /qn".replace("/C/Users/D''Angelo/", "/C/Users/D''Angelo/".replace('/', File.separatorChar)) in g)
        assertTrue(g, "'--actualizada=1'" in g && g.lines().none { it.startsWith(" ") })
    }
}
