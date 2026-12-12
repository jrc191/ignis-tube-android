package dev.arranque.musica.player

import android.app.PendingIntent
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/** Servicio de medios: da la notificación multimedia, el control desde auriculares/pantalla de bloqueo y mantiene el audio vivo. */
class ServicioMusica : MediaSessionService() {
    private var sesion: MediaSession? = null

    // Al cambiar el estilo de los widgets en Ajustes, se vuelve a publicar en la sesión.
    private val alCambiarEstilo = SharedPreferences.OnSharedPreferenceChangeListener { _, clave ->
        if (clave == "estilo") publicarEstiloWidget()
    }

    override fun onCreate() {
        super.onCreate()
        val abrir = PendingIntent.getActivity(
            this, 0,
            Intent(this, dev.arranque.musica.presentation.MusicaActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // Canal de notificación con nombre en español (el predeterminado de Media3 sale en inglés).
        setMediaNotificationProvider(
            androidx.media3.session.DefaultMediaNotificationProvider.Builder(this)
                .setChannelId("reproduccion").setChannelName(dev.arranque.musica.R.string.canal_reproduccion).build(),
        )
        sesion = MediaSession.Builder(this, MotorMusica.obtener(this).player).setSessionActivity(abrir).build()
        publicarEstiloWidget()
        dev.arranque.musica.widget.ActualizadorWidgets.preferencias(this).registerOnSharedPreferenceChangeListener(alCambiarEstilo)
    }

    /**
     * Pone en los extras de la sesión el estilo de los widgets (sólido, cristal o cristal con portada). Ignis Island lo
     * lee de ahí para dibujar su tarjeta igual que los widgets; cualquier app que controle la sesión lo puede ver, y no
     * dice nada de lo que se escucha.
     */
    private fun publicarEstiloWidget() {
        val estilo = dev.arranque.musica.widget.ActualizadorWidgets.estilo(this)
        sesion?.setSessionExtras(Bundle().apply { putString(EXTRA_ESTILO_WIDGET, estilo.name) })
    }

    override fun onGetSession(controlInfo: MediaSession.ControllerInfo): MediaSession? = sesion

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Si no suena nada, el servicio no tiene motivo para seguir vivo.
        val p = sesion?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        dev.arranque.musica.widget.ActualizadorWidgets.preferencias(this).unregisterOnSharedPreferenceChangeListener(alCambiarEstilo)
        sesion?.run { release() }
        sesion = null
        super.onDestroy()
    }

    companion object {
        /** Clave del estilo de los widgets en los extras de la sesión (la lee Ignis Island). */
        const val EXTRA_ESTILO_WIDGET = "dev.arranque.musica.ESTILO_WIDGET"
    }
}
