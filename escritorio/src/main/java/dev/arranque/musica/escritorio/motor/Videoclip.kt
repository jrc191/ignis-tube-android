package dev.arranque.musica.escritorio.motor

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.SincroniaVideo
import dev.arranque.musica.domain.TramoVideo
import dev.arranque.musica.domain.UriEnLinea
import dev.arranque.musica.domain.VideoEnDisco
import dev.arranque.musica.domain.VideosEnLinea
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

/** Decodifica un audio a muestras mono con el propio mpv, tan deprisa como pueda. */
internal object Decodificador {
    const val HZ = 11_025
    private const val MAX_BYTES = 15L * 60 * HZ * 2

    suspend fun muestras(origen: String, tmp: File): FloatArray = withContext(Dispatchers.IO) {
        val salida = File.createTempFile("pcm", null, tmp)
        val fin = Channel<String?>(1)
        try {
            Mpv(
                mapOf(
                    "vid" to "no", "ao" to "pcm", "ao-pcm-file" to salida.path, "ao-pcm-waveheader" to "no", "audio-samplerate" to "$HZ", "audio-channels" to "mono",
                    "audio-format" to "s16", "untimed" to "yes", "config" to "no", "load-scripts" to "no", "ytdl" to "no", "terminal" to "no", "idle" to "yes",
                ),
            ) { if (it is EventoMpv.Fin) fin.trySend(it.error) }.use { m ->
                m.orden("loadfile", origen)
                val error = withTimeoutOrNull(60_000) { fin.receive() ?: "" } ?: throw java.io.IOException("tarda demasiado")
                if (error.isNotEmpty()) throw java.io.IOException(error)
            }
            val b = salida.inputStream().use { it.readNBytes(MAX_BYTES.toInt()) }
            val s = ByteBuffer.wrap(b).order(ByteOrder.nativeOrder()).asShortBuffer()
            FloatArray(s.remaining()) { s.get(it) / 32768f }
        } finally { salida.delete() }
    }
}

/** Lo que necesita un [Videoclip] de la app. */
class EntornoVideo(
    val videos: VideosEnLinea, val tmp: File, val leer: (String) -> String?, val guardar: (String, String) -> Unit,
    /** Lo que abre mpv para oír la canción (para compararla con el vídeo). */
    val direccion: (Cancion) -> String,
)

/**
 * El videoclip de una canción, sin sonido y a su compás, como en el móvil: se descarga según se ve y, comparando los dos audios
 * ([SincroniaVideo]), se sabe qué escena toca en cada momento. Solo da imagen ([imagen]) cuando es la que toca.
 */
class Videoclip(private val v: String, private val entorno: EntornoVideo) : java.io.Closeable {
    private val disco = VideoEnDisco(File.createTempFile("videoclip", null, entorno.tmp))
    private val visto = AtomicLong()
    private val _imagen = MutableStateFlow<ImageBitmap?>(null)
    val imagen: StateFlow<ImageBitmap?> = _imagen.asStateFlow()
    @Volatile private var cargado = false
    @Volatile private var enSuSitio = false
    private val hayImagen = Channel<Unit>(Channel.CONFLATED)
    private val mpv: Mpv
    private val lienzo: LienzoMpv

    init {
        abiertos[v] = disco
        mpv = Mpv(
            mapOf(
                "vo" to "libmpv", "aid" to "no", "sid" to "no", "hwdec" to "no", "config" to "no", "load-scripts" to "no", "ytdl" to "no", "osc" to "no", "terminal" to "no",
                "idle" to "yes", "keep-open" to "yes", "pause" to "yes", "cache" to "yes", "demuxer-max-bytes" to "8MiB", "demuxer-max-back-bytes" to "2MiB", "media-controls" to "no",
            ),
        ) { if (it is EventoMpv.Cargado) cargado = true }
        lienzo = LienzoMpv(mpv) { hayImagen.trySend(Unit) }
        mpv.orden("loadfile", "${Flujos.PROTOCOLO}://video/$v")
    }

