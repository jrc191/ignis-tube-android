package dev.arranque.musica.player

import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import dev.arranque.musica.presentation.Ajustes
import dev.arranque.musica.presentation.PulsacionAuriculares

/**
 * Botón de los auriculares (el del cable o el de reproducir/pausa de los Bluetooth): cuenta las pulsaciones seguidas y,
 * cuando paran, hace lo que diga Ajustes → Sonido para 1, 2 o 3 pulsaciones. Los botones de la notificación no pasan
 * por aquí: van directos, sin esperar.
 */
class BotonAuriculares(private val motor: MotorMusica) {
    private val hilo = Handler(Looper.getMainLooper())
    private var pulsaciones = 0
    private val ejecutar = Runnable {
        val n = pulsaciones.coerceIn(1, 3)
        pulsaciones = 0
        motor.conLaCola { hacer(Ajustes.accionAuriculares(n)) }
    }

    /** true si la pulsación es nuestra (y no la debe tratar Media3). Hilo principal. */
    fun alPulsar(intent: Intent): Boolean {
        if (!Ajustes.botonAuriculares) return false
        val ev = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
        else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
        ev ?: return false
        if (ev.keyCode != KeyEvent.KEYCODE_HEADSETHOOK && ev.keyCode != KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) return false
        if (ev.action != KeyEvent.ACTION_DOWN || ev.repeatCount > 0) return true
        pulsaciones++
        hilo.removeCallbacks(ejecutar)
        // Si 2 y 3 pulsaciones no hacen nada distinto, la primera responde al momento.
        val sinMas = Ajustes.accionAuriculares(2) == PulsacionAuriculares.NADA && Ajustes.accionAuriculares(3) == PulsacionAuriculares.NADA
        if (pulsaciones >= 3 || (pulsaciones == 1 && sinMas)) ejecutar.run() else hilo.postDelayed(ejecutar, ESPERA_MS)
        return true
    }

    private fun hacer(a: PulsacionAuriculares) {
        // Con la app recién arrancada por el botón, todo lo que no sea «nada» también pone la música.
        val parado = motor.player.playbackState == androidx.media3.common.Player.STATE_IDLE
        when (a) {
            PulsacionAuriculares.ALTERNAR -> motor.alternar()
            PulsacionAuriculares.SIGUIENTE -> motor.siguiente()
            PulsacionAuriculares.ANTERIOR -> motor.anterior()
            PulsacionAuriculares.ADELANTAR -> motor.buscar(motor.player.currentPosition + 10_000)
            PulsacionAuriculares.ATRASAR -> motor.buscar(motor.player.currentPosition - 10_000)
            PulsacionAuriculares.NADA -> Unit
        }
        if (parado && a != PulsacionAuriculares.ALTERNAR && a != PulsacionAuriculares.NADA) motor.alternar()
    }

    private companion object {
        /** Tiempo máximo entre dos pulsaciones para que cuenten juntas. */
        const val ESPERA_MS = 450L
    }
}
