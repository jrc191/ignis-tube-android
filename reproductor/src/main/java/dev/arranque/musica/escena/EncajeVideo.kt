package dev.arranque.musica.escena

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import dev.arranque.musica.data.DecodificadorAudio
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.SincroniaVideo
import dev.arranque.musica.domain.TramoVideo
import dev.arranque.musica.domain.UriEnLinea
import dev.arranque.musica.enlinea.YouTubeMusic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Cómo encaja cada videoclip con su canción ([SincroniaVideo]). Hace falta el audio de los dos (el de la canción, del archivo
 * si es tuya), así que solo se calcula la primera vez y se guarda: unos pocos números por canción.
 */
internal object EncajeVideo {
    private const val VERSION = "2"
    private const val MAX_GUARDADOS = 500
    /** Sesiones y conciertos enteros: no merece la pena. */
    private const val MAX_MS = 12 * 60_000L

    private fun prefs(contexto: Context) = contexto.getSharedPreferences("encaje_video", Context.MODE_PRIVATE)
    private fun clave(c: Cancion, video: String) = "$VERSION|${c.id}|$video"

    /** Lo ya calculado (vacío = no encajan), o null si aún no se ha mirado. */
    fun guardado(contexto: Context, c: Cancion, video: String): List<TramoVideo>? =
        if (UriEnLinea.videoId(c.uri) == video) listOf(TramoVideo(0, 0)) else prefs(contexto).getString(clave(c, video), null)?.let(SincroniaVideo::leer)

    /** Sigue aunque se cierre el reproductor o cambie la canción: lo que se empieza se acaba y queda guardado. */
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val enCurso = ConcurrentHashMap<String, Deferred<List<TramoVideo>>>()

    /**
     * Los tramos ya guardados o, si no los hay, comparando los dos audios (una sola vez aunque se pidan desde varios sitios).
     * Lanza si no se puede tener alguno de los dos: eso no se guarda y se puede volver a probar.
     */
    suspend fun obtener(contexto: Context, c: Cancion, video: String): List<TramoVideo> {
        guardado(contexto, c, video)?.let { return it }
        val k = clave(c, video)
        val nueva = ambito.async(start = CoroutineStart.LAZY) { calcular(contexto, c, video) }
        val tarea = enCurso.putIfAbsent(k, nueva) ?: nueva.also { t -> t.invokeOnCompletion { enCurso.remove(k, t) } }
        return tarea.await()
    }

    private suspend fun calcular(contexto: Context, c: Cancion, video: String): List<TramoVideo> = withContext(Dispatchers.Default) {
        if (c.duracionMs > MAX_MS) throw IOException("dura demasiado para compararla")
        // YouTube no siempre dice cuánto dura (las populares de un artista llegan con 0): entonces se sabe al tener su audio.
        val dura = c.duracionMs.takeIf { it > 0 } ?: MAX_MS
        val (h, hv) = coroutineScope {
            val deVideo = async { deYouTube(contexto, video, dura + 5 * 60_000L) }
            val id = UriEnLinea.videoId(c.uri)
            val propia = if (id != null) deYouTube(contexto, id, dura + 5_000) else huella(contexto, Uri.parse(c.uri), dura + 5_000)
            propia to deVideo.await()
        }
        SincroniaVideo.alinear(h, hv).also { t ->
            val p = prefs(contexto)
            p.edit().apply { if (p.all.size >= MAX_GUARDADOS) clear() }.putString(clave(c, video), SincroniaVideo.escribir(t)).apply()
        }
    }

    private suspend fun deYouTube(contexto: Context, id: String, hastaMs: Long): SincroniaVideo.Huella {
        val f = withContext(Dispatchers.IO) { File.createTempFile("videoclip-audio", null, contexto.cacheDir) }
        try {
            withContext(Dispatchers.IO) { YouTubeMusic.descargarAudio(id, f) }
            return try {
                huella(contexto, Uri.fromFile(f), hastaMs)
            } catch (_: IOException) {
                // Hay móviles que no abren el formato de menos calidad: con el normal.
                withContext(Dispatchers.IO) { YouTubeMusic.descargarAudio(id, f, alta = true) }
                huella(contexto, Uri.fromFile(f), hastaMs)
            }
        } finally {
            f.delete()
        }
    }

    private suspend fun huella(contexto: Context, uri: Uri, hastaMs: Long): SincroniaVideo.Huella {
        val t = withContext(Dispatchers.IO) {
            // Sin pasar de lo que dura de verdad: el decodificador reserva memoria para todo el tramo que se le pide.
            DecodificadorAudio.decodificar(contexto, uri, 0, duracionDe(contexto, uri)?.let { minOf(hastaMs, it + 1_000) } ?: hastaMs)
        } ?: throw IOException("no se pudo leer su audio")
        // El primer sonido puede no estar en el cero (retardo del códec): se cuenta como silencio.
        val m = (t.inicioMs * t.fs / 1000).toInt().let { if (it <= 0) t.muestras else FloatArray(it) + t.muestras }
        return SincroniaVideo.huella(m, t.fs)
    }

    private fun duracionDe(contexto: Context, uri: Uri): Long? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(contexto, uri)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.takeIf { it > 0 }
        } catch (_: RuntimeException) {
            null
        } finally {
            r.release()
        }
    }
}
