package dev.arranque.musica.escritorio

import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.escritorio.motor.LibMpv
import dev.arranque.musica.escritorio.motor.Mpv
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File
import kotlin.system.exitProcess

/**
 * `Ignis Tube.exe --comprobar`: arranca sin ventana, reproduce un tono sin tarjeta de sonido y escribe el resultado en
 * `comprobacion.txt`. La usa la CI para saber que el instalador lleva todo lo que hace falta.
 */
internal object Comprobacion {
    fun hacer() {
        val salida = File(Carpetas.raiz, "comprobacion.txt").apply { parentFile.mkdirs(); writeText("") }
        fun apuntar(t: String) { println(t); salida.appendText(t + "\n") }
        val codigo = try {
            LibMpv.lib
            Mpv(emptyMap()) {}.use { apuntar("mpv: ${it.leer("mpv-version")} · FFmpeg ${it.leer("ffmpeg-version")}") }
            val app = Contenedor(mapOf("ao" to "null"))
            app.motor.reproducir(listOf(Cancion("prueba", "av://lavfi:sine=d=20", "Prueba", "Ignis", "", 20_000, 0, "wav", "", null)), 0)
            runBlocking { withTimeout(20_000) { app.motor.estado.first { it.reproduciendo && it.infoAudio?.contains("kHz") == true } } }
            apuntar("Suena: ${app.motor.estado.value.infoAudio}")
            app.cerrar()
            apuntar("BIEN")
            0
        } catch (e: Throwable) { apuntar("MAL: ${e.stackTraceToString()}"); 1 }
        exitProcess(codigo)
    }
}
