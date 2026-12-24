package dev.arranque.musica.escena

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.EstadoRed
import dev.arranque.musica.domain.ReglasVideo
import dev.arranque.musica.enlinea.YouTubeMusic
import dev.arranque.musica.tube.AjustesTube
import dev.arranque.musica.tube.RedDelMovil
import dev.arranque.musica.tube.RedYouTube
import kotlinx.coroutines.CancellationException

/** Cómo fue el último intento de poner el vídeo, para enseñarlo en Ajustes → YouTube Music (null = aún ninguno). */
object EstadoVideo {
    /** Se calcula al leerla: lo que pasa con un vídeo cortado depende de un ajuste que está en la misma pantalla. */
    private var frase by mutableStateOf<(() -> String)?>(null)

    var texto: String?
        get() = frase?.invoke()
        internal set(v) { frase = v?.let { { it } }; detalle = null }

    /** El motivo técnico que ha dado YouTube, si lo hay. */
    var detalle by mutableStateOf<String?>(null)
        private set

    /** YouTube no ha mandado el vídeo entero: solo los primeros `hastaMs` (0 = nada). */
    internal fun cortado(titulo: String, hastaMs: Long, causa: String) {
        frase = {
            when {
                hastaMs <= 0 -> "YouTube no ha dado el vídeo de «$titulo»: queda la portada"
                AjustesTube.soloAlCompas -> "YouTube solo ha dado los primeros ${hastaMs / 1000} s del vídeo de «$titulo»: después queda la portada"
                else -> "YouTube solo ha dado los primeros ${hastaMs / 1000} s del vídeo de «$titulo»: después se repiten"
            }
        }
        detalle = causa
    }
}

/** Si ahora se puede poner (y preparar) el videoclip: ajustes, red y que no se esté mandando a una tele. */
internal fun videoPermitido(red: EstadoRed): Boolean =
    !dev.arranque.musica.tele.Tele.activa && ReglasVideo.permitido(AjustesTube.modoVideo, AjustesTube.ahorroDatos, RedYouTube.politica.permitida(), red)

/** El id del videoclip de la canción si ahora se puede poner vídeo ([ReglasVideo.permitido]); null si no lo hay. */
@Composable
fun rememberVideoclip(c: Cancion): String? {
    val red by RedDelMovil.estado.collectAsState()
    val permitido = videoPermitido(red)
    val id by produceState<String?>(null, c.titulo, c.artista, permitido) {
        value = null
        if (!permitido) return@produceState
        value = buscarVideoclip(c)
    }
    return id
}

/** El id del videoclip de la canción, o null si no tiene o no se ha podido buscar (queda dicho en [EstadoVideo]). */
internal suspend fun buscarVideoclip(c: Cancion): String? = try {
    YouTubeMusic.videoMusical(c.titulo, c.artistas.ifEmpty { listOf(c.artista) })
        .also { if (it == null) EstadoVideo.texto = "«${c.titulo}» no tiene videoclip en YouTube Music" }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    EstadoVideo.texto = "No se pudo buscar el videoclip de «${c.titulo}» (${e.message ?: e.javaClass.simpleName})"
    null
}
