package dev.arranque.musica.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.media3.common.C
import androidx.media3.common.DeviceInfo
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaStyleNotificationHelper
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dev.arranque.musica.R
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.Repetir
import dev.arranque.musica.domain.albumConocido
import dev.arranque.musica.presentation.CachePortadas
import dev.arranque.musica.red.AparatoRed
import dev.arranque.musica.red.ReproductorConectado
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.abs

/**
 * La notificación y los controles de la pantalla de bloqueo cuando se escucha en otro aparato (el PC o la tele): dicen qué suena y
 * dónde, y lo manejan desde aquí, también con los botones de volumen. Es una sesión aparte de la de [ServicioMusica], que es la de lo
 * que suena en el móvil; mientras está esta, la otra se esconde ([visible]). La mantiene quien comparte ([dev.arranque.musica.compartir.ServicioCompartir]).
 */
@OptIn(UnstableApi::class)
class ControlDelOtro(private val contexto: Context, private val rep: ReproductorConectado, private val ambito: CoroutineScope, private val alPulsar: (String) -> PendingIntent) {
    private val avisos = contexto.getSystemService(NotificationManager::class.java)
    private var sesion: MediaSession? = null
    private var jugador: ReproductorDelOtro? = null
    private var puesto: List<Any?>? = null
    private var antes: EstadoReproductor? = null
    private var hora = 0L
    private var bajando: Job? = null
    private var portada: Pair<String, Bitmap?>? = null

    fun iniciar() {
        ambito.launch(Dispatchers.Main) { rep.estado.collect(::poner) }
    }

    private fun poner(e: EstadoReproductor) {
        val otro = rep.otro
        val c = e.actual
        // Al abrir, en pausa desde hace rato, no hace falta: sale cuando suena, y luego se queda aunque se pause.
        if (otro == null || c == null || (sesion == null && !e.reproduciendo)) { quitar(); return }
        val ahora = System.currentTimeMillis()
        // El avance normal lo calcula el sistema: solo se le cuenta lo que cambia.
        val a = antes
        val igual = a != null && a.copy(posicionMs = 0) == e.copy(posicionMs = 0) && abs(e.posicionMs - a.posicionMs - (if (a.reproduciendo) ahora - hora else 0)) < SALTO_MS
        antes = e; hora = ahora
        if (igual && jugador?.otro?.let { it.id == otro.id && it.estado.volumen == otro.estado.volumen } == true) return
        val j = jugador ?: ReproductorDelOtro(rep, otro).also { jugador = it }
        j.otro = otro
        if (portada?.first != c.uri) buscarPortada(c)
        j.refrescar()
        if (sesion == null) {
            avisos.createNotificationChannel(NotificationChannel(CANAL, contexto.getString(R.string.canal_reproduccion), NotificationManager.IMPORTANCE_LOW))
            sesion = MediaSession.Builder(contexto, j).setId("otro-aparato").setSessionActivity(abrir()).build()
            _visible.value = true
        }
        avisar()
    }

    private fun buscarPortada(c: Cancion) {
        portada = c.uri to null
        jugador?.portada = null
        bajando?.cancel()
        bajando = ambito.launch(Dispatchers.Main) {
            val b = try { CachePortadas.obtener(contexto, c.uri, 600) } catch (e: CancellationException) { throw e } catch (_: Exception) { null } ?: return@launch
            val bytes = withContext(Dispatchers.Default) { ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray() }
            portada = c.uri to b
            jugador?.apply { portada = bytes; refrescar() }
            avisar()
        }
    }

