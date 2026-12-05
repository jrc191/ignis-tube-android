package dev.arranque.musica.domain

import kotlin.math.abs
import kotlin.math.sqrt

/** Forma de onda para dibujar en el editor de mezcla. Kotlin puro. */
object FormaDeOnda {
    /**
     * Reduce las muestras a `barras` alturas de 0 a 1 (el pico de cada trozo). Se suaviza con la raíz para que los
     * pasajes suaves se vean y no queden aplastados por los golpes fuertes.
     */
    fun envolvente(muestras: FloatArray, barras: Int): FloatArray {
        if (barras <= 0) return FloatArray(0)
        val r = FloatArray(barras)
        if (muestras.isEmpty()) return r
        var maximo = 0f
        for (b in 0 until barras) {
            val desde = (b.toLong() * muestras.size / barras).toInt()
            val hasta = ((b + 1).toLong() * muestras.size / barras).toInt().coerceAtLeast(desde + 1).coerceAtMost(muestras.size)
            var pico = 0f
            for (i in desde until hasta) pico = maxOf(pico, abs(muestras[i]))
            r[b] = pico
            maximo = maxOf(maximo, pico)
        }
        if (maximo <= 0f) return r
        for (b in 0 until barras) r[b] = sqrt(r[b] / maximo)
        return r
    }
}
