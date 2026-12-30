package dev.arranque.musica.escena

import android.net.Uri
import android.os.Build
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import dev.arranque.musica.domain.CalidadVideo
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.EstadoRed
import dev.arranque.musica.domain.Franjas
import dev.arranque.musica.domain.ReglasVideo
import dev.arranque.musica.domain.VideoEnDisco
import dev.arranque.musica.enlinea.YouTubeMusic
import dev.arranque.musica.presentation.PortadaLlena
import dev.arranque.musica.tube.AjustesTube
import dev.arranque.musica.tube.RedDelMovil
import dev.arranque.musica.tube.RedYouTube
import kotlinx.coroutines.CancellationException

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

/** Cómo fue el último intento de poner el vídeo, para enseñarlo en Ajustes → YouTube Music (null = aún ninguno). */
object EstadoVideo {
    /** Se calcula al leerla: lo que pasa con un vídeo cortado depende de un ajuste que está en la misma pantalla. */
    private var frase by mutableStateOf<(() -> String)?>(null)

    var texto: String?
        get() = frase?.invoke()
        internal set(v) { frase = v?.let { { it } }; detalle = null }

    /** El motivo técnico que ha dado YouTube, si lo hay. */
    var detalle by mutableStateOf<String?>(null)
        private set

    /** YouTube no ha mandado el vídeo entero: solo los primeros `hastaMs` (0 = nada). */
    internal fun cortado(titulo: String, hastaMs: Long, causa: String) {
        frase = {
            when {
                hastaMs <= 0 -> "YouTube no ha dado el vídeo de «$titulo»: queda la portada"
                AjustesTube.soloAlCompas -> "YouTube solo ha dado los primeros ${hastaMs / 1000} s del vídeo de «$titulo»: después queda la portada"
                else -> "YouTube solo ha dado los primeros ${hastaMs / 1000} s del vídeo de «$titulo»: después se repiten"
            }
        }
        detalle = causa
    }
}

/** Si ahora se puede poner (y preparar) el videoclip: ajustes, red y que no se esté mandando a una tele. */
internal fun videoPermitido(red: EstadoRed): Boolean =
    !dev.arranque.musica.tele.Tele.activa && ReglasVideo.permitido(AjustesTube.modoVideo, AjustesTube.ahorroDatos, RedYouTube.politica.permitida(), red)

/** El id del videoclip de la canción si ahora se puede poner vídeo ([ReglasVideo.permitido]); null si no lo hay. */
@Composable
fun rememberVideoclip(c: Cancion): String? {
    val red by RedDelMovil.estado.collectAsState()
    val permitido = videoPermitido(red)
    val id by produceState<String?>(null, c.titulo, c.artista, permitido) {
        value = null
        if (!permitido) return@produceState
        value = buscarVideoclip(c)
    }
    return id
}

/** El id del videoclip de la canción, o null si no tiene o no se ha podido buscar (queda dicho en [EstadoVideo]). */
internal suspend fun buscarVideoclip(c: Cancion): String? = try {
    YouTubeMusic.videoMusical(c.titulo, c.artistas.ifEmpty { listOf(c.artista) })
        .also { if (it == null) EstadoVideo.texto = "«${c.titulo}» no tiene videoclip en YouTube Music" }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    EstadoVideo.texto = "No se pudo buscar el videoclip de «${c.titulo}» (${e.message ?: e.javaClass.simpleName})"
    null
}

/** Lo que ocupa el fundido de cada borde, respecto al lado del vídeo. */
private const val FUNDIDO = 0.09f

/**
 * Funde con lo de detrás los bordes que no llegan al del `sitio`: los de los lados o, en un vídeo más alargado que la
 * pantalla, los de arriba y abajo. La curva es suave en los dos extremos, para que no se note dónde empieza.
 */
private fun Modifier.fundirBordes(sitio: () -> IntSize): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val s = sitio()
    val pasos = 8
    val curva = (0..pasos).map { i -> (i / pasos.toFloat()).let { it * FUNDIDO to Color.Black.copy(alpha = it * it * (3 - 2 * it)) } }
    val tonos = (curva + curva.reversed().map { (x, c) -> 1f - x to c }).toTypedArray()
    if (s.width - size.width > 2f) drawRect(Brush.horizontalGradient(*tonos), blendMode = BlendMode.DstIn)
    if (s.height - size.height > 2f) drawRect(Brush.verticalGradient(*tonos), blendMode = BlendMode.DstIn)
}

