package dev.arranque.musica.escritorio.motor

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import com.sun.jna.Pointer
import dev.arranque.musica.domain.Franjas
import dev.arranque.musica.domain.MedidorFranjas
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

    private val _fondo = MutableStateFlow<ImageBitmap?>(null)
    /** El fotograma en muy pequeño: ampliado sale desenfocado, para lo que el vídeo no llena. */
    val fondo: StateFlow<ImageBitmap?> = _fondo.asStateFlow()

    /** Pasa cada fotograma a Compose hasta que se cancele. Tres mapas que se turnan: uno se ve mientras mpv dibuja en otro, sin copias. */
    suspend fun pintar() {
        var talla = 0 to 0
        var mapas = emptyList<Bitmap>()
        var turno = 0
        val colores = FloatArray(ANCHO_FONDO * ALTO_FONDO * 3)
        var hayFondo = false
        var medido = 0L
        while (true) {
            hayImagen.receive()
            val w = mpv.leer("dwidth")?.toIntOrNull() ?: continue
            val h = mpv.leer("dheight")?.toIntOrNull() ?: continue
            if (w <= 0 || h <= 0) continue
            if (talla != w to h) {
                talla = w to h
                mapas = List(3) { Bitmap().apply { allocPixels(ImageInfo(w, h, ColorType.RGB_888X, ColorAlphaType.OPAQUE)) } }
            }
            val m = mapas[turno]
            val puntos = Pointer(m.peekPixels()?.addr ?: continue)
            if (!lienzo.dibujar(w, h, m.rowBytes, puntos) || !mostrar) continue
            turno = (turno + 1) % mapas.size
            m.notifyPixelsChanged()
            val ahora = System.currentTimeMillis()
            if (ahora - medido > 400) { medido = ahora; medir(puntos, w, h, m.rowBytes) }
            _fondo.value = reducir(puntos, w, h, m.rowBytes, colores, hayFondo); hayFondo = true
            _imagen.value = m.asComposeImageBitmap()
        }
    }

    private val medidor = MedidorFranjas(160, 90)
    private val _franjas = MutableStateFlow<Franjas?>(null)
    /** Las franjas negras que lleva grabadas, según lo que se ha visto ya; null hasta haber visto bastante. */
    val franjas: StateFlow<Franjas?> = _franjas.asStateFlow()

    private fun medir(p: Pointer, w: Int, h: Int, fila: Int) {
        medidor.anadir(IntArray(160 * 90) { i ->
            val v = p.getInt((i / 160 * h / 90).toLong() * fila + (i % 160 * w / 160) * 4L)
            ((v and 255) + (v shr 8 and 255) + (v shr 16 and 255)) / 3
        })
        // Un vídeo vertical metido en uno apaisado deja un tercio a cada lado.
        if (medidor.utiles >= 5) _franjas.value = medidor.franjas(minimo = 5, maxima = 0.36f)
    }

    /** La media de unos cuantos puntos de cada zona, mezclada con la anterior para que los cambios de plano no den destellos. */
    private fun reducir(p: Pointer, w: Int, h: Int, fila: Int, colores: FloatArray, seguir: Boolean): ImageBitmap {
        val octetos = ByteArray(ANCHO_FONDO * ALTO_FONDO * 4)
        for (y in 0 until ALTO_FONDO) for (x in 0 until ANCHO_FONDO) {
            var r = 0; var g = 0; var b = 0
            for (j in 0 until 4) for (i in 0 until 4) {
                val v = p.getInt(((y * 4 + j) * h / (ALTO_FONDO * 4)).toLong() * fila + ((x * 4 + i) * w / (ANCHO_FONDO * 4)) * 4L)
                r += v and 255; g += v shr 8 and 255; b += v shr 16 and 255
            }
            val k = y * ANCHO_FONDO + x
            listOf(r, g, b).forEachIndexed { c, suma ->
                val n = suma / 16f
                colores[k * 3 + c] = if (seguir) colores[k * 3 + c] * 0.85f + n * 0.15f else n
                octetos[k * 4 + c] = colores[k * 3 + c].toInt().toByte()
            }
            octetos[k * 4 + 3] = -1
        }
        return Bitmap().apply { val info = ImageInfo(ANCHO_FONDO, ALTO_FONDO, ColorType.RGB_888X, ColorAlphaType.OPAQUE); installPixels(info, octetos, ANCHO_FONDO * 4); setImmutable() }.asComposeImageBitmap()
    }

    override fun close() { abiertos.remove(id); lienzo.close(); mpv.close() }

    companion object {
        private const val ANCHO_FONDO = 16
        private const val ALTO_FONDO = 9
        private val abiertos = ConcurrentHashMap<String, VideoEnDisco>()
        /** Lo que medirá un mp4 por trozos cuando esté entero, según el índice (`sidx`) de su principio; -1 si no lo lleva. */
        internal fun tamanoMp4(d: VideoEnDisco): Long {
            fun leer(pos: Long, n: Int): java.nio.ByteBuffer? {
                val b = ByteArray(n); var hay = 0
                while (hay < n) { val x = d.leer(pos + hay, b, hay, n - hay); if (x <= 0) return null; hay += x }
                return java.nio.ByteBuffer.wrap(b)
            }
            var pos = 0L
            repeat(8) {
                val cabeza = leer(pos, 8) ?: return -1
                val largo = cabeza.getInt(0).toLong() and 0xffffffffL
                if (largo < 8 || largo > 4_000_000) return -1
                when (String(cabeza.array(), 4, 4, Charsets.ISO_8859_1)) {
                    "ftyp", "moov", "free", "styp" -> pos += largo
                    "sidx" -> {
                        val b = leer(pos + 8, (largo - 8).toInt()) ?: return -1
                        val nueva = b.get(0).toInt() != 0
                        val primero = if (nueva) b.getLong(20) else b.getInt(16).toLong() and 0xffffffffL
                        val inicio = if (nueva) 28 else 20
                        val trozos = b.getShort(inicio + 2).toInt() and 0xffff
                        return pos + largo + primero + (0 until trozos).sumOf { b.getInt(inicio + 4 + it * 12).toLong() and 0x7fffffffL }
                    }
                    else -> return -1
                }
            }
            return -1
        }

        /** Lo que lee mpv de `ignis://video/<id>`. */
        fun flujo(id: String): Flujo? = abiertos[id]?.let { d ->
            object : Flujo {
                /** Sin saber cuánto mide, mpv recorre el archivo entero antes de empezar, y lo que falta no se pide hasta que el vídeo avanza. */
                override val tamano by lazy { tamanoMp4(d) }
                override fun leer(posicion: Long, destino: ByteArray, n: Int) = d.leer(posicion, destino, 0, n)
                override fun close() {}
            }
        }
    }
}