    private fun abrir() = PendingIntent.getActivity(
        contexto, 0, Intent(contexto, dev.arranque.musica.presentation.MusicaActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Solo si cambia algo de lo que se lee en ella: así, si se descarta en pausa, no vuelve por la cara. */
    private fun avisar() {
        val s = sesion ?: return
        val e = rep.estado.value
        val c = e.actual ?: return
        val otro = rep.otro ?: return
        val nuevo = listOf(c.id, c.titulo, c.artista, e.reproduciendo, otro.id, portada?.second)
        if (nuevo == puesto) return
        puesto = nuevo
        avisos.notify(NOTIFICACION, notificacion(s, e, c, otro))
    }

    private fun notificacion(s: MediaSession, e: EstadoReproductor, c: Cancion, otro: AparatoRed): Notification =
        NotificationCompat.Builder(contexto, CANAL).setSmallIcon(R.drawable.ic_notificacion).setContentTitle(c.titulo).setContentText(c.artista).setSubText("En ${otro.nombre}")
            .setLargeIcon(portada?.second).setContentIntent(abrir()).setOngoing(e.reproduciendo).setSilent(true).setShowWhen(false).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            // Desde Android 13 el sistema pone los suyos a partir de la sesión; antes, salen estos.
            .addAction(androidx.media3.session.R.drawable.media3_icon_previous, "Anterior", alPulsar(ANTERIOR))
            .addAction(if (e.reproduciendo) androidx.media3.session.R.drawable.media3_icon_pause else androidx.media3.session.R.drawable.media3_icon_play, if (e.reproduciendo) "Pausar" else "Reproducir", alPulsar(ALTERNAR))
            .addAction(androidx.media3.session.R.drawable.media3_icon_next, "Siguiente", alPulsar(SIGUIENTE))
            .setStyle(MediaStyleNotificationHelper.MediaStyle(s).setShowActionsInCompactView(0, 1, 2)).build()

    /** Los botones de la notificación. false si `accion` no es de aquí. */
    fun atender(accion: String?): Boolean {
        when (accion) { ANTERIOR -> rep.anterior(); ALTERNAR -> rep.alternar(); SIGUIENTE -> rep.siguiente(); else -> return false }
        return true
    }

    fun quitar() {
        if (sesion == null) return
        bajando?.cancel()
        avisos.cancel(NOTIFICACION)
        sesion?.release(); sesion = null
        jugador?.release(); jugador = null
        puesto = null; antes = null; portada = null
        _visible.value = false
    }

    companion object {
        private const val CANAL = "reproduccion"
        private const val NOTIFICACION = 7302
        private const val SALTO_MS = 1_500L
        const val ANTERIOR = "dev.arranque.musica.otro.ANTERIOR"
        const val ALTERNAR = "dev.arranque.musica.otro.ALTERNAR"
        const val SIGUIENTE = "dev.arranque.musica.otro.SIGUIENTE"
        private val _visible = MutableStateFlow(false)
        /** Si están puestos los controles de otro aparato: entonces los de este, en pausa, sobran. */
        val visible: StateFlow<Boolean> = _visible
    }
}

/** Lo que suena en otro aparato, como lo entiende Android: su estado es el que llega por la red y lo que se le pide se le manda a él. */
@OptIn(UnstableApi::class)
internal class ReproductorDelOtro(private val rep: ReproductorConectado, otro: AparatoRed) : SimpleBasePlayer(Looper.getMainLooper()) {
    var otro: AparatoRed = otro
        set(v) { field = v; volumen = v.estado.volumen }
    /** El suyo o, hasta que conteste, el que se le acaba de pedir: pulsando seguido, cada pulsación suma sobre la anterior. */
    private var volumen: Int? = otro.estado.volumen
    var portada: ByteArray? = null

    fun refrescar() = invalidateState()

    override fun getState(): State {
        rep.refrescarPosicion()
        val e = rep.estado.value
        val c = e.actual ?: return State.Builder().build()
        val volumen = volumen
        val ordenes = Player.Commands.Builder().addAll(
            COMMAND_PLAY_PAUSE, COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM, COMMAND_SEEK_TO_NEXT, COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, COMMAND_SEEK_TO_PREVIOUS, COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
            COMMAND_SET_REPEAT_MODE, COMMAND_SET_SHUFFLE_MODE, COMMAND_GET_CURRENT_MEDIA_ITEM, COMMAND_GET_TIMELINE, COMMAND_GET_METADATA,
        ).addIf(COMMAND_GET_DEVICE_VOLUME, volumen != null).addIf(COMMAND_SET_DEVICE_VOLUME_WITH_FLAGS, volumen != null).addIf(COMMAND_ADJUST_DEVICE_VOLUME_WITH_FLAGS, volumen != null).build()
        // La que suena entre otras dos, para que se pueda pasar a la anterior y a la siguiente: cuáles son lo decide el otro aparato.
        val lista = listOf(vecina("antes", e.cola.getOrNull(e.indice - 1)), actual(c, e), vecina("despues", e.cola.getOrNull(e.siguiente)))
        val posicion = e.posicionMs.coerceIn(0, if (e.duracionMs > 0) e.duracionMs else Long.MAX_VALUE)
        return State.Builder().setAvailableCommands(ordenes).setPlaylist(lista).setCurrentMediaItemIndex(1)
            .setPlaybackState(STATE_READY).setPlayWhenReady(e.reproduciendo, PLAY_WHEN_READY_CHANGE_REASON_REMOTE)
            .setContentPositionMs(if (e.reproduciendo) PositionSupplier.getExtrapolating(posicion, 1f) else PositionSupplier.getConstant(posicion))
            .setShuffleModeEnabled(e.aleatorio).setRepeatMode(when (e.repetir) { Repetir.NO -> REPEAT_MODE_OFF; Repetir.TODO -> REPEAT_MODE_ALL; Repetir.UNA -> REPEAT_MODE_ONE })
            .setDeviceInfo(DeviceInfo.Builder(DeviceInfo.PLAYBACK_TYPE_REMOTE).setMaxVolume(if (volumen != null) 100 else 0).build()).setDeviceVolume(volumen ?: 0)
            .build()
    }

    private fun actual(c: Cancion, e: EstadoReproductor): MediaItemData {
        // El artista lleva detrás dónde suena: en los controles del sistema no hay otro sitio.
        val m = MediaMetadata.Builder().setTitle(c.titulo).setArtist("${c.artista} · en ${otro.nombre}").setAlbumTitle(c.albumConocido)
            .apply { portada?.let { setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER) } }.build()
        return MediaItemData.Builder("${e.indice}:${c.id}").setMediaItem(MediaItem.Builder().setMediaId(c.id).setMediaMetadata(m).build()).setMediaMetadata(m)
            .setDurationUs(if (e.duracionMs > 0) e.duracionMs * 1_000 else C.TIME_UNSET).setIsSeekable(true).build()
    }

    private fun vecina(cual: String, c: Cancion?) = MediaItemData.Builder(cual).setMediaItem(MediaItem.Builder().setMediaId(c?.id ?: cual).setMediaMetadata(MediaMetadata.Builder().setTitle(c?.titulo).setArtist(c?.artista).build()).build()).build()

    private fun hecho(): ListenableFuture<*> = Futures.immediateVoidFuture()

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> { if (rep.estado.value.reproduciendo != playWhenReady) rep.alternar(); return hecho() }
    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        when (seekCommand) {
            COMMAND_SEEK_TO_NEXT, COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> rep.siguiente()
            COMMAND_SEEK_TO_PREVIOUS, COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> rep.anterior()
            else -> if (positionMs != C.TIME_UNSET) rep.buscar(positionMs)
        }
        return hecho()
    }
    override fun handleSetShuffleModeEnabled(shuffleModeEnabled: Boolean): ListenableFuture<*> { rep.aleatorio(shuffleModeEnabled); return hecho() }
    override fun handleSetRepeatMode(repeatMode: Int): ListenableFuture<*> {
        rep.repetir(when (repeatMode) { REPEAT_MODE_ALL -> Repetir.TODO; REPEAT_MODE_ONE -> Repetir.UNA; else -> Repetir.NO }); return hecho()
    }
    override fun handleSetDeviceVolume(deviceVolume: Int, flags: Int): ListenableFuture<*> = fijar(deviceVolume)
    override fun handleIncreaseDeviceVolume(flags: Int): ListenableFuture<*> = mas(PASO)
    override fun handleDecreaseDeviceVolume(flags: Int): ListenableFuture<*> = mas(-PASO)
    private fun mas(d: Int): ListenableFuture<*> = fijar((volumen ?: 0) + d)
    private fun fijar(v: Int): ListenableFuture<*> { if (volumen != null) v.coerceIn(0, 100).let { volumen = it; rep.volumenDelOtro(it) }; return hecho() }
    override fun handleRelease(): ListenableFuture<*> = hecho()

    private companion object { const val PASO = 5 }
}
