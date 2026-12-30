package dev.arranque.musica.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.text.Normalizer

/** Cómo se escribe el valor de una condición. */
enum class ValorCampo { TEXTO, NUMERO, NINGUNO }

/**
 * En qué se fija una condición. `si` y `no` son las dos formas de comparar («contiene» / «no contiene»), y `unidad`, lo que va
 * detrás del número.
 */
enum class CampoRegla(val etiqueta: String, val valor: ValorCampo, val si: String, val no: String, val unidad: String = "") {
    ARTISTA("Artista", ValorCampo.TEXTO, "contiene", "no contiene"),
    GENERO("Género", ValorCampo.TEXTO, "contiene", "no contiene"),
    ALBUM("Álbum", ValorCampo.TEXTO, "contiene", "no contiene"),
    TITULO("Título", ValorCampo.TEXTO, "contiene", "no contiene"),
    CARPETA("Carpeta", ValorCampo.TEXTO, "contiene", "no contiene"),
    ANIO("Año", ValorCampo.NUMERO, "desde", "hasta"),
    DURACION("Duración", ValorCampo.NUMERO, "más de", "menos de", "min"),
    ANADIDA("Añadida", ValorCampo.NUMERO, "hace menos de", "hace más de", "días"),
    ESCUCHAS("Escuchada", ValorCampo.NUMERO, "más de", "menos de", "veces"),
    ULTIMA("Última escucha", ValorCampo.NUMERO, "hace menos de", "hace más de", "días"),
    FAVORITA("Favorita", ValorCampo.NINGUNO, "sí", "no"),
    SIN_PERDIDA("Sin pérdida", ValorCampo.NINGUNO, "sí", "no"),
    YOUTUBE("De YouTube Music", ValorCampo.NINGUNO, "sí", "no"),
}

/** Una condición: el campo, si se cumple (`si`) o lo contrario, y con qué se compara. */
@Serializable
data class Regla(val campo: CampoRegla, val si: Boolean = true, val valor: String = "") {
    /** Le falta el valor: aún se está escribiendo y no cuenta. */
    val incompleta: Boolean get() = when (campo.valor) { ValorCampo.TEXTO -> valor.isBlank(); ValorCampo.NUMERO -> valor.toIntOrNull() == null; ValorCampo.NINGUNO -> false }

    /** «Año desde 2010», «Favorita», «No de YouTube Music». */
    val texto: String get() = when (campo.valor) {
        ValorCampo.NINGUNO -> if (si) campo.etiqueta else "No ${campo.etiqueta.replaceFirstChar { it.lowercase() }}"
        ValorCampo.TEXTO -> "${campo.etiqueta} ${if (si) "con" else "sin"} «${valor.trim()}»"
        ValorCampo.NUMERO -> "${campo.etiqueta} ${(if (si) campo.si else campo.no)} $valor ${campo.unidad}".trim()
    }
}

enum class OrdenReglas(val etiqueta: String) {
    MAS_ESCUCHADAS("Más escuchadas"), RECIENTES("Recién añadidas"), OLVIDADAS("Hace más que no suenan"), ARTISTA("Artista y álbum"), TITULO("Título"), AZAR("Al azar cada día"),
}