    /** Lo lleva al compás de `c` hasta que se cancele. */
    suspend fun seguir(c: Cancion, sonando: () -> Boolean, velocidad: () -> Float, posicion: () -> Long) = coroutineScope {
        launch { descargar() }
        launch(Dispatchers.Default) { pintar() }
        var tramos: List<TramoVideo>? = null
        launch { tramos = encaje(c) }
        var tardaSalto = 150L
        var haSaltado = false
        while (true) {
            val t = tramos
            val dur = mpv.ms("duration") ?: 0
            val aqui = mpv.ms("time-pos") ?: 0
            val fin = disco.cortadoEnMs
            val toca = t?.takeIf { it.isNotEmpty() && cargado }?.let { SincroniaVideo.posicion(it, posicion(), dur) }?.takeIf { it >= 0 && (fin == null || it < fin - 1_500) }
            var corre = false
            if (toca == null || (toca + 1_000 >= disco.hastaMs && !disco.entero)) enSuSitio = false
            else {
                corre = true
                val falta = toca - aqui
                val ritmo = SincroniaVideo.velocidad(falta)
                if (ritmo == null) {
                    enSuSitio = false
                    if (!haSaltado) mpv.orden("seek", "%.3f".format(java.util.Locale.ROOT, (toca + tardaSalto) / 1000.0), "absolute+exact")
                    haSaltado = !haSaltado   // se le da una vuelta para que llegue antes de volver a saltar
                } else {
                    if (haSaltado) { tardaSalto = (tardaSalto + falta).coerceIn(0, 1_000); haSaltado = false }
                    mpv.poner("speed", "%.3f".format(java.util.Locale.ROOT, velocidad() * ritmo))
                    if (abs(falta) < 120) enSuSitio = true
                }
            }
            if (!enSuSitio) _imagen.value = null
            visto.set((toca ?: aqui).coerceAtLeast(0))
            mpv.poner("pause", if (sonando() && corre) "no" else "yes")
            delay(if (enSuSitio) 250 else 400)
        }
    }

    private suspend fun descargar() {
        try {
            withContext(Dispatchers.IO) { entorno.videos.descargarVideo(v, disco, visto::get) }
            disco.terminar(entero = true)
        } catch (e: CancellationException) { throw e } catch (_: Exception) { disco.terminar(entero = false) }
    }

    /** Pasa cada fotograma de mpv a Compose. Dos búferes que se turnan: uno se ve mientras se dibuja en el otro. */
    private suspend fun pintar() {
        var talla = 0 to 0
        var bufer = ByteArray(0)
        var mapas = emptyList<Bitmap>()
        var turno = 0
        while (true) {
            hayImagen.receive()
            val w = mpv.leer("dwidth")?.toIntOrNull() ?: continue
            val h = mpv.leer("dheight")?.toIntOrNull() ?: continue
            if (w <= 0 || h <= 0) continue
            if (talla != w to h) {
                talla = w to h; bufer = ByteArray(w * h * 4)
                mapas = List(3) { Bitmap().apply { allocPixels(ImageInfo(w, h, ColorType.RGB_888X, ColorAlphaType.OPAQUE)) } }
            }
            if (!lienzo.dibujar(w, h, bufer) || !enSuSitio) continue
            val m = mapas[turno]; turno = (turno + 1) % mapas.size
            m.installPixels(m.imageInfo, bufer, w * 4)
            m.notifyPixelsChanged()
            _imagen.value = m.asComposeImageBitmap()
        }
    }

    /** Los tramos del vídeo que tocan en cada parte de la canción: los guardados o comparando los audios. Vacío si no encajan. */
    private suspend fun encaje(c: Cancion): List<TramoVideo> {
        val clave = "encaje_${c.id}_$v"
        entorno.leer(clave)?.let { return SincroniaVideo.leer(it) }
        return try {
            withContext(Dispatchers.Default) {
                val delVideo = File.createTempFile("audio", null, entorno.tmp)
                val deCancion = File.createTempFile("audio", null, entorno.tmp)
                try {
                    val propia = UriEnLinea.videoId(c.uri)
                    entorno.videos.descargarAudio(v, delVideo)
                    if (propia != null) entorno.videos.descargarAudio(propia, deCancion)
                    val cancion = SincroniaVideo.huella(Decodificador.muestras(if (propia != null) deCancion.path else entorno.direccion(c), entorno.tmp), Decodificador.HZ)
                    val video = SincroniaVideo.huella(Decodificador.muestras(delVideo.path, entorno.tmp), Decodificador.HZ)
                    SincroniaVideo.alinear(cancion, video).also { entorno.guardar(clave, SincroniaVideo.escribir(it)) }
                } finally { delVideo.delete(); deCancion.delete() }
            }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
    }

    override fun close() {
        abiertos.remove(v, disco)
        disco.close()   // primero: suelta a mpv si estaba esperando datos
        lienzo.close()
        mpv.close()
    }

    companion object {
        private val abiertos = ConcurrentHashMap<String, VideoEnDisco>()

        /** El vídeo `v` que se está descargando, para que lo lea mpv. */
        fun flujo(v: String): Flujo? = abiertos[v]?.let { d ->
            object : Flujo {
                override val tamano = -1L
                override fun leer(posicion: Long, destino: ByteArray, n: Int) = d.leer(posicion, destino, 0, n)
                override fun close() {}
            }
        }
    }
}
