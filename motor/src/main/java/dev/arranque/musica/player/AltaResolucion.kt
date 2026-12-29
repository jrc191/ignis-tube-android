package dev.arranque.musica.player

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessorChain
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.audio.AudioOutputProvider
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.AudioTrackAudioOutputProvider
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioOutputProvider
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import com.google.common.primitives.ImmutableIntArray
import java.nio.ByteBuffer
import java.nio.ByteOrder

/*
 * Audio de más de 16 bits con ecualizador, velocidad y salto de silencios.
 *
 * DefaultAudioSink solo deja dos caminos: bajar todo a 16 bits y pasar por los procesadores, o sacar coma flotante sin ellos.
 * Aquí se usa el primero sin perder nada: [SalidaAltaResolucion] le dice que cada muestra de 24 o 32 bits son varias de 16 (los
 * bytes no se tocan, y una trama sigue midiendo lo mismo) y el primer procesador de [CadenaIgnis] las junta otra vez, ya en
 * coma flotante. Lo demás de Media3 (posición, cortes sin pausa, velocidad) funciona como siempre.
 */

/** Si se usa la alta resolución. Se mira al empezar cada canción. */
internal object AltaResolucion {
    /** Lo elegido en los ajustes. */
    @Volatile var pedida = true
    /** Este aparato no pudo abrir la salida en coma flotante: se sigue en 16 bits hasta reiniciar la app. */
    @Volatile var fallida = false
    val activa get() = pedida && !fallida
}

/** La salida de sonido de todos los reproductores del motor, con `proc` dentro. */
@UnstableApi
internal fun crearSalida(contexto: Context, proc: ProcesadorAudio): AudioSink {
    val cadena = CadenaIgnis(proc)
    val sink = DefaultAudioSink.Builder(contexto).setAudioProcessorChain(cadena)
        .setAudioOutputProvider(SalidaFlotante(AudioTrackAudioOutputProvider.Builder(contexto).build())).build()
    return SalidaAltaResolucion(sink, cadena, proc.escucha)
}

/** Bytes por muestra si se puede empaquetar como 16 bits (la trama tiene que ser un número entero de muestras de 16); si no, 0. */
@UnstableApi
private fun bytesEmpaquetables(encoding: Int, canales: Int): Int {
    val bytes = when (encoding) { C.ENCODING_PCM_24BIT -> 3; C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 4; else -> return 0 }
    return if (canales in 1..8 && bytes * canales % 2 == 0) bytes else 0
}

@UnstableApi
internal class SalidaAltaResolucion(sink: AudioSink, private val cadena: CadenaIgnis, private val escucha: EscuchaPcm) : ForwardingAudioSink(sink) {
    override fun handleBuffer(buffer: java.nio.ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        escucha.recibir(buffer, presentationTimeUs)
        return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    }

    override fun setOutputStreamOffsetUs(outputStreamOffsetUs: Long) {
        escucha.desplazamientoUs = outputStreamOffsetUs
        super.setOutputStreamOffsetUs(outputStreamOffsetUs)
    }

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long = super.getCurrentPositionUs(sourceEnded).also(escucha::posicion)

    override fun flush() {
        escucha.vaciar()
        super.flush()
        escucha.olvidarPosicion()
    }

    override fun getFormatSupport(format: Format): Int {
        // Con «directo», los decodificadores (el de Android y FFmpeg) entregan coma flotante en lugar de 16 bits.
        if (AltaResolucion.activa && format.sampleMimeType == MimeTypes.AUDIO_RAW && format.pcmEncoding == C.ENCODING_PCM_FLOAT && bytesEmpaquetables(format.pcmEncoding, format.channelCount) > 0) {
            val de16 = super.getFormatSupport(format.buildUpon().setPcmEncoding(C.ENCODING_PCM_16BIT).build())
            return if (de16 == AudioSink.SINK_FORMAT_UNSUPPORTED) de16 else AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY
        }
        return super.getFormatSupport(format)
    }

