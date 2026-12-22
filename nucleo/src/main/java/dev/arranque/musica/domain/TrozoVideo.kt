package dev.arranque.musica.domain

/** El trozo del videoclip que se comparte: siempre dentro del vídeo y de [DURACION_MS], o el vídeo entero si es más corto. */
object TrozoVideo {
    /** Lo que dura una historia sin que Instagram la parta. */
    const val DURACION_MS = 15_000L
    /** Por dónde se empieza si no se elige: el principio de un videoclip suele ser la introducción o el logotipo. */
    const val INICIO_MS = 30_000L

    fun dura(totalMs: Long): Long = if (totalMs in 1 until DURACION_MS) totalMs else DURACION_MS

    /** `inicioMs` metido en el vídeo. Sin saber aún cuánto dura (`totalMs` 0), solo se evita empezar antes del cero. */
    fun inicio(inicioMs: Long, totalMs: Long): Long =
        if (totalMs <= 0) inicioMs.coerceAtLeast(0) else inicioMs.coerceIn(0, (totalMs - DURACION_MS).coerceAtLeast(0))

    /** El inicio que deja `centroMs` en medio del trozo (al tocar la barra). */
    fun centrado(centroMs: Long, totalMs: Long): Long = inicio(centroMs - dura(totalMs) / 2, totalMs)
}
