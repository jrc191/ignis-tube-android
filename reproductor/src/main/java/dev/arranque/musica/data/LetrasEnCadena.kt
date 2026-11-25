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

/**
 * Prueba varias fuentes en orden y se queda con la primera que tenga la letra. Si una falla (sin red, servicio caído) sigue con
 * la siguiente. Devuelve null solo si alguna respondió que no la tiene; si todas fallaron, lanza el error para poder reintentar.
 */
class LetrasEnCadena(private val fuentes: List<LetrasEnLinea>) : LetrasEnLinea {
    override suspend fun buscar(cancion: Cancion): String? {
        var respondio = false
        var ultimoError: Exception? = null
        for (f in fuentes) {
            try {
                f.buscar(cancion)?.let { return it }
                respondio = true
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                ultimoError = e
            }
        }
        if (!respondio && ultimoError != null) throw ultimoError
        return null
    }
}
