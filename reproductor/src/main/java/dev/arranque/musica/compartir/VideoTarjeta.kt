package dev.arranque.musica.compartir

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import dev.arranque.musica.domain.VideoEnDisco
import dev.arranque.musica.enlinea.YouTubeMusic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Cómo va el vídeo de la tarjeta: `archivo` cuando está listo; `fallo` si no se ha podido hacer. */
class EstadoVideoTarjeta(val progreso: Float = 0f, val archivo: File? = null, val fallo: String? = null) {
    val acabado get() = archivo != null || fallo != null
}

/**
 * El vídeo de la tarjeta «Vídeo musical», en formato historia: un trozo del videoclip dentro de la tarjeta. Se descarga
 * solo hasta donde hace falta y se monta en el móvil. Va sin sonido, como el videoclip del reproductor: la canción se
 * añade en Instagram con su sticker de música.
 */
@OptIn(UnstableApi::class)
object VideoTarjeta {
    /** Lo que dura una historia sin que Instagram la parta. */
    private const val DURACION_MS = 15_000L
    /** El principio de un videoclip suele ser la introducción o el logotipo. */
    private const val INICIO_MS = 30_000L
    private const val MINIMO_MS = 3_000L

    /** `marco`: la tarjeta con el hueco del vídeo transparente ([TarjetaCancion.marcoVideo]). Llamar en el hilo principal. */
    suspend fun crear(ctx: Context, videoclip: String, marco: Bitmap, alAvanzar: (Float) -> Unit): File {
        val dir = File(ctx.cacheDir, "compartir").apply { mkdirs() }
        dir.listFiles { f -> f.name.startsWith("cancion-") }?.forEach { it.delete() }
        val bruto = File.createTempFile("videoclip", ".tmp", ctx.cacheDir)
        val salida = File(dir, "cancion-${System.currentTimeMillis()}.mp4")
        val video = VideoEnDisco(bruto)
        var bien = false
        try {
            val hasta = descargar(videoclip, video) { alAvanzar(it * 0.5f) }
            // Si YouTube lo corta antes, lo último que haya llegado.
            val fin = minOf(hasta, INICIO_MS + DURACION_MS)
            val inicio = (fin - DURACION_MS).coerceAtLeast(0)
            if (fin - inicio < MINIMO_MS) throw IOException("YouTube no ha dado el vídeo")
            val avance = { p: Float -> alAvanzar(0.5f + p * 0.5f) }
            try {
                montar(ctx, bruto, inicio, fin, marco, salida, avance)
            } catch (e: IOException) {
                // Hay vídeos en los que no se puede saltar a la mitad: entonces, desde el principio.
                if (inicio == 0L) throw e
                montar(ctx, bruto, 0, minOf(fin, DURACION_MS), marco, salida, avance)
            }
            bien = true
            return salida
        } finally {
            video.close()
            if (!bien) salida.delete()
        }
    }

    /** Descarga hasta pasar el final del trozo y devuelve hasta qué momento hay vídeo. */
    private suspend fun descargar(videoclip: String, video: VideoEnDisco, alAvanzar: (Float) -> Unit): Long = coroutineScope {
        val meta = INICIO_MS + DURACION_MS + 1_000
        var error: Exception? = null
        val descarga = launch(Dispatchers.IO, CoroutineStart.DEFAULT) {
            try {
                // Como si se fuera viendo justo por detrás de lo que llega: así no se espera a nadie.
                YouTubeMusic.descargarVideo(videoclip, video) { (video.hastaMs - 5_000).coerceAtLeast(0) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e
            }
        }
        while (descarga.isActive && video.hastaMs < meta) {
            alAvanzar((video.hastaMs.toFloat() / meta).coerceIn(0f, 1f))
            delay(100)
        }
        descarga.cancelAndJoin()
        if (video.hastaMs <= 0) throw error ?: IOException("YouTube no ha dado el vídeo")
        video.hastaMs
    }

    private suspend fun montar(ctx: Context, bruto: File, inicio: Long, fin: Long, marco: Bitmap, salida: File, alAvanzar: (Float) -> Unit) = coroutineScope {
        val hueco = TarjetaCancion.HUECO_VIDEO
        val ancho = TarjetaCancion.ANCHO; val alto = TarjetaCancion.ALTO
        // A 16:9 y al ancho de la historia; luego, reducido y movido hasta el hueco (el eje va de -1 a 1, con la y hacia arriba).
        val alHueco = Matrix().apply {
            val e = hueco.width() / ancho
            setScale(e, e)
            postTranslate(2 * hueco.centerX() / ancho - 1, 1 - 2 * hueco.centerY() / alto)
        }
        val efectos = listOf(
            Presentation.createForAspectRatio(16f / 9f, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP),
            Presentation.createForWidthAndHeight(ancho, alto, Presentation.LAYOUT_SCALE_TO_FIT),
            MatrixTransformation { alHueco },
            OverlayEffect(listOf(BitmapOverlay.createStaticBitmapOverlay(marco))),
        )
        val trozo = MediaItem.Builder().setUri(Uri.fromFile(bruto))
            .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(inicio).setEndPositionMs(fin).build()).build()
        val editado = EditedMediaItem.Builder(trozo).setRemoveAudio(true).setEffects(Effects(emptyList(), efectos)).build()
        lateinit var transformer: Transformer
        val progreso = launch(start = CoroutineStart.LAZY) {
            val p = ProgressHolder()
            while (true) {
                if (transformer.getProgress(p) == Transformer.PROGRESS_STATE_AVAILABLE) alAvanzar(p.progress / 100f)
                delay(150)
            }
        }
        try {
            suspendCancellableCoroutine { cont ->
                transformer = Transformer.Builder(ctx).setVideoMimeType(MimeTypes.VIDEO_H264).addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) { if (cont.isActive) cont.resume(Unit) }
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        if (cont.isActive) cont.resumeWithException(IOException(exportException.errorCodeName, exportException))
                    }
                }).build()
                cont.invokeOnCancellation { android.os.Handler(android.os.Looper.getMainLooper()).post { transformer.cancel() } }
                transformer.start(editado, salida.path)
                progreso.start()
            }
        } finally {
            progreso.cancel()
        }
    }
}

/** El vídeo ya montado, en bucle, en la vista previa de la hoja de compartir. */
@OptIn(UnstableApi::class)
@Composable
internal fun VistaVideoTarjeta(archivo: File, modifier: Modifier) {
    val ctx = LocalContext.current
    val jugador = remember(archivo) {
        ExoPlayer.Builder(ctx).build().apply {
            volume = 0f; repeatMode = Player.REPEAT_MODE_ONE
            setMediaItem(MediaItem.fromUri(Uri.fromFile(archivo))); prepare(); play()
        }
    }
    DisposableEffect(jugador) { onDispose { jugador.release() } }
    AndroidView({ TextureView(it).also(jugador::setVideoTextureView) }, modifier, update = { jugador.setVideoTextureView(it) })
}
