package dev.arranque.musica.data

import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.ColaAnterior
import org.json.JSONArray
import org.json.JSONObject

/**
 * La cola que suena, guardada en el almacenamiento privado de la app para seguir donde se dejó si Android la cierra. Las
 * canciones van enteras: así vuelve sin esperar a la biblioteca, también con las de YouTube Music que aún no sonaron.
 * La canción por la que va y su posición, que cambian a cada momento, se apuntan aparte.
 */
class ColaEnDisco(
    val canciones: List<Cancion>,
    val mezcla: Boolean,
    val tocada: Boolean,
    /** Las de YouTube Music en cuyo lugar suena tu copia, por el id de la copia. */
    val copias: Map<String, Cancion>,
    /** La que se puede recuperar, y sus copias. */
    val anterior: ColaAnterior?,
    val copiasAnterior: Map<String, Cancion>,
) {
    fun escribir(): String = JSONObject().apply {
        put("canciones", canciones(canciones)).put("mezcla", mezcla).put("tocada", tocada).put("copias", copias(copias))
        anterior?.let { a ->
            put("anterior", JSONObject().put("canciones", canciones(a.canciones)).put("indice", a.indice).put("posicion", a.posicionMs)
                .put("mezcla", a.mezcla).put("tocada", a.tocada).put("copias", copias(copiasAnterior)))
        }
    }.toString()

    companion object {
        /** null si no se entiende (o no hay ninguna canción). */
        fun leer(texto: String): ColaEnDisco? = try {
            val o = JSONObject(texto)
            val a = o.optJSONObject("anterior")
            val deAntes = a?.let { leerCanciones(it.getJSONArray("canciones")) }.orEmpty()
            ColaEnDisco(
                leerCanciones(o.getJSONArray("canciones")), o.optBoolean("mezcla"), o.optBoolean("tocada"), leerCopias(o.getJSONObject("copias")),
                if (a == null || deAntes.isEmpty()) null
                else ColaAnterior(deAntes, a.getInt("indice").coerceIn(deAntes.indices), a.getLong("posicion"), a.optBoolean("mezcla"), a.optBoolean("tocada")),
                a?.let { leerCopias(it.getJSONObject("copias")) }.orEmpty(),
            ).takeIf { it.canciones.isNotEmpty() }
        } catch (_: Exception) {
            null
        }

        private fun canciones(l: List<Cancion>) = JSONArray(l.map(::cancion))
        private fun leerCanciones(a: JSONArray) = (0 until a.length()).map { leerCancion(a.getJSONObject(it)) }
        private fun copias(m: Map<String, Cancion>) = JSONObject().also { o -> m.forEach { (id, c) -> o.put(id, cancion(c)) } }
        private fun leerCopias(o: JSONObject): Map<String, Cancion> = o.keys().asSequence().associateWith { leerCancion(o.getJSONObject(it)) }

        private fun cancion(c: Cancion) = JSONObject().put("id", c.id).put("uri", c.uri).put("titulo", c.titulo).put("artista", c.artista)
            .put("album", c.album).put("duracion", c.duracionMs).put("pista", c.pista).put("formato", c.formato).put("carpeta", c.carpeta)
            .put("lrc", c.lrcUri).put("anadida", c.anadida).put("anio", c.anio).put("genero", c.genero)

        private fun leerCancion(o: JSONObject) = Cancion(
            id = o.getString("id"), uri = o.getString("uri"), titulo = o.getString("titulo"), artista = o.getString("artista"),
            album = o.getString("album"), duracionMs = o.getLong("duracion"), pista = o.getInt("pista"), formato = o.getString("formato"),
            carpeta = o.getString("carpeta"), lrcUri = if (o.has("lrc")) o.getString("lrc") else null, anadida = o.getLong("anadida"),
            anio = o.getInt("anio"), genero = o.getString("genero"),
        )
    }
}
