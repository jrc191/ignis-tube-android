package dev.arranque.musica.player

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.Format
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/**
 * Los últimos segundos de sonido que ha recibido una salida, en mono y a pocas muestras, con el instante de la canción que
 * dicen ser. Sirve para comparar dos reproductores que tocan lo mismo: en los MP3 de calidad variable ese instante se
 * equivoca hasta medio segundo tras un salto. Solo guarda mientras [activa].
 */
internal class EscuchaPcm {
    @Volatile var activa = false
        set(v) { field = v; if (!v) vaciar() }

    private val datos = FloatArray((SEGUNDOS * FRECUENCIA).toInt())
    private var total = 0L
    /** Instante de la canción (µs) justo tras la última muestra. */
    private var finUs = 0L
    private var canales = 0
    private var fs = 0
    private var codificacion = 0
    private var ultimoUs = C.TIME_UNSET
    // Lo que va sumando la muestra a medias.
    private var suma = 0f
    private var sumadas = 0
    private var fase = 0
    /** Lo que la salida suma a los instantes de la canción. */
    @Volatile var desplazamientoUs = 0L

    @Synchronized fun formato(f: Format) {
        if (canales == f.channelCount && fs == f.sampleRate && codificacion == f.pcmEncoding) return
        canales = f.channelCount; fs = f.sampleRate; codificacion = f.pcmEncoding
        vaciar()
    }

    @Synchronized fun vaciar() { total = 0; ultimoUs = C.TIME_UNSET; suma = 0f; sumadas = 0; fase = 0 }

    /** Un trozo que llega a la salida. El mismo puede llegar varias veces si no cabía: solo cuenta la primera. */
    @Synchronized fun recibir(b: ByteBuffer, enSalidaUs: Long) {
        val us = enSalidaUs - desplazamientoUs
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
    fun posicion(enSalidaUs: Long) {
        muestra = if (enSalidaUs == Long.MIN_VALUE || desplazamientoUs == C.TIME_UNSET) null else Muestra(enSalidaUs - desplazamientoUs, SystemClock.elapsedRealtime())
    }

    fun olvidarPosicion() { muestra = null }

    /**
     * Por dónde va la canción ahora mismo (ms), sonando a `velocidad`, o null si no se sabe. `currentPosition` no sirve para
     * mezclar: con la memoria de sonido llena, Media3 solo la actualiza cada cuarto de segundo.
     */
    fun posicionMs(velocidad: Float): Long? {
        val m = muestra ?: return null
        val pasados = SystemClock.elapsedRealtime() - m.cuandoMs
        return if (pasados > 1_500) null else m.us / 1000 + (pasados * velocidad).toLong()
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

        /** Lo que dura el trozo que se compara, y cuánto pueden mentir como mucho los instantes. */
        private const val TROZO_MS = 700
        private const val HOLGURA_MS = 500

        sealed interface Medida
        /** Lo que en `segundo` figura en un instante, en `primero` figura estos milisegundos después. */
        data class Error(val ms: Double) : Medida
        /** Ahora no suena nada: no se puede comparar, pero tampoco se oiría una repetición. */
        data object Silencio : Medida
        /** Aún no ha llegado bastante sonido, o no se reconoce. */
        data object Nada : Medida

        /** Busca un trozo de lo último de `segundo` en `primero`: si los instantes no mienten, están en el mismo. */
        fun comparar(primero: EscuchaPcm, segundo: EscuchaPcm): Medida {
            val uno = primero.ultimas((SEGUNDOS * 1000).toInt())
            val dos = segundo.ultimas((SEGUNDOS * 1000).toInt())
            val fin = minOf(dos.finMs, uno.finMs - HOLGURA_MS)
            val inicio = maxOf(dos.inicioMs, uno.inicioMs, fin - TROZO_MS)
            if (fin - inicio < TROZO_MS / 2) return Nada
            val trozo = dos.entre(inicio, fin)
            if (trozo.muestras.isEmpty()) return Nada
            if (trozo.muestras.all { abs(it) < 0.0005f }) return Silencio
            val ref = uno.entre(trozo.inicioMs - HOLGURA_MS, trozo.finMs + HOLGURA_MS)
            val esperado = Math.round((trozo.inicioMs - ref.inicioMs) * FRECUENCIA / 1000).toInt()
            val donde = dev.arranque.musica.domain.AlineacionRelevo.encajar(ref.muestras, trozo.muestras, esperado) ?: return Nada
            return Error(ref.inicioMs + donde * 1000.0 / FRECUENCIA - trozo.inicioMs)
        }
    }
}
