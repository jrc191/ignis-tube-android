package dev.arranque.musica.escena

import android.content.Context
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import dev.arranque.musica.domain.CalidadVideo
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.ReglasVideo
import dev.arranque.musica.domain.SincroniaVideo
import dev.arranque.musica.domain.TramoVideo
import dev.arranque.musica.domain.VideoEnDisco
import dev.arranque.musica.domain.formatearTiempo
import dev.arranque.musica.enlinea.YouTubeMusic
import dev.arranque.musica.tube.AjustesTube
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

/** Cada cuánto se vuelve a intentar comparar los audios si falla, y cuántas veces. */
private const val REINTENTO_ENCAJE_MS = 15_000L
private const val INTENTOS_ENCAJE = 3

/** Lo deprisa que va, sin verse, un vídeo en el que no se puede saltar hasta alcanzar a la canción. */
private const val ALCANCE = 8f

/** Fotogramas perdidos por segundo desde los que el móvil no puede con esa resolución. */
private const val MAX_PERDIDOS = 5

/** «empieza en 0:13» y, si el vídeo lleva cortes, cuántos. */
private fun describir(t: List<TramoVideo>): String {
    val d = t.first().desfaseMs
    val inicio = if (d >= 0) "la canción empieza en ${formatearTiempo(d)} del vídeo" else "el vídeo empieza en ${formatearTiempo(-d)} de la canción"
    return if (t.size > 1) "$inicio, con ${t.size - 1} ${if (t.size == 2) "corte" else "cortes"}" else inicio
}

/**
 * El videoclip `v` sin sonido y al compás de la canción, sin saber dónde se dibuja: lo pinta en el reproductor
 * [VideoFondo] y en la tarjeta de Ignis Island `VideoParaIsla`, cada uno poniendo su superficie en [jugador].
 *
 * Se descarga a un archivo temporal según se ve ([descargar]) y sigue a la canción comparando el audio de los dos
 * ([acompasar], con [EncajeVideo]): mientras eso se calcula, o hasta que llega la parte que toca, [seVe] es falso. Si no
 * encajan, o donde YouTube lo haya cortado, tampoco se ve o, sin «Solo si va al compás» ([AjustesTube.soloAlCompas]), va
 * en bucle por su cuenta. Todo en el hilo principal.
 *
 * Se pide como mucho de `altura` puntos. Si no llega a tiempo o el móvil no puede con ella, se llama a `alNoPoder` una vez.
 */
