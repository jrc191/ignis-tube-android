package dev.arranque.musica.domain

/**
 * La transición «Automática» de las mezclas («Reproducir mezclada», «Mezclar» en la cola y el editor), como la de
 * Spotify pero por reglas: según encajen la tonalidad (rueda Camelot) y el tempo, elige estilo y duración en compases.
 * Con el pulso analizado, la mezcla empieza en un compás: al empezar el outro de la que se va (o a tiempo de acabar
 * donde deja de sonar) y la que entra lo hace en su primer compás. Sin pulso, al final, antes del silencio. Con las letras de
 * las dos, además, se mueve o se acorta para que no canten a la vez ([MezclaSinPisar]). Kotlin puro.
 */
object TransicionAutomatica {
    /** La transición elegida y por qué, en palabras (se enseña en el editor). */
    class Eleccion(val transicion: Transicion, val motivo: String)

    /**
     * null si de alguna de las dos no se sabe ni el tempo ni la tonalidad: entonces se usa el fundido de Ajustes.
     * `duracionDeMs` es lo que dura la canción que se va (para el silencio del final; 0 si no se sabe). Con
     * `igualarTempo` (y una diferencia de tempo que se pueda igualar, ver [IgualarTempo]), las mezclas largas aguantan
     * más diferencia: los golpes no se separan. `vozDe` y `vozA`: cuándo se canta en cada una (null si no se sabe).
     */
    fun elegir(de: AnalisisCancion?, a: AnalisisCancion?, duracionDeMs: Long, igualarTempo: Boolean = false, vozDe: Voces? = null, vozA: Voces? = null): Eleccion? {
        val bd = de?.bpm; val ba = a?.bpm
        val cd = de?.camelot; val ca = a?.camelot
        val tempoConocido = bd != null && ba != null
        val claveConocida = cd != null && ca != null
        if (!tempoConocido && !claveConocida) return null
        // Lo que no se sabe cuenta como «a medias»: ni encaja del todo ni choca del todo.
        val tempo = if (bd != null && ba != null) OrdenMezcla.diferenciaTempo(bd, ba) else 6.0
        val clave = if (cd != null && ca != null) cd.distancia(ca) else 2
        val compas = (de?.compasMs ?: a?.compasMs)?.let { Math.round(it) }
        fun compases(k: Int, respaldoSeg: Int): Long =
            (compas?.let { it * k } ?: (respaldoSeg * 1000L)).coerceIn(Transicion.MIN_SEG * 1000L, Transicion.MAX_SEG * 1000L)

        val igualado = igualarTempo && IgualarTempo.factor(bd, ba) != null
        val estilo: EstiloTransicion
        val duracion: Long
        val motivo: String
        when {
            igualado && clave <= 1 && tempo <= 6.0 -> {
                estilo = EstiloTransicion.GRAVES; duracion = compases(8, 12)
                motivo = "Encajan en tonalidad: cambio de graves largo con el tempo igualado"
            }
            igualado && clave <= 2 && tempo <= IgualarTempo.MAX_DIFERENCIA -> {
                estilo = EstiloTransicion.FUNDIDO; duracion = compases(8, 12)
                motivo = "Encajan bastante: fundido largo con el tempo igualado"
            }
            clave <= 1 && tempo <= 1.5 -> {
                estilo = EstiloTransicion.GRAVES; duracion = compases(8, 12)
                motivo = "Encajan en tonalidad y tempo: cambio de graves largo"
            }
            // Con algo más de diferencia de tempo los golpes se van separando: mejor una mezcla más corta.
            clave <= 1 && tempo <= 4.0 -> {
                estilo = EstiloTransicion.GRAVES; duracion = compases(4, 8)
                motivo = "Encajan en tonalidad y casi en tempo: cambio de graves corto"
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
        // Lo más tarde que puede empezar la mezcla para acabar con la canción (o donde deja de sonar).
        val ultimo: Long? = (fin ?: duracionDeMs).takeIf { it > 0L }?.let { (it - duracion).coerceAtLeast(0L) }
        // Con pulso, la salida va siempre en un compás.
        fun enCompas(ms: Long, antes: Boolean): Long =
            if (de?.compasMs != null && (de.compasInicioMs != null || de.compasFinMs != null)) de.compasCerca(ms, antes) ?: ms else ms
        val conPulso = de?.compasMs != null && (de.compasInicioMs != null || de.compasFinMs != null)
        // Salida: al empezar el outro si así cabe la mezcla; si no, lo más tarde posible.
        val outro = if (ultimo != null) de?.outroInicioMs?.takeIf { it > duracionDeMs / 2 && it <= ultimo } else null
        val salida: Long? = when {
            ultimo == null -> null
            outro != null -> enCompas(outro, antes = false).let { s -> if (s > ultimo) enCompas(ultimo, antes = true) else s }
            conPulso -> enCompas(ultimo, antes = true)
            fin != null -> ultimo
            else -> null
        }?.coerceAtLeast(0L)
        // Entrada: el primer compás de la que entra (tras el silencio del principio), si se sabe y no es muy tarde.
        val entrada = a?.compasInicioMs?.takeIf { it in 1L..30_000L }
        val t = Transicion(
            estilo, (duracion / 1000L).toInt().coerceIn(Transicion.MIN_SEG, Transicion.MAX_SEG),
            salidaMs = salida, entradaMs = entrada, duracionMs = duracion.takeIf { estilo != EstiloTransicion.CORTE },
        )
        val donde = when {
            outro != null -> ", al empezar el outro"
            fin != null -> ", antes del silencio del final"
            else -> ""
        }
        val normal = Eleccion(t, motivo + donde + if (conPulso && salida != null) ", cuadrada al compás" else "")
        if (vozDe == null || vozA == null || duracionDeMs <= 0L) return normal
        val r = MezclaSinPisar.ajustar(
            t, vozDe, vozA, fin ?: duracionDeMs, puedenRimar = clave <= 1 && (igualado || tempo <= 1.5) && tempoConocido && claveConocida,
            compasMs = de?.compasMs?.takeIf { conPulso }, compasCerca = { ms -> if (conPulso) de?.compasCerca(ms, antes = true) else null },
        )
        return when (r.cambio) {
            MezclaSinPisar.Cambio.NINGUNO -> normal
            MezclaSinPisar.Cambio.RIMAN -> Eleccion(r.transicion, normal.motivo + "; los versos que coinciden riman")
            MezclaSinPisar.Cambio.RETRASADA -> Eleccion(r.transicion, "$motivo, cuando ya no se pisan las voces")
            MezclaSinPisar.Cambio.ACORTADA -> Eleccion(r.transicion, "$motivo, acortado para que no se pisen las voces")
            MezclaSinPisar.Cambio.SIN_MEZCLA -> Eleccion(r.transicion, "Las dos cantan justo en el cambio: la siguiente entra cuando acaba esta")
        }
    }
}
