package dev.arranque.musica.domain

/** Estilos de paso de una canción a otra, como los que usa un DJ. */
enum class EstiloTransicion(val etiqueta: String, val descripcion: String) {
    FUNDIDO("Fundido", "La siguiente entra mientras la anterior se apaga"),
    GRAVES("Cambio de graves", "La siguiente entra sin graves y a mitad de la mezcla se cambian de una a otra, como hacen los DJ"),
    CORTE("Corte", "Sin mezcla: pasa directamente a la siguiente"),
}

/** Cómo se pasa de una canción concreta a otra concreta. `segundos` no cuenta en el corte. */
data class Transicion(val estilo: EstiloTransicion, val segundos: Int) {
    /** Cuánto se solapan las dos canciones, en ms (0 en el corte). */
    val solapeMs: Long get() = if (estilo == EstiloTransicion.CORTE) 0L else segundos.coerceIn(MIN_SEG, MAX_SEG) * 1000L

    companion object {
        const val MIN_SEG = 2
        const val MAX_SEG = 16
    }
}
