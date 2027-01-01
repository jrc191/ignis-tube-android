package dev.arranque.musica.domain

/** El trozo del videoclip que se comparte, en tiempos del vídeo. */
data class Trozo(val inicioMs: Long, val finMs: Long) {
    val duraMs: Long get() = finMs - inicioMs
}

/**
 * Las reglas del [Trozo]: siempre dentro del vídeo, de [MINIMA_MS] a [MAXIMA_MS] (o el vídeo entero si es más corto). Sin saber aún
 * cuánto dura (`totalMs` 0), solo se evita empezar antes del cero.
 */
object TrozoVideo {
    /** Lo que dura si no se toca. */
    const val DURACION_MS = 15_000L
    const val MINIMA_MS = 3_000L
    const val MAXIMA_MS = 30_000L
    /** Por dónde se empieza si la canción no está sonando: el principio de un videoclip suele ser la introducción o el logotipo. */
    const val INICIO_MS = 30_000L

    private fun tope(totalMs: Long) = if (totalMs > 0) totalMs else Long.MAX_VALUE / 4

    /** El que empieza justo en `inicioMs`. Cerca del final sale más corto, en vez de empezar antes. */
    fun desde(inicioMs: Long, totalMs: Long): Trozo {
        val tope = tope(totalMs)
        val i = inicioMs.coerceIn(0, (tope - MINIMA_MS).coerceAtLeast(0))
        return Trozo(i, minOf(i + DURACION_MS, tope))
    }

    /** `t` metido en un vídeo de `totalMs`, sin cambiar dónde empieza si se puede. */
    fun dentro(t: Trozo, totalMs: Long): Trozo {
        val tope = tope(totalMs)
        val i = t.inicioMs.coerceIn(0, (tope - MINIMA_MS).coerceAtLeast(0))
        return Trozo(i, minOf(i + t.duraMs.coerceIn(MINIMA_MS, MAXIMA_MS), tope))
    }

    /** El mismo, entero, a otra parte del vídeo. */
    fun mover(t: Trozo, inicioMs: Long, totalMs: Long): Trozo {
        val i = inicioMs.coerceIn(0, (tope(totalMs) - t.duraMs).coerceAtLeast(0))
        return Trozo(i, i + t.duraMs)
    }

    /** Con `centroMs` en medio (al tocar la barra). */
    fun centrado(t: Trozo, centroMs: Long, totalMs: Long): Trozo = mover(t, centroMs - t.duraMs / 2, totalMs)

    /** Mueve el principio y deja el final donde está. */
    fun conInicio(t: Trozo, inicioMs: Long): Trozo {
        val hasta = (t.finMs - MINIMA_MS).coerceAtLeast(0)
        return t.copy(inicioMs = inicioMs.coerceIn((t.finMs - MAXIMA_MS).coerceIn(0, hasta), hasta))
    }

    /** Mueve el final y deja el principio donde está. */
    fun conFin(t: Trozo, finMs: Long, totalMs: Long): Trozo {
        val tope = tope(totalMs)
        return t.copy(finMs = finMs.coerceIn(minOf(t.inicioMs + MINIMA_MS, tope), minOf(t.inicioMs + MAXIMA_MS, tope)))
    }

    /**
     * Por dónde empieza la parte del vídeo que se ve de cerca al elegir (`anchoMs`), partiendo de `vistaMs`: se mueve lo justo para
     * que el trozo entero quede dentro con algo de aire a los lados.
     */
    fun vista(vistaMs: Long, t: Trozo, anchoMs: Long, totalMs: Long): Long {
        val aire = minOf(4_000L, (anchoMs - t.duraMs).coerceAtLeast(0) / 2)
        return vistaMs.coerceIn(t.finMs + aire - anchoMs, t.inicioMs - aire).coerceIn(0, (totalMs - anchoMs).coerceAtLeast(0))
    }
}
