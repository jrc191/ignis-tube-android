package dev.arranque.musica.escena

import android.content.Context
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.enlinea.YouTubeMusic
import dev.arranque.musica.tube.RedDelMovil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Encaja los videoclips antes de que hagan falta ([EncajeVideo]): el de la canción que suena, aunque no esté abierto el
 * reproductor, y los de las dos siguientes de la cola. Así, al llegar a ellas ya se sabe por dónde empieza el vídeo.
 * Con `soloLaQueSuena` no se mira la cola: para Ignis Island, con la app cerrada, se gasta lo justo.
 */
internal object PreparaVideos {
    suspend fun seguir(contexto: Context, estado: Flow<EstadoReproductor>, soloLaQueSuena: Boolean = false) {
        estado.map { proximas(it).take(if (soloLaQueSuena) 1 else 3) }.distinctUntilChanged { a, b -> a.map { it.id } == b.map { it.id } }.collectLatest { canciones ->
            for (c in canciones) {
                if (!videoPermitido(RedDelMovil.estado.value)) return@collectLatest
                try {
                    val v = YouTubeMusic.videoMusical(c.titulo, c.artistas.ifEmpty { listOf(c.artista) }) ?: continue
                    EncajeVideo.obtener(contexto, c, v)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Se vuelve a intentar cuando suene.
                }
            }
        }
    }

    private fun proximas(e: EstadoReproductor): List<Cancion> {
        if (!e.reproduciendo) return emptyList()
        // En aleatorio solo se sabe cuál es la siguiente.
        val otra = if (e.aleatorio || e.siguiente < 0) -1 else e.siguiente + 1
        return listOf(e.indice, e.siguiente, otra).distinct().mapNotNull { e.cola.getOrNull(it) }
    }
}
