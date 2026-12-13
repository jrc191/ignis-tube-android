package dev.arranque.musica.domain

/**
 * Lo que se lleva hecho al sincronizar una letra a mano: cada verso con su momento de entrada (null si aún no se ha
 * marcado). Se marca verso a verso mientras suena la canción y al final se guarda como LRC.
 */
data class SincronizacionLetra(val versos: List<String>, val tiempos: List<Long?>) {
    init { require(versos.size == tiempos.size) }

    val marcados: Int get() = tiempos.count { it != null }
    val completa: Boolean get() = tiempos.all { it != null }
    /** Primer verso sin marcar (o el último si ya están todos). */
    val siguiente: Int get() = tiempos.indexOfFirst { it == null }.let { if (it < 0) versos.lastIndex else it }

    fun marcar(i: Int, ms: Long) = if (i !in versos.indices) this else copy(tiempos = tiempos.toMutableList().also { it[i] = ms.coerceAtLeast(0) })
    fun quitar(i: Int) = if (i !in versos.indices) this else copy(tiempos = tiempos.toMutableList().also { it[i] = null })
    fun quitarTodo() = copy(tiempos = List(versos.size) { null })

    /**
     * Un tiempo para cada verso, siempre en orden. Los que faltan se reparten entre sus vecinos marcados; los del final,
     * cada 2 s tras el último (así no se pierde ningún verso al guardar).
     */
    fun tiemposCompletos(): List<Long> {
        val salida = LongArray(versos.size)
        var anterior = 0L
        var i = 0
        while (i < versos.size) {
            val t = tiempos[i]
            if (t != null) { anterior = maxOf(t, anterior); salida[i] = anterior; i++; continue }
            var j = i
            while (j < versos.size && tiempos[j] == null) j++
            val huecos = j - i
            val fin = if (j < versos.size) maxOf(tiempos[j]!!, anterior) else null
            for (k in 0 until huecos) {
                salida[i + k] = if (fin != null) anterior + (fin - anterior) * (k + 1) / (huecos + 1) else anterior + 2000L * (k + 1)
            }
            anterior = salida[j - 1]
            i = j
        }
        return salida.toList()
    }

    /** La letra en formato LRC (`[mm:ss.xx] verso`), lista para guardar. */
    fun lrc(): String = tiemposCompletos().zip(versos).joinToString("\n") { (ms, v) -> "[${marca(ms)}] $v".trimEnd() }

    companion object {
        /** Empieza desde una letra: si ya estaba sincronizada se conservan sus tiempos para retocarlos. */
        fun desde(letra: Letra): SincronizacionLetra {
            val lineas = letra.lineas.filter { it.texto.isNotBlank() }
            return SincronizacionLetra(lineas.map { it.texto }, lineas.map { if (letra.sincronizada) it.ms else null })
        }

        /**
         * Versos a partir de un texto pegado: una línea por verso, sin líneas vacías ni encabezados de sección como
         * «[Coro]» o «[Verso 1: Artista]» (los de Genius). Si el texto ya trae tiempos LRC, se conservan.
         */
        fun desdeTexto(texto: String): SincronizacionLetra {
            val letra = LectorLrc.leer(texto) ?: return SincronizacionLetra(emptyList(), emptyList())
            val lineas = letra.lineas.filter { it.texto.isNotBlank() && !(!letra.sincronizada && esEncabezado(it.texto)) }
            return SincronizacionLetra(lineas.map { it.texto.trim() }, lineas.map { if (letra.sincronizada) it.ms else null })
        }

        private fun esEncabezado(linea: String): Boolean {
            val t = linea.trim()
            return (t.startsWith("[") && t.endsWith("]")) || (t.startsWith("(") && t.endsWith(")") && t.length <= 30 && t.contains(Regex("(?i)coro|estribillo|verso|intro|outro|puente|chorus|verse|bridge|hook|pre-?coro|pre-?chorus")))
        }

        /** `mm:ss.xx` (centésimas), como en los ficheros LRC. */
        fun marca(ms: Long): String {
            val c = ms.coerceAtLeast(0) / 10
            return "%02d:%02d.%02d".format(java.util.Locale.ROOT, c / 6000, (c / 100) % 60, c % 100)
        }
    }
}
