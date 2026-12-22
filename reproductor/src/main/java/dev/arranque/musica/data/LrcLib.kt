package dev.arranque.musica.data

import dev.arranque.musica.domain.albumConocido
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.LetrasEnLinea
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

/** Quita «(feat. X)», «[ft. X]», «(with X)» y «- feat. X» del título: los servicios de letras no suelen tenerlos así. */
internal fun tituloSinInvitados(t: String): String =
    t.replace(Regex("""\s*[(\[][^)\]]*\b(?:feat|ft|featuring|with|prod)\b[^)\]]*[)\]]""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s+[-–]\s*(?:feat|ft|featuring)\.?\s.*$""", RegexOption.IGNORE_CASE), "").trim().ifEmpty { t }

internal fun codificar(t: String): String = URLEncoder.encode(t, "UTF-8").replace("+", "%20")

/** GET con límites: HTTPS, tiempos cortos, sin redirecciones a otros sitios y respuesta de máximo 512 KB. null = 404. */
internal fun pedirJson(url: String): String? {
    val u = URL(url)
    require(u.protocol == "https") { "solo https" }
    val con = u.openConnection() as HttpURLConnection
    try {
        con.connectTimeout = 8000
        con.readTimeout = 8000
        con.instanceFollowRedirects = false
        con.setRequestProperty("User-Agent", "IgnisMusica/0.1")
        if (con.responseCode == 404) return null
        if (con.responseCode != 200) throw java.io.IOException("HTTP ${con.responseCode}")
        return String(con.inputStream.leerHasta(512 * 1024), Charsets.UTF_8)
    } finally {
        con.disconnect()
    }
}

/**
 * Letras de LRCLIB (lrclib.net): servicio abierto, sin clave y con letras sincronizadas.
 * Primero busca la coincidencia exacta; si no está, hace una búsqueda más flexible (con el primer artista y sin «feat.»).
 * Solo se envían título, artista, álbum y duración de la canción, nada más.
 */
class LrcLib : LetrasEnLinea {
    override suspend fun buscar(cancion: Cancion): String? = withContext(Dispatchers.IO) {
        val artistas = (listOf(cancion.artista) + cancion.artistas.take(1)).distinct()
        val titulos = listOf(cancion.titulo, tituloSinInvitados(cancion.titulo)).distinct()
        for (a in artistas) for (t in titulos) exacta(t, a, cancion)?.let { return@withContext it }
        for (a in artistas) flexible(titulos.last(), a, cancion)?.let { return@withContext it }
        null
    }

    private fun elegir(j: JSONObject): String? {
        val sinc = j.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
        val plana = j.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
        return sinc ?: plana
    }

    private fun exacta(titulo: String, artista: String, c: Cancion): String? {
        val cuerpo = pedirJson(
            "https://lrclib.net/api/get?track_name=${codificar(titulo)}&artist_name=${codificar(artista)}" +
                "&album_name=${codificar(c.albumConocido.orEmpty())}&duration=${c.duracionMs / 1000}",
        ) ?: return null
        return elegir(JSONObject(cuerpo))
    }

    private fun flexible(titulo: String, artista: String, c: Cancion): String? {
        val cuerpo = pedirJson("https://lrclib.net/api/search?track_name=${codificar(titulo)}&artist_name=${codificar(artista)}") ?: return null
        val lista = JSONArray(cuerpo)
        val candidatas = (0 until minOf(lista.length(), 20)).map { lista.getJSONObject(it) }.filter { !it.optBoolean("instrumental") && elegir(it) != null }
        // Misma canción: la duración debe coincidir (±6 s); entre las que valen, mejor la sincronizada.
        val validas = if (c.duracionMs > 0) candidatas.filter { abs(it.optDouble("duration") * 1000 - c.duracionMs) <= 6000 } else candidatas
        val mejor = validas.firstOrNull { it.optString("syncedLyrics").let { s -> s.isNotBlank() && s != "null" } } ?: validas.firstOrNull() ?: return null
        return elegir(mejor)
    }
}