@OptIn(UnstableApi::class)
internal class VideoAlCompas(
    contexto: Context, private val v: String, private val altura: Int = CalidadVideo.BASE, private val alNoPoder: () -> Unit = {},
) : Closeable {
    private val app = contexto.applicationContext
    private val video = VideoEnDisco(File.createTempFile("videoclip", null, app.cacheDir))
    /** Por dónde va el vídeo, para que la descarga no se adelante de más. */
    private val visto = AtomicLong()
    private var titulo = ""
    /** Los puntos del vídeo que se ve («1080p»), que pueden ser menos de los pedidos; 0 si aún no se sabe. */
    private var puntos = 0
    private var haPodido = true
    /** Avisos seguidos de que se saltan fotogramas estando en su sitio. */
    private var atascos = 0

    private val conImagen = MutableStateFlow(false)
    private val enSuSitio = MutableStateFlow(false)
    /** Los tramos con su desfase (vacío = va por libre); null mientras se comparan los audios. */
    private val encaje = MutableStateFlow<List<TramoVideo>?>(null)
    /** Por qué no se han podido comparar (null = se han comparado, o en ello). */
    private val falloEncaje = MutableStateFlow<String?>(null)

    private val _seVe = MutableStateFlow(false)
    /** Si hay imagen y es la que toca. */
    val seVe: StateFlow<Boolean> = _seVe.asStateFlow()
    private val _aspecto = MutableStateFlow(16f / 9f)
    val aspecto: StateFlow<Float> = _aspecto.asStateFlow()

    val jugador: ExoPlayer = ExoPlayer.Builder(app).build().apply {
        volume = 0f
        repeatMode = Player.REPEAT_MODE_ONE
        setMediaSource(ProgressiveMediaSource.Factory { DatosVideo(video) }.createMediaSource(MediaItem.fromUri("videoclip:$v")))
        prepare()
    }

    init {
        jugador.addListener(object : Player.Listener {
            override fun onRenderedFirstFrame() { conImagen.value = true }
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) _aspecto.value = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                // Un vídeo de cine (1920×800) también es «1080p».
                puntos = if (videoSize.width > videoSize.height) maxOf(videoSize.height, videoSize.width * 9 / 16) else videoSize.width
            }
            override fun onPlayerError(error: PlaybackException) {
                conImagen.value = false
                if (error.errorCode in PlaybackException.ERROR_CODE_DECODER_INIT_FAILED until PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED) noPuede()
                // Si no ha llegado nada, el motivo bueno es el de la descarga.
                if (video.hastaMs > 0) EstadoVideo.texto = "El vídeo de «$titulo» ha fallado: queda la portada (${error.errorCodeName})"
            }
        })
        jugador.addAnalyticsListener(object : AnalyticsListener {
            override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
                // Al saltar o al correr para alcanzar a la canción se pierden siempre: solo cuenta estando en su sitio.
                atascos = if (enSuSitio.value && droppedFrames * 1_000L > MAX_PERDIDOS * elapsedMs) atascos + 1 else 0
                if (atascos >= 2) noPuede()
            }
        })
    }

    private fun noPuede() {
        if (!haPodido) return
        haPodido = false
        alNoPoder()
    }

    /** Descarga el vídeo hasta el final; si YouTube lo corta, lo que haya llegado sigue valiendo. */
    suspend fun descargar(titulo: String) {
        this.titulo = titulo
        EstadoVideo.texto = "Cargando el vídeo de «$titulo»…"
        try {
            withContext(Dispatchers.IO) {
                // Los que quedaron si el sistema cerró la app con el reproductor abierto.
                val viejo = System.currentTimeMillis() - 3_600_000
                app.cacheDir.listFiles { f -> f.name.startsWith("videoclip") && f.lastModified() < viejo }?.forEach { it.delete() }
                YouTubeMusic.descargarVideo(v, video, altura, visto::get)
            }
            video.terminar(entero = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            video.terminar(entero = false)
            val causa = (e.message ?: e.javaClass.simpleName).take(300)
            EstadoVideo.cortado(titulo, video.hastaMs, causa)
        }
    }

    /** Lleva el vídeo al compás de la canción `c` hasta que se cancele. Lo que cambia mientras suena se pregunta cada vez. */
    suspend fun acompasar(c: Cancion, sonando: () -> Boolean, duracionMs: () -> Long, velocidad: () -> Float, posicion: () -> Long) {
        titulo = c.titulo
        encaje.value = EncajeVideo.guardado(app, c, v)
        falloEncaje.value = null
        enSuSitio.value = false
        // Se perdió la superficie con el vídeo en marcha (la isla se cerró, por ejemplo): se retoma donde estaba.
        if (jugador.playerError != null) jugador.prepare()
        coroutineScope {
            launch { encajar(c) }
            combine(conImagen, enSuSitio) { a, b -> a && b }.onEach { _seVe.value = it }.launchIn(this)
            combine(conImagen, encaje, falloEncaje, enSuSitio) { imagen, t, fallo, sitio -> contar(imagen, t, fallo, sitio) }.launchIn(this)
            try {
                seguir(sonando, duracionMs, velocidad, posicion)
            } finally {
                _seVe.value = false
            }
        }
    }

    /** Pone la imagen en otra superficie (o en ninguna, con null). No se da por visible hasta que se pinta en ella. */
    fun dibujarEn(superficie: android.view.Surface?) {
        conImagen.value = false
        _seVe.value = false
        jugador.setVideoSurface(superficie)
        if (superficie == null) jugador.pause()
    }

    override fun close() {
        video.close()
        jugador.release()
    }

    private suspend fun encajar(c: Cancion) {
        if (encaje.value != null) return
        repeat(INTENTOS_ENCAJE) { n ->
            try {
                encaje.value = EncajeVideo.obtener(app, c, v)
                falloEncaje.value = null
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                falloEncaje.value = (e.message ?: e.javaClass.simpleName).take(200)
                if (n < INTENTOS_ENCAJE - 1) delay(REINTENTO_ENCAJE_MS)
            }
        }
        encaje.value = emptyList()
    }

    /** Qué se está haciendo, para Ajustes: los avisos de descarga cortada o fallida mandan. */
    private fun contar(imagen: Boolean, t: List<TramoVideo>?, fallo: String?, sitio: Boolean) {
        if (video.cortadoEnMs != null) return
        val alSuAire = if (AjustesTube.soloAlCompas) "queda la portada" else "va por su cuenta"
        EstadoVideo.texto = when {
            fallo != null -> "No se ha podido comparar el audio del vídeo de «$titulo» ($fallo)" + if (t == null) ": se vuelve a intentar" else ": $alSuAire"
            t == null -> "Comparando el audio del vídeo de «$titulo» con el de la canción…"
            t.isEmpty() -> "El vídeo de «$titulo» lleva otra versión de la canción: $alSuAire"
            !imagen || !sitio -> "Llevando el vídeo de «$titulo» a su sitio…"
            else -> "Vídeo de «$titulo» al compás de la canción (${listOfNotNull("${puntos}p".takeIf { puntos > 0 }, describir(t)).joinToString(", ")})"
        }
    }

    private suspend fun seguir(sonando: () -> Boolean, duracionMs: () -> Long, velocidad: () -> Float, posicion: () -> Long) {
        // Lo que tarda en verse la imagen después de un salto: se apunta a ese poco más adelante. Se aprende en cada salto.
        var tardaSalto = 150L
        var haSaltado = false
        var esperaDesde = 0L
        var llegadoAntes = 0L
        while (true) {
            val fin = video.cortadoEnMs
            val p = posicion() + AjustesTube.ajusteVideoMs
            val tramos = encaje.value
            val listo = jugador.playbackState == Player.STATE_READY
            // Dónde debería ir el vídeo ahora. Sin poder compararlos, si duran casi lo mismo se supone que empiezan a la vez.
            val toca = (if (tramos.isNullOrEmpty()) p.takeIf { tramos != null && !AjustesTube.soloAlCompas && ReglasVideo.sincronizar(duracionMs(), jugador.duration) } else SincroniaVideo.posicion(tramos, p, jugador.duration))
                // Cortado a mitad, va al compás solo mientras la canción no pase de ahí.
                ?.takeIf { fin == null || it < fin - 1_500 }
            var corre = true
            jugador.repeatMode = if (toca != null) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
            if (toca != null && toca < 0) {
                // El vídeo empieza más tarde que la canción: espera en su principio, con la portada a la vista.
                if (jugador.currentPosition > 0) jugador.seekTo(0)
                enSuSitio.value = false
                corre = false
            } else if (toca != null) {
                val falta = toca - jugador.currentPosition
                val ritmo = SincroniaVideo.velocidad(falta)
                when {
                    // Esa parte aún no ha llegado: mejor la portada que otra escena.
                    toca + 1_000 >= video.hastaMs && !video.entero -> { enSuSitio.value = false; corre = false }
                    // Tras un salto, la posición ya es la nueva aunque la imagen aún no esté.
                    !listo -> if (jugador.playbackState == Player.STATE_ENDED) jugador.seekTo(toca)
                    ritmo == null && jugador.isCurrentMediaItemSeekable -> {
                        jugador.seekTo(toca + tardaSalto)
                        haSaltado = true
                        enSuSitio.value = false
                    }
                    // Hay vídeos en los que no se puede saltar: se llega deprisa, sin que se vea, o se espera a la canción.
                    ritmo == null -> {
                        enSuSitio.value = false
                        corre = falta > 0
                        jugador.playbackParameters = PlaybackParameters(ALCANCE)
                    }
                    else -> {
                        if (haSaltado) { tardaSalto = (tardaSalto + falta).coerceIn(0, 1_000); haSaltado = false }
                        // Lo que falte se recupera yendo un poco más deprisa o más despacio: así no hay saltos.
                        jugador.playbackParameters = PlaybackParameters(velocidad() * ritmo)
                        if (abs(falta) < 120) enSuSitio.value = true
                    }
                }
            } else {
                if (fin != null && jugador.currentPosition >= fin - 500 || jugador.playbackState == Player.STATE_ENDED) jugador.seekTo(0)
                if (jugador.playbackParameters.speed != 1f) jugador.playbackParameters = PlaybackParameters.DEFAULT
                enSuSitio.value = tramos != null && !AjustesTube.soloAlCompas
                corre = enSuSitio.value
            }
            // Esperando a que llegue la parte que toca: si va para largo, con menos resolución llegará antes.
            val faltan = if (toca != null && !video.entero && fin == null) toca + 1_000 - video.hastaMs else 0L
            if (faltan <= 0 || !sonando()) esperaDesde = 0L
            else if (esperaDesde == 0L) { esperaDesde = SystemClock.elapsedRealtime(); llegadoAntes = video.hastaMs }
            else if (CalidadVideo.noLlega(SystemClock.elapsedRealtime() - esperaDesde, video.hastaMs - llegadoAntes, faltan)) noPuede()
            visto.set((toca ?: jugador.currentPosition).coerceAtLeast(0))
            jugador.playWhenReady = sonando() && corre
            delay(if (enSuSitio.value) 250 else 100)
        }
    }
}
