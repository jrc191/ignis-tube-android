package dev.arranque.musica.domain

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Igualar el tempo durante una mezcla, como hace un DJ: las dos canciones suenan siempre al mismo tempo, así los golpes
 * no se separan. La que entra empieza al tempo de la que se va y, a lo largo de la mezcla, las dos se deslizan juntas
 * hasta el tempo de la que entra, que acaba a su velocidad normal. El tono no cambia (lo hace el reproductor). Kotlin puro.
 */
object IgualarTempo {
    /** Más de un 8 % de diferencia ya se nota al estirar: no se iguala. */
    const val MAX_DIFERENCIA = 8.0
    /** Menos de un 0,3 % no hace falta: en una mezcla no da tiempo a que se separen. */
    const val MIN_DIFERENCIA = 0.3

    /**
     * Cuánto hay que acelerar la que entra (`b`) para que suene al tempo de la que se va (`a`), contando que una canción
     * al doble o a la mitad de tempo también encaja. null si no se sabe algún tempo, si ya coinciden o si la diferencia
     * es demasiada.
     */
    fun factor(a: Float?, b: Float?): Double? {
        if (a == null || b == null || a <= 0f || b <= 0f) return null
        var r = a.toDouble() / b
        while (r > sqrt(2.0)) r /= 2
        while (r < 1 / sqrt(2.0)) r *= 2
        val diferencia = abs(ln(r)) * 100
        if (diferencia < MIN_DIFERENCIA || diferencia > MAX_DIFERENCIA) return null
        return r
    }

    /**
     * Velocidades (la que se va, la que entra) en el punto `t` de la mezcla (0 a 1) con el factor `r` de [factor]: al
     * empezar, la que se va a su velocidad y la que entra a la de la otra (`r`); al acabar, la que entra a la suya (1).
     * En todo momento suenan al mismo tempo.
     */
    fun velocidades(r: Double, t: Float): Pair<Float, Float> {
        val p = t.coerceIn(0f, 1f).toDouble()
        return r.pow(-p).toFloat() to r.pow(1 - p).toFloat()
    }
}
