package dev.arranque.musica.domain

import java.text.Normalizer
import java.util.Locale

/** Varias copias de la misma canción. `sugerida` es la que conviene conservar; la decisión final es del usuario. */
class GrupoDuplicados(val titulo: String, val canciones: List<Cancion>, val sugerida: Cancion)

/**
 * Busca la misma canción repetida, p. ej. al descargarla desde la carpeta de cada artista que participa.
 * Dos canciones son copias si el título es el mismo (sin «feat.», tildes ni signos), duran casi lo mismo y
 * comparten algún artista. Solo mira las etiquetas: no abre ficheros.
 */
object DetectorDuplicados {
    private const val TOLERANCIA_MS = 3000L
    private const val TOLERANCIA_ESTRICTA_MS = 1000L

    private val parentesisFeat = Regex("""[(\[][^)\]]*\b(?:feat|ft|featuring|with|prod)\b[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
    private val colaFeat = Regex("""\s[-–]?\s*(?:feat|ft|featuring)\.?\s.*$""", RegexOption.IGNORE_CASE)
    private val diacriticos = Regex("\\p{M}+")
    private val noAlfanum = Regex("[^\\p{L}\\p{N}]+")

    fun normalizarTitulo(titulo: String): String {
        var t = parentesisFeat.replace(titulo, " ")
        t = colaFeat.replace(t, "")
        t = Normalizer.normalize(t.lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(diacriticos, "")
        return t.replace(noAlfanum, " ").trim()
    }

    fun detectar(canciones: List<Cancion>): List<GrupoDuplicados> {
        val porTitulo = canciones.groupBy { normalizarTitulo(it.titulo) }.filterKeys { it.isNotEmpty() }
        val salida = ArrayList<GrupoDuplicados>()
        for ((_, cubo) in porTitulo) {
            if (cubo.size < 2) continue
            val artistas = cubo.map { c -> c.artistas.map(Artistas::clave).toSet() }
            val padre = IntArray(cubo.size) { it }
            fun raiz(i: Int): Int { var r = i; while (padre[r] != r) { padre[r] = padre[padre[r]]; r = padre[r] }; return r }
            for (i in cubo.indices) for (j in i + 1 until cubo.size) {
                if (sonCopias(cubo[i], cubo[j], artistas[i], artistas[j])) padre[raiz(i)] = raiz(j)
            }
            cubo.indices.groupBy { raiz(it) }.values.filter { it.size > 1 }.forEach { idx ->
                val grupo = idx.map { cubo[it] }
                salida += GrupoDuplicados(grupo.first().titulo, grupo.sortedBy { it.id }, mejor(grupo))
            }
        }
        return salida.sortedBy { it.titulo.lowercase(Locale.ROOT) }
    }

    private fun sonCopias(a: Cancion, b: Cancion, aa: Set<String>, ab: Set<String>): Boolean {
        if (a.id == b.id) return false
        val comparten = aa.any { it in ab }
        if (a.duracionMs == 0L || b.duracionMs == 0L) return comparten
        val dif = kotlin.math.abs(a.duracionMs - b.duracionMs)
        return dif <= TOLERANCIA_MS && (comparten || dif <= TOLERANCIA_ESTRICTA_MS)
    }

    /** Sin pérdida antes que con pérdida, luego la que nombra a más artistas y la más larga. */
    private fun mejor(grupo: List<Cancion>): Cancion =
        grupo.sortedWith(
            compareByDescending<Cancion> { it.sinPerdida }.thenByDescending { it.artistas.size }
                .thenByDescending { it.duracionMs }.thenBy { it.id },
        ).first()
}