/**
 * El videoclip de la canción en el reproductor, sin sonido y recortado para llenar su sitio o, con `entero`, sin recortar y con
 * la portada desenfocada en lo que sobra.
 * `v` sale de [rememberVideoclip] (nunca con ahorro de datos y, con «Solo con Wi-Fi», solo en una red sin coste). De
 * descargarlo y llevarlo al compás se encarga [VideoAlCompas]. Aparece fundido cuando ya hay imagen; si no hay vídeo o
 * falla, no se ve nada y queda lo de debajo.
 * Se pausa con la canción y al salir de la app. `alVerse` dice si se ve.
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoFondo(v: String, c: Cancion, reproduciendo: Boolean, duracionMs: Long, velocidad: Float, posicion: () -> Long, modifier: Modifier = Modifier, franjas: Franjas = Franjas.NINGUNA, entero: Boolean = false, alVerse: (Boolean) -> Unit = {}) {
    val ctx = LocalContext.current
    // Otra resolución es otra descarga: al cambiarla en Ajustes, o si en automático no puede con ella, se empieza de nuevo.
    val calidad = AjustesTube.calidadVideo
    val tope = if (calidad == CalidadVideo.AUTOMATICA) AjustesTube.topeVideo else CalidadVideo.MAXIMA
    val clip = remember(v, calidad, tope) {
        val altura = calidad.altura(RedDelMovil.actual(), RedDelMovil.kbps(), ctx.resources.run { configuration.smallestScreenWidthDp * displayMetrics.density }.toInt(), tope)
        VideoAlCompas(ctx, v, altura) { if (calidad == CalidadVideo.AUTOMATICA) CalidadVideo.menor(altura)?.let { AjustesTube.topeVideo = it } }
    }
    val avisar by rememberUpdatedState(alVerse)
    val seVe by clip.seVe.collectAsState()
    val aspecto by clip.aspecto.collectAsState()
    LaunchedEffect(seVe) { avisar(seVe) }
    DisposableEffect(clip) { onDispose { avisar(false); clip.close() } }
    LaunchedEffect(clip) { clip.descargar(c.titulo) }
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
    LaunchedEffect(clip, c.id) { clip.acompasar(c, { sonando }, { duracion }, { velocidadCancion }, { posicionActual() }) }
    // Entra despacio, pero en un corte se quita enseguida: la escena de antes ya no toca.
    val alfa by animateFloatAsState(if (seVe) 1f else 0f, tween(if (seVe) 500 else 150), label = "video-fondo")
    // La proporción de la imagen de verdad, sin las franjas negras que traiga grabadas.
    val util = aspecto * (1f - 2 * franjas.ancho) / (1f - 2 * franjas.alto)
    var sitio by remember { mutableStateOf(IntSize.Zero) }
    Box(modifier.fillMaxSize().onSizeChanged { sitio = it }.clipToBounds().graphicsLayer { alpha = alfa }, contentAlignment = Alignment.Center) {
        if (entero) {
            // Antes de Android 12 no hay desenfoque: negro, que una portada nítida a los lados distrae.
            if (Build.VERSION.SDK_INT >= 31) PortadaLlena(c.uri, Modifier.fillMaxSize().blur(48.dp), lado = 160)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (Build.VERSION.SDK_INT >= 31) 0.45f else 1f)))
        }
        // La caja toma la forma del vídeo o la de todo el sitio, y el vídeo siempre la llena: es el mismo reproductor en los dos casos.
        Box((if (entero) Modifier.aspectRatio(util).fundirBordes { sitio } else Modifier.fillMaxSize()).clipToBounds()) { AndroidView(
            factory = { TextureView(it).also(clip.jugador::setVideoTextureView) },
            modifier = Modifier.align(Alignment.Center).layout { m, r ->
                // Recorta para llenar la caja (como ContentScale.Crop) manteniendo la proporción del vídeo. Lo que la llena es la
                // imagen de verdad: las franjas negras que traiga grabadas quedan fuera.
                val w = r.maxWidth.toFloat(); val h = r.maxHeight.toFloat()
                val altoUtil = 1f - 2 * franjas.alto; val anchoUtil = 1f - 2 * franjas.ancho
                val ancho = (if (w / h > util) w else h * util) / anchoUtil
                val alto = ancho / aspecto
                val p = m.measure(Constraints.fixed(ancho.toInt(), alto.toInt()))
                layout(r.maxWidth, r.maxHeight) { p.place(((w - ancho) / 2).toInt(), ((h - alto) / 2).toInt()) }
            },
            update = { clip.jugador.setVideoTextureView(it) },
        ) }
    }
}
