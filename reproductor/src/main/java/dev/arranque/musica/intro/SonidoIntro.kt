package dev.arranque.musica.intro

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import dev.arranque.musica.R
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Los sonidos de la intro. Van en dos partes porque la espera a que la app esté lista, entre una y otra, no siempre dura
 * lo mismo. No suenan con el móvil en silencio o en vibración, ni encima de la música de otra app.
 */
internal class SonidoIntro(contexto: Context, private val tele: Boolean) {
    private val callado = contexto.getSystemService(AudioManager::class.java).let { a ->
        a.isMusicActive || (!tele && a.ringerMode != AudioManager.RINGER_MODE_NORMAL)
    }
    private val pool = if (callado) null else SoundPool.Builder().setMaxStreams(2).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
    ).build()
    private val cargado = CompletableDeferred<Unit>()
    private var marca = 0
    private var final = 0

    init {
        pool?.let { p ->
            var quedan = 2
            p.setOnLoadCompleteListener { _, _, _ -> if (--quedan == 0) cargado.complete(Unit) }
            marca = p.load(contexto, R.raw.intro_marca, 1)
            final = p.load(contexto, if (tele) R.raw.intro_entrada else R.raw.intro_bienvenida, 1)
        }
    }

    /** Espera a que estén cargados, para que imagen y sonido empiecen a la vez; si tardan demasiado, sin esperar más. */
    suspend fun preparar() { if (pool != null) withTimeoutOrNull(600) { cargado.await() } }

    fun sonarMarca() { pool?.play(marca, 1f, 1f, 1, 0, 1f) }
    fun sonarFinal() { pool?.play(final, 1f, 1f, 1, 0, 1f) }
    fun parar() { pool?.autoPause() }
    fun soltar() { pool?.release() }
}
