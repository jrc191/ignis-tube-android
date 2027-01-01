package dev.arranque.musica.escritorio

import dev.arranque.musica.escritorio.motor.MotorEscritorio
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.escritorio.motor.LibMpv
import dev.arranque.musica.escritorio.motor.Mpv
import dev.arranque.musica.player.MotorMusica
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File
import kotlin.system.exitProcess

/**
 * `Ignis Tube.exe --comprobar` (o `ignis-tube --comprobar`): arranca sin ventana, reproduce un tono sin tarjeta de sonido y escribe el resultado en
 * `comprobacion.txt`. La usa la CI para saber que el instalador lleva todo lo que hace falta.
 */
internal object Comprobacion {
    fun hacer() {
        val salida = File(CARPETA, "comprobacion.txt").apply { parentFile.mkdirs(); writeText("") }
        fun apuntar(t: String) { println(t); salida.appendText(t + "\n") }
        val codigo = try {
            LibMpv.lib
            Mpv(emptyMap()) {}.use { apuntar("mpv: ${it.leer("mpv-version")} · FFmpeg ${it.leer("ffmpeg-version")}") }
            MotorMusica.opcionesMpv = mapOf("ao" to "null")
            val app = App()
            val motor = app.contenedor.motor
            motor.reproducir(listOf(Cancion("prueba", "av://lavfi:sine=d=20", "Prueba", "Ignis", "", 20_000, 0, "wav", "", null)), 0)
            runBlocking { withTimeout(20_000) { motor.estado.first { it.reproduciendo && it.infoAudio?.contains("kHz") == true } } }
            apuntar("Suena: ${motor.estado.value.infoAudio}")
            runBlocking { apuntar("Biblioteca: ${app.contenedor.biblioteca.canciones.first().size} canciones") }
            if (MotorEscritorio.esWindows) AccesosWindows.ponerLosDeLaApp().let { apuntar("Accesos: ${it ?: "puestos"}"); check(it == null) }
            app.cerrar()
            apuntar("BIEN")
            0
        } catch (e: Throwable) { apuntar("MAL: ${e.stackTraceToString()}"); 1 }
        exitProcess(codigo)
    }
}
