package dev.arranque.musica.presentation

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Fragmentos de canciones para el recap. Usa un `MediaPlayer` propio (no toca la cola ni el reproductor principal),
 * arranca hacia el 38 % de la canción y entra y sale con un fundido de 800 ms.
 * Todo se hace en el hilo principal: `prepareAsync` no bloquea y los fundidos son corrutinas con pausas.
 */
class PreviewRecap(contexto: Context, activoAlEmpezar: Boolean) {
    private val ctx = contexto.applicationContext
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mp: MediaPlayer? = null
    private var fundido: Job? = null
    private var pedido: String? = null
    private var pausadoPorUsuario = false

    /** Sonido de los fragmentos activado (botón de altavoz). */
    var activo by mutableStateOf(activoAlEmpezar)
        private set
    /** URI de la canción que suena ahora mismo (para el mini ecualizador), o null. */
    var sonando by mutableStateOf<String?>(null)
        private set

    fun alternar() {
        activo = !activo
        val p = pedido
        if (!activo) apagar() else if (p != null) arrancar(p)
    }

    /** Pide que suene `uri` (o nada, con null). Si ya suena esa misma, no hace nada. */
    fun pedir(uri: String?) {
        if (uri == pedido) return
        pedido = uri
        if (uri == null || !activo) apagar() else arrancar(uri)
    }

    /** Mantener pulsada la historia pausa también el fragmento. */
    fun pausar(p: Boolean) {
        pausadoPorUsuario = p
        val m = mp ?: return
        try { if (p && m.isPlaying) m.pause() else if (!p && sonando != null && !m.isPlaying) m.start() } catch (_: Exception) {}
    }

    private fun arrancar(uri: String) {
        val anterior = mp
        mp = null
        fundido?.cancel()
        fundido = ambito.launch {
            // Aunque se cancele el fundido (el usuario pasa rápido de tarjeta), el reproductor anterior siempre se libera.
            if (anterior != null) try { bajar(anterior) } finally { liberar(anterior) }
            val nuevo = MediaPlayer()
            try {
                nuevo.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                nuevo.setDataSource(ctx, Uri.parse(uri))
                nuevo.setVolume(0f, 0f)
                nuevo.setOnPreparedListener { m ->
                    if (mp !== m) return@setOnPreparedListener
                    try {
                        val d = m.duration
                        if (d > 0) m.seekTo((d * 0.38).toInt())
                        if (!pausadoPorUsuario) m.start()
                        sonando = uri
                        fundido = ambito.launch { subir(m) }
                    } catch (_: Exception) {}
                }
                nuevo.setOnCompletionListener { if (mp === it) sonando = null }
                nuevo.setOnErrorListener { m, _, _ -> if (mp === m) { mp = null; sonando = null }; liberar(m); true }
                mp = nuevo
                nuevo.prepareAsync()
            } catch (_: Exception) {
                liberar(nuevo)
                sonando = null
            }
        }
    }

    private fun apagar() {
        val m = mp ?: run { sonando = null; return }
        mp = null
        sonando = null
        fundido?.cancel()
        fundido = ambito.launch { try { bajar(m) } finally { liberar(m) } }
    }

    private suspend fun subir(m: MediaPlayer) = rampa(m, 0f, 1f)
    private suspend fun bajar(m: MediaPlayer) = rampa(m, 1f, 0f)

    private suspend fun rampa(m: MediaPlayer, desde: Float, hasta: Float) {
        val pasos = 16
        for (i in 0..pasos) {
            val v = desde + (hasta - desde) * i / pasos
            try { m.setVolume(v, v) } catch (_: Exception) { return }
            delay(FUNDIDO_MS / pasos)
        }
    }

    private fun liberar(m: MediaPlayer) {
        try { m.stop() } catch (_: Exception) {}
        try { m.release() } catch (_: Exception) {}
    }

    /** Al cerrar el recap: corta en seco y libera todo. */
    fun cerrar() {
        fundido?.cancel()
        mp?.let { liberar(it) }
        mp = null
        sonando = null
        pedido = null
        ambito.cancel()
    }

    private companion object { const val FUNDIDO_MS = 800L }
}
