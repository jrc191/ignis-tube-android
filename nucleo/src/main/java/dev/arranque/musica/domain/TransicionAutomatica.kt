package dev.arranque.musica.domain

/**
 * La transición «Automática» de las mezclas («Reproducir mezclada», «Mezclar» en la cola y el editor), como la de
 * Spotify pero por reglas: según encajen la tonalidad (rueda Camelot) y el tempo, elige estilo y duración en compases;
 * y si la canción que se va acaba en silencio, la mezcla termina donde deja de sonar. Kotlin puro.
 */
object TransicionAutomatica {
    /** La transición elegida y por qué, en palabras (se enseña en el editor). */
    class Eleccion(val transicion: Transicion, val motivo: String)

    /**
     * null si de alguna de las dos no se sabe ni el tempo ni la tonalidad: entonces se usa el fundido de Ajustes.
     * `duracionDeMs` es lo que dura la canción que se va (para el silencio del final; 0 si no se sabe).
     */
    fun elegir(de: AnalisisCancion?, a: AnalisisCancion?, duracionDeMs: Long): Eleccion? {
        val bd = de?.bpm; val ba = a?.bpm
        val cd = de?.camelot; val ca = a?.camelot
        val tempoConocido = bd != null && ba != null
        val claveConocida = cd != null && ca != null
        if (!tempoConocido && !claveConocida) return null
        // Lo que no se sabe cuenta como «a medias»: ni encaja del todo ni choca del todo.
        val tempo = if (bd != null && ba != null) OrdenMezcla.diferenciaTempo(bd, ba) else 6.0
        val clave = if (cd != null && ca != null) cd.distancia(ca) else 2
        val compas = (bd ?: ba)?.takeIf { it > 0f }?.let { Transicion.compasMs(it) }
        fun compases(k: Int, respaldoSeg: Int): Long =
            (compas?.let { it * k } ?: (respaldoSeg * 1000L)).coerceIn(Transicion.MIN_SEG * 1000L, Transicion.MAX_SEG * 1000L)

        val estilo: EstiloTransicion
        val duracion: Long
        val motivo: String
        when {
            clave <= 1 && tempo <= 4.0 -> {
                estilo = EstiloTransicion.GRAVES; duracion = compases(8, 12)
                motivo = "Encajan en tonalidad y tempo: cambio de graves largo"
            }
            clave >= 4 && tempo > 12.0 -> {
                estilo = EstiloTransicion.CORTE; duracion = 0L
                motivo = "Chocan en tonalidad y en tempo: mejor un corte limpio"
            }
            clave <= 2 && tempo <= 8.0 -> {
                estilo = EstiloTransicion.FUNDIDO; duracion = compases(4, 8)
                motivo = "Encajan bastante: fundido medio"
            }
            else -> {
                estilo = EstiloTransicion.FUNDIDO; duracion = compases(2, 4)
                motivo = "No encajan del todo: fundido corto"
            }
        }
        // Si acaba en silencio (al menos un segundo, y no antes de la mitad), la mezcla termina donde deja de sonar.
        val fin = de?.finSonidoMs?.takeIf { duracionDeMs > 0L && it > duracionDeMs / 2 && duracionDeMs - it >= 1000L }
        val salida = fin?.let { (it - duracion).coerceAtLeast(0L) }
        val t = Transicion(
            estilo, (duracion / 1000L).toInt().coerceIn(Transicion.MIN_SEG, Transicion.MAX_SEG),
            salidaMs = salida, duracionMs = duracion.takeIf { estilo != EstiloTransicion.CORTE },
        )
        return Eleccion(t, if (fin != null) "$motivo, antes del silencio del final" else motivo)
    }
}
