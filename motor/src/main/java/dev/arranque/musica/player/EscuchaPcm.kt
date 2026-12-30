package dev.arranque.musica.player

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.Format
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/**
 * Los últimos segundos de sonido que ha recibido una salida, en mono y a pocas muestras, con su instante en
 * el reloj de esa salida. Sirve para comparar dos reproductores que tocan lo mismo por lo que de verdad suena: la posición que dicen no
 * basta, porque en los MP3 de calidad variable se equivoca hasta medio segundo tras un salto. Solo guarda mientras [activa].
 */
internal class EscuchaPcm {
    @Volatile var activa = false
        set(v) { field = v; if (!v) vaciar() }

    private val datos = FloatArray((SEGUNDOS * FRECUENCIA).toInt())
    private var total = 0L
    /** Instante (µs) justo tras la última muestra. */
    private var finUs = 0L
    private var canales = 0
    private var fs = 0
    private var codificacion = 0
    private var ultimoUs = C.TIME_UNSET
    // Lo que va sumando la muestra a medias.
    private var suma = 0f
    private var sumadas = 0
    private var fase = 0

    @Synchronized fun formato(f: Format) {
        if (canales == f.channelCount && fs == f.sampleRate && codificacion == f.pcmEncoding) return
        canales = f.channelCount; fs = f.sampleRate; codificacion = f.pcmEncoding
        vaciar()
    }

    @Synchronized fun vaciar() { total = 0; ultimoUs = C.TIME_UNSET; suma = 0f; sumadas = 0; fase = 0 }

    /** Un trozo que llega a la salida. El mismo puede llegar varias veces si no cabía: solo cuenta la primera. */
    @Synchronized fun recibir(b: ByteBuffer, us: Long) {
        if (!activa || us == ultimoUs || fs <= 0 || canales <= 0) return
        val bytes = when (codificacion) { C.ENCODING_PCM_16BIT -> 2; C.ENCODING_PCM_24BIT -> 3; C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 4; else -> return }
        if (total > 0 && abs(us - finUs) > 20_000) vaciar()
        ultimoUs = us
        val d = b.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val tramas = d.remaining() / (bytes * canales)
        repeat(tramas) {
            var x = 0f
            repeat(canales) {
                x += when (codificacion) {
                    C.ENCODING_PCM_16BIT -> d.short / 32768f
                    C.ENCODING_PCM_24BIT -> ((d.get().toInt() and 0xFF) or ((d.get().toInt() and 0xFF) shl 8) or (d.get().toInt() shl 16)) / 8388608f
                    C.ENCODING_PCM_32BIT -> d.int / 2147483648f
                    else -> d.float
                }
            }
            suma += x / canales
            sumadas++
            fase += FRECUENCIA
            if (fase >= fs) {
                fase -= fs
                datos[(total++ % datos.size).toInt()] = suma / sumadas
                suma = 0f; sumadas = 0
            }
        }
        finUs = us + tramas * 1_000_000L / fs
    }

    private class Muestra(val us: Long, val cuandoMs: Long)
    @Volatile private var muestra: Muestra? = null

    /** La salida acaba de decir por dónde va. */
    fun posicion(us: Long) { muestra = if (us == Long.MIN_VALUE) null else Muestra(us, SystemClock.elapsedRealtime()) }

    fun olvidarPosicion() { muestra = null }

    /** Lo que suena ahora mismo a `velocidad`, en el reloj de la salida (ms), o null si no se sabe. */
    fun sonandoMs(velocidad: Float): Double? {
        val m = muestra ?: return null
        val pasados = SystemClock.elapsedRealtime() - m.cuandoMs
        return if (pasados > 1_500) null else m.us / 1000.0 + pasados * velocidad
    }

    /** Lo que el reloj de la salida lleva de más sobre la posición de la canción; null si aún no se sabe. */
    private var deMas: Double? = null

