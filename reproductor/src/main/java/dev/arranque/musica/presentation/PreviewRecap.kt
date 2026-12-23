package dev.arranque.musica.presentation

import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import dev.arranque.musica.player.fabricaMedios
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Fragmentos de canciones para el recap. Usa un reproductor propio (no toca la cola ni el reproductor principal),
 * arranca hacia el 38 % de la canción y entra y sale con un fundido de 800 ms.
 * Todo se hace en el hilo principal: preparar no bloquea y los fundidos son corrutinas con pausas.
 */
@OptIn(UnstableApi::class)
class PreviewRecap(contexto: Context, activoAlEmpezar: Boolean) {
    private val ctx = contexto.applicationContext
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mp: ExoPlayer? = null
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
        if (sonando != null) mp?.playWhenReady = !p
    }

    private fun arrancar(uri: String) {
        val anterior = mp
        mp = null
        sonando = null
        fundido?.cancel()
        fundido = ambito.launch {
            // Aunque se cancele el fundido (el usuario pasa rápido de tarjeta), el reproductor anterior siempre se libera.
            if (anterior != null) try { bajar(anterior) } finally { anterior.release() }
            // Con el origen del reproductor de la app: así suenan también las de YouTube Music.
            val nuevo = ExoPlayer.Builder(ctx).setMediaSourceFactory(fabricaMedios(ctx)).build()
            mp = nuevo
            nuevo.volume = 0f
            nuevo.setMediaItem(MediaItem.fromUri(uri))
            nuevo.addListener(object : Player.Listener {
                private var colocado = false
                override fun onPlaybackStateChanged(estado: Int) {
                    if (mp !== nuevo) return
                    if (estado == Player.STATE_ENDED) { sonando = null; return }
                    if (estado != Player.STATE_READY || sonando == uri) return
                    if (!colocado) {
                        colocado = true
                        if (nuevo.duration > 0) { nuevo.seekTo((nuevo.duration * 0.38).toLong()); return }
                    }
                    nuevo.playWhenReady = !pausadoPorUsuario
                    sonando = uri
                    fundido = ambito.launch { subir(nuevo) }
                }
                override fun onPlayerError(error: PlaybackException) { if (mp === nuevo) { mp = null; sonando = null }; nuevo.release() }
            })
            nuevo.prepare()
        }
    }

    private fun apagar() {
        val m = mp ?: run { sonando = null; return }
        mp = null
        sonando = null
        fundido?.cancel()
        fundido = ambito.launch { try { bajar(m) } finally { m.release() } }
    }

    private suspend fun subir(m: ExoPlayer) = rampa(m, 0f, 1f)
    private suspend fun bajar(m: ExoPlayer) = rampa(m, m.volume, 0f)

    private suspend fun rampa(m: ExoPlayer, desde: Float, hasta: Float) {
        val pasos = 16
        for (i in 0..pasos) {
            m.volume = desde + (hasta - desde) * i / pasos
            delay(FUNDIDO_MS / pasos)
        }
    }

    /** Al cerrar el recap: corta en seco y libera todo. */
    fun cerrar() {
        fundido?.cancel()
        mp?.release()
        mp = null
        sonando = null
        pedido = null
        ambito.cancel()
    }

    private companion object { const val FUNDIDO_MS = 800L }
}
