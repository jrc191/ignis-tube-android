package dev.arranque.musica.domain

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Curvas del fundido entre canciones. Son de potencia constante, como en los mezcladores de DJ: a mitad de la mezcla
 * cada canción suena al 71 % y el volumen total ni se hunde ni se dispara.
 * `t` va de 0 (empieza el fundido) a 1 (termina).
 */
object CurvaFundido {
    /** Volumen de la canción que entra. */
    fun entrada(t: Float): Float = sin(t.coerceIn(0f, 1f) * PI / 2).toFloat()

    /** Volumen de la canción que se va. */
    fun salida(t: Float): Float = cos(t.coerceIn(0f, 1f) * PI / 2).toFloat()

    /**
     * Volúmenes (entra, sale) según el estilo. En el cambio de graves las dos suenan casi enteras a la vez: la que entra
     * sube en la primera mitad (sin graves) y la que se va baja en la segunda (ya sin graves).
     */
    fun volumenes(estilo: EstiloTransicion, t: Float): Pair<Float, Float> = when (estilo) {
        EstiloTransicion.GRAVES -> entrada(2 * t) to salida(2 * t - 1)
        else -> entrada(t) to salida(t)
    }

    /** En el cambio de graves, a mitad de la mezcla los graves pasan de la canción que se va a la que entra. */
    fun gravesEnLaQueEntra(t: Float): Boolean = t >= 0.5f
}
