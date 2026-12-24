package dev.arranque.musica.escritorio.motor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Decodifica un audio a muestras mono con el propio mpv, tan deprisa como pueda: así se analiza todo lo que suena. */
object Decodificador {
    const val HZ = 11_025
    private const val MAX_MS = 15 * 60_000L

    /** Bloquea. Lanza [IOException] si no se puede abrir. */
    fun muestras(origen: String, tmp: File, desdeMs: Long = 0, duracionMs: Long = MAX_MS): FloatArray {
        val salida = File.createTempFile("pcm", null, tmp)
        val fin = Channel<String?>(1)
        try {
            Mpv(
                mapOf(
                    "vid" to "no", "ao" to "pcm", "ao-pcm-file" to salida.path, "ao-pcm-waveheader" to "no", "audio-samplerate" to "$HZ", "audio-channels" to "mono",
                    "audio-format" to "s16", "untimed" to "yes", "config" to "no", "load-scripts" to "no", "ytdl" to "no", "terminal" to "no", "idle" to "yes",
                    "start" to segundos(desdeMs), "length" to segundos(duracionMs.coerceAtMost(MAX_MS)),
                ),
            ) { if (it is EventoMpv.Fin) fin.trySend(it.error) }.use { m ->
                m.orden("loadfile", origen)
                val error = runBlocking(Dispatchers.IO) { withTimeoutOrNull(60_000) { fin.receive() ?: "" } } ?: throw IOException("tarda demasiado")
                if (error.isNotEmpty()) throw IOException(error)
            }
            val s = ByteBuffer.wrap(salida.readBytes()).order(ByteOrder.nativeOrder()).asShortBuffer()
            return FloatArray(s.remaining()) { s.get(it) / 32768f }
        } finally { salida.delete() }
    }

    private fun segundos(ms: Long) = "%.3f".format(java.util.Locale.ROOT, ms / 1000.0)
}
