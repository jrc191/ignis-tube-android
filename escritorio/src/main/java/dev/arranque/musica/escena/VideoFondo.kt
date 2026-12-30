package dev.arranque.musica.escena

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.LifecycleEventObserver
import dev.arranque.musica.domain.CalidadVideo
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.Franjas
import dev.arranque.musica.domain.SincroniaVideo
import dev.arranque.musica.domain.TramoVideo
import dev.arranque.musica.domain.VideoEnDisco
import dev.arranque.musica.enlinea.YouTubeMusic
import dev.arranque.musica.escritorio.motor.PantallaMpv
import dev.arranque.musica.tube.AjustesTube
import dev.arranque.musica.tube.RedDelMovil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

/** Las franjas ya medidas de cada vídeo, para acertar desde el principio si se vuelve a poner. */
private val franjasVistas = java.util.concurrent.ConcurrentHashMap<String, Franjas>()

/** El videoclip de la canción detrás del reproductor, como en el móvil; aquí lo decodifica mpv y lo pinta Compose. */
@Composable
fun VideoFondo(v: String, c: Cancion, reproduciendo: Boolean, duracionMs: Long, velocidad: Float, posicion: () -> Long, modifier: Modifier = Modifier, franjas: Franjas = Franjas.NINGUNA, entero: Boolean = false, alVerse: (Boolean) -> Unit = {}) {
    val ctx = LocalContext.current
    // Otra resolución es otra descarga: al cambiarla en Ajustes, o si en automático el PC no puede con ella, se empieza de nuevo.
    val calidad = AjustesTube.calidadVideo
    val tope = if (calidad == CalidadVideo.AUTOMATICA) AjustesTube.topeVideo else CalidadVideo.MAXIMA
    val clip = remember(v, calidad, tope) {
        val altura = calidad.altura(RedDelMovil.actual(), RedDelMovil.kbps(), CalidadVideo.MAXIMA, tope)
        VideoAlCompas(ctx, v, altura) { if (calidad == CalidadVideo.AUTOMATICA) CalidadVideo.menor(altura)?.let { AjustesTube.topeVideo = it } }
    }
    val avisar by rememberUpdatedState(alVerse)
    val seVe by clip.seVe.collectAsState()
    LaunchedEffect(seVe) { avisar(seVe) }
    DisposableEffect(clip) { onDispose { avisar(false); clip.close() } }
    LaunchedEffect(clip) { clip.descargar(c.titulo) }
    // Con la ventana minimizada no se decodifica nada.
    var delante by remember { mutableStateOf(true) }
    val ciclo = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(ciclo) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) delante = false; if (e == Lifecycle.Event.ON_START) delante = true }
        ciclo.addObserver(o)
        onDispose { ciclo.removeObserver(o) }
    }
    val sonando by rememberUpdatedState(reproduciendo && delante)
    val ritmo by rememberUpdatedState(velocidad)
    val donde by rememberUpdatedState(posicion)
    LaunchedEffect(clip, c.id) { clip.acompasar(c, { sonando }, { ritmo }, { donde() }) }
    // Las que dan las miniaturas de YouTube faltan o fallan en algunos vídeos: mandan las del propio vídeo.
    val medidas by clip.franjas.collectAsState()
    LaunchedEffect(medidas) { medidas?.let { franjasVistas[v] = it } }
    val alfa by animateFloatAsState(if (seVe) 1f else 0f, tween(if (seVe) 500 else 150), label = "video-fondo")
    val bordes = medidas ?: franjasVistas[v] ?: franjas
    if (!entero) { Fotograma(clip.imagen, modifier.graphicsLayer { alpha = alfa }, bordes, clip.fondo); return }
    val imagen by clip.imagen.collectAsState()
    // La proporción de la imagen de verdad, sin las franjas negras que traiga grabadas.
    val util = imagen?.let { it.width * (1f - 2 * bordes.ancho) / (it.height * (1f - 2 * bordes.alto)) }
    var ultima by remember(clip) { mutableStateOf(16f / 9) }
    SideEffect { if (util != null) ultima = util }
    var sitio by remember { mutableStateOf(IntSize.Zero) }
    Box(modifier.fillMaxSize().onSizeChanged { sitio = it }.clipToBounds().graphicsLayer { alpha = alfa }, contentAlignment = Alignment.Center) {
        DetrasDelVideo(c)
        Fotograma(clip.imagen, Modifier.aspectRatio(util ?: ultima).fundirBordes { sitio }, bordes)
    }
}

/** Lo que se ve de un vídeo en su sitio, sin las franjas negras que traiga grabadas; con `fondo`, sin recortarlo de más ([encajar]). */
@Composable
internal fun Fotograma(imagen: StateFlow<ImageBitmap?>, modifier: Modifier, franjas: Franjas = Franjas.NINGUNA, fondo: StateFlow<ImageBitmap?> = imagen) {
    val actual by imagen.collectAsState()
    val alto by animateFloatAsState(franjas.alto, tween(400), label = "franjas-alto")
    val ancho by animateFloatAsState(franjas.ancho, tween(400), label = "franjas-ancho")
    Canvas(modifier.fillMaxSize().clipToBounds()) { actual?.let { encajar(it, fondo.value, Franjas(alto, ancho)) } }
}

