package dev.arranque.musica.domain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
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

    /**
     * Picos de graves (< 250 Hz), medios y agudos (> 2,5 kHz) de cada trozo, como las ondas de colores del editor de
     * Spotify. Todo en la misma escala: la suma de las tres del trozo más fuerte vale 1.
     */
    class Bandas(val graves: FloatArray, val medios: FloatArray, val agudos: FloatArray) {
        val size: Int get() = graves.size
    }

    fun bandas(muestras: FloatArray, fs: Int, barras: Int): Bandas {
        val g = FloatArray(barras.coerceAtLeast(0)); val m = FloatArray(g.size); val a = FloatArray(g.size)
        if (barras <= 0 || muestras.isEmpty() || fs <= 0) return Bandas(g, m, a)
        // Filtros de un polo: suaves, pero de sobra para pintar.
        val kBajo = exp(-2.0 * PI * 250.0 / fs).toFloat()
        val kAlto = exp(-2.0 * PI * 2500.0 / fs).toFloat()
        var bajo = 0f
        var hastaAlto = 0f
        for (b in 0 until barras) {
            val desde = (b.toLong() * muestras.size / barras).toInt()
            val hasta = ((b + 1).toLong() * muestras.size / barras).toInt().coerceAtLeast(desde + 1).coerceAtMost(muestras.size)
            var pg = 0f; var pm = 0f; var pa = 0f
            for (i in desde until hasta) {
                val x = muestras[i]
                bajo = (1f - kBajo) * x + kBajo * bajo
                hastaAlto = (1f - kAlto) * x + kAlto * hastaAlto
                pg = maxOf(pg, abs(bajo)); pm = maxOf(pm, abs(hastaAlto - bajo)); pa = maxOf(pa, abs(x - hastaAlto))
            }
            g[b] = pg; m[b] = pm; a[b] = pa
        }
        var maximo = 0f
        for (b in 0 until barras) maximo = maxOf(maximo, g[b] + m[b] + a[b])
        if (maximo > 0f) for (b in 0 until barras) { g[b] /= maximo; m[b] /= maximo; a[b] /= maximo }
        return Bandas(g, m, a)
    }
}
