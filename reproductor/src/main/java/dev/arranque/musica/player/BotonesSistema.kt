package dev.arranque.musica.player

import android.os.Bundle
import androidx.media3.common.Player
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dev.arranque.musica.domain.Repetir
import dev.arranque.musica.presentation.ContenedorMusica
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Dos botones propios en los controles del sistema (notificación y pantalla de bloqueo): el corazón, para marcar
 * la canción como favorita sin abrir la app, y repetir (no → todo → una). El icono de cada uno sigue el estado real.
 */
class BotonesSistema(private val contenedor: ContenedorMusica, private val motor: MotorMusica) {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var favoritos: Set<String> = emptySet()
    private var sesion: MediaSession? = null

    private val oyente = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_REPEAT_MODE_CHANGED, Player.EVENT_TIMELINE_CHANGED)) refrescar()
        }
    }

    /** Se engancha a la sesión ya creada: escucha el reproductor y los favoritos de la biblioteca. */
    fun enganchar(s: MediaSession) {
        sesion = s
        s.player.addListener(oyente)
        ambito.launch { contenedor.biblioteca.favoritos.collect { favoritos = it; refrescar() } }
        refrescar()
    }

    fun soltar() {
        sesion?.player?.removeListener(oyente)
        sesion = null
        ambito.cancel()
    }

    /** Las órdenes propias que se ofrecen a cada mando que se conecta (notificación, bloqueo, relojes…), y las de `extra`. */
    fun alConectar(s: MediaSession, extra: List<SessionCommand> = emptyList()): MediaSession.ConnectionResult {
        val ordenes = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon().add(FAVORITO).add(REPETIR).addSessionCommands(extra).build()
        return MediaSession.ConnectionResult.AcceptedResultBuilder(s)
            .setAvailableSessionCommands(ordenes)
            .setMediaButtonPreferences(botones(s.player))
            .build()
    }

    fun alOrden(orden: SessionCommand): ListenableFuture<SessionResult> {
        val s = sesion ?: return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_UNKNOWN))
        when (orden.customAction) {
            FAVORITO.customAction -> {
                val id = s.player.currentMediaItem?.mediaId
                if (!id.isNullOrEmpty()) {
                    // Se pinta ya el cambio; la biblioteca lo confirma al guardar.
                    favoritos = if (id in favoritos) favoritos - id else favoritos + id
                    refrescar()
                    ambito.launch { contenedor.biblioteca.alternarFavorito(id) }
                }
            }
            REPETIR.customAction -> motor.repetir(
                when (s.player.repeatMode) {
                    Player.REPEAT_MODE_OFF -> Repetir.TODO
                    Player.REPEAT_MODE_ALL -> Repetir.UNA
                    else -> Repetir.NO
                },
            )
            else -> return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
        }
        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
    }

    private fun refrescar() {
        val s = sesion ?: return
        s.setMediaButtonPreferences(botones(s.player))
    }

    private fun botones(p: Player): List<CommandButton> {
        val id = p.currentMediaItem?.mediaId
        val hayCancion = !id.isNullOrEmpty()
        val esFavorita = hayCancion && id in favoritos
        val corazon = CommandButton.Builder(if (esFavorita) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED)
            .setDisplayName(if (esFavorita) "Quitar de favoritas" else "Añadir a favoritas")
            .setSessionCommand(FAVORITO)
            .setEnabled(hayCancion)
            .build()
        val (icono, nombre) = when (p.repeatMode) {
            Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL to "Repetir todo"
            Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE to "Repetir una"
            else -> CommandButton.ICON_REPEAT_OFF to "Sin repetir"
        }
        val repetir = CommandButton.Builder(icono).setDisplayName(nombre).setSessionCommand(REPETIR).build()
        return listOf(corazon, repetir)
    }

    private companion object {
        val FAVORITO = SessionCommand("dev.arranque.musica.FAVORITO", Bundle.EMPTY)
        val REPETIR = SessionCommand("dev.arranque.musica.REPETIR", Bundle.EMPTY)
    }
}
