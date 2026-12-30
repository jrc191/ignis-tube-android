package dev.arranque.musica.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import dev.arranque.musica.domain.AjustesAudio
import dev.arranque.musica.domain.BandaParam
import dev.arranque.musica.domain.Dsp
import dev.arranque.musica.domain.Efectos
import dev.arranque.musica.domain.TipoBanda
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.tanh

/**
 * Procesador de audio del reproductor: ecualizador paramétrico (biquads en cascada), preamplificación, refuerzo de
 * graves, balance, mono, espacializador (ensanchado estéreo y crossfeed) y limitador suave. Trabaja en `double` sobre PCM de 16, 24 y 32 bits o coma flotante, sin pasar a 16 bits,
 * y no hace nada (copia directa) cuando todo está en su valor neutro.
 *
 * Los ajustes llegan desde la interfaz como un objeto inmutable; el hilo de audio solo lee la última versión.
 */
@UnstableApi
class ProcesadorAudio : BaseAudioProcessor() {
    /** Lo que ha llegado a la salida de este reproductor, para compararlo con el de otro. */
    internal val escucha = EscuchaPcm()

    @Volatile private var ajustes = AjustesAudio()
    @Volatile private var version = 0
    @Volatile private var preampLineal = 1.0
    @Volatile private var normalizacionLineal = 1.0

    private var versionAplicada = -1
    private var fs = 44100
    private var canales = 2
    private var codificacion = C.ENCODING_PCM_16BIT

    // Coeficientes por banda (iguales para todos los canales) y estado por canal y banda.
    private var b0 = DoubleArray(0); private var b1 = DoubleArray(0); private var b2 = DoubleArray(0)
    private var a1 = DoubleArray(0); private var a2 = DoubleArray(0)
    private var z1 = DoubleArray(0); private var z2 = DoubleArray(0)
    private var nBandas = 0
    private var usaEq = false
    private var gananciaIzq = 1.0
    private var gananciaDer = 1.0
    private var mono = false
    private var limitador = true
    private var gananciaGraves = 1.0
    private var espacio = 0f
    private var crossfeed = false
    // Crossfeed: paso bajo de un polo por canal y un pequeño retardo (≈0,3 ms) de lo que cruza al otro lado.
    private var alfaCruce = 0.0
    private var bajoIzq = 0.0; private var bajoDer = 0.0
    private var retardoIzq = DoubleArray(1); private var retardoDer = DoubleArray(1); private var posRetardo = 0

    /** Ganancia de ReplayGain de la canción que suena (dB). Se aplica igual con el ecualizador apagado. */
    fun fijarNormalizacion(db: Float) { normalizacionLineal = 10.0.pow(db / 20.0) }

    /**
     * Estante de graves para el «cambio de graves» de las transiciones (dB; 0 = sin efecto). null quita la banda: mientras
     * dura una mezcla se deja puesta aunque esté a 0, para que cambiar la ganancia no reinicie los filtros (ni chasque).
     */
    @Volatile private var gravesMezclaDb: Float? = null
    fun fijarGravesMezcla(db: Float?) {
        if (db == gravesMezclaDb) return
        gravesMezclaDb = db
        version++
    }

    /**
     * Filtro del carril «Filtro» de las transiciones (0,5 = sin filtro; hacia 0 paso bajo, hacia 1 paso alto; ver
     * [Dsp.filtroMezcla]). null quita la banda; como la de graves, se deja puesta mientras dura la mezcla.
     */
    @Volatile private var filtroMezcla: Float? = null
    fun fijarFiltroMezcla(v: Float?) {
        if (v == filtroMezcla) return
        filtroMezcla = v
        version++
    }

    fun fijar(nuevos: AjustesAudio) {
        preampLineal = 10.0.pow(nuevos.preampEfectivoDb / 20.0)
        ajustes = nuevos
        version++
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding !in soportados || inputAudioFormat.channelCount !in 1..8) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        // El formato nuevo vale desde [onFlush]: hasta entonces aún puede llegar el final de la canción anterior, con el suyo.
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val total = inputBuffer.remaining()
        if (total == 0) return
        val salida = replaceOutputBuffer(total)
        val a = ajustes
        val neutro = !(a.activo && a.bandas.any { abs(it.db) >= 0.01f } || (a.activo && abs(a.preampEfectivoDb) >= 0.05f) || a.balance != 0f || a.mono || a.graves >= 0.1f || a.espacio >= 0.01f || a.crossfeed || normalizacionLineal != 1.0 || gravesMezclaDb != null || filtroMezcla != null)
        if (neutro) {
            salida.put(inputBuffer)
            salida.flip()
            return
        }
        if (versionAplicada != version) reconstruir(a)