/** Una lista que se rellena sola con las canciones que cumplen sus condiciones, y cambia cuando cambia tu música. */
@Serializable
data class ListaPorReglas(
    val id: String, val nombre: String, val reglas: List<Regla>,
    /** Tienen que cumplirse todas; si no, basta con una. */
    val todas: Boolean = true,
    val orden: OrdenReglas = OrdenReglas.MAS_ESCUCHADAS,
    /** Como mucho; 0 = sin límite. */
    val limite: Int = 0,
) {
    val clave: String get() = CLAVE + id

    val resumen: String get() = reglas.filterNot { it.incompleta }.joinToString(if (todas) " · " else " o ") { it.texto }

    fun canciones(todasLas: List<Cancion>, escuchas: Map<String, Escucha>, favoritas: Set<String>, ahoraMs: Long, dia: Long): List<Cancion> {
        val valen = reglas.filterNot { it.incompleta }.map { Lista(it) }
        if (valen.isEmpty()) return emptyList()
        val salen = todasLas.filter { c ->
            val e = escuchas[c.id]
            if (todas) valen.all { it.cumple(c, e, c.id in favoritas, ahoraMs) } else valen.any { it.cumple(c, e, c.id in favoritas, ahoraMs) }
        }
        val ordenadas = when (orden) {
            OrdenReglas.MAS_ESCUCHADAS -> salen.sortedByDescending { escuchas[it.id]?.veces ?: 0 }
            OrdenReglas.RECIENTES -> salen.sortedByDescending { it.anadida }
            OrdenReglas.OLVIDADAS -> salen.sortedBy { escuchas[it.id]?.ultima ?: 0 }
            OrdenReglas.ARTISTA -> salen.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { c: Cancion -> c.artista }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.album }.thenBy { it.pista })
            OrdenReglas.TITULO -> salen.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.titulo })
            // El mismo orden durante todo el día: si no, cambiaría con cada canción que suena.
            OrdenReglas.AZAR -> salen.sortedBy { it.id }.shuffled(kotlin.random.Random(dia * 31 + id.hashCode()))
        }
        return if (limite > 0) ordenadas.take(limite) else ordenadas
    }

    /** Una condición lista para mirarla en miles de canciones: el texto ya sin tildes y el número ya leído. */
    private class Lista(private val r: Regla) {
        private val texto = normal(r.valor)
        private val n = r.valor.toLongOrNull() ?: 0

        fun cumple(c: Cancion, e: Escucha?, favorita: Boolean, ahoraMs: Long): Boolean = when (r.campo) {
            CampoRegla.ARTISTA -> contiene(c.artista)
            CampoRegla.GENERO -> contiene(c.genero)
            CampoRegla.ALBUM -> contiene(c.album)
            CampoRegla.TITULO -> contiene(c.titulo)
            CampoRegla.CARPETA -> contiene(java.net.URLDecoder.decode(c.carpeta.replace("+", "%2B").replace(Regex("%(?![0-9A-Fa-f]{2})"), "%25"), "UTF-8"))
            // Sin año no se sabe: no cumple ni una cosa ni la otra.
            CampoRegla.ANIO -> c.anio > 0 && if (r.si) c.anio >= n else c.anio <= n
            CampoRegla.DURACION -> c.duracionMs > 0 && if (r.si) c.duracionMs > n * 60_000 else c.duracionMs < n * 60_000
            CampoRegla.ANADIDA -> c.anadida > 0 && (ahoraMs - c.anadida < n * DIA_MS) == r.si
            CampoRegla.ESCUCHAS -> (e?.veces ?: 0).let { if (r.si) it > n else it < n }
            // La que nunca ha sonado cuenta como de hace muchísimo.
            CampoRegla.ULTIMA -> (e != null && e.ultima > 0 && ahoraMs - e.ultima < n * DIA_MS) == r.si
            CampoRegla.FAVORITA -> favorita == r.si
            CampoRegla.SIN_PERDIDA -> c.sinPerdida == r.si
            CampoRegla.YOUTUBE -> (c.origen == Origen.YOUTUBE) == r.si
        }

        private fun contiene(t: String) = (texto in normal(t)) == r.si
    }

    companion object {
        /** Delante del id, para que no se confunda con la clave de un mix. */
        const val CLAVE = "reglas:"
        private const val DIA_MS = 24L * 3600 * 1000
        private val marcas = Regex("\\p{M}+")
        private val json = Json { ignoreUnknownKeys = true }
        private fun normal(t: String) = Normalizer.normalize(t.trim().lowercase(), Normalizer.Form.NFD).replace(marcas, "")

        fun escribir(l: ListaPorReglas): String = json.encodeToString(serializer(), l)
        /** null si no se entiende (de una versión más nueva, por ejemplo). */
        fun leer(texto: String): ListaPorReglas? = try { json.decodeFromString(serializer(), texto) } catch (_: IllegalArgumentException) { null }
    }
}
