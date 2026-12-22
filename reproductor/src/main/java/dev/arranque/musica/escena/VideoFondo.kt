package dev.arranque.musica.escena

import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import dev.arranque.musica.domain.AudioEnLinea
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.ReglasVideo
import dev.arranque.musica.domain.ResolutorAudio
import dev.arranque.musica.domain.UriEnLinea
import dev.arranque.musica.domain.VideosEnLinea
import dev.arranque.musica.enlinea.YouTubeMusic
import dev.arranque.musica.player.FabricaDatos
import dev.arranque.musica.tube.AjustesTube
import dev.arranque.musica.tube.RedDelMovil
import dev.arranque.musica.tube.RedYouTube
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** El vídeo se pide por trozos como el audio, pero con el enlace de la imagen. */
private object ResolutorVideo : ResolutorAudio {
    override suspend fun resolver(videoId: String, renovar: Boolean): AudioEnLinea = YouTubeMusic.resolverVideo(videoId, renovar)
}

/** Cómo fue el último intento de poner el vídeo, para enseñarlo en Ajustes → YouTube Music (null = aún ninguno). */
object EstadoVideo {
    var texto by mutableStateOf<String?>(null)
        internal set
}

/** El id del videoclip de la canción si ahora se puede poner vídeo ([ReglasVideo.permitido]); null si no lo hay. */
@Composable
fun rememberVideoclip(c: Cancion): String? {
    val red by RedDelMovil.estado.collectAsState()
    val permitido = !dev.arranque.musica.tele.Tele.activa &&
        ReglasVideo.permitido(AjustesTube.modoVideo, AjustesTube.ahorroDatos, RedYouTube.politica.permitida(), red)
    val id by produceState<String?>(null, c.titulo, c.artista, permitido) {
        value = null
        if (!permitido) return@produceState
        value = try {
            YouTubeMusic.videoMusical(c.titulo, c.artistas.ifEmpty { listOf(c.artista) })
                .also { if (it == null) EstadoVideo.texto = "«${c.titulo}» no tiene videoclip en YouTube Music" }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            EstadoVideo.texto = "No se pudo buscar el videoclip de «${c.titulo}» (${e.message ?: e.javaClass.simpleName})"
            null
        }
    }
    return id
}

/**
 * El videoclip de la canción detrás del reproductor del estilo Escena, sin sonido y recortado para llenar la pantalla.
 * `v` sale de [rememberVideoclip] (nunca con ahorro de datos y, con «Solo con Wi-Fi», solo en una red sin coste). Se lee
 * por trozos o, si YouTube solo da la lista HLS, con ella. Aparece fundido cuando ya hay imagen; si no hay vídeo o
 * falla, no se ve nada y queda lo de debajo. Si dura casi lo mismo que la canción, va a su compás (se corrige si se
 * desvía); si no, en bucle por su cuenta. Se pausa con la canción y al salir de la app.
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoFondo(v: String, titulo: String, reproduciendo: Boolean, duracionMs: Long, posicion: () -> Long, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    // El enlace se pide antes de crear el reproductor: así se sabe si es HLS y, si falla, no se crea nada.
    val enlace by produceState<AudioEnLinea?>(null, v) {
        value = null
        value = try {
            withContext(Dispatchers.IO) { YouTubeMusic.resolverVideo(v) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            EstadoVideo.texto = "YouTube no ha dado el vídeo de «$titulo»: se ven sus escenas (${e.cause?.message ?: e.message ?: e.javaClass.simpleName})"
            null
        }
    }
    val origen = enlace?.takeIf { it.videoId == v } ?: return
    var visible by remember(v) { mutableStateOf(false) }
    var aspecto by remember(v) { mutableFloatStateOf(16f / 9f) }
    val jugador = remember(v) {
        ExoPlayer.Builder(ctx)
            .setMediaSourceFactory(DefaultMediaSourceFactory(FabricaDatos(ctx, ResolutorVideo)))
            .build().apply {
                volume = 0f
                // Solo la imagen, y como mucho a 480p también cuando la lista HLS ofrece más.
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).setMaxVideoSize(854, 854).build()
                repeatMode = Player.REPEAT_MODE_ONE
                if (origen.mime == VideosEnLinea.HLS) setMediaSource(
                    HlsMediaSource.Factory(DefaultHttpDataSource.Factory().setDefaultRequestProperties(origen.cabeceras)).createMediaSource(MediaItem.fromUri(origen.url)),
                )
                else setMediaItem(MediaItem.fromUri(UriEnLinea.ESQUEMA + v))
                prepare()
            }
    }
    DisposableEffect(jugador) {
        val oyente = object : Player.Listener {
            override fun onRenderedFirstFrame() { visible = true; EstadoVideo.texto = "Vídeo de «$titulo» en marcha" }
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) aspecto = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
            }
            override fun onPlayerError(error: PlaybackException) {
                visible = false
                EstadoVideo.texto = "El vídeo de «$titulo» ha fallado: se ven sus escenas (${error.errorCodeName})"
            }
        }
        jugador.addListener(oyente)
        onDispose { jugador.removeListener(oyente); jugador.release() }
    }
    // Fuera de la app (o con la pantalla apagada) no se decodifica nada.
    var enPrimerPlano by remember { mutableStateOf(true) }
    val ciclo = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(ciclo) {
        val o = LifecycleEventObserver { _, ev ->
            if (ev == Lifecycle.Event.ON_STOP) enPrimerPlano = false
            if (ev == Lifecycle.Event.ON_START) enPrimerPlano = true
        }
        ciclo.addObserver(o)
        onDispose { ciclo.removeObserver(o) }
    }
    val sonando by rememberUpdatedState(reproduciendo && enPrimerPlano)
    val duracion by rememberUpdatedState(duracionMs)
    val posicionActual by rememberUpdatedState(posicion)
    LaunchedEffect(jugador) {
        var primera = true
        while (true) {
            val dv = jugador.duration
            val alCompas = ReglasVideo.sincronizar(duracion, dv)
            jugador.repeatMode = if (alCompas) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
            if (alCompas) {
                val p = posicionActual()
                if (primera || abs(jugador.currentPosition - p) > 700) { jugador.seekTo(p); primera = false }
            }
            jugador.playWhenReady = sonando
            delay(1000)
        }
    }
    val alfa by animateFloatAsState(if (visible) 1f else 0f, tween(700), label = "video-fondo")
    Box(modifier.fillMaxSize().clipToBounds().graphicsLayer { alpha = alfa }) {
        AndroidView(
            factory = { TextureView(it).also(jugador::setVideoTextureView) },
            modifier = Modifier.align(Alignment.Center).layout { m, r ->
                // Recorta para llenar la caja (como ContentScale.Crop) manteniendo la proporción del vídeo.
                val w = r.maxWidth.toFloat(); val h = r.maxHeight.toFloat()
                val (ancho, alto) = if (w / h > aspecto) w to w / aspecto else h * aspecto to h
                val p = m.measure(Constraints.fixed(ancho.toInt(), alto.toInt()))
                layout(r.maxWidth, r.maxHeight) { p.place(((w - ancho) / 2).toInt(), ((h - alto) / 2).toInt()) }
            },
            update = { jugador.setVideoTextureView(it) },
        )
    }
}
