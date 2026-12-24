package dev.arranque.musica.presentation

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.escritorio.motor.EventoMpv
import dev.arranque.musica.escritorio.motor.FiltrosMpv
import dev.arranque.musica.escritorio.motor.Mpv
import dev.arranque.musica.escritorio.red.Fuentes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Fragmentos de canciones para el recap, como en el móvil: hacia el 38 % de la canción, con un fundido de 800 ms, en un mpv propio. */
class PreviewRecap(@Suppress("UNUSED_PARAMETER") contexto: Context, activoAlEmpezar: Boolean) {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mpv: Mpv? = null
    private var tarea: Job? = null
    private var pedido: String? = null
    private var pausado = false
    @Volatile private var listo = false
    private var volumen = 0f
        set(v) { field = v; mpv?.poner("volume", FiltrosMpv.volumen(v.toDouble())) }

    /** Sonido de los fragmentos activado (botón de altavoz). */
    var activo by mutableStateOf(activoAlEmpezar)
        private set
    /** URI de la canción que suena ahora mismo (para el mini ecualizador), o null. */
    var sonando by mutableStateOf<String?>(null)
        private set

    fun alternar() { activo = !activo; if (activo) pedido?.let(::arrancar) else apagar() }

    /** Pide que suene `uri` (o nada, con null). Si ya suena esa misma, no hace nada. */
    fun pedir(uri: String?) {
        if (uri == pedido) return
        pedido = uri
        if (uri == null || !activo) apagar() else arrancar(uri)
    }

    fun pausar(p: Boolean) { pausado = p; if (sonando != null) mpv?.poner("pause", if (p) "yes" else "no") }

    private fun arrancar(uri: String) {
        tarea?.cancel()
        tarea = ambito.launch {
            rampa(0f)
            sonando = null
            val m = mpv ?: Mpv(mapOf("vid" to "no", "config" to "no", "ytdl" to "no", "terminal" to "no", "idle" to "yes", "audio-display" to "no", "volume" to "0") + dev.arranque.musica.player.MotorMusica.opcionesMpv) { if (it is EventoMpv.Cargado) listo = true }.also { mpv = it }
            listo = false
            m.poner("start", "38%"); m.poner("pause", if (pausado) "yes" else "no")
            m.orden("loadfile", Fuentes.direccion(Cancion("", Uri.parse(uri).toString(), "", "", "", 0, 0, "", "", null)))
            withTimeoutOrNull(10_000) { while (!listo) delay(40) } ?: return@launch
            sonando = uri
            rampa(1f)
        }
    }

    private fun apagar() {
        tarea?.cancel()
        sonando = null
        tarea = ambito.launch { rampa(0f); mpv?.orden("stop") }
    }

    private suspend fun rampa(hasta: Float) { val desde = volumen; if (desde != hasta) for (i in 1..16) { volumen = desde + (hasta - desde) * i / 16; delay(50) } }

    /** Al cerrar el recap: corta en seco y libera todo. */
    fun cerrar() { ambito.cancel(); mpv?.close(); mpv = null; sonando = null; pedido = null }
}