    /**
     * Por dónde va la canción de verdad, sabiendo lo que `dice` el reproductor. Con la memoria de sonido llena, Media3 solo
     * actualiza su posición cada cuarto de segundo: va siempre igual o por detrás, así que la menor diferencia con el reloj
     * de la salida es la buena. Se usa solo en el hilo principal.
     */
    fun afinar(dice: Long, velocidad: Float): Long {
        val sonando = sonandoMs(velocidad) ?: return dice
        val diferencia = sonando - dice
        val menor = minOf(deMas ?: diferencia, diferencia)
        // Otra canción u otro punto: el reloj de la salida ya no lleva lo mismo de más.
        deMas = if (diferencia - menor > 1_200) diferencia else menor
        return Math.round(sonando - deMas!!)
    }

    class Trozo(val muestras: FloatArray, val finMs: Double) {
        val inicioMs get() = finMs - muestras.size * 1000.0 / FRECUENCIA

        /** La parte entre dos instantes (lo que haya de ella). */
        fun entre(desdeMs: Double, hastaMs: Double): Trozo {
            val i = ((desdeMs - inicioMs) * FRECUENCIA / 1000).toInt().coerceIn(0, muestras.size)
            val j = ((hastaMs - inicioMs) * FRECUENCIA / 1000).toInt().coerceIn(i, muestras.size)
            return Trozo(muestras.copyOfRange(i, j), inicioMs + j * 1000.0 / FRECUENCIA)
        }
    }

    /** Las últimas `ms` guardadas (o las que haya). */
    @Synchronized fun ultimas(ms: Int): Trozo {
        val n = minOf(total, datos.size.toLong(), ms * FRECUENCIA / 1000L).toInt()
        return Trozo(FloatArray(n) { datos[((total - n + it) % datos.size).toInt()] }, finUs / 1000.0)
    }

    companion object {
        /** Muestras por segundo: un cuarto de milisegundo de precisión. */
        const val FRECUENCIA = 4_000
        private const val SEGUNDOS = 5f

        /** Lo que dura el trozo que se compara, y cuánto pueden mentir como mucho las posiciones. */
        private const val TROZO_MS = 700
        private const val HOLGURA_MS = 500

        sealed interface Medida
        /** `segundo` va estos milisegundos por detrás de `primero` (negativo, por delante). */
        data class Retraso(val ms: Double) : Medida
        /** Ahora no suena nada: no se puede comparar, pero tampoco se oiría una repetición. */
        data object Silencio : Medida
        /** Aún no ha llegado bastante sonido, o no se reconoce. */
        data object Nada : Medida

        /**
         * Compara lo que suena en cada uno. `a` y `b`: lo que suena en `primero` y en `segundo` en un mismo momento, en el reloj
         * de cada uno. `porPosicion`: el retraso que dicen sus posiciones, para saber dónde buscar.
         */
        fun comparar(primero: EscuchaPcm, segundo: EscuchaPcm, a: Double, b: Double, porPosicion: Double): Medida {
            val uno = primero.ultimas((SEGUNDOS * 1000).toInt())
            val dos = segundo.ultimas((SEGUNDOS * 1000).toInt())
            // Un instante t de `segundo` cae en t + salto de `primero` si las posiciones no mienten.
            val salto = a - porPosicion - b
            val fin = minOf(dos.finMs, uno.finMs - HOLGURA_MS - salto)
            val inicio = maxOf(dos.inicioMs, uno.inicioMs - salto, fin - TROZO_MS)
            if (fin - inicio < TROZO_MS / 2) return Nada
            val trozo = dos.entre(inicio, fin)
            if (trozo.muestras.isEmpty()) return Nada
            if (trozo.muestras.all { abs(it) < 0.0005f }) return Silencio
            val ref = uno.entre(trozo.inicioMs + salto - HOLGURA_MS, trozo.finMs + salto + HOLGURA_MS)
            val esperado = Math.round((trozo.inicioMs + salto - ref.inicioMs) * FRECUENCIA / 1000).toInt()
            val donde = dev.arranque.musica.domain.AlineacionRelevo.encajar(ref.muestras, trozo.muestras, esperado) ?: return Nada
            return Retraso((a - (ref.inicioMs + donde * 1000.0 / FRECUENCIA)) - (b - trozo.inicioMs))
        }
    }
}
