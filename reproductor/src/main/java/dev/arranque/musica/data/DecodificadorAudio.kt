package dev.arranque.musica.data

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteOrder

/**
 * Decodifica un tramo de un archivo a muestras mono en coma flotante, para analizarlo (no para oírlo).
 * Usa los decodificadores de Android: APE, WavPack, DSD y demás formatos que solo abre FFmpeg devuelven null.
 * La frecuencia se reduce a unos 11–12 kHz promediando muestras: de sobra para silencios, tempo y tonalidad.
 */
object DecodificadorAudio {
    class Tramo(val muestras: FloatArray, val fs: Int, val inicioMs: Long)

    private const val FS_OBJETIVO = 11025
    private const val ESPERA_US = 10_000L
    private const val LIMITE_MS = 20_000L

    fun decodificar(contexto: Context, uri: Uri, desdeMs: Long, duracionMs: Long): Tramo? {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            ex.setDataSource(contexto, uri, null)
            val pista = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return null
            val formato = ex.getTrackFormat(pista)
            val mime = formato.getString(MediaFormat.KEY_MIME) ?: return null
            ex.selectTrack(pista)
            ex.seekTo(desdeMs.coerceAtLeast(0) * 1000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val c = MediaCodec.createDecoderByType(mime).also { codec = it }
            c.configure(formato, null, null, 0)
            c.start()

            var fs = formato.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var canales = formato.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var flotante = false
            var factor = (fs / FS_OBJETIVO).coerceAtLeast(1)
            val desdeUs = desdeMs * 1000
            val hastaUs = (desdeMs + duracionMs) * 1000
            var salida = FloatArray(((duracionMs + 1000) * fs / factor / 1000).toInt().coerceAtLeast(1024))
            var n = 0
            var acumulado = 0f
            var cuenta = 0
            var inicioRealUs = -1L
            val info = MediaCodec.BufferInfo()
            var finEntrada = false
            val limite = System.currentTimeMillis() + LIMITE_MS
            // Las muestras de cada bloque se copian de golpe aquí (leerlas una a una del búfer es mucho más lento).
            var cortos = ShortArray(0)
            var flotantes = FloatArray(0)

            while (System.currentTimeMillis() < limite) {
                // Se le da al decodificador todo lo que admita sin esperar; solo se espera cuando ya no cabe más.
                var alimentado = false
                while (!finEntrada) {
                    val i = c.dequeueInputBuffer(0)
                    if (i < 0) break
                    val b = c.getInputBuffer(i) ?: return null
                    val leidos = ex.readSampleData(b, 0)
                    if (leidos < 0 || ex.sampleTime > hastaUs) {
                        c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        finEntrada = true
                    } else {
                        c.queueInputBuffer(i, 0, leidos, ex.sampleTime, 0)
                        ex.advance()
                    }
                    alimentado = true
                }
                val o = c.dequeueOutputBuffer(info, if (alimentado) 0L else ESPERA_US)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val f = c.outputFormat
                    fs = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    canales = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    val codificacion = if (f.containsKey(MediaFormat.KEY_PCM_ENCODING)) f.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
                    if (codificacion != AudioFormat.ENCODING_PCM_16BIT && codificacion != AudioFormat.ENCODING_PCM_FLOAT) return null
                    flotante = codificacion == AudioFormat.ENCODING_PCM_FLOAT
                    factor = (fs / FS_OBJETIVO).coerceAtLeast(1)
                } else if (o >= 0) {
                    val fin = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    if (info.size > 0 && info.presentationTimeUs >= desdeUs && info.presentationTimeUs <= hastaUs) {
                        if (inicioRealUs < 0) inicioRealUs = info.presentationTimeUs
                        val b = c.getOutputBuffer(o) ?: return null
                        b.position(info.offset)
                        b.limit(info.offset + info.size)
                        val ordenado = b.slice().order(ByteOrder.nativeOrder())
                        val total = if (flotante) info.size / 4 else info.size / 2
                        if (flotante) {
                            if (flotantes.size < total) flotantes = FloatArray(total)
                            ordenado.asFloatBuffer().get(flotantes, 0, total)
                        } else {
                            if (cortos.size < total) cortos = ShortArray(total)
                            ordenado.asShortBuffer().get(cortos, 0, total)
                        }
                        var k = 0
                        // Mezcla a mono y promedia `factor` muestras seguidas.
                        while (k + canales <= total) {
                            var suma = 0f
                            for (ch in 0 until canales) suma += if (flotante) flotantes[k + ch] else cortos[k + ch] / 32768f
                            acumulado += suma / canales
                            if (++cuenta == factor) {
                                if (n == salida.size) salida = salida.copyOf(salida.size * 2)
                                salida[n++] = acumulado / factor
                                acumulado = 0f
                                cuenta = 0
                            }
                            k += canales
                        }
                    }
                    c.releaseOutputBuffer(o, false)
                    if (fin) break
                }
            }
            if (n == 0 || inicioRealUs < 0) return null
            return Tramo(salida.copyOf(n), fs / factor, inicioRealUs / 1000)
        } catch (_: Exception) {
            return null
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            try { ex.release() } catch (_: Exception) {}
        }
    }
}
