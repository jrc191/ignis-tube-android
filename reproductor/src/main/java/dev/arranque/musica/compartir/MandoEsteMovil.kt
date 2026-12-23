package dev.arranque.musica.compartir

import android.content.Context
import android.media.AudioManager
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.ReproductorControl
import dev.arranque.musica.red.CambiosReproductor
import dev.arranque.musica.red.EstadoMovilRed
import dev.arranque.musica.red.MandoReproductor
import dev.arranque.musica.red.OrdenRed
import dev.arranque.musica.red.TipoOrden
import dev.arranque.musica.tube.EnTele
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlin.math.roundToInt

/**
 * Ignis Tube: el PC como mando de este móvil. Cuenta lo que suena aquí en cuanto cambia (el PC espera en [esperar]) y hace lo
 * que pide ([hacer]). Lo usan los hilos del servidor; el reproductor solo se toca desde el principal.
 */
class MandoEsteMovil(contexto: Context, private val motor: ReproductorControl) {
    private val audio = contexto.applicationContext.getSystemService(AudioManager::class.java)
    private val cambios = CambiosReproductor()
    private var seq = System.currentTimeMillis()   // si el servicio se reinicia, sigue creciendo

    val sonando: Boolean get() = motor.estado.value.reproduciendo

    private fun volumen(): Int = audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)

    private fun fijarVolumen(v: Int) =
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (v / 100f * audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).roundToInt(), 0)

    /** El estado de ahora, con otro número si ha cambiado algo que se vea. */
    @Synchronized
    private fun ahora(): EstadoMovilRed {
        val e = runBlocking(Dispatchers.Main) { motor.refrescarPosicion(); motor.estado.value }
        val v = volumen()
        val donde = EnTele.tele.value
        if (cambios.hay(e, System.currentTimeMillis(), v to donde)) seq++
        return MandoReproductor.estado(e, seq, v, donde)
    }

    /** Espera hasta `esperaMs` a que cambie algo respecto a `desde` (negativo: contesta ya). */
    fun esperar(desde: Long, esperaMs: Long): EstadoMovilRed {
        val hasta = System.currentTimeMillis() + esperaMs.coerceIn(0, 30_000)
        while (true) {
            val e = ahora()
            if (e.seq != desde || desde < 0 || System.currentTimeMillis() >= hasta) return e
            Thread.sleep(if (e.reproduciendo) PASO_MS else PASO_PARADO_MS)
        }
    }

    fun hacer(o: OrdenRed, biblioteca: (String) -> Cancion?) = runBlocking(Dispatchers.Main) {
        // Poner música aquí desde el PC es quererla aquí: el móvil deja de hacer de mando de otro aparato.
        if (o.tipoOrden == TipoOrden.REPRODUCIR) EnTele.soltar()
        MandoReproductor.aplicar(o, motor, { m -> if (m.videoId != null) m.aDominio(null) else biblioteca(m.id) }, ::fijarVolumen)
    }

    private companion object {
        const val PASO_MS = 250L
        const val PASO_PARADO_MS = 500L
    }
}
