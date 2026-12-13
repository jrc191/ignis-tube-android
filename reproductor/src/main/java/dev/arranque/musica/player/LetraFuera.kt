package dev.arranque.musica.player

import android.content.Context
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import dev.arranque.musica.data.BaseMusica
import dev.arranque.musica.data.RepositorioSqlite
import dev.arranque.musica.domain.BibliotecaRepositorio
import dev.arranque.musica.domain.Letra
import dev.arranque.musica.domain.trozoQueSuena
import dev.arranque.musica.presentation.Ajustes
import dev.arranque.musica.presentation.ContenedorMusica
import dev.arranque.musica.widget.ActualizadorWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Reproductor que ve la sesión multimedia (notificación, pantalla de bloqueo, Bluetooth del coche): el mismo de la app,
 * pero con el verso que suena en el lugar del artista mientras hay letra sincronizada (Ajustes → Letra). Sin verso, el
 * artista de siempre.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PlayerConLetra(player: Player) : ForwardingPlayer(player) {
    private val oyentes = LinkedHashSet<Player.Listener>()
    private var verso: String? = null

    override fun addListener(listener: Player.Listener) { super.addListener(listener); oyentes += listener }
    override fun removeListener(listener: Player.Listener) { super.removeListener(listener); oyentes -= listener }

    override fun getMediaMetadata(): MediaMetadata {
        val base = super.getMediaMetadata()
        val v = verso ?: return base
        return base.buildUpon().setArtist(v).setSubtitle(v).build()
    }

    /** Cambia el verso (null = ninguno) y avisa a la sesión para que repinte la notificación. Hilo principal. */
    fun fijarVerso(nuevo: String?) {
        if (nuevo == verso) return
        verso = nuevo
        val m = mediaMetadata
        val eventos = Player.Events(androidx.media3.common.FlagSet.Builder().add(Player.EVENT_MEDIA_METADATA_CHANGED).build())
        for (o in oyentes.toList()) {
            o.onMediaMetadataChanged(m)
            o.onEvents(this, eventos)
        }
    }

    companion object {
        /** El que usa el servicio de medios ahora mismo (null si no está en marcha). */
        @Volatile var actual: PlayerConLetra? = null
    }
}

/**
 * Sigue la letra de lo que suena aunque la app no esté a la vista y manda el verso actual a la notificación y al widget
 * grande. Solo trabaja mientras suena y con la opción encendida; la letra se lee de la biblioteca al cambiar de canción.
 */
object LetraFuera {
    /** Lo que cabe en una línea de la notificación en un móvil normal (con los «…» de los trozos). */
    private const val MAX_CARACTERES = 34
    private var repo: BibliotecaRepositorio? = null
    private var cancionId: String? = null
    private var letra: Letra? = null
    private var ultimaCarga = 0L
    private var ultimoVerso: String? = null

    private fun repositorio(contexto: Context): BibliotecaRepositorio =
        ContenedorMusica.existente()?.biblioteca
            ?: repo ?: RepositorioSqlite(contexto.applicationContext, BaseMusica(contexto.applicationContext)).also { repo = it }

    fun iniciar(contexto: Context, motor: MotorMusica, ambito: CoroutineScope) {
        val app = contexto.applicationContext
        Ajustes.iniciar(app)
        ambito.launch {
            while (true) {
                delay(300)
                val e = motor.estado.value
                val c = e.actual
                if (!Ajustes.letraFuera || c == null) { publicar(app, null); continue }
                val ahora = System.currentTimeMillis()
                // Al cambiar de canción se lee su letra; si no tenía, se vuelve a mirar de vez en cuando (puede que se
                // acabe de buscar o escribir).
                if (c.id != cancionId || (letra == null && ahora - ultimaCarga > 5000)) {
                    if (c.id != cancionId) { letra = null; publicar(app, null) }
                    cancionId = c.id
                    ultimaCarga = ahora
                    letra = try { repositorio(app).letraDe(c) } catch (_: Exception) { null }
                }
                val l = letra
                if (l == null || !l.sincronizada || !motor.player.isPlaying) { if (l == null || !l.sincronizada) publicar(app, null); continue }
                // Los versos largos no caben en una línea de la notificación: se enseña el trozo que se está cantando.
                val pos = motor.player.currentPosition + Ajustes.letraDesfaseMs
                publicar(app, l.trozoQueSuena(l.indiceEn(pos), pos, MAX_CARACTERES))
            }
        }
    }

    private fun publicar(contexto: Context, verso: String?) {
        if (verso == ultimoVerso) return
        ultimoVerso = verso
        PlayerConLetra.actual?.fijarVerso(verso)
        ActualizadorWidgets.fijarVerso(contexto, verso)
    }
}
