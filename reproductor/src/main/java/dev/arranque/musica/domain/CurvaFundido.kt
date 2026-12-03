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
}