/**
 * El videoclip `v` sin sonido y al compás de la canción: se descarga según se ve y, comparando los dos audios ([EncajeVideo]), se
 * sabe qué escena toca. Mientras se calcula, o donde no encaja, no se ve; sin «Solo si va al compás» va en bucle por su cuenta.
 */
internal class VideoAlCompas(contexto: Context, private val v: String, private val altura: Int = CalidadVideo.BASE, private val alNoPoder: () -> Unit = {}) : Closeable {
    private val app = contexto.applicationContext
    private val video = VideoEnDisco(File.createTempFile("videoclip", null, app.cacheDir))
    private val visto = AtomicLong()
    private val pantalla = PantallaMpv(video)
    val imagen: StateFlow<ImageBitmap?> get() = pantalla.imagen
    val fondo: StateFlow<ImageBitmap?> get() = pantalla.fondo
    val franjas: StateFlow<Franjas?> get() = pantalla.franjas
    private val _seVe = MutableStateFlow(false)
    val seVe: StateFlow<Boolean> = _seVe.asStateFlow()

    suspend fun acompasar(c: Cancion, sonando: () -> Boolean, velocidad: () -> Float, posicion: () -> Long) = coroutineScope {
        var tramos: List<TramoVideo>? = EncajeVideo.guardado(app, c, v)
        launch(Dispatchers.Default) { pantalla.pintar() }
        if (tramos == null) launch {
            tramos = try { EncajeVideo.obtener(app, c, v) } catch (e: CancellationException) { throw e } catch (e: Exception) {
                EstadoVideo.texto = "No se ha podido comparar el audio del vídeo de «${c.titulo}» (${e.message})"
                emptyList()
            }
            if (tramos?.isEmpty() == true) EstadoVideo.texto = "El vídeo de «${c.titulo}» lleva otra versión de la canción: ${if (AjustesTube.soloAlCompas) "queda la portada" else "va por su cuenta"}"
        }
        val m = pantalla.mpv
        var tardaSalto = 150L
        var haSaltado = false
        var enSitio = false
        var intentando = 0L
        try {
            while (true) {
                val t = tramos
                val dur = m.ms("duration") ?: 0
                val aqui = m.ms("time-pos") ?: 0
                val fin = video.cortadoEnMs
                val toca = t?.takeIf { it.isNotEmpty() && pantalla.cargado }?.let { SincroniaVideo.posicion(it, posicion() + AjustesTube.ajusteVideoMs, dur) }?.takeIf { it >= 0 && (fin == null || it < fin - 1_500) }
                var corre = false
                if (toca != null && (toca + 1_000 < video.hastaMs || video.entero)) {
                    corre = true
                    val falta = toca - aqui
                    val ritmo = SincroniaVideo.velocidad(falta)
                    if (ritmo == null) {
                        enSitio = false
                        if (!haSaltado) m.orden("seek", "%.3f".format(java.util.Locale.ROOT, (toca + tardaSalto) / 1000.0), "absolute+exact")
                        haSaltado = !haSaltado   // se le da una vuelta para que llegue antes de volver a saltar
                    } else {
                        if (haSaltado) { tardaSalto = (tardaSalto + falta).coerceIn(0, 1_000); haSaltado = false }
                        m.poner("speed", "%.3f".format(java.util.Locale.ROOT, velocidad() * ritmo))
                        if (abs(falta) < 120) { if (!enSitio) EstadoVideo.texto = "Vídeo de «${c.titulo}» al compás de la canción"; enSitio = true }
                    }
                } else if (t != null && !AjustesTube.soloAlCompas && pantalla.cargado) {
                    // Por su cuenta, en bucle.
                    if (dur > 0 && aqui >= (fin ?: dur) - 500) m.orden("seek", "0", "absolute")
                    m.poner("speed", "1")
                    enSitio = true; corre = true
                } else enSitio = false
                // Un PC (o una red) que no llega a mover el vídeo a esta resolución: se baja un escalón.
                if (!corre || enSitio || !sonando()) intentando = 0L else if (intentando == 0L) intentando = System.currentTimeMillis()
                else if (System.currentTimeMillis() - intentando > 15_000) { intentando = 0L; alNoPoder() }
                pantalla.mostrar = enSitio
                _seVe.value = enSitio && imagen.value != null
                visto.set((toca ?: aqui).coerceAtLeast(0))
                m.poner("pause", if (sonando() && corre) "no" else "yes")
                delay(if (enSitio) 250 else 200)
            }
        } finally { _seVe.value = false }
    }

    /** Lo descarga hasta el final; si YouTube lo corta, lo que haya llegado sigue valiendo. */
    suspend fun descargar(titulo: String) {
        EstadoVideo.texto = "Cargando el vídeo de «$titulo»…"
        try {
            withContext(Dispatchers.IO) {
                val viejo = System.currentTimeMillis() - 3_600_000
                app.cacheDir.listFiles { f -> f.name.startsWith("videoclip") && f.lastModified() < viejo }?.forEach { it.delete() }
                YouTubeMusic.descargarVideo(v, video, altura, visto::get)
            }
            video.terminar(entero = true)
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            video.terminar(entero = false)
            EstadoVideo.cortado(titulo, video.hastaMs, (e.message ?: e.javaClass.simpleName).take(300))
        }
    }

    override fun close() { video.close(); pantalla.close() }   // primero el vídeo: suelta a mpv si estaba esperando datos
}
