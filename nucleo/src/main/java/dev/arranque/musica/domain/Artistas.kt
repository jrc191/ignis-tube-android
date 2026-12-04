package dev.arranque.musica.domain

import java.util.Locale

/**
 * Los artistas de una canción vienen en una sola etiqueta separados por comas («Xiyo, Fernandezz, dn.aire»).
 * Aquí se separan y se comparan sin distinguir mayúsculas, así «dn.aire» y «Dn.Aire» son la misma persona.
 */
object Artistas {
    /** Nombres que llevan una coma dentro y no son dos artistas. */
    private val conComa = listOf("tyler, the creator", "earth, wind & fire", "crosby, stills, nash & young", "emerson, lake & palmer")
    private val separador = Regex("""\s*(?:,|;|\s[Ff]eat\.?\s|\s[Ff]t\.?\s|\s[Ff]eaturing\s)\s*""")

    /** Clave para comparar: sin mayúsculas ni espacios de más. */
    fun clave(nombre: String): String = nombre.trim().replace(Regex("\\s+"), " ").lowercase(Locale.ROOT)

    /** Separa la etiqueta en artistas distintos (sin repetir), conservando el orden en que aparecen. */
    fun separar(crudo: String): List<String> {
        val texto = crudo.trim()
        if (texto.isEmpty()) return listOf(texto)
        var resto = texto
        val fijos = ArrayList<String>(1)
        for (n in conComa) {
            val i = resto.indexOf(n, ignoreCase = true)
            if (i >= 0) { fijos += resto.substring(i, i + n.length); resto = resto.removeRange(i, i + n.length) }
        }
        val partes = resto.split(separador).map { it.trim().trim('"') }.filter { p -> p.any { it.isLetterOrDigit() } }
        val vistos = HashSet<String>()
        val salida = (fijos + partes).filter { vistos.add(clave(it)) }
        return salida.ifEmpty { listOf(texto) }
    }

    /** De las formas en que aparece un mismo artista, la más frecuente (con mayúsculas si hay empate). */
    fun elegirNombre(formas: Map<String, Int>): String =
        formas.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenByDescending { e -> e.key.any { it.isUpperCase() } }.thenBy { it.key }).first().key
}

/** Un artista de la biblioteca con todas las canciones en las que participa. */
class GrupoArtista(val clave: String, val nombre: String, val canciones: List<Cancion>)

/** Agrupa por artista individual: una canción de varios artistas sale en cada uno de ellos. Ordenado por nombre. */
fun agruparPorArtista(canciones: List<Cancion>): List<GrupoArtista> {
    val porClave = HashMap<String, MutableList<Cancion>>()
    val formas = HashMap<String, HashMap<String, Int>>()
    for (c in canciones) for (a in c.artistas) {
        val k = Artistas.clave(a)
        porClave.getOrPut(k) { ArrayList() }.add(c)
        formas.getOrPut(k) { HashMap() }.merge(a, 1, Int::plus)
    }
    return porClave.map { (k, cs) -> GrupoArtista(k, Artistas.elegirNombre(formas.getValue(k)), cs) }.sortedBy { it.nombre.lowercase(Locale.ROOT) }
}

/** ¿Participa este artista (por nombre, sin mayúsculas) en la canción? */
fun Cancion.tieneArtista(nombre: String): Boolean {
    val k = Artistas.clave(nombre)
    return artistas.any { Artistas.clave(it) == k }
}
