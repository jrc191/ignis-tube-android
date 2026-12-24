package dev.arranque.musica.escritorio.motor

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import dev.arranque.musica.domain.VideoEnDisco
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Un mpv sin sonido que lee un vídeo mientras se descarga y da sus fotogramas a Compose. */
class PantallaMpv(disco: VideoEnDisco) : java.io.Closeable {
    private val id = UUID.randomUUID().toString()
    private val _imagen = MutableStateFlow<ImageBitmap?>(null)
    val imagen: StateFlow<ImageBitmap?> = _imagen.asStateFlow()
    @Volatile var cargado = false
        private set
    /** Con false no se da imagen: la que llega no es la que toca. */
    @Volatile var mostrar = false
        set(v) { field = v; if (!v) _imagen.value = null }
    private val hayImagen = Channel<Unit>(Channel.CONFLATED)
    val mpv: Mpv
    private val lienzo: LienzoMpv

    init {
        abiertos[id] = disco
        mpv = Mpv(
            mapOf(
                "vo" to "libmpv", "aid" to "no", "sid" to "no", "hwdec" to "auto-copy-safe", "config" to "no", "load-scripts" to "no", "ytdl" to "no", "osc" to "no", "terminal" to "no",
                "idle" to "yes", "keep-open" to "yes", "pause" to "yes", "cache" to "yes", "demuxer-max-bytes" to "8MiB", "demuxer-max-back-bytes" to "2MiB", "media-controls" to "no",
            ),
        ) { if (it is EventoMpv.Cargado) cargado = true }
        lienzo = LienzoMpv(mpv) { hayImagen.trySend(Unit) }
        mpv.orden("loadfile", "${Flujos.PROTOCOLO}://video/$id")
    }

    /** Pasa cada fotograma a Compose hasta que se cancele. Tres búferes que se turnan: uno se ve mientras se dibuja en otro. */
    suspend fun pintar() {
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
            if (!lienzo.dibujar(w, h, bufer) || !mostrar) continue
            val m = mapas[turno]; turno = (turno + 1) % mapas.size
            m.installPixels(m.imageInfo, bufer, w * 4)
            m.notifyPixelsChanged()
            _imagen.value = m.asComposeImageBitmap()
        }
    }

    override fun close() { abiertos.remove(id); lienzo.close(); mpv.close() }

    companion object {
        private val abiertos = ConcurrentHashMap<String, VideoEnDisco>()
        /** Lo que lee mpv de `ignis://video/<id>`. */
        fun flujo(id: String): Flujo? = abiertos[id]?.let { d ->
            object : Flujo {
                override val tamano = -1L
                override fun leer(posicion: Long, destino: ByteArray, n: Int) = d.leer(posicion, destino, 0, n)
                override fun close() {}
            }
        }
    }
}
