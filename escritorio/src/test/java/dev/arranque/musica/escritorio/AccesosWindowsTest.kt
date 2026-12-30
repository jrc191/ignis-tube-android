package dev.arranque.musica.escritorio

import dev.arranque.musica.escritorio.motor.MotorEscritorio
import org.junit.Assert.assertNull
import org.junit.Assume
import org.junit.Test
import java.io.File

/** Los accesos de la barra de tareas se ponen con la shell de Windows de verdad (solo en Windows). */
class AccesosWindowsTest {
    @Test fun seAceptan() {
        Assume.assumeTrue(MotorEscritorio.esWindows)
        val exe = File(System.getenv("SystemRoot"), "notepad.exe")
        repeat(2) { assertNull(AccesosWindows.poner(exe, listOf("Seguir escuchando" to "--acceso=SEGUIR", "Buscar" to "--acceso=BUSCAR"), "IgnisTube.Pruebas")) }
    }
}
