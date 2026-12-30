package dev.arranque.musica.domain

/**
 * La letra de una canción puesta en el tiempo de un trozo de su videoclip. La letra va con la canción y el videoclip puede
 * llevar una introducción, diálogos o cortes: cada verso se pasa por los tramos de [SincroniaVideo].
 */
object LetraEnVideo {
    /** Un verso dentro del trozo: los tiempos cuentan desde su principio (`desdeMs` es negativo si ya se estaba cantando). */
    data class Verso(val desdeMs: Long, val hastaMs: Long, val texto: String, val palabras: List<PalabraLetra> = emptyList()) {
        /** Cuántas palabras han empezado ya en `ms`. */
        fun palabrasSonadas(ms: Long): Int = palabras.count { it.ms <= ms }
    }

    /** Lo que se queda el último verso, que no tiene otro detrás. */
    private const val ULTIMO_MS = 6_000L
    /** Restos de un verso partido por un corte del vídeo que no da tiempo a leer. */
    private const val MINIMO_MS = 300L

    /**
     * Los versos que se cantan entre `inicioMs` y `finMs` del vídeo, en orden. `desfaseMs`: lo que se adelanta la letra a mano
     * en el reproductor. Vacía si la letra no tiene tiempos o el vídeo no encaja con la canción.
     */
    fun versos(letra: Letra, tramos: List<TramoVideo>, inicioMs: Long, finMs: Long, desfaseMs: Long = 0): List<Verso> {
        if (!letra.sincronizada) return emptyList()
        val salida = ArrayList<Verso>()
        letra.lineas.forEachIndexed { i, l ->
            if (l.texto.isBlank()) return@forEachIndexed   // una línea vacía es una pausa: solo dice dónde acaba la anterior
            val empieza = l.ms - desfaseMs
            val acaba = (letra.lineas.getOrNull(i + 1)?.ms ?: (maxOf(l.ms, l.palabras.lastOrNull()?.ms ?: 0) + ULTIMO_MS)) - desfaseMs
            tramos.forEachIndexed { k, t ->
                val s = maxOf(empieza, t.desdeMs)
                val e = minOf(acaba, tramos.getOrNull(k + 1)?.desdeMs ?: Long.MAX_VALUE)
                val mover = t.desfaseMs - inicioMs
                if (e - s < MINIMO_MS || e + mover <= 0 || s + mover >= finMs - inicioMs) return@forEachIndexed
                salida += Verso(s + mover, e + mover, l.texto.trim(), l.palabras.map { it.copy(ms = it.ms - desfaseMs + mover) })
            }
        }
        return salida.sortedBy { it.desdeMs }
    }
}
