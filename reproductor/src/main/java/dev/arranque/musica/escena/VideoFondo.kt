package dev.arranque.musica.escena

import android.net.Uri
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
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.ReglasVideo
import dev.arranque.musica.domain.SincroniaVideo
import dev.arranque.musica.domain.VideoEnDisco
import dev.arranque.musica.enlinea.YouTubeMusic
import dev.arranque.musica.tube.AjustesTube
import dev.arranque.musica.tube.RedDelMovil
import dev.arranque.musica.tube.RedYouTube
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

/** Lee el vídeo del archivo en el que se va descargando. */
@OptIn(UnstableApi::class)
internal class DatosVideo(private val video: VideoEnDisco) : BaseDataSource(false) {
    private var uri: Uri? = null
    private var pos = 0L

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        pos = dataSpec.position
        return C.LENGTH_UNSET.toLong()
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val n = video.leer(pos, buffer, offset, length)
        if (n < 0) return C.RESULT_END_OF_INPUT
        pos += n
        return n
    }

    override fun getUri(): Uri? = uri
    override fun close() { uri = null }
}

/** Lo más que se espera por los audios antes de poner el vídeo por libre. */
private const val ESPERA_ENCAJE_MS = 25_000L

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
 * El videoclip de la canción en el reproductor, sin sonido y recortado para llenar su sitio.
 * `v` sale de [rememberVideoclip] (nunca con ahorro de datos y, con «Solo con Wi-Fi», solo en una red sin coste). Se
 * descarga a un archivo temporal según se ve. Aparece fundido cuando ya hay imagen; si no hay vídeo o falla, no se ve nada
 * y queda lo de debajo. Va al compás de la canción, comparando el audio de los dos ([EncajeVideo]): mientras eso se calcula, o
 * hasta que llega la parte que toca, tampoco se ve. Si no encajan, o donde YouTube lo haya cortado, va en bucle por su cuenta.
 * Se pausa con la canción y al salir de la app. `alVerse` dice si se ve.
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoFondo(v: String, c: Cancion, reproduciendo: Boolean, duracionMs: Long, velocidad: Float, posicion: () -> Long, modifier: Modifier = Modifier, alVerse: (Boolean) -> Unit = {}) {
    val ctx = LocalContext.current
    val titulo = c.titulo
    val video = remember(v) { VideoEnDisco(File.createTempFile("videoclip", null, ctx.cacheDir)) }
    var visible by remember(v) { mutableStateOf(false) }
    val avisar by rememberUpdatedState(alVerse)
    // Los tramos con su desfase (vacío = va por libre); null mientras se comparan los audios.
    var encaje by remember(v, c.id) { mutableStateOf(EncajeVideo.guardado(ctx, c, v)) }
    var enSuSitio by remember(v, c.id) { mutableStateOf(false) }
    LaunchedEffect(v, c.id) {
        if (encaje != null) return@LaunchedEffect
        encaje = try {
            withTimeout(ESPERA_ENCAJE_MS) { EncajeVideo.calcular(ctx.applicationContext, c, v) }
        } catch (e: TimeoutCancellationException) {
            emptyList()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }
    LaunchedEffect(visible && enSuSitio) { avisar(visible && enSuSitio) }
    DisposableEffect(v) { onDispose { avisar(false) } }
    var aspecto by remember(v) { mutableFloatStateOf(16f / 9f) }
    // Por dónde va el vídeo, para que la descarga no se adelante de más.
    val visto = remember(v) { AtomicLong() }
    LaunchedEffect(v) {
        EstadoVideo.texto = "Cargando el vídeo de «$titulo»…"
        try {
            withContext(Dispatchers.IO) {
                // Los que quedaron si el sistema cerró la app con el reproductor abierto.
                val viejo = System.currentTimeMillis() - 3_600_000
                ctx.cacheDir.listFiles { f -> f.name.startsWith("videoclip") && f.lastModified() < viejo }?.forEach { it.delete() }
                YouTubeMusic.descargarVideo(v, video, visto::get)
            }
            video.terminar(entero = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            video.terminar(entero = false)
            val causa = (e.message ?: e.javaClass.simpleName).take(300)
            EstadoVideo.texto = if (video.hastaMs > 0) "YouTube ha cortado el vídeo de «$titulo» a los ${video.hastaMs / 1000} s: se repite hasta ahí ($causa)"
            else "YouTube no ha dado el vídeo de «$titulo»: queda la portada ($causa)"
        }
    }
    val jugador = remember(v) {
        ExoPlayer.Builder(ctx).build().apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            setMediaSource(ProgressiveMediaSource.Factory { DatosVideo(video) }.createMediaSource(MediaItem.fromUri("videoclip:$v")))
            prepare()
        }
    }
    DisposableEffect(jugador) {
        val oyente = object : Player.Listener {
            override fun onRenderedFirstFrame() { visible = true }
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) aspecto = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
            }
            override fun onPlayerError(error: PlaybackException) {
                visible = false
                // Si no ha llegado nada, el motivo bueno es el de la descarga.
                if (video.hastaMs > 0) EstadoVideo.texto = "El vídeo de «$titulo» ha fallado: queda la portada (${error.errorCodeName})"
            }
        }
        jugador.addListener(oyente)
        onDispose { jugador.removeListener(oyente); video.close(); jugador.release() }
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
    val velocidadCancion by rememberUpdatedState(velocidad)
    // Qué se está haciendo, para Ajustes: los avisos de descarga cortada o fallida mandan.
    LaunchedEffect(visible, encaje) {
        if (visible && video.cortadoEnMs == null) EstadoVideo.texto = when {
            encaje == null -> "Comparando el audio del vídeo de «$titulo» con el de la canción…"
            encaje!!.isNotEmpty() -> "Vídeo de «$titulo» en marcha, al compás de la canción"
            else -> "Vídeo de «$titulo» en marcha, por libre: no se ha podido encajar con la canción"
        }
    }
    LaunchedEffect(jugador, c.id) {
        while (true) {
            val fin = video.cortadoEnMs
            val p = posicionActual()
            val tramos = encaje
            // Dónde debería ir el vídeo ahora. Sin poder compararlos, si duran casi lo mismo se supone que empiezan a la vez.
            val toca = (if (tramos.isNullOrEmpty()) p.takeIf { tramos != null && ReglasVideo.sincronizar(duracion, jugador.duration) } else SincroniaVideo.posicion(tramos, p, jugador.duration))
                // Cortado a mitad, va al compás solo mientras la canción no pase de ahí.
                ?.takeIf { fin == null || it < fin - 1_500 }
            jugador.repeatMode = if (toca != null) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
            val esperando = toca != null && toca < 0
            if (esperando) {
                // El vídeo empieza más tarde que la canción: espera en su principio, con la portada a la vista.
                if (jugador.currentPosition > 0) jugador.seekTo(0)
                enSuSitio = false
            } else if (toca != null) {
                val falta = toca - jugador.currentPosition
                val ritmo = SincroniaVideo.velocidad(falta)
                if (toca + 1_000 < video.hastaMs || video.entero) {
                    if (ritmo == null) jugador.seekTo(toca)
                    // Lo que falte se recupera yendo un poco más deprisa o más despacio: así no hay saltos.
                    jugador.playbackParameters = PlaybackParameters(velocidadCancion * (ritmo ?: 1f))
                    enSuSitio = enSuSitio && ritmo != null || abs(falta) < 300
                } else enSuSitio = false   // esa parte aún no ha llegado: mejor la portada que otra escena
            } else {
                if (fin != null && jugador.currentPosition >= fin - 500 || jugador.playbackState == Player.STATE_ENDED) jugador.seekTo(0)
                if (jugador.playbackParameters.speed != 1f) jugador.playbackParameters = PlaybackParameters.DEFAULT
                enSuSitio = tramos != null
            }
            visto.set((toca ?: jugador.currentPosition).coerceAtLeast(0))
            jugador.playWhenReady = sonando && !esperando
            delay(250)
        }
    }
    val alfa by animateFloatAsState(if (visible && enSuSitio) 1f else 0f, tween(700), label = "video-fondo")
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
