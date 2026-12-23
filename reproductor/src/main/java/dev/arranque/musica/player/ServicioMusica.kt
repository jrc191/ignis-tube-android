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
    private var botones: BotonesSistema? = null
    private var videoIsla: VideoParaIsla? = null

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
        // Canal de notificación con nombre en español (el predeterminado de Media3 sale en inglés) e icono de la app.
        setMediaNotificationProvider(
            androidx.media3.session.DefaultMediaNotificationProvider.Builder(this)
                .setChannelId("reproduccion").setChannelName(dev.arranque.musica.R.string.canal_reproduccion).build()
                // Icono propio (la nota de Ignis) en vez del genérico de Media3.
                .also { it.setSmallIcon(dev.arranque.musica.R.drawable.ic_notificacion) },
        )
        // La sesión ve el reproductor con el verso de la letra en el lugar del artista (si está activado).
        val conLetra = PlayerConLetra(MotorMusica.obtener(this).player).also { PlayerConLetra.actual = it }
        // El botón de los auriculares cuenta pulsaciones (Ajustes → Sonido); la notificación y los demás mandos, no.
        dev.arranque.musica.presentation.Ajustes.iniciar(this)
        val boton = BotonAuriculares(MotorMusica.obtener(this))
        // Favorito y repetir en la notificación y la pantalla de bloqueo.
        val propios = BotonesSistema(dev.arranque.musica.presentation.ContenedorMusica.obtener(this), MotorMusica.obtener(this)).also { botones = it }
        // El videoclip de fondo en la tarjeta de Ignis Island.
        val video = VideoParaIsla(this, MotorMusica.obtener(this)).also { videoIsla = it }
        val alPulsar = object : MediaSession.Callback {
            override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult =
                propios.alConectar(session, video.ordenesPara(controller))
            override fun onDisconnected(session: MediaSession, controller: MediaSession.ControllerInfo) = video.alDesconectar(controller)
            override fun onCustomCommand(
                session: MediaSession, controller: MediaSession.ControllerInfo, customCommand: androidx.media3.session.SessionCommand, args: android.os.Bundle,
            ): com.google.common.util.concurrent.ListenableFuture<androidx.media3.session.SessionResult> =
                if (customCommand.customAction == VideoParaIsla.ORDEN.customAction) video.alOrden(session, controller, args) else propios.alOrden(customCommand)
            override fun onMediaButtonEvent(session: MediaSession, controllerInfo: MediaSession.ControllerInfo, intent: Intent): Boolean =
                if (session.isMediaNotificationController(controllerInfo)) false else boton.alPulsar(intent)
        }
        sesion = MediaSession.Builder(this, conLetra).setSessionActivity(abrir).setCallback(alPulsar).build().also { propios.enganchar(it) }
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
        // Si no suena nada, el servicio no tiene motivo para seguir vivo. Con «Parar al quitar la app de recientes»
        // (Ajustes → Sonido), tampoco si suena: se pausa y se cierra.
        dev.arranque.musica.presentation.Ajustes.iniciar(this)
        val p = sesion?.player
        if (dev.arranque.musica.presentation.Ajustes.pararAlQuitar && p != null && p.playWhenReady) {
            p.pause()
            stopSelf()
            return
        }
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        dev.arranque.musica.widget.ActualizadorWidgets.preferencias(this).unregisterOnSharedPreferenceChangeListener(alCambiarEstilo)
        PlayerConLetra.actual = null
        botones?.soltar()
        botones = null
        videoIsla?.soltar()
        videoIsla = null
        sesion?.run { release() }
        sesion = null
        super.onDestroy()
    }

    companion object {
        /** Clave del estilo de los widgets en los extras de la sesión (la lee Ignis Island). */
        const val EXTRA_ESTILO_WIDGET = "dev.arranque.musica.ESTILO_WIDGET"
    }
}
