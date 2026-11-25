package dev.arranque.musica.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import dev.arranque.musica.data.AudioJson
import dev.arranque.musica.domain.AjustesAudio
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.Normalizacion
import dev.arranque.musica.domain.Repetir
import dev.arranque.musica.domain.ReproductorControl
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Motor de reproducción: ExoPlayer (Media3) con decodificadores FFmpeg de reserva, ecualizador propio y
 * temporizador de apagado. Vive tanto como el proceso; el servicio de medios y la interfaz comparten esta instancia.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class MotorMusica private constructor(private val contexto: Context) : ReproductorControl {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = contexto.getSharedPreferences("musica_motor", Context.MODE_PRIVATE)

    /** Ecualizador paramétrico y demás ajustes de sonido: va dentro de la cadena de audio del reproductor. */
    private val procesador = ProcesadorAudio()

    /** Igual que la fábrica de Next, pero con nuestro procesador de audio delante del sink. */
    private class FabricaConProcesador(contexto: Context, private val proc: ProcesadorAudio) : NextRenderersFactory(contexto) {
        override fun buildAudioSink(contexto: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
            DefaultAudioSink.Builder(contexto)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessors(arrayOf<AudioProcessor>(proc))
                .build()
    }

    val player: ExoPlayer = ExoPlayer.Builder(contexto, FabricaConProcesador(contexto, procesador).setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON))
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_LOCAL)
        .build()

    private var cola: List<Cancion> = emptyList()
    private val _estado = MutableStateFlow(EstadoReproductor())
    override val estado: StateFlow<EstadoReproductor> = _estado.asStateFlow()
    private val _audio = MutableStateFlow(AudioJson.leer(prefs.getString("audio", null)))
    override val audio: StateFlow<AjustesAudio> = _audio.asStateFlow()
    private var tareaGuardado: Job? = null
    private var finTemporizadorMs = 0L
    private var tareaTemporizador: Job? = null

    // Volumen del reproductor = temporizador (apagado suave) × fundido entre canciones. El volumen del sistema no se toca.
    private var factorTemporizador = 1f
    private var factorFundido = 1f
    private fun aplicarVolumen() { player.volume = factorTemporizador * factorFundido }

    private var replayGain = ReplayGain.Datos(null, null, null)
    private var normalizacionDb: Float? = null
    private var bitPerfectActivo = false
    private var puntoA = -1L
    private var puntoB = -1L
    private var tareaBucle: Job? = null

    private val oyente = object : Player.Listener {
        override fun onEvents(p: Player, e: Player.Events) = publicar()
        override fun onTracksChanged(tracks: Tracks) {
            replayGain = ReplayGain.leer(tracks)
            aplicarNormalizacion()
            aplicarBitPerfect()
        }
        override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
            limpiarBucle()
            // Pistas largas (audiolibros, sesiones): se retoman donde se dejaron.
            val id = item?.mediaId ?: return
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT || !_audio.value.recordarPosicion) return
            val guardada = prefs.getLong("pos_$id", 0L)
            if (guardada > 5000) player.seekTo(guardada)
        }
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            // El temporizador «fin de la pista» ya se cumplió: se desactiva solo.
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM && finPista) {
                finPista = false
                player.pauseAtEndOfMediaItems = false
                publicar()
            }
        }
        override fun onPlayerError(error: PlaybackException) {
            // El aviso lleva un botón «Saltar»: no se salta solo para que se vea qué canción falla.
            _estado.update { it.copy(error = "Archivo no encontrado o formato incompatible") }
        }
    }

    init {
        player.addListener(oyente)
        player.shuffleModeEnabled = prefs.getBoolean("aleatorio", false)
        player.repeatMode = when (prefs.getString("repetir", "NO")) { "TODO" -> Player.REPEAT_MODE_ALL; "UNA" -> Player.REPEAT_MODE_ONE; else -> Player.REPEAT_MODE_OFF }
        procesador.fijar(_audio.value)
        player.skipSilenceEnabled = _audio.value.saltarSilencios
        player.playbackParameters = PlaybackParameters(prefs.getFloat("velocidad", 1f).coerceIn(0.5f, 2f), 1f)
        publicar()
        // Mini controlador flotante sobre apps de navegación (apagado salvo que el usuario lo active y dé permiso).
        dev.arranque.musica.overlay.OverlayNavegacion.iniciar(contexto, this, ambito)
        // Los widgets con barra de progreso: mientras suena se repinta solo la barra, cada 5 s (el tiempo en cifras avanza por su cuenta).
        ambito.launch {
            while (true) {
                delay(5000)
                if (player.isPlaying) dev.arranque.musica.widget.ActualizadorWidgets.progreso(contexto)
            }
        }
        // Fundido entre canciones: sube el volumen al empezar y lo baja al acabar, solo si está activado.
        ambito.launch {
            while (true) {
                val seg = _audio.value.fundidoSeg
                if (seg <= 0 || !player.isPlaying) {
                    if (factorFundido != 1f) { factorFundido = 1f; aplicarVolumen() }
                    delay(500); continue
                }
                val dur = player.duration
                val n = seg * 1000L
                var f = 1f
                if (dur != C.TIME_UNSET && dur > 2 * n) {
                    val pos = player.currentPosition
                    if (pos < n) f = pos / n.toFloat()
                    if (dur - pos < n && (player.hasNextMediaItem() || player.repeatMode == Player.REPEAT_MODE_ALL)) f = minOf(f, (dur - pos) / n.toFloat())
                }
                f = f.coerceIn(0f, 1f)
                if (f != factorFundido) { factorFundido = f; aplicarVolumen() }
                delay(100)
            }
        }
        // Cada 5 s mientras suena: suma el tiempo escuchado a la canción actual (una reproducción cuenta tras 10 s).
        ambito.launch {
            while (true) {
                delay(5000)
                if (!player.isPlaying) continue
                val id = cola.getOrNull(player.currentMediaItemIndex)?.id ?: continue
                if (id != idRegistrado) { idRegistrado = id; contada = false; msPendientes = 0 }
                msPendientes += 5000
                val nueva = !contada && msPendientes >= 10_000
                if (nueva) contada = true
                registro?.registrar(id, 5000, nueva)
                // Pistas de 20 min o más: se guarda por dónde van; al acabarlas se olvida.
                val dur = player.duration
                if (_audio.value.recordarPosicion && dur != C.TIME_UNSET && dur >= 20 * 60_000L) {
                    val pos = player.currentPosition
                    if (dur - pos < 15_000) prefs.edit().remove("pos_$id").apply() else prefs.edit().putLong("pos_$id", pos).apply()
                }
            }
        }
    }

    private var firmaWidget = ""

    /** Los widgets solo se repintan si cambia algo que se ve en ellos (canción, play/pausa), no con cada avance de posición. */
    private fun avisarWidgets() {
        val a = cola.getOrNull(player.currentMediaItemIndex)
        val firma = "${a?.id}|${a?.titulo}|${a?.artista}|${a?.album}|${player.isPlaying}|${cola.isEmpty()}|${player.shuffleModeEnabled}|${player.repeatMode}"
        if (firma == firmaWidget) return
        firmaWidget = firma
        if (a != null) dev.arranque.musica.widget.ActualizadorWidgets.recordar(contexto, a.titulo, a.artista, a.album, a.uri)
        dev.arranque.musica.widget.ActualizadorWidgets.actualizar(contexto)
    }

    private fun publicar() {
        val dur = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
        _estado.update {
            it.copy(
                cola = cola,
                indice = if (cola.isEmpty()) -1 else player.currentMediaItemIndex,
                reproduciendo = player.isPlaying,
                error = if (player.isPlaying) null else it.error,
                infoAudio = infoAudioActual(),
                salidaId = salidaFijada,
                velocidad = player.playbackParameters.speed,
                puntoA = puntoA, puntoB = puntoB, normalizacionDb = normalizacionDb,
                temporizadorFinPista = finPista,
                posicionMs = player.currentPosition.coerceAtLeast(0),
                duracionMs = dur,
                aleatorio = player.shuffleModeEnabled,
                repetir = when (player.repeatMode) { Player.REPEAT_MODE_ALL -> Repetir.TODO; Player.REPEAT_MODE_ONE -> Repetir.UNA; else -> Repetir.NO },
            )
        }
        avisarWidgets()
    }

    private var salidaFijada: Int? = null
    private var finPista = false
    /** Se rellena desde el contenedor; guarda lo que escuchas (historial local). */
    var registro: dev.arranque.musica.domain.EstadisticasRepositorio? = null
    private var idRegistrado: String? = null
    private var msPendientes = 0L
    private var contada = false
    private var controlador: com.google.common.util.concurrent.ListenableFuture<androidx.media3.session.MediaController>? = null

    /** «FLAC · 44,1 kHz · 1011 kbps» a partir del formato que decodifica el motor. */
    private fun infoAudioActual(): String? {
        val actual = cola.getOrNull(player.currentMediaItemIndex) ?: return null
        val f = player.audioFormat ?: return actual.etiquetaFormato
        val partes = ArrayList<String>()
        partes += actual.etiquetaFormato
        if (f.sampleRate > 0) partes += String.format(java.util.Locale("es"), "%.1f kHz", f.sampleRate / 1000f).replace(",0 ", " ")
        if (f.bitrate > 0) partes += "${f.bitrate / 1000} kbps"
        if (bitPerfectActivo) partes += "BIT-PERFECT"
        return partes.joinToString(" · ")
    }

    override fun fijarSalida(id: Int?) {
        val audio = contexto.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
        val dispositivo = id?.let { i -> audio.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.id == i } }
        salidaFijada = dispositivo?.id
        player.setPreferredAudioDevice(dispositivo)
        aplicarBitPerfect()
        publicar()
    }

    private fun item(c: Cancion) =MediaItem.Builder()
        .setMediaId(c.id)
        .setUri(Uri.parse(c.uri))
        .setMediaMetadata(MediaMetadata.Builder().setTitle(c.titulo).setArtist(c.artista).setAlbumTitle(c.album).build())
        .build()

    private fun asegurarServicio() {
        // El servicio de medios mantiene el audio vivo con la pantalla apagada y muestra la notificación.
        try { ContextCompat.startForegroundService(contexto, Intent(contexto, ServicioMusica::class.java)) } catch (_: Exception) {}
        // Un controlador enlazado mantiene el servicio y su notificación mientras la app esté viva (recomendado por Media3).
        if (controlador == null) {
            val token = androidx.media3.session.SessionToken(contexto, android.content.ComponentName(contexto, ServicioMusica::class.java))
            controlador = androidx.media3.session.MediaController.Builder(contexto, token).buildAsync()
        }
    }

    // ---------- Reproductor ----------

    override fun reproducir(canciones: List<Cancion>, indice: Int) {
        cola = canciones.take(5000)
        player.setMediaItems(cola.map(::item), indice.coerceIn(0, cola.lastIndex.coerceAtLeast(0)), 0)
        player.prepare()
        player.play()
        asegurarServicio()
        _estado.update { it.copy(error = null) }
        publicar()
    }

    /**
     * La biblioteca cambió (etiquetas editadas, reescaneo...): la cola y la notificación toman los datos nuevos
     * sin interrumpir lo que suena (solo cambian los metadatos del elemento).
     */
    fun actualizarCanciones(nuevas: List<Cancion>) {
        if (cola.isEmpty()) return
        val porId = nuevas.associateBy { it.id }
        var cambio = false
        val actualizada = cola.mapIndexed { i, c ->
            val n = porId[c.id]
            if (n != null && (n.titulo != c.titulo || n.artista != c.artista || n.album != c.album)) {
                cambio = true
                try { player.replaceMediaItem(i, item(n)) } catch (_: Exception) {}
                n
            } else c
        }
        if (cambio) { cola = actualizada; publicar() }
    }

    override fun anadirALaCola(cancion: Cancion, tras: Boolean) {
        if (cola.isEmpty()) { reproducir(listOf(cancion), 0); return }
        val pos = if (tras) (player.currentMediaItemIndex + 1).coerceAtMost(cola.size) else cola.size
        cola = cola.toMutableList().apply { add(pos, cancion) }
        player.addMediaItem(pos, item(cancion))
        publicar()
    }

    override fun quitarDeCola(indice: Int) {
        if (indice !in cola.indices) return
        cola = cola.toMutableList().apply { removeAt(indice) }
        player.removeMediaItem(indice)
        publicar()
    }

    override fun insertarEnCola(posicion: Int, cancion: Cancion) {
        val pos = posicion.coerceIn(0, cola.size)
        cola = cola.toMutableList().apply { add(pos, cancion) }
        player.addMediaItem(pos, item(cancion))
        publicar()
    }

    override fun moverEnCola(desde: Int, hasta: Int) {
        if (desde !in cola.indices || hasta !in cola.indices || desde == hasta) return
        cola = cola.toMutableList().apply { add(hasta, removeAt(desde)) }
        player.moveMediaItem(desde, hasta)
        publicar()
    }

    override fun limpiarCola() {
        val actual = player.currentMediaItemIndex
        if (actual !in cola.indices) return
        cola = listOf(cola[actual])
        if (actual + 1 < player.mediaItemCount) player.removeMediaItems(actual + 1, player.mediaItemCount)
        if (actual > 0) player.removeMediaItems(0, actual)
        publicar()
    }

    override fun saltarError() {
        _estado.update { it.copy(error = null) }
        if (player.hasNextMediaItem()) { player.seekToNextMediaItem(); player.prepare(); player.play() }
        else { player.stop() }
    }

    override fun saltarA(indice: Int) {
        if (indice !in cola.indices) return
        player.seekTo(indice, 0)
        player.play()
    }

    override fun alternar() { if (player.isPlaying) player.pause() else { if (player.playbackState == Player.STATE_IDLE) player.prepare(); player.play() } }
    override fun siguiente() { player.seekToNextMediaItem() }
    override fun anterior() {
        // Como casi todos los reproductores: pasados 3 s, vuelve al principio de la canción.
        if (player.currentPosition > 3000 || !player.hasPreviousMediaItem()) player.seekTo(0) else player.seekToPreviousMediaItem()
    }
    override fun buscar(ms: Long) { player.seekTo(ms.coerceAtLeast(0)); publicar() }

    override fun aleatorio(activo: Boolean) { player.shuffleModeEnabled = activo; prefs.edit().putBoolean("aleatorio", activo).apply() }
    override fun repetir(modo: Repetir) {
        player.repeatMode = when (modo) { Repetir.TODO -> Player.REPEAT_MODE_ALL; Repetir.UNA -> Player.REPEAT_MODE_ONE; Repetir.NO -> Player.REPEAT_MODE_OFF }
        prefs.edit().putString("repetir", modo.name).apply()
    }

    override fun refrescarPosicion() {
        _estado.update { it.copy(posicionMs = player.currentPosition.coerceAtLeast(0), temporizadorRestanteMs = restanteTemporizador()) }
    }

    // ---------- Temporizador de apagado ----------

    private fun restanteTemporizador() = if (finTemporizadorMs == 0L) 0L else (finTemporizadorMs - System.currentTimeMillis()).coerceAtLeast(0)

    override fun temporizador(minutos: Int) {
        tareaTemporizador?.cancel()
        factorTemporizador = 1f; aplicarVolumen()
        finPista = minutos == -1
        player.pauseAtEndOfMediaItems = finPista
        if (minutos == -1) { finTemporizadorMs = 0; publicar(); return }
        if (minutos <= 0) { finTemporizadorMs = 0; refrescarPosicion(); return }
        finTemporizadorMs = System.currentTimeMillis() + minutos * 60_000L
        tareaTemporizador = ambito.launch {
            // Apagado suave: el último medio minuto el volumen baja poco a poco en vez de cortarse de golpe.
            while (restanteTemporizador() > 0) {
                val r = restanteTemporizador()
                factorTemporizador = if (_audio.value.apagadoSuave && r < 30_000) (r / 30_000f).coerceIn(0f, 1f) else 1f
                aplicarVolumen()
                refrescarPosicion()
                delay(if (r < 30_000) 250 else 1000)
            }
            player.pause()
            factorTemporizador = 1f; aplicarVolumen()
            finTemporizadorMs = 0
            refrescarPosicion()
        }
    }

    // ---------- Sonido avanzado ----------

    /** ReplayGain: iguala el volumen con la etiqueta del archivo. Sin etiqueta no se toca nada (no se inventa un valor). */
    private fun aplicarNormalizacion() {
        val modo = _audio.value.normalizacion
        val g = when (modo) {
            Normalizacion.NO -> null
            Normalizacion.PISTA -> replayGain.pistaDb ?: replayGain.albumDb
            Normalizacion.ALBUM -> replayGain.albumDb ?: replayGain.pistaDb
        }
        if (g == null) { procesador.fijarNormalizacion(0f); normalizacionDb = null }
        else {
            // Subir el volumen no puede pasar de 0 dBFS: con el pico del archivo se calcula el máximo; sin él, solo se baja.
            val pico = replayGain.picoPista
            val tope = if (pico != null && pico > 0f) (-20.0 * kotlin.math.log10(pico.toDouble())).toFloat() else 0f
            val aplicado = minOf(g, tope)
            procesador.fijarNormalizacion(aplicado)
            normalizacionDb = aplicado
        }
        publicar()
    }

    private fun aplicarBitPerfect() {
        if (android.os.Build.VERSION.SDK_INT < 34) return
        val a = _audio.value
        val frecuencia = player.audioFormat?.sampleRate ?: 0
        val consegui = BitPerfectUsb.aplicar(contexto, a.bitPerfectUsb, salidaFijada, frecuencia)
        // Con ecualizador, balance, mono o normalización el audio ya no sale intacto: no se anuncia como bit-perfect.
        val intacto = !a.activo && a.balance == 0f && !a.mono && (normalizacionDb == null || normalizacionDb == 0f)
        bitPerfectActivo = a.bitPerfectUsb && consegui && intacto
        publicar()
    }

    override fun fijarVelocidad(velocidad: Float) {
        val v = (Math.round(velocidad.coerceIn(0.5f, 2f) * 20) / 20f)
        prefs.edit().putFloat("velocidad", v).apply()
        player.playbackParameters = PlaybackParameters(v, 1f)   // velocidad sin cambiar el tono
        publicar()
    }

    private fun limpiarBucle() { tareaBucle?.cancel(); puntoA = -1L; puntoB = -1L }

    override fun quitarBucle() { limpiarBucle(); publicar() }

    override fun marcarBucle() {
        when {
            puntoA < 0 -> puntoA = player.currentPosition
            puntoB < 0 -> {
                val b = player.currentPosition
                if (b - puntoA < 1000) puntoA = -1L   // un bucle de menos de un segundo no tiene sentido: se empieza de nuevo
                else {
                    puntoB = b
                    tareaBucle = ambito.launch {
                        while (true) { delay(60); if (player.isPlaying && player.currentPosition >= puntoB) player.seekTo(puntoA) }
                    }
                }
            }
            else -> limpiarBucle()
        }
        publicar()
    }

    // ---------- Sonido (ecualizador y ajustes) ----------

    override fun actualizarAudio(cambio: (AjustesAudio) -> AjustesAudio) {
        val previo = _audio.value
        val nuevo = cambio(previo)
        _audio.value = nuevo
        procesador.fijar(nuevo)
        if (nuevo.saltarSilencios != previo.saltarSilencios) player.skipSilenceEnabled = nuevo.saltarSilencios
        if (nuevo.normalizacion != previo.normalizacion) aplicarNormalizacion()
        if (nuevo.bitPerfectUsb != previo.bitPerfectUsb || nuevo.activo != previo.activo) aplicarBitPerfect()
        // Al arrastrar un deslizador llegan muchos cambios seguidos: se guarda solo el último.
        tareaGuardado?.cancel()
        tareaGuardado = ambito.launch {
            delay(400)
            prefs.edit().putString("audio", AudioJson.escribir(_audio.value)).apply()
        }
    }

    companion object {
        @Volatile private var instancia: MotorMusica? = null
        /** El motor si ya está creado (los widgets no deben crearlo solo para pintarse). */
        fun existente(): MotorMusica? = instancia
        fun obtener(contexto: Context): MotorMusica =
            instancia ?: synchronized(this) { instancia ?: MotorMusica(contexto.applicationContext).also { instancia = it } }
    }
}
