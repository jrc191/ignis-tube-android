package dev.arranque.musica.compartir

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import dev.arranque.musica.domain.CalidadVideo
import dev.arranque.musica.domain.TrozoVideo
import dev.arranque.musica.escena.DatosVideo
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * El vídeo de la tarjeta «Vídeo musical», en formato historia: el trozo elegido del videoclip dentro de la tarjeta, montado en
 * el móvil. Va sin sonido, como el videoclip del reproductor: la canción se añade en Instagram con su sticker de música.
 */
@OptIn(UnstableApi::class)
object VideoTarjeta {
    private const val MINIMO_MS = 3_000L

    /**
     * Monta el trozo que empieza en `inicioMs`; si aún no ha llegado, lo espera. `marco`: la tarjeta con el hueco del vídeo
     * transparente ([TarjetaCancion.marcoVideo]). `letra`: la capa con los versos de ese trozo (principio y fin en el vídeo), o
     * null si no lleva. Llamar en el hilo principal.
     */
    suspend fun crear(ctx: Context, descarga: DescargaTarjeta, inicioMs: Long, marco: Bitmap, letra: (Long, Long) -> BitmapOverlay?, alAvanzar: (Float) -> Unit): File {
        val dir = File(ctx.cacheDir, "compartir").apply { mkdirs() }
        dir.listFiles { f -> f.name.startsWith("cancion-") }?.forEach { it.delete() }
        val salida = File(dir, "cancion-${System.currentTimeMillis()}.mp4")
        var bien = false
        try {
            val meta = inicioMs + TrozoVideo.DURACION_MS + 1_000
            descarga.pedirHasta(meta)
            while (!descarga.tiene(meta)) {
                alAvanzar((descarga.video.hastaMs.toFloat() / meta).coerceIn(0f, 1f) * 0.5f)
                delay(100)
            }
            if (descarga.video.hastaMs <= 0) throw descarga.error ?: IOException("YouTube no ha dado el vídeo")
            // Si YouTube lo corta antes, lo último que haya llegado.
            val fin = minOf(descarga.video.hastaMs, inicioMs + TrozoVideo.DURACION_MS)
            val inicio = if (fin - inicioMs >= MINIMO_MS) inicioMs else (fin - TrozoVideo.DURACION_MS).coerceAtLeast(0)
            if (fin - inicio < MINIMO_MS) throw IOException("YouTube no ha dado el vídeo")
            val avance = { p: Float -> alAvanzar(0.5f + p * 0.5f) }
            try {
                montar(ctx, descarga.bruto, inicio, fin, marco, letra(inicio, fin), salida, avance)
            } catch (e: IOException) {
                // Hay vídeos en los que no se puede saltar a la mitad: entonces, desde el principio.
                if (inicio == 0L) throw e
                val hasta = minOf(fin, TrozoVideo.DURACION_MS)
                montar(ctx, descarga.bruto, 0, hasta, marco, letra(0, hasta), salida, avance)
            }
            bien = true
            return salida
        } finally {
            if (!bien) salida.delete()
        }
    }

    private suspend fun montar(ctx: Context, bruto: File, inicio: Long, fin: Long, marco: Bitmap, letra: BitmapOverlay?, salida: File, alAvanzar: (Float) -> Unit) = coroutineScope {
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
            OverlayEffect(listOfNotNull(BitmapOverlay.createStaticBitmapOverlay(marco), letra)),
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

/**
 * El trozo elegido, en bucle y dentro del hueco de la tarjeta, sin esperar a que esté montado. `alDurar` dice cuánto vídeo
 * hay para elegir en cuanto se sabe, y `alIr`, en cada fotograma, por dónde va dentro del trozo. Mientras no ha llegado esa
 * parte, se ve la miniatura de la tarjeta con un aviso.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun VistaTrozo(descarga: DescargaTarjeta, inicioMs: Long, modifier: Modifier, alIr: (Long) -> Unit, alDurar: (Long) -> Unit) {
    val ctx = LocalContext.current
    val jugador = remember(descarga) {
        ExoPlayer.Builder(ctx).build().apply {
            volume = 0f; repeatMode = Player.REPEAT_MODE_ONE
            setMediaSource(ProgressiveMediaSource.Factory { DatosVideo(descarga.video) }.createMediaSource(MediaItem.fromUri("videoclip:tarjeta")))
            prepare(); play()
        }
    }
    DisposableEffect(jugador) { onDispose { jugador.release() } }
    val inicio by rememberUpdatedState(inicioMs)
    val durar by rememberUpdatedState(alDurar)
    var listo by remember(descarga) { mutableStateOf(false) }
    LaunchedEffect(jugador) {
        while (true) {
            // Si YouTube lo ha cortado, solo se puede elegir entre lo que llegó.
            val total = if (descarga.acabada && !descarga.video.entero) descarga.video.hastaMs else jugador.duration.coerceAtLeast(0)
            if (total > 0) durar(total)
            val i = TrozoVideo.inicio(inicio, total)
            descarga.pedirHasta(i + TrozoVideo.DURACION_MS + 1_000)
            // Con un segundo por delante ya se puede empezar a ver.
            if (descarga.video.hastaMs > i + 1_000) {
                if (jugador.currentPosition !in i - 250..i + TrozoVideo.DURACION_MS) jugador.seekTo(i)
                listo = jugador.playbackState == Player.STATE_READY || listo && jugador.playbackState != Player.STATE_IDLE
            } else listo = false
            delay(120)
        }
    }
    val ir by rememberUpdatedState(alIr)
    LaunchedEffect(jugador) {
        // El reproductor no dice su posición en cada fotograma: entre medias se cuenta con el reloj.
        var dicha = -1L; var cuando = 0L
        while (true) androidx.compose.runtime.withFrameMillis { ahora ->
            val p = jugador.currentPosition
            if (p != dicha) { dicha = p; cuando = ahora }
            ir(p + (if (jugador.isPlaying) (ahora - cuando).coerceAtMost(400) else 0) - inicio)
        }
    }
    val alfa by animateFloatAsState(if (listo) 1f else 0f, label = "trozo")
    Box(modifier, contentAlignment = Alignment.Center) {
        AndroidView({ TextureView(it).also(jugador::setVideoTextureView) }, Modifier.fillMaxSize().graphicsLayer { alpha = alfa }, update = { jugador.setVideoTextureView(it) })
        if (!listo && !(descarga.acabada && descarga.video.hastaMs <= 0)) Box(Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 12.dp, vertical = 6.dp)) {
            Text("Cargando esa parte…", color = Color.White, fontSize = 12.sp)
        }
    }
}
