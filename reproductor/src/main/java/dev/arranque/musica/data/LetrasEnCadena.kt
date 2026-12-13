package dev.arranque.musica.data

import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.LetrasEnLinea
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Letras de lyrics.ovh: servicio abierto y sin clave, solo texto (sin tiempos). Se usa cuando LRCLIB no la tiene.
 * Solo se envían el artista y el título.
 */
class LyricsOvh : LetrasEnLinea {
    override suspend fun buscar(cancion: Cancion): String? = withContext(Dispatchers.IO) {
        val titulo = tituloSinInvitados(cancion.titulo)
        for (artista in (cancion.artistas.take(1) + cancion.artista).distinct()) {
            val cuerpo = pedirJson("https://api.lyrics.ovh/v1/${codificar(artista)}/${codificar(titulo)}") ?: continue
            JSONObject(cuerpo).optString("lyrics").trim().takeIf { it.isNotBlank() && it != "null" }?.let { return@withContext it }
        }
        null
    }
}

/** La letra trae marcas de tiempo LRC (`[mm:ss…]`). */
internal fun esSincronizada(letra: String): Boolean = Regex("""(?m)^\s*\[\d{1,3}:\d{1,2}""").containsMatchIn(letra)

/**
 * Prueba varias fuentes en orden. Se queda con la primera letra sincronizada; si una fuente solo tiene el texto, lo
 * guarda y sigue buscando una con tiempos, y si ninguna la tiene, devuelve ese texto. Si una falla (sin red, servicio
 * caído) sigue con la siguiente. Devuelve null solo si alguna respondió que no la tiene; si todas fallaron, lanza el
 * error para poder reintentar.
 */
class LetrasEnCadena(private val fuentes: List<LetrasEnLinea>) : LetrasEnLinea {
    override suspend fun buscar(cancion: Cancion): String? {
        var respondio = false
        var ultimoError: Exception? = null
        var soloTexto: String? = null
        for (f in fuentes) {
            try {
                val letra = f.buscar(cancion)
                respondio = true
                if (letra != null) {
                    if (esSincronizada(letra)) return letra
                    if (soloTexto == null) soloTexto = letra
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                ultimoError = e
            }
        }
        if (soloTexto != null) return soloTexto
        if (!respondio && ultimoError != null) throw ultimoError
        return null
    }
}