        val bytes = bytesPorMuestra(codificacion)
        val tramaBytes = bytes * canales
        val tramas = total / tramaBytes
        val preamp = (if (usaEq) preampLineal else 1.0) * normalizacionLineal * gananciaGraves
        val muestras = DoubleArray(canales)
        for (t in 0 until tramas) {
            for (ch in 0 until canales) {
                var x = leer(inputBuffer) * preamp
                if (nBandas > 0) {
                    val base = ch * nBandas
                    for (k in 0 until nBandas) {
                        // Forma directa II transpuesta.
                        val y = b0[k] * x + z1[base + k]
                        z1[base + k] = b1[k] * x - a1[k] * y + z2[base + k]
                        z2[base + k] = b2[k] * x - a2[k] * y
                        x = y
                    }
                }
                muestras[ch] = x
            }
            if (canales >= 2) {
                if (mono) { val m = (muestras[0] + muestras[1]) * 0.5; muestras[0] = m; muestras[1] = m }
                if (crossfeed && !mono) cruzar(muestras)
                if (espacio > 0f && !mono) {
                    val (l, r) = Efectos.ensanchar(muestras[0], muestras[1], espacio)
                    muestras[0] = l; muestras[1] = r
                }
                muestras[0] *= gananciaIzq
                muestras[1] *= gananciaDer
            }
            for (ch in 0 until canales) escribir(salida, limitar(muestras[ch]))
        }
        // Si llegaran bytes sueltos que no forman una trama completa, pasan sin tocar.
        while (inputBuffer.hasRemaining()) salida.put(inputBuffer.get())
        salida.flip()
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        if (inputAudioFormat != AudioProcessor.AudioFormat.NOT_SET) {
            fs = inputAudioFormat.sampleRate
            canales = inputAudioFormat.channelCount
            codificacion = inputAudioFormat.encoding
        }
        z1.fill(0.0); z2.fill(0.0)
        bajoIzq = 0.0; bajoDer = 0.0
        retardoIzq.fill(0.0); retardoDer.fill(0.0)
        versionAplicada = -1
    }

    /** Cada canal recibe los graves y medios del otro, algo más bajos y con un retardo mínimo. */
    private fun cruzar(m: DoubleArray) {
        val l = m[0]; val r = m[1]
        bajoIzq += alfaCruce * (l - bajoIzq)
        bajoDer += alfaCruce * (r - bajoDer)
        val n = retardoIzq.size
        val deIzq = retardoIzq[posRetardo]; val deDer = retardoDer[posRetardo]
        retardoIzq[posRetardo] = bajoIzq; retardoDer[posRetardo] = bajoDer
        posRetardo = (posRetardo + 1) % n
        val k = 1.0 / (1.0 + Efectos.CRUCE)
        m[0] = (l + Efectos.CRUCE * deDer) * k
        m[1] = (r + Efectos.CRUCE * deIzq) * k
    }

    override fun onReset() {
        z1 = DoubleArray(0); z2 = DoubleArray(0)
        nBandas = 0
        versionAplicada = -1
    }

    private fun reconstruir(a: AjustesAudio) {
        val activas = if (a.activo) a.bandas.filter { abs(it.db) >= 0.01f } else emptyList()
        // Las bandas de la mezcla (graves y filtro) van siempre las últimas: así ponerlas o quitarlas no mueve el estado de
        // las del ecualizador.
        val mezcla = gravesMezclaDb?.let { Dsp.coeficientes(BandaParam(GRAVES_HZ, it, 0.7f, TipoBanda.ESTANTE_GRAVE), fs.toDouble()) }
        val filtro = filtroMezcla?.let { Dsp.filtroMezcla(it, fs.toDouble()) }
        // El refuerzo de graves va tras el ecualizador y antes de las bandas de la mezcla.
        val refuerzo = if (a.graves >= 0.1f) Dsp.coeficientes(BandaParam(Efectos.GRAVES_HZ, a.graves.coerceAtMost(Efectos.MAX_GRAVES), 0.7f, TipoBanda.ESTANTE_GRAVE), fs.toDouble()) else null
        val coefs = activas.map { Dsp.coeficientes(it, fs.toDouble()) } + listOfNotNull(refuerzo, mezcla, filtro)
        val n = coefs.size
        if (n != nBandas || z1.size != n * canales) {
            // Se conserva el estado de las bandas que siguen (mismo canal, misma posición).
            val nz1 = DoubleArray(n * canales); val nz2 = DoubleArray(n * canales)
            if (z1.size == nBandas * canales) for (ch in 0 until canales) for (k in 0 until minOf(n, nBandas)) {
                nz1[ch * n + k] = z1[ch * nBandas + k]; nz2[ch * n + k] = z2[ch * nBandas + k]
            }
            z1 = nz1; z2 = nz2
        }
        nBandas = n
        b0 = DoubleArray(n) { coefs[it].b0 }; b1 = DoubleArray(n) { coefs[it].b1 }; b2 = DoubleArray(n) { coefs[it].b2 }
        a1 = DoubleArray(n) { coefs[it].a1 }; a2 = DoubleArray(n) { coefs[it].a2 }
        usaEq = a.activo && (activas.isNotEmpty() || abs(a.preampEfectivoDb) >= 0.05f)
        mono = a.mono
        limitador = a.limitador
        gananciaGraves = if (refuerzo != null) 10.0.pow(Efectos.margenGravesDb(a.graves) / 20.0) else 1.0
        espacio = a.espacio.coerceIn(0f, 1f)
        crossfeed = a.crossfeed
        alfaCruce = 1.0 - kotlin.math.exp(-2.0 * Math.PI * Efectos.CRUCE_HZ / fs)
        val muestrasRetardo = maxOf(1, Math.round(fs * 0.0003).toInt())
        if (retardoIzq.size != muestrasRetardo) {
            retardoIzq = DoubleArray(muestrasRetardo); retardoDer = DoubleArray(muestrasRetardo); posRetardo = 0
        }
        gananciaIzq = if (a.balance > 0f) 1.0 - a.balance else 1.0
        gananciaDer = if (a.balance < 0f) 1.0 + a.balance else 1.0
        versionAplicada = version
    }

    /** Limitador suave: por debajo de -1 dBFS no toca nada; por encima, curva que no llega a pasar de 0 dBFS. */
    private fun limitar(x: Double): Double {
        val u = abs(x)
        if (limitador) {
            if (u <= UMBRAL) return x
            val y = UMBRAL + (1.0 - UMBRAL) * tanh((u - UMBRAL) / (1.0 - UMBRAL))
            return if (x < 0) -y else y
        }
        return if (codificacion == C.ENCODING_PCM_FLOAT) x else x.coerceIn(-1.0, 1.0)
    }

    private fun leer(b: ByteBuffer): Double = when (codificacion) {
        C.ENCODING_PCM_16BIT -> b.short / 32768.0
        C.ENCODING_PCM_24BIT -> {
            // Tres bytes con el menos significativo primero, con signo.
            val v = (b.get().toInt() and 0xFF) or ((b.get().toInt() and 0xFF) shl 8) or (b.get().toInt() shl 16)
            v / 8388608.0
        }
        C.ENCODING_PCM_32BIT -> b.int / 2147483648.0
        else -> b.float.toDouble()
    }

    private fun escribir(o: ByteBuffer, x: Double) {
        when (codificacion) {
            C.ENCODING_PCM_16BIT -> o.putShort(Math.round(x.coerceIn(-1.0, 1.0) * 32767.0).toInt().toShort())
            C.ENCODING_PCM_24BIT -> {
                val v = Math.round(x.coerceIn(-1.0, 1.0) * 8388607.0).toInt()
                o.put(v.toByte()); o.put((v shr 8).toByte()); o.put((v shr 16).toByte())
            }
            C.ENCODING_PCM_32BIT -> o.putInt(Math.round(x.coerceIn(-1.0, 1.0) * 2147483647.0).toInt())
            else -> o.putFloat(x.toFloat())
        }
    }

    private fun bytesPorMuestra(c: Int) = when (c) { C.ENCODING_PCM_16BIT -> 2; C.ENCODING_PCM_24BIT -> 3; else -> 4 }

    private companion object {
        const val UMBRAL = 0.89   // ≈ -1 dBFS
        const val GRAVES_HZ = 180
        val soportados = setOf(C.ENCODING_PCM_16BIT, C.ENCODING_PCM_24BIT, C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT)
    }
}
