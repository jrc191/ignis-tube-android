package dev.arranque.musica.player

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.ParserException
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import androidx.media3.extractor.TrackOutput
import dev.arranque.musica.domain.CabeceraAiff

/**
 * Lee AIFF y AIFF-C sin comprimir, que Media3 no abre. Las muestras se entregan como en un WAV: con el byte menos significativo
 * primero, a 16, 24 o 32 bits o en coma flotante.
 */
@UnstableApi
class ExtractorAiff : Extractor {
    private lateinit var salida: ExtractorOutput
    private lateinit var pista: TrackOutput
    private var audio: CabeceraAiff.Audio? = null
    /** Dónde empiezan las muestras y cuántos bytes son. */
    private var inicio = -1L
    private var bytes = 0L
    private var tramaEntra = 1
    private var tramaSale = 1
    private var tramasPorBloque = 1
    /** Las muestras venían antes que su descripción: al encontrarla hay que volver. */
    private var volver = false
    private var trama = 0L
    private var entra = ByteArray(0)
    private val sale = ParsableByteArray()

    override fun sniff(input: ExtractorInput): Boolean {
        val b = ByteArray(12)
        return input.peekFully(b, 0, 12, true) && CabeceraAiff.esAiff(b)
    }

    override fun init(output: ExtractorOutput) { salida = output; pista = output.track(0, C.TRACK_TYPE_AUDIO); output.endTracks() }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
        val a = audio
        if (a == null || inicio < 0) return cabecera(input, seekPosition)
        if (volver) {
            volver = false
            if (input.position != inicio) { seekPosition.position = inicio; return Extractor.RESULT_SEEK }
        }
        val quedan = bytes / tramaEntra - trama
        if (quedan <= 0) return Extractor.RESULT_END_OF_INPUT
        val n = minOf(quedan, tramasPorBloque.toLong()).toInt()
        // Un archivo cortado se oye hasta donde llegue.
        var leidos = 0
        while (leidos < n * tramaEntra) {
            val k = input.read(entra, leidos, n * tramaEntra - leidos)
            if (k == C.RESULT_END_OF_INPUT) break
            leidos += k
        }
        val tramas = leidos / tramaEntra
        if (tramas == 0) return Extractor.RESULT_END_OF_INPUT
        convertir(a, tramas * a.canales)
        sale.position = 0; sale.setLimit(tramas * tramaSale)
        pista.sampleData(sale, tramas * tramaSale)
        pista.sampleMetadata(tiempo(trama, a), C.BUFFER_FLAG_KEY_FRAME, tramas * tramaSale, 0, null)
        trama += tramas
        return Extractor.RESULT_CONTINUE
    }

    /** Recorre los bloques hasta tener la descripción (COMM) y las muestras (SSND), en el orden en que vengan. */
    private fun cabecera(input: ExtractorInput, salto: PositionHolder): Int {
        if (input.position == 0L) input.skipFully(12)
        val b = ByteArray(8)
        if (!input.readFully(b, 0, 8, true)) throw ParserException.createForMalformedContainer("AIFF sin audio", null)
        val p = ParsableByteArray(b)
        val tipo = p.readString(4)
        val largo = p.readUnsignedInt()
        val finBloque = input.position + largo + (largo and 1)
        when (tipo) {
            "COMM" -> {
                val c = ByteArray(largo.coerceAtMost(64).toInt())
                input.readFully(c, 0, c.size)
                audio = CabeceraAiff.comm(c)?.takeIf { it.seLee } ?: throw ParserException.createForUnsupportedContainerFeature("AIFF comprimido o no reconocido")
            }
            "SSND" -> {
                input.readFully(b, 0, 8)
                p.position = 0
                inicio = input.position + p.readUnsignedInt()
                bytes = largo - 8 - (inicio - input.position)
                if (audio == null) volver = true
            }
        }
        val a = audio
        if (a != null && inicio >= 0) {
            preparar(a)
            volver = true
            return Extractor.RESULT_CONTINUE
        }
        if (finBloque - input.position > SALTO) { salto.position = finBloque; return Extractor.RESULT_SEEK }
        input.skipFully((finBloque - input.position).toInt())
        return Extractor.RESULT_CONTINUE
    }

    private fun preparar(a: CabeceraAiff.Audio) {
        tramaEntra = a.bytesMuestra * a.canales
        val (codificacion, bytesSale) = when {
            a.flotante -> C.ENCODING_PCM_FLOAT to 4
            a.bytesMuestra <= 2 -> C.ENCODING_PCM_16BIT to 2
            // En mono, los 24 bits van en 32: así también salen en alta resolución (ver AltaResolucion).
            a.bytesMuestra == 3 && a.canales % 2 == 0 -> C.ENCODING_PCM_24BIT to 3
            else -> C.ENCODING_PCM_32BIT to 4
        }
        this.bytesSale = bytesSale
        tramaSale = bytesSale * a.canales
        tramasPorBloque = (a.frecuencia / 10).coerceAtLeast(1)
        entra = ByteArray(tramasPorBloque * tramaEntra)
        sale.reset(tramasPorBloque * tramaSale)
        pista.format(
            Format.Builder().setContainerMimeType("audio/aiff").setSampleMimeType(MimeTypes.AUDIO_RAW).setPcmEncoding(codificacion)
                .setChannelCount(a.canales).setSampleRate(a.frecuencia).setMaxInputSize(tramasPorBloque * tramaSale)
                .setAverageBitrate((a.frecuencia.toLong() * tramaEntra * 8).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()).build(),
        )
        pista.durationUs(tiempo(bytes / tramaEntra, a))
        salida.seekMap(object : SeekMap {
            override fun isSeekable() = true
            override fun getDurationUs() = tiempo(bytes / tramaEntra, a)
            override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
                val t = (timeUs * a.frecuencia / C.MICROS_PER_SECOND).coerceIn(0, (bytes / tramaEntra - 1).coerceAtLeast(0)) / tramasPorBloque * tramasPorBloque
                return SeekMap.SeekPoints(SeekPoint(tiempo(t, a), inicio + t * tramaEntra))
            }
        })
    }

    private var bytesSale = 2

    private fun tiempo(tramas: Long, a: CabeceraAiff.Audio) = tramas * C.MICROS_PER_SECOND / a.frecuencia

    private fun convertir(a: CabeceraAiff.Audio, muestras: Int) {
        val o = sale.data
        val be = a.bytesMuestra
        for (i in 0 until muestras) {
            val e = i * be; val s = i * bytesSale
            when {
                a.flotante && be == 8 -> {
                    var v = 0L
                    for (k in 0 until 8) v = (v shl 8) or (entra[e + k].toLong() and 0xFF)
                    val f = java.lang.Double.longBitsToDouble(v).toFloat().toRawBits()
                    for (k in 0 until 4) o[s + k] = (f shr (8 * k)).toByte()
                }
                be == 1 -> { o[s] = 0; o[s + 1] = entra[e] }   // 8 bits con signo: el byte alto de uno de 16
                else -> {
                    // Los que falten por abajo (24 en 32) van a cero.
                    val hueco = bytesSale - be
                    for (k in 0 until hueco) o[s + k] = 0
                    for (k in 0 until be) o[s + hueco + k] = if (a.enteroPequeno) entra[e + k] else entra[e + be - 1 - k]
                }
            }
        }
    }

    override fun seek(position: Long, timeUs: Long) {
        volver = false
        val a = audio
        trama = if (a == null || inicio < 0) 0 else ((position - inicio) / tramaEntra).coerceAtLeast(0)
        // A mitad de la cabecera se sigue por donde diga la posición; al principio del todo se empieza de cero.
        if (position == 0L) { audio = null; inicio = -1; trama = 0 }
    }

    override fun release() {}

    private companion object { const val SALTO = 64 * 1024L }
}
