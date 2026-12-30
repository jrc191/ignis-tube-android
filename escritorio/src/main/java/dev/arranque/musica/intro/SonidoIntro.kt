package dev.arranque.musica.intro

import android.content.Context
import dev.arranque.musica.R
import dev.arranque.musica.escritorio.motor.EventoMpv
import dev.arranque.musica.escritorio.motor.Mpv
import dev.arranque.musica.player.MotorMusica
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/** Los sonidos de la intro, con mpv. */
internal class SonidoIntro(contexto: Context, @Suppress("UNUSED_PARAMETER") tele: Boolean) {
    private inner class Sonido(contexto: Context, id: Int) {
        val listo = CompletableDeferred<Unit>()
        private val archivo = File(contexto.cacheDir, "intro-$id.ogg").apply { if (!isFile) writeBytes(R.bytes(id)) }
        val mpv = Mpv(mapOf("vid" to "no", "config" to "no", "terminal" to "no", "idle" to "yes", "pause" to "yes", "ytdl" to "no") + MotorMusica.opcionesMpv) { if (it is EventoMpv.Cargado) listo.complete(Unit) }.also { it.orden("loadfile", archivo.path) }
    }
    private val marca = try { Sonido(contexto, R.raw.intro_marca) } catch (_: Throwable) { null }
    private val final = try { Sonido(contexto, R.raw.intro_bienvenida) } catch (_: Throwable) { null }

    suspend fun preparar() { withTimeoutOrNull(600) { marca?.listo?.await(); final?.listo?.await() } }
    fun sonarMarca() { marca?.mpv?.poner("pause", "no") }
    fun sonarFinal() { final?.mpv?.poner("pause", "no") }
    fun parar() { marca?.mpv?.poner("pause", "yes"); final?.mpv?.poner("pause", "yes") }
    fun soltar() { listOfNotNull(marca, final).forEach { s -> Thread { s.mpv.close() }.apply { isDaemon = true }.start() } }
}

/** Compose da en el PC el lienzo de Skia: se dibuja con el de Android por encima. */
internal fun DibujoIntro.dibujar(c: org.jetbrains.skia.Canvas, ancho: Float, alto: Float, t: Float, lienzo: Int) = dibujar(android.graphics.Canvas(c), ancho, alto, t, lienzo)
