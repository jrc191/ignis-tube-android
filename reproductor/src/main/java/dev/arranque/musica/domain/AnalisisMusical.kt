package dev.arranque.musica.domain

import kotlin.math.abs

/**
 * Lo que se sabe del sonido de una canción tras analizarla (una sola vez; se guarda). Cualquier dato puede faltar:
 * los formatos que solo abre FFmpeg (APE, DSD…) no se pueden decodificar fuera del reproductor.
 */
data class AnalisisCancion(
    /** Dónde deja de sonar de verdad (ms), antes del silencio final; null si no se sabe. */
    val finSonidoMs: Long? = null,
)

/** Cálculos sobre muestras de audio mono en coma flotante (−1..1). Kotlin puro: no sabe de dónde salen las muestras. */
object AnalisisMusical {
    /** −60 dBFS: por debajo de esto se considera silencio. */
    private const val UMBRAL_SILENCIO = 0.001f

    /**
     * Dónde termina el sonido dentro de un tramo que empieza en `inicioMs`: el final del último bloque de 50 ms que
     * supera el umbral, más un pequeño margen para no cortar la cola de una nota. Si todo el tramo es silencio, su inicio.
     */
    fun finDelSonido(muestras: FloatArray, fs: Int, inicioMs: Long): Long {
        val bloque = (fs / 20).coerceAtLeast(1)
        var ultimo = -1
        var i = 0
        while (i < muestras.size) {
            val fin = minOf(i + bloque, muestras.size)
            var pico = 0f
            for (k in i until fin) pico = maxOf(pico, abs(muestras[k]))
            if (pico > UMBRAL_SILENCIO) ultimo = fin
            i = fin
        }
        if (ultimo < 0) return inicioMs
        return inicioMs + ultimo * 1000L / fs + 150
    }
}
