package dev.arranque.musica.presentation

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray

/**
 * Marcadores dentro de una canción: puntos guardados de una pista (una sesión de DJ, un podcast, un audiolibro) para
 * volver a ellos. Se guardan en el móvil por canción, como los ajustes; la interfaz se redibuja al cambiarlos.
 */
object Marcadores {
    private lateinit var prefs: SharedPreferences
    /** Sube con cada cambio: leerlo desde Compose hace que se repinte lo que enseña marcadores. */
    var version by mutableIntStateOf(0); private set

    fun iniciar(contexto: Context) {
        if (::prefs.isInitialized) return
        prefs = contexto.applicationContext.getSharedPreferences("musica_marcadores", Context.MODE_PRIVATE)
    }

    /** Los marcadores de la canción, en milisegundos y en orden. */
    fun de(cancionId: String): List<Long> {
        version   // para que Compose se entere de los cambios
        if (!::prefs.isInitialized) return emptyList()
        val texto = prefs.getString(cancionId, null) ?: return emptyList()
        return try { JSONArray(texto).let { a -> (0 until a.length()).map { a.getLong(it) } }.sorted() } catch (_: Exception) { emptyList() }
    }

    /** Añade un marcador; si ya hay uno a menos de 2 s, no lo repite. Devuelve si se añadió. */
    fun anadir(cancionId: String, ms: Long): Boolean {
        val actuales = de(cancionId)
        if (actuales.any { kotlin.math.abs(it - ms) < 2000 }) return false
        guardar(cancionId, actuales + ms.coerceAtLeast(0))
        return true
    }

    fun quitar(cancionId: String, ms: Long) = guardar(cancionId, de(cancionId) - ms)

    private fun guardar(cancionId: String, lista: List<Long>) {
        prefs.edit().apply {
            if (lista.isEmpty()) remove(cancionId) else putString(cancionId, JSONArray(lista.sorted()).toString())
        }.apply()
        version++
    }
}
