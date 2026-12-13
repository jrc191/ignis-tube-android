package dev.arranque.musica.data

import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.LetrasEnLinea
import dev.arranque.musica.presentation.Ajustes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.Normalizer
import kotlin.math.abs

/**
 * Letras de NetEase Cloud Music (music.163.com): mucha música latina y urbana con letra sincronizada. Es la API web
 * pública que usan muchos reproductores libres, sin clave ni cuenta. Se usa de respaldo, cuando LRCLIB no tiene la
 * letra con tiempos; se apaga en Ajustes → Letra. Solo se envían el título y el artista (y se compara la duración aquí).
 */
class NetEase : LetrasEnLinea {
    override suspend fun buscar(cancion: Cancion): String? = withContext(Dispatchers.IO) {
        if (!Ajustes.letraNetease) return@withContext null
        val titulo = tituloSinInvitados(cancion.titulo)
        val artista = cancion.artistas.firstOrNull() ?: cancion.artista
        val id = buscarId(titulo, artista, cancion.duracionMs) ?: return@withContext null
        val cuerpo = pedirJson("https://music.163.com/api/song/lyric?id=$id&lv=1&kv=1&tv=-1") ?: return@withContext null
        val j = JSONObject(cuerpo)
        if (j.optBoolean("nolyric") || j.optBoolean("uncollected")) return@withContext null
        limpiar(j.optJSONObject("lrc")?.optString("lyric").orEmpty())
    }

    /** La canción de los resultados con el mismo título y artista y, si se sabe, la misma duración (±4 s). */
    private fun buscarId(titulo: String, artista: String, duracionMs: Long): Long? {
        val cuerpo = pedirJson("https://music.163.com/api/search/get?s=${codificar("$artista $titulo")}&type=1&limit=10") ?: return null
        val canciones = JSONObject(cuerpo).optJSONObject("result")?.optJSONArray("songs") ?: return null
        val t = normal(titulo)
        val a = normal(artista)
        for (i in 0 until canciones.length()) {
            val c = canciones.getJSONObject(i)
            val artistas = c.optJSONArray("artists")
            val nombres = (0 until (artistas?.length() ?: 0)).map { normal(artistas!!.getJSONObject(it).optString("name")) }
            val mismoTitulo = normal(tituloSinInvitados(c.optString("name"))).let { it == t || it.startsWith(t) || t.startsWith(it) }
            val mismoArtista = nombres.any { it == a || it.contains(a) || a.contains(it) }
            val duracion = c.optLong("duration")
            val mismaDuracion = duracionMs <= 0 || duracion <= 0 || abs(duracion - duracionMs) <= 4000
            if (mismoTitulo && mismoArtista && mismaDuracion) return c.optLong("id").takeIf { it > 0 }
        }
        return null
    }

    /** Sin acentos, en minúscula y solo letras y números, para comparar nombres escritos de forma distinta. */
    private fun normal(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), "")

    /** Quita las líneas de créditos (作词 / 作曲…) y descarta las «letras» de piezas instrumentales. */
    private fun limpiar(lrc: String): String? {
        if (lrc.isBlank() || "纯音乐" in lrc) return null
        val creditos = Regex("""^\s*(\[[^\]]*\]\s*)+\s*(作词|作曲|编曲|制作人|混音|母带|和声|吉他|贝斯|鼓|录音|监制|出品|发行|词|曲|Lyrics|Composer|Producer|Written by)\s*[:：]""", RegexOption.IGNORE_CASE)
        val lineas = lrc.lines().filterNot { creditos.containsMatchIn(it) }
        val texto = lineas.joinToString("\n").trim()
        return texto.takeIf { t -> t.lines().any { it.replace(Regex("""\[[^\]]*\]"""), "").isNotBlank() } }
    }
}