    override fun supportsFormat(format: Format) = getFormatSupport(format) != AudioSink.SINK_FORMAT_UNSUPPORTED

    override fun configure(config: AudioSink.AudioSinkConfig) {
        val f = config.format
        escucha.formato(f)
        val bytes = if (AltaResolucion.activa && f.sampleMimeType == MimeTypes.AUDIO_RAW) bytesEmpaquetables(f.pcmEncoding, f.channelCount) else 0
        if (bytes == 0) { cadena.juntar.siguiente = null; super.configure(config); return }
        cadena.juntar.siguiente = f.pcmEncoding to f.channelCount
        val empaquetado = f.buildUpon().setPcmEncoding(C.ENCODING_PCM_16BIT).setChannelCount(f.channelCount * bytes / 2).setChannelMask(Format.NO_VALUE).build()
        val nueva = AudioSink.AudioSinkConfig.Builder(empaquetado).setTimeline(config.timeline).setMediaPeriodId(config.mediaPeriodId)
        // El orden de los canales (más de dos) lo aplica nuestro procesador: el de Media3 movería trozos de muestra.
        cadena.juntar.orden = config.outputChannelMapping
        super.configure(nueva.build())
    }
}

/** El sistema no se niega a la coma flotante: Media3 la rechaza si no se le ha pedido. */
@UnstableApi
internal class SalidaFlotante(proveedor: AudioOutputProvider) : ForwardingAudioOutputProvider(proveedor) {
    private fun permitir(c: AudioOutputProvider.FormatConfig) =
        if (c.format.pcmEncoding == C.ENCODING_PCM_FLOAT) c.buildUpon().setEnableHighResolutionPcmOutput(true).build() else c

    override fun getFormatSupport(formatConfig: AudioOutputProvider.FormatConfig) = super.getFormatSupport(permitir(formatConfig))
    override fun getOutputConfig(formatConfig: AudioOutputProvider.FormatConfig) = super.getOutputConfig(permitir(formatConfig))
}

/** Los procesadores del reproductor: juntar, el sonido de la app ([ProcesadorAudio]), silencios y velocidad. */
@UnstableApi
internal class CadenaIgnis(proc: ProcesadorAudio) : AudioProcessorChain {
    val juntar = JuntarMuestras()
    private val silencios = SaltarSilencios()
    private val velocidad = SonicAudioProcessor()
    private val todos = arrayOf<AudioProcessor>(juntar, proc, silencios, velocidad)

    override fun getAudioProcessors() = todos
    override fun applyPlaybackParameters(p: PlaybackParameters): PlaybackParameters { velocidad.setSpeed(p.speed); velocidad.setPitch(p.pitch); return p }
    override fun applySkipSilenceEnabled(si: Boolean): Boolean { silencios.activar(si); return si }
    override fun getMediaDuration(d: Long) = if (velocidad.isActive) velocidad.getMediaDuration(d) else d
    override fun getSkippedOutputFrameCount() = silencios.saltadas
}

/** Deshace el empaquetado de [SalidaAltaResolucion] y entrega coma flotante. Con audio normal no está activo. */
@UnstableApi
internal class JuntarMuestras : BaseAudioProcessor() {
    /** Formato real (codificación y canales) de lo que se va a configurar; null = no viene empaquetado. */
    var siguiente: Pair<Int, Int>? = null
    var orden: ImmutableIntArray? = null
    private var pendiente: Triple<Int, Int, ImmutableIntArray?>? = null
    private var actual: Triple<Int, Int, ImmutableIntArray?>? = null

    override fun onConfigure(f: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val (cod, canales) = siguiente ?: run { pendiente = null; return AudioProcessor.AudioFormat.NOT_SET }
        val o = orden
        pendiente = Triple(cod, canales, o)
        return AudioProcessor.AudioFormat(f.sampleRate, o?.length() ?: canales, C.ENCODING_PCM_FLOAT)
    }

    override fun onFlush(m: AudioProcessor.StreamMetadata) { actual = pendiente }

