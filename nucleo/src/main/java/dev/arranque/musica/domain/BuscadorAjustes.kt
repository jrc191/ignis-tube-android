package dev.arranque.musica.domain

import java.text.Normalizer

/** Búsqueda en los ajustes por título o descripción, sin distinguir mayúsculas ni tildes. */
object BuscadorAjustes {
    private val marcas = Regex("\\p{M}+")
    private val signos = Regex("[^\\p{L}\\p{N}]+")

    private val guion = Regex("(?<=\\p{L})-(?=\\p{L})")
    /** «Wi-Fi» vale también como «wifi». */
    private fun palabras(t: String) = normal(t).split(' ').filter { it.isNotEmpty() }
    private fun conJuntas(t: String) = palabras(t) + if (guion in t) palabras(t.replace(guion, "")) else emptyList()
    private fun normal(t: String) = Normalizer.normalize(t.lowercase(), Normalizer.Form.NFD).replace(marcas, "").replace(signos, " ").trim()

    /**
     * Los que tienen todas las palabras de `consulta` (o su principio: «vid» encuentra «vídeo»). Primero los que las tienen
     * en el título y, de esos, los que empiezan por lo escrito.
     */
    fun <T> buscar(consulta: String, ajustes: List<T>, titulo: (T) -> String, detalle: (T) -> String): List<T> {
        val q = palabras(consulta)
        if (q.isEmpty()) return emptyList()
        val junta = q.joinToString(" ")
        fun estan(en: List<String>) = q.all { p -> en.any { it.startsWith(p) } }
        return ajustes.mapNotNull { a ->
            val t = palabras(titulo(a))
            val nota = when {
                t.joinToString(" ").startsWith(junta) -> 0
                estan(conJuntas(titulo(a))) -> 1
                estan(conJuntas(titulo(a)) + conJuntas(detalle(a))) -> 2
                else -> return@mapNotNull null
            }
            a to nota
        }.sortedBy { it.second }.map { it.first }
    }
}
