package dev.arranque.musica.domain

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Para mezclar dos canciones, un segundo reproductor toma el relevo del final de la que se va. Tiene que ir clavado con el
 * primero: si va por detrás se oye dos veces la misma palabra, y si va por delante falta un trozo. Aquí se decide cómo
 * ponerlo en su sitio mientras aún está en silencio. Kotlin puro.
 */
object AlineacionRelevo {
    /** Por debajo no se distingue. */
    const val CLAVADO_MS = 12L
    /** Lo más que se admite al llegar el momento: con más se oiría repetido. */
    const val TOLERANCIA_MS = 30L
    /** Hasta aquí se corrige corriendo un poco más o menos; por encima, saltando. */
    private const val MAX_AJUSTE_MS = 60L
    /** Despacio: la salida coge el sonido a tandas, y un cambio más corto podría no llegar a oírse. */
    private const val AJUSTE_DURA_MS = 1_000L
    /** Un arranque no tarda más de esto, ni por Bluetooth. */
    const val MAX_ADELANTO_MS = 1_500L

    sealed interface Paso
    data object Listo : Paso
    /** Saltar a donde va el primero más `adelantoMs`: lo que tarda en volver a sonar. */
    data class Saltar(val adelantoMs: Long) : Paso
    /** Ir a esta velocidad durante `duranteMs`. */
    data class Ajustar(val velocidad: Float, val duranteMs: Long) : Paso

    /** `retrasoMs`: lo que va por detrás (negativo, por delante). `adelantoMs`: el que se usó la última vez que arrancó. */
    fun paso(retrasoMs: Long, adelantoMs: Long): Paso = when {
        abs(retrasoMs) <= CLAVADO_MS -> Listo
        abs(retrasoMs) <= MAX_AJUSTE_MS -> Ajustar(1f + retrasoMs.toFloat() / AJUSTE_DURA_MS, AJUSTE_DURA_MS)
        else -> Saltar((adelantoMs + retrasoMs).coerceIn(-MAX_ADELANTO_MS, MAX_ADELANTO_MS))
    }

    /**
     * Cuántas muestras hay que correr `trozo` para que coincida con `referencia` (dónde empieza dentro de ella), o null si no
     * es el mismo sonido o es silencio. En música que se repite igual hay varios sitios casi idénticos: gana el más cercano a
     * `esperado`.
     */
    fun encajar(referencia: FloatArray, trozo: FloatArray, esperado: Int): Int? {
        val huecos = referencia.size - trozo.size
        if (trozo.isEmpty() || huecos < 0) return null
        var energiaTrozo = 0.0
        for (x in trozo) energiaTrozo += x * x
        if (energiaTrozo / trozo.size < SILENCIO) return null
        val parecido = DoubleArray(huecos + 1)
        var energia = 0.0
        for (i in trozo.indices) energia += referencia[i] * referencia[i]
        for (d in 0..huecos) {
            var suma = 0.0
            for (i in trozo.indices) suma += referencia[d + i] * trozo[i]
            parecido[d] = if (energia > 0) suma / sqrt(energia * energiaTrozo) else 0.0
            if (d < huecos) energia = (energia - referencia[d] * referencia[d] + referencia[d + trozo.size] * referencia[d + trozo.size]).coerceAtLeast(0.0)
        }
        val mejor = parecido.max()
        if (mejor < MISMO_SONIDO) return null
        return (0..huecos).filter { d ->
            parecido[d] >= mejor - 0.01 && (d == 0 || parecido[d] >= parecido[d - 1]) && (d == huecos || parecido[d] >= parecido[d + 1])
        }.minByOrNull { abs(it - esperado) }
    }

    private const val SILENCIO = 1e-7
    private const val MISMO_SONIDO = 0.9
}
