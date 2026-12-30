package dev.arranque.musica.player

import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaButtonReceiver
import dev.arranque.musica.presentation.Ajustes

/**
 * «Reproducir» desde los auriculares, el coche o el reloj con la app cerrada: Android se lo da a la última app que sonó, y
 * aquí se arranca el servicio, que sigue la cola guardada. Sin cola que seguir, o apagado en Ajustes → Sonido, no hace nada.
 */
@OptIn(UnstableApi::class)
class ReceptorAuriculares : MediaButtonReceiver() {
    override fun shouldStartForegroundService(context: Context, intent: Intent): Boolean {
        Ajustes.iniciar(context)
        if (!Ajustes.seguirCerrada || !MotorMusica.hayColaGuardada(context)) return false
        intent.putExtra(EXTRA, true)
        return true
    }

    companion object {
        /** El servicio lo ha arrancado este receptor: tiene unos segundos para ponerse en primer plano. */
        const val EXTRA = "dev.arranque.musica.SEGUIR"
    }
}
