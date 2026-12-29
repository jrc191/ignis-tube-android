package dev.arranque.musica.presentation

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.ColaGuardada
import dev.arranque.musica.domain.UriEnLinea
import dev.arranque.musica.domain.VariasColas
import dev.arranque.musica.domain.cancionEnLinea
import org.json.JSONArray
import org.json.JSONObject

/**
 * Las colas guardadas (Musicolet tiene hasta 20; aquí, 10). Se guardan en el móvil y la interfaz se redibuja al
 * cambiarlas. La cola activa es la que tiene el reproductor; su copia guardada se pone al día al cambiar de cola.
 */
object Colas {
    private lateinit var prefs: SharedPreferences
    var estado by mutableStateOf(VariasColas()); private set

    fun iniciar(contexto: Context) {
        if (::prefs.isInitialized) return
        prefs = contexto.applicationContext.getSharedPreferences("musica_colas", Context.MODE_PRIVATE)
        estado = leer(prefs.getString("colas", null)) ?: VariasColas()
    }

    fun cambiar(nuevo: VariasColas) {
        estado = nuevo
        if (::prefs.isInitialized) prefs.edit().putString("colas", escribir(nuevo)).apply()
    }

    private fun escribir(v: VariasColas): String = JSONObject().apply {
        put("activa", v.activa)
        put("colas", JSONArray(v.colas.map { c ->
            JSONObject().put("id", c.id).put("nombre", c.nombre).put("indice", c.indice).put("posicion", c.posicionMs).put("ids", JSONArray(c.ids))
                .put("enLinea", JSONArray(c.enLinea.mapNotNull(::escribirCancion)))
        }))
    }.toString()

    private fun escribirCancion(c: Cancion): JSONObject? = UriEnLinea.videoId(c.uri)?.let { v ->
        JSONObject().put("video", v).put("titulo", c.titulo).put("artista", c.artista).put("album", c.album).put("duracion", c.duracionMs)
    }

    private fun leerCancion(o: JSONObject): Cancion? = o.getString("video").takeIf { UriEnLinea.videoId(UriEnLinea.ESQUEMA + it) != null }
        ?.let { cancionEnLinea(it, o.getString("titulo"), listOf(o.getString("artista")), o.optString("album"), o.optLong("duracion")) }

    private fun leer(texto: String?): VariasColas? = try {
        texto?.let { JSONObject(it) }?.let { o ->
            val a = o.getJSONArray("colas")
            val colas = (0 until a.length()).map { i ->
                val c = a.getJSONObject(i)
                val ids = c.getJSONArray("ids").let { l -> (0 until l.length()).map { l.getString(it) } }
                // Las colas de versiones anteriores no traen las de YouTube Music.
                val enLinea = c.optJSONArray("enLinea")?.let { l -> (0 until l.length()).mapNotNull { leerCancion(l.getJSONObject(it)) } }.orEmpty()
                ColaGuardada(c.getLong("id"), c.getString("nombre"), ids, c.optInt("indice"), c.optLong("posicion"), enLinea)
            }
            if (colas.isEmpty()) null else VariasColas(colas, o.optLong("activa", colas.first().id))
        }
    } catch (_: Exception) { null }
}
