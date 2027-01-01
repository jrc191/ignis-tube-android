package dev.arranque.musica.escritorio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class ActualizadorTest {
    @Test fun lasRutasConComillasNoRompenElGuion() {
        val g = Actualizador.guion(File("/C/Users/D'Angelo/Ignis Tube.exe"), File("/C/Users/D'Angelo/nueva.msi"), File("/r.txt"), sonando = true)
        assertTrue(g, "'/C/Users/D''Angelo/Ignis Tube.exe'".replace('/', File.separatorChar) in g)
        assertTrue(g, "/i \"/C/Users/D''Angelo/nueva.msi\" /qn".replace("/C/Users/D''Angelo/", "/C/Users/D''Angelo/".replace('/', File.separatorChar)) in g)
        assertTrue(g, "'--actualizada=1'" in g && g.lines().none { it.startsWith(" ") })
    }

    /** El guion de Linux, de verdad: un programa de mentira que apunta con qué se abre. */
    private fun actualizar(sano: Boolean): Pair<String, String> {
        val raiz = File.createTempFile("d'angelo ", "").apply { delete(); mkdirs() }
        try {
            fun programa(dir: File, version: String) = File(dir, "bin/ignis-tube").apply {
                parentFile.mkdirs(); writeText("#!/bin/sh\necho \"$version \$1\" > '${raiz.path.replace("'", "'\\''")}/abierto.txt'\n"); setExecutable(true)
                File(dir, "instalar.sh").writeText("exit 0\n")
            }
            val exe = programa(File(raiz, "opt/ignis-tube"), "vieja")
            programa(File(raiz, "nueva/ignis-tube"), "nueva")
            val paquete = File(raiz, "nueva.tar.gz")
            if (sano) ProcessBuilder("tar", "-czf", paquete.path, "-C", File(raiz, "nueva").path, "ignis-tube").start().waitFor() else paquete.writeText("a medias")
            val guion = File(raiz, "a.sh").apply { writeText(Actualizador.guionLinux(File(raiz, "opt/ignis-tube"), exe, paquete, 999_999_999, sonando = true)) }
            ProcessBuilder("sh", guion.path).redirectErrorStream(true).start().apply { inputStream.readBytes() }.waitFor()
            return File(raiz, "abierto.txt").readText().trim() to File(raiz, "opt").list()!!.sorted().joinToString()
        } finally { raiz.deleteRecursively() }
    }

    @Test fun enLinuxCambiaLaCarpetaYVuelveAAbrir() {
        assumeTrue(System.getProperty("os.name") == "Linux")
        assertEquals("nueva --actualizada=1" to "ignis-tube", actualizar(sano = true))
    }

    @Test fun enLinuxSiElPaqueteEstaMalSigueLaDeAntes() {
        assumeTrue(System.getProperty("os.name") == "Linux")
        assertEquals("vieja --sin-actualizar=1" to "ignis-tube", actualizar(sano = false))
    }
}
