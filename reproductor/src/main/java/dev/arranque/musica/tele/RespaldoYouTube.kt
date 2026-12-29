package dev.arranque.musica.tele

import android.content.Context
import android.content.SharedPreferences
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.CoincidenciasEnLinea
import dev.arranque.musica.domain.ElementoEnLinea
import dev.arranque.musica.domain.UriEnLinea
import dev.arranque.musica.domain.cancionEnLinea
import dev.arranque.musica.enlinea.YouTubeMusic
import dev.arranque.musica.tube.RedYouTube

/**
 * Ignis Tube TV: la misma canción en YouTube Music, para cuando la del móvil no llega (móvil apagado o en otra red) o
 * la tele no puede con su formato. Busca título y artista y solo acepta un resultado que sea la misma canción
 * ([CoincidenciasEnLinea.equivalente]); si no hay ninguno, el motor la salta. Lo encontrado se recuerda: la próxima vez
 * no hace falta buscar. Suena con los datos de la del móvil (título, artista, álbum).
 */
object RespaldoYouTube {
    private lateinit var prefs: SharedPreferences

    fun iniciar(contexto: Context) {
        prefs = contexto.getSharedPreferences("tele_respaldo", Context.MODE_PRIVATE)
    }

    /** La versión en YouTube Music de `c`, o null (sin red permitida, sin resultados o ninguno es la misma). */
    suspend fun buscar(c: Cancion): Cancion? {
        if (!RedYouTube.politica.permitida()) return null
        // La que se eligió a mano en el móvil para este archivo.
        dev.arranque.musica.tube.CopiasLocales.indice.videoElegido(c.id)?.let { id -> return enLineaCon(c, id, c.duracionMs) }
        prefs.getString(c.id, null)?.let { id -> return enLineaCon(c, id, c.duracionMs) }
        val artista = c.artistas.firstOrNull().orEmpty()
        val r = YouTubeMusic.buscar("${c.titulo} $artista".trim())
        val candidatas = buildList {
            (r.principal as? ElementoEnLinea.DeCancion)?.let { add(it.cancion) }
            addAll(r.canciones)
        }
        val eq = CoincidenciasEnLinea.equivalente(c, candidatas) ?: return null
        val id = UriEnLinea.videoId(eq.uri) ?: return null
        prefs.edit().putString(c.id, id).apply()
        return enLineaCon(c, id, eq.duracionMs)
    }

    /**
     * La miniatura de YouTube Music de la canción del móvil `id`, si ya se encontró allí antes (no busca nada nuevo), o
     * null. Bloquea: desde un hilo de fondo.
     */
    fun miniatura(id: String, lado: Int): android.graphics.Bitmap? {
        val video = (if (::prefs.isInitialized) prefs.getString(id, null) else null) ?: return null
        val url = YouTubeMusic.miniatura(video) ?: return null
        return dev.arranque.musica.tube.MiniaturasEnLinea.cargarUrl(url, lado)
    }

    private fun enLineaCon(c: Cancion, videoId: String, duracionMs: Long): Cancion =
        cancionEnLinea(videoId, c.titulo, c.artistas, c.album, if (duracionMs > 0) duracionMs else c.duracionMs)
}