    override fun queueInput(e: ByteBuffer) {
        val (cod, canales, o) = actual ?: return
        if (!e.hasRemaining()) return
        val bytes = if (cod == C.ENCODING_PCM_24BIT) 3 else 4
        val tramas = e.remaining() / (bytes * canales)
        val salen = o?.length() ?: canales
        val s = replaceOutputBuffer(tramas * salen * 4)
        if (o == null && cod == C.ENCODING_PCM_FLOAT) s.put(e)
        else if (o == null) repeat(tramas * canales) { s.putFloat(leer(e, e.position(), cod)); e.position(e.position() + bytes) }
        else repeat(tramas) {
            for (c in 0 until salen) s.putFloat(leer(e, e.position() + o.get(c) * bytes, cod))
            e.position(e.position() + bytes * canales)
        }
        s.flip()
    }

    private fun leer(b: ByteBuffer, i: Int, cod: Int): Float = when (cod) {
        // 24 bits caben enteros en la coma flotante de 32: no se pierde nada.
        C.ENCODING_PCM_24BIT -> ((b.get(i).toInt() and 0xFF) or ((b.get(i + 1).toInt() and 0xFF) shl 8) or (b.get(i + 2).toInt() shl 16)) / 8388608f
        C.ENCODING_PCM_32BIT -> (b.getInt(i) / 2147483648.0).toFloat()
        else -> b.getFloat(i)
    }

    override fun onReset() { siguiente = null; orden = null; pendiente = null; actual = null }
}

/**
 * El salto de silencios de Media3 solo entiende 16 bits: con coma flotante se le pasa una copia y se devuelve lo que salga. Es
 * lo único que baja la resolución, y solo si está activado.
 */
@UnstableApi
internal class SaltarSilencios : BaseAudioProcessor() {
    private val real = SilenceSkippingAudioProcessor()
    private var activado = false
    private var flotante = false
    private var copia = ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())
    val saltadas: Long get() = real.skippedFrames

    fun activar(si: Boolean) { activado = si; real.setEnabled(si) }

    override fun isActive() = super.isActive() && activado

    override fun onConfigure(f: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        real.configure(AudioProcessor.AudioFormat(f.sampleRate, f.channelCount, C.ENCODING_PCM_16BIT))
        return f
    }

    override fun onFlush(m: AudioProcessor.StreamMetadata) {
        flotante = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        real.flush(m)
    }

    override fun queueInput(e: ByteBuffer) {
        if (!e.hasRemaining()) return
        val entra = if (!flotante) e else {
            val n = e.remaining() / 4
            if (copia.capacity() < n * 2) copia = ByteBuffer.allocateDirect(n * 2).order(ByteOrder.nativeOrder())
            copia.clear()
            repeat(n) { copia.putShort((e.float.coerceIn(-1f, 1f) * 32767f).toInt().toShort()) }
            copia.flip(); copia
        }
        sacar(entra)
    }

    override fun onQueueEndOfStream() { real.queueEndOfStream(); sacar(null) }

    /** Pasa `entra` entero por el procesador real y junta todo lo que devuelva. */
    private fun sacar(entra: ByteBuffer?) {
        val trozos = ArrayList<ByteArray>()
        do {
            if (entra != null && entra.hasRemaining()) real.queueInput(entra)
            val o = real.output
            if (o.hasRemaining()) trozos += ByteArray(o.remaining()).also { o.get(it) }
        } while (entra != null && entra.hasRemaining())
        val total = trozos.sumOf { it.size }
        if (total == 0) return
        val s = replaceOutputBuffer(if (flotante) total * 2 else total)
        for (t in trozos) if (!flotante) s.put(t) else {
            val b = ByteBuffer.wrap(t).order(ByteOrder.nativeOrder())
            while (b.hasRemaining()) s.putFloat(b.short / 32768f)
        }
        s.flip()
    }

    override fun onReset() { real.reset(); activado = false; flotante = false }
}
