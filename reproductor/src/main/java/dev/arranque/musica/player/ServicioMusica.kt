package dev.arranque.musica.player

import android.app.PendingIntent
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** Servicio de medios: da la notificación multimedia, el control desde auriculares/pantalla de bloqueo y mantiene el audio vivo. */
class ServicioMusica : MediaSessionService() {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Main)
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
                .setChannelId(CANAL).setChannelName(dev.arranque.musica.R.string.canal_reproduccion).build()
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
            // «Reproducir» sin nada puesto: la cola guardada aún se está leyendo.
            @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
            override fun onPlaybackResumption(
                mediaSession: MediaSession, controller: MediaSession.ControllerInfo, isForPlayback: Boolean,
            ): com.google.common.util.concurrent.ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                val futuro = com.google.common.util.concurrent.SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
                val motor = MotorMusica.obtener(this@ServicioMusica)
                motor.conLaCola {
                    val p = motor.player
                    val puestas = (0 until p.mediaItemCount).map(p::getMediaItemAt)
                    if (puestas.isEmpty()) futuro.setException(UnsupportedOperationException("No hay ninguna cola guardada"))
                    else futuro.set(MediaSession.MediaItemsWithStartPosition(puestas, p.currentMediaItemIndex, p.currentPosition))
                }
                return futuro
            }
        }
        sesion = MediaSession.Builder(this, conLetra).setSessionActivity(abrir).setCallback(alPulsar).build().also { propios.enganchar(it) }
        publicarEstiloWidget()
        ambito.launch { ControlDelOtro.visible.drop(1).collect { triggerNotificationUpdate() } }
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

    /** Con la música en otro aparato salen sus controles ([ControlDelOtro]): los de aquí, en pausa, dirían otra canción. */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        if (ControlDelOtro.visible.value && !session.player.playWhenReady) androidx.core.app.ServiceCompat.stopForeground(this, androidx.core.app.ServiceCompat.STOP_FOREGROUND_REMOVE)
        else super.onUpdateNotification(session, startInForegroundRequired)
    }

    override fun onGetSession(controlInfo: MediaSession.ControllerInfo): MediaSession? = sesion

    private val hilo = android.os.Handler(android.os.Looper.getMainLooper())

    private var arrancado = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Solo la primera vez: luego ya está la notificación de Media3.
        if (!arrancado && intent?.getBooleanExtra(EXTRA_ARRANQUE, false) == true) { arrancado = true; enPrimerPlano() }
        return super.onStartCommand(intent, flags, startId)
    }

    /**
     * Recién arrancado, desde la app o desde los auriculares con ella cerrada: Android da unos segundos para enseñar la notificación y, si no
     * sale, cierra la app con un error. Sale esta enseguida y la de Media3 ocupa su sitio al empezar la música. Si no
     * empieza (sin conexión, el archivo ya no está…), se quita.
     */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun enPrimerPlano() {
        val avisos = getSystemService(android.app.NotificationManager::class.java)
        avisos.createNotificationChannel(android.app.NotificationChannel(CANAL, getString(dev.arranque.musica.R.string.canal_reproduccion), android.app.NotificationManager.IMPORTANCE_LOW))
        val aviso = androidx.core.app.NotificationCompat.Builder(this, CANAL)
            .setSmallIcon(dev.arranque.musica.R.drawable.ic_notificacion).setContentTitle("Preparando la música…").setSilent(true).build()
        androidx.core.app.ServiceCompat.startForeground(
            this, androidx.media3.session.DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID, aviso,
            if (android.os.Build.VERSION.SDK_INT >= 29) android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0,
        )
        hilo.postDelayed({
            if (sesion?.player?.playbackState == androidx.media3.common.Player.STATE_IDLE) {
                androidx.core.app.ServiceCompat.stopForeground(this, androidx.core.app.ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }, 8_000)
    }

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
        hilo.removeCallbacksAndMessages(null)
        ambito.cancel()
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
        private const val CANAL = "reproduccion"
        /** Lo ha arrancado la app (o su receptor): tiene unos segundos para ponerse en primer plano. */
        const val EXTRA_ARRANQUE = "dev.arranque.musica.ARRANQUE"
        /** Clave del estilo de los widgets en los extras de la sesión (la lee Ignis Island). */
        const val EXTRA_ESTILO_WIDGET = "dev.arranque.musica.ESTILO_WIDGET"
    }
}
