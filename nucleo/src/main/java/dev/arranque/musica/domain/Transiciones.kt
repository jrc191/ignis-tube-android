package dev.arranque.musica.domain

/** Estilos de paso de una canción a otra, como los que usa un DJ. */
enum class EstiloTransicion(val etiqueta: String, val descripcion: String) {
    FUNDIDO("Fundido", "La siguiente entra mientras la anterior se apaga"),
    GRAVES("Cambio de graves", "La siguiente entra sin graves y a mitad de la mezcla se cambian de una a otra, como hacen los DJ"),
    CORTE("Corte", "Sin mezcla: pasa directamente a la siguiente"),
}

/**
 * Cómo se pasa de una canción concreta a otra concreta. `segundos` no cuenta en el corte.
 * Puntos elegidos en el editor de mezcla: `salidaMs` es dónde empieza a irse la primera (null = al final, justo para que
 * la mezcla acabe con ella) y `entradaMs`, desde dónde entra la segunda (null = desde el principio).
 */
data class Transicion(val estilo: EstiloTransicion, val segundos: Int, val salidaMs: Long? = null, val entradaMs: Long? = null) {
    /** Cuánto se solapan las dos canciones, en ms (0 en el corte). */
    val solapeMs: Long get() = if (estilo == EstiloTransicion.CORTE) 0L else segundos.coerceIn(MIN_SEG, MAX_SEG) * 1000L

    /** Tiene algún punto elegido a mano (si no, la mezcla va al final de una y al principio de la otra). */
    val conPuntos: Boolean get() = salidaMs != null || entradaMs != null

    /**
     * Dónde empieza la transición en la canción que se va, que acaba en `finMs`. El punto elegido nunca deja la mezcla
     * a medias: como tarde, empieza a tiempo de terminar con la canción.
     */
    fun inicioEn(finMs: Long): Long {
        val ultimo = (finMs - solapeMs).coerceAtLeast(0L)
        return salidaMs?.coerceIn(0L, ultimo) ?: ultimo
    }

    /** Desde dónde entra la siguiente, que dura `duracionMs` (nunca tan tarde que no dé para la mezcla). */
    fun entradaEn(duracionMs: Long): Long {
        val e = entradaMs ?: return 0L
        if (duracionMs <= 0L) return e.coerceAtLeast(0L)
        return e.coerceIn(0L, (duracionMs - solapeMs - 1000L).coerceAtLeast(0L))
    }

    companion object {
        const val MIN_SEG = 2
        const val MAX_SEG = 16
    }
}
