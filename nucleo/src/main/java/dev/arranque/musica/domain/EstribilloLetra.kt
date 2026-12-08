package dev.arranque.musica.domain

import java.util.Locale

/**
 * Dónde empieza el estribillo según la letra sincronizada, sin decodificar nada: si la letra lo marca («[Estribillo]»,
 * «[Coro]», «[Chorus]»…), ahí; si no, donde empieza por primera vez el bloque de versos que más se repite (lo que más
 * se repite de una canción casi siempre es el estribillo). null sin letra sincronizada o sin nada que se repita.
 */
object EstribilloLetra {
    private val marca = Regex("""^[\[(]\s*(estribillo|coro|chorus|hook|refrain|ritornello)\b[^\])]*[\])]:?$""")
    private const val MIN_VERSOS = 2

    fun buscar(letra: Letra): Long? {
        if (!letra.sincronizada) return null
        val lineas = letra.lineas.filter { it.texto.isNotBlank() }
        lineas.firstOrNull { marca.matches(it.texto.trim().lowercase(Locale.ROOT)) }?.let { return it.ms }

        val claves = lineas.map { normalizar(it.texto) }
        var mejor = -1
        var mejorNota = 0
        for (i in claves.indices) {
            if (claves[i].length < 3) continue
            // Cada vez que el verso vuelve a salir más adelante: cuántos versos seguidos se repiten desde ahí.
            var veces = 0
            var largo = 0
            for (j in i + 1 until claves.size) {
                if (claves[j] != claves[i]) continue
                var k = 0
                while (j + k < claves.size && i + k < j && claves[i + k] == claves[j + k]) k++
                if (k >= MIN_VERSOS) { veces++; largo = maxOf(largo, k) }
            }
            // Más veces y más versos seguidos, mejor; con empate, el primero (el que abre el bloque y su primera vez).
            val nota = (veces + 1) * minOf(largo, 8)
            if (veces > 0 && nota > mejorNota) { mejorNota = nota; mejor = i }
        }
        return lineas.getOrNull(mejor)?.ms
    }

    /** Sin mayúsculas, tildes de más ni signos: «¡Oh, oh!» y «oh oh» son el mismo verso. */
    private fun normalizar(t: String): String =
        t.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() || it == ' ' }.trim().replace(Regex("\\s+"), " ")
}
