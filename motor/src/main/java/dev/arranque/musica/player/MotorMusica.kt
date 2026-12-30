package dev.arranque.musica.player

import dev.arranque.musica.data.ColaEnDisco
import dev.arranque.musica.domain.albumConocido
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import dev.arranque.musica.data.AudioJson
import dev.arranque.musica.domain.AjustesAudio
import dev.arranque.musica.domain.AlFallarRed
import dev.arranque.musica.domain.AlineacionRelevo
import dev.arranque.musica.domain.VersionesLocales
import dev.arranque.musica.domain.RadioAutomatica
import dev.arranque.musica.domain.ReglasRed
import dev.arranque.musica.domain.UriEnLinea
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.ColaAnterior
import dev.arranque.musica.domain.CurvaFundido
import dev.arranque.musica.domain.CurvasMezcla
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.EstiloTransicion
import dev.arranque.musica.domain.MezclaSinPisar
import dev.arranque.musica.domain.Transicion
import dev.arranque.musica.domain.Voces
import dev.arranque.musica.domain.Normalizacion
import dev.arranque.musica.domain.Repetir
import dev.arranque.musica.domain.TipoSalida
import dev.arranque.musica.domain.ReproductorControl
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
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

    /*
     * Fundido cruzado. La cola, la sesión multimedia y los widgets siguen siempre en `player`. Para mezclar, un segundo
     * reproductor («saliente») toca el final de la canción que se va mientras `player` ya ha pasado a la siguiente.
     */
    private enum class Fase {
        NADA,
        /** El saliente está cargado, parado un poco antes de donde empezará la mezcla. */
        PREPARADA,
        /** El saliente toca lo mismo que `player`, en silencio, mientras se pone a la par. */
        ALINEANDO,
        RELEVO,
        MEZCLA,
    }
    private val procesadorSaliente = ProcesadorAudio()
    private var saliente: ExoPlayer? = null
    private var fase = Fase.NADA
    /** Posición de la canción que se va donde empieza la mezcla, y cuánto dura. */
    private var inicioMezclaMs = 0L
    private var duracionMezclaMs = 0L
    private var idEntrante: String? = null
    /** Canción que entró mezclada: no se le aplica el fundido de entrada normal. */
    private var llegoPorMezcla: String? = null
    private var relevoMs = 0L
    /** Canción en la que la mezcla falló: hasta que cambie, se usa el fundido simple. */
    private var sinMezclaPara: String? = null
    /** Dónde empieza a sonar (en silencio) el saliente. */
    private var salidaMs = 0L
    /** Lo que tarda el saliente en sonar de verdad al darle al «play» y tras un salto. Se aprende en cada mezcla. */
    private var tardaArranque = 100L
    private var tardaSalto = 100L
    /** Lo que va por detrás de `player` según la última medida; null mientras no se sabe o se está corrigiendo. */
    private var retrasoMs: Long? = null
    private var tareaAlinear: Job? = null
    /** Cómo fue el último paso de una canción a otra, en frío: para saber qué pasó si una transición no suena. */
    private val _detalleMezcla = MutableStateFlow<String?>(null)
    val detalleMezcla: StateFlow<String?> = _detalleMezcla.asStateFlow()
    /** Lo que se sabía de la mezcla la última vez que se miró. */
    private var planMezcla = ""
    private var falloSaliente: String? = null
    private var dispositivoFijado: android.media.AudioDeviceInfo? = null
    /** Fin real del sonido por id de canción (-1 = no se pudo saber), y las que ya se han pedido. */
    private val finesSonido = HashMap<String, Long>()
    private val finesPedidos = HashSet<String>()
    /** Transición elegida para la pareja actual → siguiente («de|a»); `parPedido` es la que se está leyendo. */
    private var parTransicion: String? = null
    private var transicionPar: Transicion? = null
    private var parPedido: String? = null
    private var idSiguientePar: String? = null
    /** Estilo de la mezcla en curso y si ya se cambiaron los graves (en el «cambio de graves»). */
    /** Curvas (volumen, graves y filtro de cada canción) de la mezcla en curso. */
    private var curvasMezcla: CurvasMezcla = EstiloTransicion.FUNDIDO.curvas()
    /** Igualar el tempo: factor de la pareja actual → siguiente (null = no se iguala) y el de la mezcla en curso. */
    private var factorTempoPar: Double? = null
    private var factorMezcla: Double? = null
    private var velocidadSaleAplicada = 1f
    private var velocidadEntraAplicada = 1f
    /** Canción que entró con un corte elegido: no se le aplica el fundido de entrada. */
    private var sinEntradaPara: String? = null

    /** Igual que la fábrica de Next, pero con nuestro procesador de audio delante del sink. */
    private class FabricaConProcesador(contexto: Context, private val proc: ProcesadorAudio) : NextRenderersFactory(contexto) {
        override fun buildAudioSink(contexto: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
            crearSalida(contexto, proc)
    }

    private val atributos = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()

    val player: ExoPlayer = ExoPlayer.Builder(contexto, FabricaConProcesador(contexto, procesador).setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON))
        .setMediaSourceFactory(fabricaMedios(contexto))
        .setLoadControl(CargaConAhorro())
        .setAudioAttributes(atributos, true)
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_LOCAL)
        .build()

    private var cola: List<Cancion> = emptyList()
        set(v) { field = v; guardarCola() }
    // La cola guardada va también antes del `init`, que empieza a leerla.
    private val archivoCola = archivoCola(contexto)
    private var tareaCola: Job? = null
    /** Se cumple cuando ya se ha mirado si había una cola guardada (y se ha puesto). */
    private val colaMirada = kotlinx.coroutines.CompletableDeferred<Unit>()
    /** La cola se ha puesto al abrir la app y aún no se ha pedido que suene: no se toca la red por ella. */
    private var sinEstrenar = false
    private var apuntado: Triple<String, Int, Long>? = null
    private val _avisosRed = MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** Ignis Tube: avisos de canciones de YouTube saltadas o pausadas por «Solo con Wi-Fi». */
    val avisosRed: SharedFlow<String> = _avisosRed
    private val _estado = MutableStateFlow(EstadoReproductor())
    override val estado: StateFlow<EstadoReproductor> = _estado.asStateFlow()
    private val _audio = MutableStateFlow(AudioJson.leer(prefs.getString("audio", null)))
    override val audio: StateFlow<AjustesAudio> = _audio.asStateFlow()
    // Aquí y no junto a la preescucha: el oyente del reproductor la lee y se crea antes que el resto de la clase.
    private val _preescucha = MutableStateFlow<Float?>(null)
    override val preescucha: StateFlow<Float?> = _preescucha.asStateFlow()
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
            // Ignis Tube: sin red permitida, las canciones de YouTube de la cola se saltan (fuera del aviso al oyente).
            // Solo cuando «Solo con Wi-Fi» lo impide. Sin conexión se salta al fallar de verdad (onPlayerError): preguntar
            // por la red con la pantalla bloqueada puede decir «sin red» aunque la haya.
            ajustarDespertar()
            // La cola guardada, recién abierta la app: todo esto se mira cuando se le dé a reproducir.
            if (sinEstrenar) return
            mirarLaQueEntra(item)
            // El paso a la canción entrante lo hace la propia mezcla; cualquier otro cambio de canción la corta.
            val esLaEntrante = fase == Fase.MEZCLA && item?.mediaId == idEntrante
            if (!esLaEntrante) {
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) _detalleMezcla.value = "sin mezcla · $planMezcla"
                cortarMezcla(); llegoPorMezcla = null
            }
            sinMezclaPara = null
            pedirFinesDeSonido()
            contarCancionTemporizador(reason)
            // Pistas largas (audiolibros, sesiones): se retoman donde se dejaron.
            val id = item?.mediaId ?: return
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT || !_audio.value.recordarPosicion) return
            val guardada = prefs.getLong("pos_$id", 0L)
            if (guardada > 5000) player.seekTo(guardada)
        }
        private fun mirarLaQueEntra(item: MediaItem?) {
            val hilo = android.os.Handler(android.os.Looper.getMainLooper())
            if (necesitaRed(item) && FuentesEnLinea.politica?.permitida() == false) hilo.post { saltarSinRed() }
            // Ignis Tube: en la última canción se piden parecidas para que la música no se acabe.
            hilo.post { quizaRadio() }
            // Ignis Tube TV: si ya se sabe que su archivo no llegará, se busca en YouTube Music sin esperar al fallo.
            hilo.post { quizaRespaldoDirecto() }
        }
        override fun onPositionDiscontinuity(viejo: Player.PositionInfo, nuevo: Player.PositionInfo, reason: Int) {
            // Buscar dentro de la canción entrante a mitad de mezcla la corta (el salto propio del relevo no cuenta).
            if (reason == Player.DISCONTINUITY_REASON_SEEK && fase == Fase.MEZCLA && SystemClock.elapsedRealtime() - relevoMs > 500) cortarMezcla()
            // Lo preparado era para otro punto: se vuelve a preparar si aún hay tiempo.
            if (reason == Player.DISCONTINUITY_REASON_SEEK && (fase == Fase.PREPARADA || fase == Fase.ALINEANDO)) descartarSaliente()
        }
        override fun onPlaybackStateChanged(estado: Int) {
            if (estado == Player.STATE_IDLE || estado == Player.STATE_ENDED) cortarMezcla()
        }
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (playWhenReady && sinEstrenar) { sinEstrenar = false; mirarLaQueEntra(player.currentMediaItem); pedirFinesDeSonido() }
            // Si vuelve a sonar la música (notificación, auriculares...), la preescucha se calla.
            if (playWhenReady && _preescucha.value != null) { seguirTrasPreescucha = false; detenerPreescucha() }
            // Pausa y reanudación (también desde la notificación o los auriculares) arrastran a la canción que se va.
            if (fase == Fase.RELEVO || fase == Fase.MEZCLA) saliente?.playWhenReady = playWhenReady
            else if (fase == Fase.ALINEANDO) descartarSaliente()   // al seguir ya no irían a la par: se empieza de nuevo
            // El temporizador «fin de la pista» ya se cumplió: se desactiva solo.
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM && finPista) {
                finPista = false
                porCanciones = false
                player.pauseAtEndOfMediaItems = false
                publicar()
            }
        }
        override fun onPlayerError(error: PlaybackException) {
            // La guardada no se ha podido leer (errores de lectura y de formato): fuera, y se pide otra vez.
            val guardada = if (error.errorCode !in 2000..3999) null else UriEnLinea.videoId(player.currentMediaItem?.localConfiguration?.uri.toString())?.takeIf(CacheAudio::tiene)
            if (guardada != null) { CacheAudio.quitar(guardada); player.prepare(); return }
            // Sin red permitida, o una de YouTube sin conexión: se salta o se pausa con un aviso, no se queda en error.
            if (error.esRedNoPermitida() || (esYouTube(player.currentMediaItem) && FuentesEnLinea.politica?.disponible() == false)) { alFallarRed(); return }
            val sinAltaResolucion = error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED && AltaResolucion.activa
            if (!sinAltaResolucion && volverAYouTube()) return
            // YouTube Music no la da, y ya se ha insistido: se pasa a la siguiente con un aviso.
            if (error.esAudioNoDisponible()) { cola.getOrNull(player.currentMediaItemIndex)?.let { saltarSolo(it); return } }
            // Ignis Tube TV: la misma canción desde YouTube Music y, si tampoco, la siguiente.
            if (FuentesEnLinea.respaldo != null) { probarRespaldo(); return }
            // Este aparato no abre la salida en coma flotante: se repite la canción en 16 bits.
            if (sinAltaResolucion) {
                AltaResolucion.fallida = true
                player.prepare()
                return
            }
            // El aviso lleva un botón «Saltar»: no se salta solo para que se vea qué canción falla.
            _estado.update { it.copy(error = "Archivo no encontrado o formato incompatible") }
        }
    }

    init {
        player.addListener(oyente)
        player.shuffleModeEnabled = prefs.getBoolean("aleatorio", false)
        player.repeatMode = when (prefs.getString("repetir", "NO")) { "TODO" -> Player.REPEAT_MODE_ALL; "UNA" -> Player.REPEAT_MODE_ONE; else -> Player.REPEAT_MODE_OFF }
        fijarAltaResolucion(_audio.value)
        procesador.fijar(_audio.value)
        procesadorSaliente.fijar(_audio.value)
        player.skipSilenceEnabled = _audio.value.saltarSilencios
        player.playbackParameters = PlaybackParameters(prefs.getFloat("velocidad", 1f).coerceIn(0.5f, 2f), 1f)
        publicar()
        ambito.launch { ponerColaGuardada() }
        vigilarSalida()
        // Lo que la app engancha (en el móvil: mini controlador flotante y widgets).
        integraciones?.alCrear(contexto, this, ambito)
        // Barras de progreso (widgets): mientras suena, cada 5 s (el tiempo en cifras avanza por su cuenta).
        ambito.launch {
            while (true) {
                delay(5000)
                if (player.isPlaying) integraciones?.alAvanzar(contexto)
            }
        }
        // Fundido entre canciones (solo si está activado): mezcla las dos canciones o, si no se puede, baja y sube el volumen.
        ambito.launch { while (true) delay(pasoFundido()) }
        // Cada 5 s mientras suena: suma el tiempo escuchado a la canción actual (una reproducción cuenta tras 10 s).
        ambito.launch {
            while (true) {
                delay(5000)
                if (!player.isPlaying) continue
                apuntarPosicion()
                adelantar()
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

    // ---------- Lo que viene, por adelantado ----------

    private var tareaAdelanto: Job? = null
    private var adelantando: String? = null
    /** Las que no se han podido bajar, y cuándo: no se insiste a cada momento. */
    private val sinAdelantar = HashMap<String, Long>()

    /**
     * Baja entera la de YouTube que suena y luego la siguiente, para que un corte de red no las pare. Lo que ya se tiene o ha
     * pedido el reproductor no se vuelve a pedir. Si se pasa a otra cosa, se deja.
     */
    private fun adelantar() {
        val quedan = listOf(player.currentMediaItemIndex, player.nextMediaItemIndex).mapNotNull { cola.getOrNull(it)?.uri?.let(UriEnLinea::videoId) }
        if (adelantando != null && adelantando !in quedan) { tareaAdelanto?.cancel(); adelantando = null }
        if (tareaAdelanto?.isActive == true || FuentesEnLinea.adelantar?.invoke() != true || FuentesEnLinea.politica?.disponible() == false) return
        if (player.currentPosition < dev.arranque.musica.domain.ReglasCache.ESPERA_MS) return
        val ahora = SystemClock.elapsedRealtime()
        val id = quedan.firstOrNull { CacheAudio.entera(it) == null && ahora - (sinAdelantar[it] ?: -REINTENTO_ADELANTO_MS) >= REINTENTO_ADELANTO_MS } ?: return
        adelantando = id
        tareaAdelanto = ambito.launch {
            val bien = try { bajarEntera(contexto, id) } catch (_: java.io.IOException) { false }
            if (!bien) sinAdelantar[id] = SystemClock.elapsedRealtime()
            adelantando = null
        }
    }

    // ---------- La cola, al cerrarse la app ----------

    /** Guarda la cola un momento después de cambiar (al ordenarla cambia cientos de veces seguidas). */
    private fun guardarCola() {
        if (!colaMirada.isCompleted) return
        tareaCola?.cancel()
        tareaCola = ambito.launch {
            delay(400)
            val copia = if (cola.isEmpty()) null else ColaEnDisco(cola, mezclaAutomatica, colaTocada, HashMap(deYouTube), _colaAnterior.value, deYouTubeAnterior)
            kotlinx.coroutines.withContext(Dispatchers.IO) {
                if (copia == null) { archivoCola.delete(); return@withContext }
                val salida = try { archivoCola.startWrite() } catch (_: java.io.IOException) { return@withContext }
                try { salida.write(copia.escribir().toByteArray()); archivoCola.finishWrite(salida) } catch (_: java.io.IOException) { archivoCola.failWrite(salida) }
            }
        }
    }

    /** Apunta por qué canción y por dónde va, si ha cambiado. */
    private fun apuntarPosicion() {
        val i = player.currentMediaItemIndex
        val id = cola.getOrNull(i)?.id ?: return
        val pos = player.currentPosition.coerceAtLeast(0)
        apuntado?.let { (deId, deI, dePos) -> if (deId == id && deI == i && kotlin.math.abs(dePos - pos) < 1000) return }
        apuntado = Triple(id, i, pos)
        prefs.edit().putString("cola_id", id).putInt("cola_i", i).putLong("cola_pos", pos).apply()
    }

    /** Al arrancar: la cola que había, en su canción y su punto, parada y sin cargar nada. */
    private suspend fun ponerColaGuardada() {
        val g = kotlinx.coroutines.withContext(Dispatchers.IO) {
            try { ColaEnDisco.leer(archivoCola.readFully().decodeToString()) } catch (_: java.io.IOException) { null }
        }
        // Mientras se leía pudo pedirse otra cosa: manda lo que suena (y es lo que hay que guardar).
        val yaSuena = cola.isNotEmpty()
        if (g != null && !yaSuena) {
            val id = prefs.getString("cola_id", null)
            val apuntada = prefs.getInt("cola_i", 0)
            val i = if (g.canciones.getOrNull(apuntada)?.id == id) apuntada else g.canciones.indexOfFirst { it.id == id }
            sinEstrenar = true
            deYouTube.putAll(g.copias)
            cola = g.canciones
            colaTocada = g.tocada
            _colaAnterior.value = g.anterior
            deYouTubeAnterior = g.copiasAnterior
            player.setMediaItems(cola.map(::item), i.coerceAtLeast(0), if (i >= 0) prefs.getLong("cola_pos", 0L) else 0L)
            fijarMezclaAutomatica(g.mezcla)
            publicar()
        }
        colaMirada.complete(Unit)
        if (yaSuena) guardarCola()
    }

    /** Hace algo cuando la cola guardada ya está puesta (al momento, si la app llevaba un rato abierta). Hilo principal. */
    fun conLaCola(hacer: () -> Unit) { ambito.launch { colaMirada.await(); hacer() } }

    /** Antes de sonar, si estaba parado y sin cargar (recién puesta la cola guardada, o tras un fallo) o aún sin servicio. */
    private fun despertar() {
        val parado = player.playbackState == Player.STATE_IDLE
        if (parado) player.prepare()
        if (parado || sinServicio) asegurarServicio()
    }

    private var firmaWidget = ""

    /** Lo enganchado solo se avisa si cambia algo que se ve (canción, play/pausa), no con cada avance de posición. */
    private fun avisarWidgets() {
        val a = cola.getOrNull(player.currentMediaItemIndex)
        val firma = "${a?.id}|${a?.titulo}|${a?.artista}|${a?.album}|${player.isPlaying}|${cola.isEmpty()}|${player.shuffleModeEnabled}|${player.repeatMode}"
        if (firma == firmaWidget) return
        firmaWidget = firma
        integraciones?.alCambiarVisible(contexto, a)
    }

    private fun publicar() {
        if (player.isPlaying) saltosSeguidos = 0
        // Sin cargar aún no se sabe lo que dura: lo que diga su ficha.
        val dur = player.duration.takeIf { it != C.TIME_UNSET }
            ?: if (sinEstrenar) cola.getOrNull(player.currentMediaItemIndex)?.duracionMs ?: 0L else 0L
        if (player.playbackState != Player.STATE_IDLE || sinEstrenar) apuntarPosicion()
        _estado.update {
            it.copy(
                cola = cola,
                indice = if (cola.isEmpty()) -1 else player.currentMediaItemIndex,
                siguiente = if (cola.isEmpty()) -1 else player.nextMediaItemIndex,
                reproduciendo = player.isPlaying,
                error = if (player.isPlaying) null else it.error,
                infoAudio = infoAudioActual(),
                salidaId = salidaFijada,
                velocidad = player.playbackParameters.speed,
                puntoA = puntoA, puntoB = puntoB, normalizacionDb = normalizacionDb,
                temporizadorFinPista = finPista,
                temporizadorCanciones = if (finPista && cancionesTemporizador == 0 && porCanciones) 1 else cancionesTemporizador,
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
    /** Se rellena desde el contenedor; dice dónde deja de sonar cada canción (para quitar el silencio final). */
    var analisis: dev.arranque.musica.domain.AnalisisRepositorio? = null
    /** Se rellena desde el contenedor; las transiciones elegidas entre dos canciones concretas. */
    var transiciones: dev.arranque.musica.domain.TransicionesRepositorio? = null
    /** Se rellena desde el contenedor; la letra de una canción (la guardada o, si se buscan solas, la que encuentre). */
    var letras: (suspend (Cancion) -> dev.arranque.musica.domain.Letra?)? = null
    private var idRegistrado: String? = null
    private var msPendientes = 0L
    private var contada = false

    /** «FLAC · 44,1 kHz · 1011 kbps» a partir del formato que decodifica el motor. */
    private fun infoAudioActual(): String? {
        val actual = cola.getOrNull(player.currentMediaItemIndex) ?: return null
        val f = player.audioFormat ?: return actual.etiquetaFormato
        val partes = ArrayList<String>()
        partes += actual.etiquetaFormato
        when (f.pcmEncoding) { C.ENCODING_PCM_24BIT -> partes += "24 bits"; C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> partes += "32 bits" }
        if (f.sampleRate > 0) partes += String.format(java.util.Locale("es"), "%.1f kHz", f.sampleRate / 1000f).replace(",0 ", " ")
        if (f.bitrate > 0) partes += "${f.bitrate / 1000} kbps"
        if (bitPerfectActivo) partes += "BIT-PERFECT"
        return partes.joinToString(" · ")
    }

    // ---------- Ecualizador por salida ----------

    /** Sigue qué salida de audio está activa (altavoz, cable, Bluetooth, USB) para el ecualizador por salida. */
    private fun vigilarSalida() {
        val audio = contexto.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
        audio.registerAudioDeviceCallback(object : android.media.AudioDeviceCallback() {
            override fun onAudioDevicesAdded(nuevos: Array<out android.media.AudioDeviceInfo>?) = revisarSalida()
            override fun onAudioDevicesRemoved(quitados: Array<out android.media.AudioDeviceInfo>?) = revisarSalida()
        }, android.os.Handler(android.os.Looper.getMainLooper()))
        revisarSalida()
    }

    /** Salida por la que sale el sonido: la fijada a mano o, si no, la que Android elige (USB, Bluetooth, cable, altavoz). */
    private fun salidaActiva(): TipoSalida {
        val audio = contexto.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
        val salidas = dispositivoFijado?.let { listOf(it) } ?: audio.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS).toList()
        val tipos = salidas.map { it.type }.toSet()
        fun hay(vararg t: Int) = t.any { it in tipos }
        return when {
            hay(android.media.AudioDeviceInfo.TYPE_USB_DEVICE, android.media.AudioDeviceInfo.TYPE_USB_HEADSET, android.media.AudioDeviceInfo.TYPE_USB_ACCESSORY) -> TipoSalida.USB
            hay(android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, android.media.AudioDeviceInfo.TYPE_BLE_HEADSET, android.media.AudioDeviceInfo.TYPE_BLE_SPEAKER, android.media.AudioDeviceInfo.TYPE_HEARING_AID) -> TipoSalida.BLUETOOTH
            hay(android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES, android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET, android.media.AudioDeviceInfo.TYPE_LINE_ANALOG) -> TipoSalida.CABLE
            else -> TipoSalida.ALTAVOZ
        }
    }

    private fun revisarSalida() {
        val nueva = salidaActiva()
        if (nueva != _audio.value.salidaActual) actualizarAudio { it.cambiarSalida(nueva) }
    }

    override fun fijarSalida(id: Int?) {
        val audio = contexto.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
        val dispositivo = id?.let { i -> audio.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.id == i } }
        salidaFijada = dispositivo?.id
        dispositivoFijado = dispositivo
        player.setPreferredAudioDevice(dispositivo)
        saliente?.setPreferredAudioDevice(dispositivo)
        aplicarBitPerfect()
        revisarSalida()
        publicar()
    }

    // ---------- Ignis Tube: «Solo con Wi-Fi» ----------

    private fun esYouTube(item: MediaItem?): Boolean =
        item?.localConfiguration?.uri?.toString()?.startsWith(UriEnLinea.ESQUEMA) == true

    /** Es de YouTube Music y no está guardada entera: sin conexión no suena. */
    private fun necesitaRed(item: MediaItem?): Boolean =
        esYouTube(item) && UriEnLinea.videoId(item?.localConfiguration?.uri.toString())?.let(CacheAudio::tiene) != true

    /** La red dejó de permitir YouTube Music: si la canción ya sonaba, se pausa donde está; si no, se salta. */
    private fun alFallarRed() {
        cortarMezcla()
        if (ReglasRed.alFallar(player.currentPosition) == AlFallarRed.PAUSAR) {
            val titulo = player.currentMediaItem?.mediaMetadata?.title ?: "la canción"
            detenerSinRed()
            _avisosRed.tryEmit("${motivoRed()}: se ha pausado «$titulo». Se puede seguir al volver la conexión")
        } else saltarSinRed()
    }

    /** Pasa a la siguiente canción de la cola que se puede oír sin YouTube Music; si no queda ninguna, se para. */
    private fun saltarSinRed() {
        val desde = player.currentMediaItemIndex
        if (desde == C.INDEX_UNSET || !necesitaRed(player.currentMediaItem)) return
        val titulo = player.currentMediaItem?.mediaMetadata?.title ?: "la canción"
        val permitida = FuentesEnLinea.politica?.disponible() != false
        val t = player.currentTimeline
        val repetir = if (player.repeatMode == Player.REPEAT_MODE_ALL) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
        val siguiente = ReglasRed.siguientePosible(
            desde,
            { i -> t.getNextWindowIndex(i, repetir, player.shuffleModeEnabled).takeIf { it != C.INDEX_UNSET } },
        ) { i -> permitida || !necesitaRed(player.getMediaItemAt(i)) }
        if (siguiente == null) {
            detenerSinRed()
            _avisosRed.tryEmit("${motivoRed()}: «$titulo» es de YouTube Music y no quedan canciones de tu biblioteca en la cola")
            return
        }
        player.seekTo(siguiente, 0)
        player.prepare()
        player.play()
        _avisosRed.tryEmit("${motivoRed()}: se ha saltado «$titulo», de YouTube Music")
    }

    /** Semilla de la última radio pedida: una vez por semilla, aunque se vuelva a la última canción. */
    private var radioPara: String? = null

    /** Si suena la última canción (sin repetir), añade al final la radio de la última de YouTube de la cola. */
    private fun quizaRadio() {
        val pedir = FuentesEnLinea.radio ?: return
        if (!RadioAutomatica.toca(true, player.hasNextMediaItem(), player.repeatMode != Player.REPEAT_MODE_OFF)) return
        val semilla = RadioAutomatica.semilla(cola.map { deYouTube[it.id] ?: it }, player.currentMediaItemIndex) ?: return
        if (radioPara == semilla.id) return
        radioPara = semilla.id
        ambito.launch {
            val propuestas = try {
                kotlinx.coroutines.withContext(Dispatchers.IO) { pedir(semilla) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                radioPara = null   // falló (sin red, por ejemplo): se puede volver a pedir
                emptyList()
            }
            // Mientras se pedía pudo cambiar la cola: solo se añade si sigue siendo la última.
            if (player.hasNextMediaItem()) return@launch
            // Con tu copia antes de mirar las repetidas: así cuenta también la que ya está en la cola.
            val nuevas = RadioAutomatica.nuevas(cola, propuestas.map(::conCopia))
            if (nuevas.isEmpty()) return@launch
            cola = cola + nuevas
            player.addMediaItems(nuevas.map(::item))
            ajustarDespertar()
            publicar()
        }
    }

    /**
     * Con canciones de YouTube en la cola, el reproductor mantiene despierto también el Wi-Fi: con la pantalla apagada se
     * dormía y la siguiente canción no llegaba a cargarse. Con solo música local, solo la CPU (gasta menos).
     */
    private fun ajustarDespertar() {
        val red = cola.any { UriEnLinea.origen(it.uri) == dev.arranque.musica.domain.Origen.YOUTUBE }
        if (red == despertarRed) return
        despertarRed = red
        player.setWakeMode(if (red) C.WAKE_MODE_NETWORK else C.WAKE_MODE_LOCAL)
    }
    private var despertarRed = false

    private fun motivoRed(): String = FuentesEnLinea.politica?.motivo ?: "Sin conexión"

    /** En pausa y sin el error: al pulsar «play» se vuelve a preparar y sigue donde estaba. */
    private fun detenerSinRed() {
        player.playWhenReady = false
        player.stop()
        _estado.update { it.copy(error = null) }
        publicar()
    }

    private fun item(c: Cancion) =MediaItem.Builder()
        .setMediaId(c.id)
        .setUri(Uri.parse(c.uri))
        // Ignis Tube: las de YouTube no traen la portada dentro del audio; va su miniatura.
        .setMediaMetadata(MediaMetadata.Builder().setTitle(c.titulo).setArtist(c.artista).setAlbumTitle(c.albumConocido).setArtworkUri(portadaEnLinea(c)).build())
        .build()

    /** El servicio de medios (de cada app) mantiene el audio vivo con la pantalla apagada y muestra la notificación. */
    private fun asegurarServicio() {
        sinServicio = false
        integraciones?.alNecesitarServicio(contexto)
    }
    /** Aún no se ha pedido el servicio. Solo se pide al ir a sonar: en pausa, Android cierra la app por arrancarlo para nada. */
    private var sinServicio = true

    // ---------- Reproductor ----------

    /** Las de YouTube Music en cuyo lugar suena tu copia, por el id de la copia: siguen dando radio, y suenan si tu archivo falla. */
    private val deYouTube = HashMap<String, Cancion>()

    private fun conCopia(c: Cancion): Cancion =
        FuentesEnLinea.preferirLocal(c).also { if (it.id != c.id) deYouTube[it.id] = c }

    /** Tu copia no se puede abrir (se borró, está dañada…): suena la de YouTube Music que se había pedido. False si no la hay. */
    private fun volverAYouTube(): Boolean {
        val i = player.currentMediaItemIndex
        val copia = cola.getOrNull(i) ?: return false
        val yt = deYouTube.remove(copia.id) ?: return false
        FuentesEnLinea.fallidas += copia.id
        if (FuentesEnLinea.politica?.permitida() == false) return false
        cola = cola.toMutableList().also { it[i] = yt }
        player.replaceMediaItem(i, item(yt))
        if (player.currentMediaItemIndex != i) player.seekTo(i, 0)
        ajustarDespertar()
        _estado.update { it.copy(error = null) }
        player.prepare()
        player.play()
        publicar()
        return true
    }

    override fun enLineaDe(cancionId: String): Cancion? = deYouTube[cancionId]

    override fun cambiarVersion(enLineaId: String) {
        for (i in cola.indices) {
            val antes = cola[i]
            val yt = if (antes.id == enLineaId) antes else deYouTube[antes.id]?.takeIf { it.id == enLineaId } ?: continue
            val suena = FuentesEnLinea.preferirLocal(yt)
            if (suena.id == antes.id) continue
            val esLaActual = i == player.currentMediaItemIndex
            val pos = if (esLaActual) player.currentPosition else 0L
            if (esLaActual) cortarMezcla()
            cola = cola.toMutableList().also { it[i] = suena }
            if (cola.none { it.id == antes.id }) deYouTube.remove(antes.id)
            if (suena.id != yt.id) deYouTube[suena.id] = yt
            player.replaceMediaItem(i, item(suena))
            // Una versión más corta puede no llegar a ese punto: entonces, desde el principio.
            if (esLaActual) player.seekTo(i, if (suena.duracionMs in 1..pos) 0 else pos)
        }
        ajustarDespertar()
        publicar()
    }

    private val _colaAnterior = MutableStateFlow<ColaAnterior?>(null)
    override val colaAnterior: StateFlow<ColaAnterior?> = _colaAnterior
    /** Las de YouTube cuyas copias estaban en la cola anterior. */
    private var deYouTubeAnterior: Map<String, Cancion> = emptyMap()
    /** Se añadió, quitó o movió algo en la cola que suena desde que se puso. */
    private var colaTocada = false

    /** La cola tal como está, para volver a ella. */
    private fun retrato() = ColaAnterior(cola, player.currentMediaItemIndex, player.currentPosition.coerceAtLeast(0), mezclaAutomatica, colaTocada)

    private fun recordarCola(nueva: List<Cancion>) {
        if (!ColaAnterior.merece(cola, nueva)) return
        _colaAnterior.value = retrato()
        deYouTubeAnterior = HashMap(deYouTube)
    }

    override fun olvidarColaAnterior() { _colaAnterior.value = null; deYouTubeAnterior = emptyMap(); guardarCola() }

    override fun recuperarCola() {
        val vuelve = _colaAnterior.value ?: return
        val copias = deYouTubeAnterior
        olvidarColaAnterior()
        recordarCola(vuelve.canciones)
        cortarMezcla()
        val i = player.currentMediaItemIndex
        val sigue = cola.getOrNull(i)?.id == vuelve.canciones[vuelve.indice].id && player.playbackState != Player.STATE_ENDED
        cola = vuelve.canciones
        colaTocada = vuelve.tocada
        deYouTube.clear(); deYouTube.putAll(copias)
        if (sigue) {
            // La misma canción (se limpió la cola, por ejemplo): se cambia lo de alrededor y ella no se corta.
            if (i + 1 < player.mediaItemCount) player.removeMediaItems(i + 1, player.mediaItemCount)
            if (i > 0) player.removeMediaItems(0, i)
            player.addMediaItems(cola.drop(vuelve.indice + 1).map(::item))
            player.addMediaItems(0, cola.take(vuelve.indice).map(::item))
        } else {
            player.setMediaItems(cola.map(::item), vuelve.indice, vuelve.posicionMs)
            player.prepare()
        }
        fijarMezclaAutomatica(vuelve.mezcla)
        ajustarDespertar()
        if (player.playWhenReady) asegurarServicio()
        _estado.update { it.copy(error = null) }
        publicar()
    }

    override fun reproducir(canciones: List<Cancion>, indice: Int) {
        val antes = retrato()
        val copiasDeAntes = HashMap(deYouTube)
        sinEstrenar = false
        cortarMezcla()
        fijarMezclaAutomatica(false)
        // De las que ya tienes en la biblioteca suena tu archivo, vengan de donde vengan.
        deYouTube.clear()
        val (lista, desde) = VersionesLocales.cambiar(canciones.take(5000), indice, ::conCopia)
        if (ColaAnterior.merece(cola, lista)) { _colaAnterior.value = antes; deYouTubeAnterior = copiasDeAntes }
        cola = lista
        colaTocada = false
        player.setMediaItems(cola.map(::item), desde.coerceIn(0, cola.lastIndex.coerceAtLeast(0)), 0)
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
            // Otra dirección (la del móvil, en la tele, cambia con la red): también, salvo en la que ya está cargada.
            val otraUri = n != null && n.uri != c.uri && (i != player.currentMediaItemIndex || player.playbackState == Player.STATE_IDLE)
            if (n != null && (otraUri || n.titulo != c.titulo || n.artista != c.artista || n.album != c.album)) {
                cambio = true
                try { player.replaceMediaItem(i, item(n)) } catch (_: Exception) {}
                n
            } else c
        }
        if (cambio) { cola = actualizada; publicar() }
    }

    override fun anadirALaCola(cancion: Cancion, tras: Boolean) {
        if (cola.isEmpty()) { reproducir(listOf(cancion), 0); return }
        val suena = conCopia(cancion)
        val pos = if (tras) (player.currentMediaItemIndex + 1).coerceAtMost(cola.size) else cola.size
        cola = cola.toMutableList().apply { add(pos, suena) }
        colaTocada = true
        player.addMediaItem(pos, item(suena))
        ajustarDespertar()
        publicar()
    }

    override fun quitarDeCola(indice: Int) {
        if (indice !in cola.indices) return
        cola = cola.toMutableList().apply { removeAt(indice) }
        colaTocada = true
        player.removeMediaItem(indice)
        publicar()
    }

    override fun insertarEnCola(posicion: Int, cancion: Cancion) {
        val pos = posicion.coerceIn(0, cola.size)
        val suena = conCopia(cancion)
        cola = cola.toMutableList().apply { add(pos, suena) }
        player.addMediaItem(pos, item(suena))
        ajustarDespertar()
        publicar()
    }

    override fun moverEnCola(desde: Int, hasta: Int) {
        if (desde !in cola.indices || hasta !in cola.indices || desde == hasta) return
        cola = cola.toMutableList().apply { add(hasta, removeAt(desde)) }
        colaTocada = true
        player.moveMediaItem(desde, hasta)
        publicar()
    }

    override fun limpiarCola() {
        val actual = player.currentMediaItemIndex
        if (actual !in cola.indices) return
        recordarCola(listOf(cola[actual]))
        cola = listOf(cola[actual])
        colaTocada = false
        if (actual + 1 < player.mediaItemCount) player.removeMediaItems(actual + 1, player.mediaItemCount)
        if (actual > 0) player.removeMediaItems(0, actual)
        publicar()
    }

    // ---------- Ignis Tube TV: respaldo de YouTube Music y salto automático ----------

    /** Canciones a las que ya se buscó respaldo (no se repite, aunque vuelvan a la cola). */
    private val conRespaldo = HashSet<String>()
    private var tareaRespaldo: Job? = null
    private var buscandoPara: String? = null
    /** Saltos automáticos seguidos sin que nada llegue a sonar: pasado el límite, se para con el aviso. */
    private var saltosSeguidos = 0

    private fun quizaRespaldoDirecto() {
        val c = cola.getOrNull(player.currentMediaItemIndex) ?: return
        if (FuentesEnLinea.respaldo != null && FuentesEnLinea.inalcanzable?.invoke(c) == true) probarRespaldo()
    }

    /**
     * La canción actual no se puede oír: se busca la misma en YouTube Music y se pone en su sitio. Si no se encuentra, ya
     * era de YouTube o ya se intentó, se salta sola ([saltarSolo]).
     */
    private fun probarRespaldo() {
        val i = player.currentMediaItemIndex
        val c = cola.getOrNull(i) ?: return
        // Ya se está buscando la suya (el fallo de la conexión llega mientras tanto): se espera a la búsqueda.
        if (tareaRespaldo?.isActive == true && buscandoPara == c.id) return
        val buscar = FuentesEnLinea.respaldo
        if (buscar == null || UriEnLinea.origen(c.uri) == dev.arranque.musica.domain.Origen.YOUTUBE || !conRespaldo.add(c.id)) { saltarSolo(c); return }
        FuentesEnLinea.fallidas += c.id
        _estado.update { it.copy(error = null) }
        tareaRespaldo?.cancel()
        buscandoPara = c.id
        tareaRespaldo = ambito.launch {
            val yt = try {
                kotlinx.coroutines.withContext(Dispatchers.IO) { buscar(c) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            // Mientras se buscaba pudo cambiar la cola o la canción: entonces no se toca nada.
            if (player.currentMediaItemIndex != i || cola.getOrNull(i)?.id != c.id) return@launch
            if (yt == null) { saltarSolo(c); return@launch }
            cola = cola.toMutableList().also { it[i] = yt }
            player.replaceMediaItem(i, item(yt))
            if (player.currentMediaItemIndex != i) player.seekTo(i, 0)
            ajustarDespertar()
            player.prepare()
            player.play()
            publicar()
            _avisosRed.tryEmit("«${c.titulo}» no llega del móvil: suena desde YouTube Music")
        }
    }

    /** Se salta la canción que no suena. Tras varias seguidas (sin red ni móvil, por ejemplo), se para con el aviso. */
    private fun saltarSolo(c: Cancion) {
        if (saltosSeguidos >= MAX_SALTOS_SEGUIDOS || !player.hasNextMediaItem()) {
            saltosSeguidos = 0
            _estado.update { it.copy(error = "No se pudo reproducir «${c.titulo}»") }
            return
        }
        saltosSeguidos++
        _avisosRed.tryEmit("«${c.titulo}» no se puede reproducir: se salta")
        saltarError()
    }

    override fun saltarError() {
        cortarMezcla()
        _estado.update { it.copy(error = null) }
        if (player.hasNextMediaItem()) { player.seekToNextMediaItem(); player.prepare(); player.play() }
        else { player.stop() }
    }

    override fun saltarA(indice: Int) {
        if (indice !in cola.indices) return
        player.seekTo(indice, 0)
        despertar()
        player.play()
    }

    override fun alternar() { if (player.isPlaying) player.pause() else { despertar(); player.play() } }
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

    /** Canciones que faltan con el temporizador por canciones, contando la que suena; 0 = apagado. */
    private var cancionesTemporizador = 0
    /** El «fin de la pista» actual lo puso el temporizador por canciones (para enseñarlo como «la última»). */
    private var porCanciones = false

    override fun temporizadorCanciones(canciones: Int) {
        temporizador(0)
        when {
            canciones <= 0 -> return
            // Con una sola, es «al acabar esta canción».
            canciones == 1 -> { temporizador(-1); porCanciones = true; publicar() }
            else -> { cancionesTemporizador = canciones; publicar() }
        }
    }

    /** Cada cambio a otra canción (sola, al saltar o por la mezcla) descuenta una; con la última se para al acabarla. */
    private fun contarCancionTemporizador(motivo: Int) {
        if (cancionesTemporizador <= 0 || motivo == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) return
        cancionesTemporizador--
        if (cancionesTemporizador <= 1) {
            cancionesTemporizador = 0
            finPista = true
            porCanciones = true
            player.pauseAtEndOfMediaItems = true
        }
        publicar()
    }

    override fun temporizador(minutos: Int) {
        tareaTemporizador?.cancel()
        cancionesTemporizador = 0
        porCanciones = false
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

    // ---------- Fundido entre canciones ----------

    /** Un paso del fundido: ajusta los volúmenes, arranca o termina la mezcla y devuelve cuánto esperar al siguiente (ms). */
    private fun pasoFundido(): Long {
        if (fase == Fase.RELEVO) return 10
        if (fase == Fase.MEZCLA) return avanzarMezcla()
        // La transición elegida para esta pareja manda; si no hay, la de Ajustes.
        val tr = transicionConSiguiente()
        // Un corte con puntos elegidos se hace como una mezcla cortísima: así salta justo en el punto y entra donde toca.
        val n = when {
            tr == null -> _audio.value.fundidoSeg * 1000L
            tr.estilo == EstiloTransicion.CORTE && tr.conPuntos -> CORTE_CON_PUNTOS_MS
            else -> tr.solapeMs
        }
        if (tr?.estilo == EstiloTransicion.CORTE) sinEntradaPara = idSiguientePar
        val durReal = player.duration
        if (!player.isPlaying || durReal == C.TIME_UNSET) {
            if (factorFundido != 1f) { factorFundido = 1f; aplicarVolumen() }
            return if (!player.isPlaying) 500 else 100
        }
        // Con «quitar el silencio del final», la canción acaba donde deja de sonar.
        val dur = finEfectivo(durReal)
        val pos = posicion(player, procesador)
        if (dur < durReal && pos >= dur) { saltarSilencioFinal(durReal); return 100 }
        planMezcla = "${if (tr != null) "elegida o automática" else "de Ajustes"} de ${n / 1000f} s, canción de ${dur / 1000} s"
        if (n <= 0 || dur <= 2 * n) {
            if (fase != Fase.NADA) descartarSaliente()
            if (factorFundido != 1f) { factorFundido = 1f; aplicarVolumen() }
            return if (dur < durReal && dur - pos < 1500) 20 else if (n <= 0) 300 else 100
        }
        // Con un punto de salida elegido en el editor de mezcla, la mezcla empieza ahí (nunca tan tarde que quede a medias).
        val inicio = if (tr != null && tr.conPuntos) minOf(tr.inicioEn(dur), dur - n) else dur - n
        planMezcla += ", desde ${inicio / 1000f} s, en ${pos / 1000f} s: $fase, ${if (puedeMezclar()) "retraso ${retrasoMs ?: "?"} ms" else "no se puede"}${falloSaliente?.let { ", $it" }.orEmpty()}"
        if (puedeMezclar()) {
            // Cambió el punto de la mezcla (otra transición elegida, el silencio del final…): lo preparado vale igual, salvo que
            // ahora falte mucho.
            if (fase != Fase.NADA && inicio != inicioMezclaMs) { if (inicio - pos > PREPARAR_MS) descartarSaliente() else inicioMezclaMs = inicio }
            if (fase == Fase.NADA && pos in (inicio - PREPARAR_MS) until inicio - 200) prepararSaliente(inicio, minOf(maxOf(inicio - ALINEAR_MS, pos + 500), dur - 1_000))
            if (fase == Fase.PREPARADA && saliente?.playbackState == Player.STATE_READY && pos >= salidaMs - tardaArranque) alinear()
            // Lo normal es que ya vaya a la par. Si no ha dado tiempo (se saltó cerca del final), se espera un poco; y si ni así, se
            // mezcla con lo que haya: mejor que quedarse sin transición.
            val aLaPar = retrasoMs.let { it != null && kotlin.math.abs(it) <= AlineacionRelevo.TOLERANCIA_MS }
            if (fase == Fase.ALINEANDO && saliente?.isPlaying == true && pos >= inicio && (aLaPar || pos >= inicio + ESPERA_MS || dur - pos < 1_500)) {
                val siguiente = cola.getOrNull(player.nextMediaItemIndex)
                // El tempo se iguala en las transiciones elegidas o automáticas (que empiezan en un compás), no en el
                // fundido simple de Ajustes, donde los golpes no están cuadrados y no serviría de nada.
                val factor = if (tr != null && tr.estilo != EstiloTransicion.CORTE && n >= 2000) factorTempoPar else null
                // Empezando tarde, las curvas van desde aquí hasta donde iban a acabar.
                val tarde = (pos - inicio).coerceAtLeast(0L)
                inicioMezclaMs = pos
                _detalleMezcla.value = "mezclada · $planMezcla, tarda $tardaArranque y $tardaSalto ms"
                relevar((n - tarde).coerceIn(minOf(n, 1_000L), n), tr?.curvasEfectivas() ?: EstiloTransicion.FUNDIDO.curvas(), tr?.entradaEn(siguiente?.duracionMs ?: 0L) ?: 0L, factor)
                return 10
            }
            if (fase != Fase.NADA && dur - pos < 1_000) {
                // La canción no se pudo cargar otra vez a tiempo: se queda con el fundido simple.
                sinMezclaPara = player.currentMediaItem?.mediaId
                descartarSaliente()
            }
        } else if (fase != Fase.NADA) descartarSaliente()
        // Fundido simple: entrada al empezar (salvo si la canción ya entró mezclada) y salida al acabar si no hubo mezcla.
        var f = 1f
        val actualId = player.currentMediaItem?.mediaId
        if (pos < n && actualId != llegoPorMezcla && actualId != sinEntradaPara) f = CurvaFundido.entrada(pos / n.toFloat())
        if (dur - pos < n && fase == Fase.NADA && (player.hasNextMediaItem() || player.repeatMode == Player.REPEAT_MODE_ALL)) f = minOf(f, CurvaFundido.salida(1f - (dur - pos) / n.toFloat()))
        if (f != factorFundido) { factorFundido = f; aplicarVolumen() }
        // Cerca del punto de mezcla se mira más a menudo para arrancarla en el momento justo.
        return if (pos >= inicio - 1000 && pos < inicio + 300 || fase == Fase.ALINEANDO && pos >= inicio) 10 else if (fase == Fase.PREPARADA) 20 else 100
    }

    /** Transición elegida de la canción actual a la siguiente (null = la de Ajustes). Si aún no se ha leído, se pide. */
    private fun transicionConSiguiente(): Transicion? {
        val repo = transiciones ?: return null
        val de = player.currentMediaItem?.mediaId ?: return null
        val i = player.nextMediaItemIndex
        if (i == C.INDEX_UNSET) return null
        val a = player.getMediaItemAt(i).mediaId
        val fundido = _audio.value.fundidoSeg
        val clave = "$de|$a|$fundido"
        if (clave == parTransicion) return transicionPar
        if (clave != parPedido) {
            parPedido = clave
            ambito.launch {
                val elegida = try { repo.entre(de, a) } catch (_: Exception) { null }
                val auto = if (elegida == null) try { automatica(de, a, null, null) } catch (_: Exception) { null } else null
                val t = elegida ?: auto
                val f = if (_audio.value.igualarTempo) try {
                    dev.arranque.musica.domain.IgualarTempo.factor(analisis?.guardado(de)?.bpm, analisis?.guardado(a)?.bpm)
                } catch (_: Exception) { null } else null
                if (parPedido == clave) { parTransicion = clave; transicionPar = t; idSiguientePar = a; factorTempoPar = f }
                // La elegida a mano se respeta; las demás se colocan para que no canten las dos a la vez. Las letras pueden
                // tardar (se buscan en línea): mientras, vale la de antes.
                if (elegida != null || auto == null && fundido <= 0) return@launch
                val sinPisar = try { sinPisarVoces(de, a, fundido, auto != null) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
                // Con la mezcla ya preparada en su sitio no se cambia.
                if (sinPisar != null && parPedido == clave && parTransicion == clave && fase == Fase.NADA) {
                    transicionPar = sinPisar
                    if (auto == null) factorTempoPar = null   // en el fundido simple los golpes no van cuadrados
                }
            }
        }
        return null
    }

    override fun recargarTransiciones() { parTransicion = null; parPedido = null }

    /** En una cola mezclada, la transición automática por tempo y tonalidad donde no se eligió otra. */
    private var mezclaAutomatica = false

    override fun fijarMezclaAutomatica(activa: Boolean) {
        if (activa == mezclaAutomatica) return
        mezclaAutomatica = activa
        guardarCola()
        recargarTransiciones()
    }

    /** La automática para la pareja, con lo ya analizado (no se decodifica nada aquí); null fuera de una mezcla. */
    private suspend fun automatica(deId: String, aId: String, vozDe: Voces?, vozA: Voces?): Transicion? {
        if (!mezclaAutomatica) return null
        val repo = analisis ?: return null
        val duracion = cola.firstOrNull { it.id == deId }?.duracionMs ?: 0L
        return dev.arranque.musica.domain.TransicionAutomatica.elegir(repo.guardado(deId), repo.guardado(aId), duracion, _audio.value.igualarTempo, vozDe, vozA)?.transicion
    }

    /**
     * La automática o el fundido de Ajustes (`fundidoSeg`), colocados según las letras para que no se pisen las voces. null si
     * no se sabe cuándo canta alguna de las dos o si ya estaba bien.
     */
    private suspend fun sinPisarVoces(deId: String, aId: String, fundidoSeg: Int, automatica: Boolean): Transicion? {
        val pedir = letras ?: return null
        val de = cola.firstOrNull { it.id == deId } ?: return null
        val a = cola.firstOrNull { it.id == aId } ?: return null
        // Primero la siguiente: la de la que suena la busca también la pantalla.
        val vozA = Voces.de(pedir(a), a.duracionMs) ?: return null
        val vozDe = Voces.de(pedir(de), de.duracionMs) ?: return null
        if (automatica) return automatica(deId, aId, vozDe, vozA)
        val duracion = player.duration.takeIf { it > 0 && player.currentMediaItem?.mediaId == deId } ?: de.duracionMs
        val simple = Transicion(EstiloTransicion.FUNDIDO, fundidoSeg, duracionMs = fundidoSeg * 1000L)
        val r = MezclaSinPisar.ajustar(simple, vozDe, vozA, finEfectivo(duracion))
        return r.transicion.takeIf { r.cambio != MezclaSinPisar.Cambio.NINGUNO }
    }

    /** Final efectivo de la canción que suena: el real o, si se quita el silencio final y se sabe dónde acaba el sonido, ese. */
    private fun finEfectivo(dur: Long): Long {
        if (!_audio.value.quitarSilencioFinal) return dur
        val fin = finesSonido[player.currentMediaItem?.mediaId] ?: return dur
        // Solo si sobra al menos un segundo, y nunca antes de la mitad: una pista oculta tras un silencio largo se respeta.
        return if (fin > dur / 2 && dur - fin >= 1000) fin else dur
    }

    /** La canción ya no suena: se pasa a la siguiente como si hubiera acabado, respetando repetir y el temporizador. */
    private fun saltarSilencioFinal(durReal: Long) {
        when {
            player.pauseAtEndOfMediaItems -> return   // «fin de la pista» del temporizador espera al final de verdad
            player.repeatMode == Player.REPEAT_MODE_ONE -> player.seekTo(0)
            player.hasNextMediaItem() -> player.seekToNextMediaItem()
            else -> player.seekTo(durReal)   // última canción de la cola: se termina
        }
    }

    /** Pide en segundo plano, una sola vez, dónde deja de sonar la canción actual y la siguiente. */
    private fun pedirFinesDeSonido() {
        if (!_audio.value.quitarSilencioFinal) return
        val repo = analisis ?: return
        val siguiente = player.nextMediaItemIndex.takeIf { it != C.INDEX_UNSET }?.let { player.getMediaItemAt(it).mediaId }
        for (id in listOfNotNull(player.currentMediaItem?.mediaId, siguiente)) {
            if (id in finesPedidos) continue
            val cancion = cola.firstOrNull { it.id == id } ?: continue
            finesPedidos += id
            ambito.launch {
                val fin = try { repo.analizar(cancion).finSonidoMs } catch (_: Exception) { null }
                finesSonido[id] = fin ?: -1L
            }
        }
    }

    /** Se mezcla si hay siguiente canción y nada lo impide: repetir una, pausa al acabar la pista, bucle A-B o salida bit-perfect. */
    private fun puedeMezclar(): Boolean =
        player.hasNextMediaItem() && player.repeatMode != Player.REPEAT_MODE_ONE && !player.pauseAtEndOfMediaItems &&
            !bitPerfectActivo && puntoB < 0 && player.currentMediaItem?.mediaId != sinMezclaPara

    private fun crearSaliente(): ExoPlayer = saliente ?: ExoPlayer.Builder(contexto, FabricaConProcesador(contexto, procesadorSaliente).setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON))
        .setMediaSourceFactory(fabricaMedios(contexto))
        .setAudioAttributes(atributos, false)   // el foco de audio solo lo pide `player`: si no, se pausarían el uno al otro
        .build()
        .also { s ->
            s.addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    // Si la canción que se va no se puede abrir otra vez, esa transición se queda con el fundido simple.
                    falloSaliente = error.errorCodeName
                    if (fase == Fase.MEZCLA) terminarMezcla() else { sinMezclaPara = player.currentMediaItem?.mediaId; descartarSaliente() }
                }
            })
            s.setPreferredAudioDevice(dispositivoFijado)
            saliente = s
        }

    /** Carga en el saliente la canción que suena, parada en `desde`: un poco antes de `inicio`, donde empezará la mezcla. */
    private fun prepararSaliente(inicio: Long, desde: Long) {
        val actual = player.currentMediaItem ?: return
        val s = crearSaliente()
        s.playWhenReady = false
        s.volume = 0f
        s.playbackParameters = player.playbackParameters
        procesadorSaliente.fijarNormalizacion(normalizacionDb ?: 0f)
        // Se escucha ya: para comparar hace falta un rato de sonido de los dos.
        procesador.escucha.activa = true
        procesadorSaliente.escucha.activa = true
        s.setMediaItem(actual, desde)
        s.prepare()
        inicioMezclaMs = inicio
        salidaMs = desde
        falloSaliente = null
        retrasoMs = null
        fase = Fase.PREPARADA
    }

    /**
     * Pone el saliente a tocar en silencio y lo deja clavado con `player` antes de que haga falta. Un reproductor no suena en
     * cuanto se le pide (por Bluetooth tarda décimas) y en algunos archivos un salto no cae donde dice: si tomara el relevo así,
     * se oiría repetida la última palabra. Se compara lo que suena de verdad en cada uno y se corrige.
     */
    private fun alinear() {
        val s = saliente ?: return
        fase = Fase.ALINEANDO
        retrasoMs = null
        var ultimoAdelanto = s.currentPosition - posicion(player, procesador)
        var saltando = false
        var sinReconocer = 0
        s.play()
        tareaAlinear?.cancel()
        tareaAlinear = ambito.launch {
            while (fase == Fase.ALINEANDO) {
                // La salida tarda un poco en dar posiciones fiables.
                delay(ASENTAR_MS)
                // Si no se reconoce el sonido (un formato que no se sabe leer), desde la tercera valen las posiciones.
                val r = medirRetraso(s, fiarse = sinReconocer >= 2) ?: run { sinReconocer++; null } ?: continue
                if (fase != Fase.ALINEANDO) break
                val paso = AlineacionRelevo.paso(r, ultimoAdelanto)
                // Con el momento encima ya no da tiempo a afinar: solo se corrige lo que se oiría.
                val justo = posicion(player, procesador) > inicioMezclaMs - ASENTAR_MS
                if (paso == AlineacionRelevo.Listo || justo && kotlin.math.abs(r) <= AlineacionRelevo.TOLERANCIA_MS) { retrasoMs = r; continue }
                retrasoMs = null
                when (paso) {
                    is AlineacionRelevo.Saltar -> {
                        if (!saltando) tardaArranque = paso.adelantoMs.coerceIn(0L, AlineacionRelevo.MAX_ADELANTO_MS)
                        ultimoAdelanto = if (saltando) paso.adelantoMs else tardaSalto
                        saltando = true
                        tardaSalto = ultimoAdelanto.coerceIn(0L, AlineacionRelevo.MAX_ADELANTO_MS)
                        s.seekTo(posicion(player, procesador) + ultimoAdelanto)
                    }
                    is AlineacionRelevo.Ajustar -> {
                        val base = player.playbackParameters
                        s.playbackParameters = PlaybackParameters(base.speed * paso.velocidad, base.pitch)
                        delay((paso.duranteMs / base.speed).toLong())
                        if (fase == Fase.ALINEANDO) {
                            s.playbackParameters = base
                            retrasoMs = 0   // lo esperado; la próxima medida lo confirma
                        }
                    }
                    AlineacionRelevo.Listo -> Unit
                }
            }
        }
    }

    /**
     * Lo que el saliente va por detrás de `player` (ms): lo que dicen sus posiciones, corregido con lo que mienten según el
     * sonido de cada uno. Sin corregir si es silencio o si hay que `fiarse`; null si aún no se sabe.
     */
    private suspend fun medirRetraso(s: ExoPlayer, fiarse: Boolean): Long? {
        val medidas = ArrayList<Long>()
        repeat(5) {
            if (!s.isPlaying || !player.isPlaying) return null
            medidas += posicion(player, procesador) - posicion(s, procesadorSaliente)
            delay(20)
        }
        val porPosicion = medidas.sorted()[medidas.size / 2]
        val a = procesador.escucha.sonandoMs(player.playbackParameters.speed)
        val b = procesadorSaliente.escucha.sonandoMs(s.playbackParameters.speed)
        if (a == null || b == null) return porPosicion.takeIf { fiarse }
        return when (val m = kotlinx.coroutines.withContext(Dispatchers.Default) { EscuchaPcm.comparar(procesador.escucha, procesadorSaliente.escucha, a, b, porPosicion.toDouble()) }) {
            is EscuchaPcm.Companion.Retraso -> Math.round(m.ms)
            EscuchaPcm.Companion.Silencio -> porPosicion
            EscuchaPcm.Companion.Nada -> porPosicion.takeIf { fiarse }
        }
    }

    /**
     * Empieza la mezcla: el saliente toma el relevo de la canción que se va y `player` salta a la siguiente, desde
     * `entradaMs` (el punto de entrada elegido en el editor de mezcla; 0 = desde el principio).
     */
    private fun relevar(n: Long, curvas: CurvasMezcla, entradaMs: Long, factorTempo: Double?) {
        val s = saliente ?: return
        fase = Fase.RELEVO
        curvasMezcla = curvas
        factorMezcla = factorTempo
        // Las bandas de graves y filtro van puestas en la que se va desde el principio (en su valor de arranque), para
        // que moverlas luego no chasque.
        aplicarCarriles(procesadorSaliente, curvas, 0f, laQueSale = true)
        dejarDeEscuchar()
        ambito.launch {
            // Durante 60 ms los dos tocan lo mismo mientras el saliente sube y `player` baja: el cambio de reproductor no se oye.
            for (i in 1..6) {
                if (fase != Fase.RELEVO) return@launch
                val t = i / 6f
                s.volume = t * curvas.volumen.saleEn(0f) * factorTemporizador
                factorFundido = 1f - t
                aplicarVolumen()
                delay(10)
            }
            if (fase != Fase.RELEVO) return@launch
            val siguiente = player.nextMediaItemIndex
            if (siguiente == C.INDEX_UNSET) { cortarMezcla(); return@launch }
            idEntrante = player.getMediaItemAt(siguiente).mediaId
            duracionMezclaMs = n
            relevoMs = SystemClock.elapsedRealtime()
            fase = Fase.MEZCLA
            factorFundido = curvas.volumen.entraEn(0f)
            aplicarVolumen()
            aplicarCarriles(procesador, curvas, 0f, laQueSale = false)   // p. ej., la que entra sin graves o con paso bajo
            // Con el tempo igualado, la que entra arranca al tempo de la que se va.
            velocidadSaleAplicada = 1f; velocidadEntraAplicada = 1f
            factorTempo?.let { aplicarVelocidades(s, it, 0f) }
            if (entradaMs > 0) player.seekTo(siguiente, entradaMs) else player.seekToNextMediaItem()
        }
    }

    /** Mezcla en curso: el avance de la canción que se va marca el punto de las dos curvas. */
    private fun avanzarMezcla(): Long {
        val s = saliente ?: run { terminarMezcla(); return 100 }
        if (!player.playWhenReady) return 100   // en pausa, todo se queda donde está
        val t = (posicion(s, procesadorSaliente) - inicioMezclaMs).toFloat() / duracionMezclaMs
        if (t >= 1f || s.playbackState == Player.STATE_ENDED || s.playbackState == Player.STATE_IDLE) { terminarMezcla(); return 100 }
        val c = curvasMezcla
        val tt = t.coerceAtLeast(0f)
        s.volume = c.volumen.saleEn(tt) * factorTemporizador
        factorFundido = c.volumen.entraEn(tt)
        aplicarVolumen()
        aplicarCarriles(procesadorSaliente, c, tt, laQueSale = true)
        aplicarCarriles(procesador, c, tt, laQueSale = false)
        factorMezcla?.let { aplicarVelocidades(s, it, tt) }
        return 30
    }

    private fun velocidadBase(): Float = prefs.getFloat("velocidad", 1f)

    /**
     * Velocidades de las dos canciones en el punto `t` de la mezcla, para que suenen al mismo tempo ([IgualarTempo]).
     * Solo se cambian cuando varían más de un 0,2 %: cada cambio lo reajusta el reproductor y no hace falta a cada paso.
     */
    private fun aplicarVelocidades(s: ExoPlayer, factor: Double, t: Float) {
        val (sale, entra) = dev.arranque.musica.domain.IgualarTempo.velocidades(factor, t)
        val base = velocidadBase()
        if (kotlin.math.abs(sale - velocidadSaleAplicada) > 0.002f) { velocidadSaleAplicada = sale; s.playbackParameters = PlaybackParameters(base * sale, 1f) }
        if (kotlin.math.abs(entra - velocidadEntraAplicada) > 0.002f) { velocidadEntraAplicada = entra; player.playbackParameters = PlaybackParameters(base * entra, 1f) }
    }

    /** La que entra (y ya sigue sola) vuelve a su velocidad de siempre. */
    private fun restaurarVelocidad() {
        if (factorMezcla == null && velocidadEntraAplicada == 1f) return
        factorMezcla = null
        velocidadSaleAplicada = 1f; velocidadEntraAplicada = 1f
        player.playbackParameters = PlaybackParameters(velocidadBase(), 1f)
    }

    /** Graves y filtro de una canción en el punto `t` de la mezcla; los carriles que no hacen nada no se ponen. */
    private fun aplicarCarriles(proc: ProcesadorAudio, c: CurvasMezcla, t: Float, laQueSale: Boolean) {
        if (c.graves.usado) proc.fijarGravesMezcla(CurvasMezcla.gravesDb(if (laQueSale) c.graves.saleEn(t) else c.graves.entraEn(t)))
        if (c.filtro.usado) proc.fijarFiltroMezcla(if (laQueSale) c.filtro.saleEn(t) else c.filtro.entraEn(t))
    }

    private fun quitarCarriles(proc: ProcesadorAudio) {
        proc.fijarGravesMezcla(null)
        proc.fijarFiltroMezcla(null)
    }

    private fun terminarMezcla() {
        llegoPorMezcla = idEntrante
        quitarCarriles(procesador)
        restaurarVelocidad()
        descartarSaliente()
        factorFundido = 1f
        aplicarVolumen()
    }

    /** Corta la mezcla (el usuario cambió de canción, buscó o paró): la canción que se va se apaga en 150 ms. */
    private fun cortarMezcla() {
        if (fase == Fase.NADA) return
        val s = saliente
        val sonando = (fase == Fase.RELEVO || fase == Fase.MEZCLA) && s != null && s.isPlaying
        quitarCarriles(procesador)
        restaurarVelocidad()
        fase = Fase.NADA
        idEntrante = null
        if (!sonando || s == null) { descartarSaliente(); return }
        ambito.launch {
            val v = s.volume
            for (i in 1..10) { s.volume = v * (1f - i / 10f); delay(15) }
            if (fase == Fase.NADA) descartarSaliente()
        }
    }

    /** Por dónde va de verdad un reproductor que está sonando (ver [EscuchaPcm.afinar]). */
    private fun posicion(p: ExoPlayer, proc: ProcesadorAudio): Long = proc.escucha.afinar(p.currentPosition, p.playbackParameters.speed)

    private fun dejarDeEscuchar() {
        tareaAlinear?.cancel()
        tareaAlinear = null
        retrasoMs = null
        procesador.escucha.activa = false
        procesadorSaliente.escucha.activa = false
    }

    /** Para el saliente y suelta sus decodificadores; el reproductor se reutiliza en la próxima mezcla. */
    private fun descartarSaliente() {
        dejarDeEscuchar()
        saliente?.run { stop(); clearMediaItems(); playbackParameters = PlaybackParameters(velocidadBase(), 1f) }
        quitarCarriles(procesadorSaliente)
        fase = Fase.NADA
        idEntrante = null
    }

    // ---------- Preescucha de una transición (editor de mezcla) ----------

    /*
     * Dos reproductores aparte, con su propio procesador (para el cambio de graves), tocan el final de una canción y la
     * entrada de la otra con las mismas curvas que la mezcla de verdad. `player`, la cola y la sesión no se tocan.
     */
    private val procesadorPreA = ProcesadorAudio()
    private val procesadorPreB = ProcesadorAudio()
    private var preA: ExoPlayer? = null
    private var preB: ExoPlayer? = null
    private var tareaPreescucha: Job? = null
    private var seguirTrasPreescucha = false
    private fun crearPreescucha(proc: ProcesadorAudio): ExoPlayer =
        ExoPlayer.Builder(contexto, FabricaConProcesador(contexto, proc).setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON))
            .setMediaSourceFactory(fabricaMedios(contexto))
            .setAudioAttributes(atributos, false)   // sin pedir el foco: `player` ya está en pausa
            .build()
            .also { it.setPreferredAudioDevice(dispositivoFijado) }

    override fun preescuchar(de: Cancion, a: Cancion, t: Transicion) {
        // Ignis Tube: con «Ahorro de datos», nada de YouTube se escucha por adelantado.
        if (!ReglasRed.preescuchaPermitida(FuentesEnLinea.politica?.ahorro == true, listOf(de, a))) return
        detenerPreescucha(reanudar = false)
        seguirTrasPreescucha = seguirTrasPreescucha || player.isPlaying
        if (player.isPlaying) player.pause()
        val n = if (t.estilo == EstiloTransicion.CORTE) CORTE_CON_PUNTOS_MS else t.solapeMs
        val durA = de.duracionMs.takeIf { it > 0 } ?: Long.MAX_VALUE
        val inicio = minOf(t.inicioEn(durA), durA - n).coerceAtLeast(0L)
        val antes = minOf(PREESCUCHA_ANTES_MS, inicio)
        val total = (antes + n + PREESCUCHA_DESPUES_MS).toFloat()
        val sa = crearPreescucha(procesadorPreA).also { preA = it }
        val sb = crearPreescucha(procesadorPreB).also { preB = it }
        val curvas = t.curvasEfectivas()
        for (p in listOf(procesadorPreA, procesadorPreB)) { p.fijar(_audio.value); p.fijarNormalizacion(0f); quitarCarriles(p) }
        aplicarCarriles(procesadorPreA, curvas, 0f, laQueSale = true)
        aplicarCarriles(procesadorPreB, curvas, 0f, laQueSale = false)
        sa.setMediaItem(item(de), inicio - antes)
        sb.setMediaItem(item(a), t.entradaEn(a.duracionMs))
        sb.volume = curvas.volumen.entraEn(0f)
        sa.volume = curvas.volumen.saleEn(0f)
        sa.prepare(); sb.prepare()
        _preescucha.value = 0f
        tareaPreescucha = ambito.launch {
            // Con el tempo igualado (como en la mezcla de verdad), la que entra arranca al tempo de la que se va.
            val factor = if (_audio.value.igualarTempo && t.estilo != EstiloTransicion.CORTE && n >= 2000) try {
                dev.arranque.musica.domain.IgualarTempo.factor(analisis?.guardado(de.id)?.bpm, analisis?.guardado(a.id)?.bpm)
            } catch (_: Exception) { null } else null
            factor?.let { sb.playbackParameters = PlaybackParameters(it.toFloat(), 1f) }
            var espera = 0
            while ((sa.playbackState != Player.STATE_READY || sb.playbackState != Player.STATE_READY) && espera < 4000) { delay(20); espera += 20 }
            if (sa.playbackState != Player.STATE_READY || sb.playbackState != Player.STATE_READY) { detenerPreescucha(); return@launch }
            sa.play()
            val desde = SystemClock.elapsedRealtime()
            fun progreso() { _preescucha.value = ((SystemClock.elapsedRealtime() - desde) / total).coerceIn(0f, 1f) }
            // Hasta el punto de salida solo suena la que se va.
            while (sa.currentPosition < inicio - tardaArranque && sa.isPlaying) { progreso(); delay(20) }
            sb.play()
            while (true) {
                val tt = if (n <= 0) 1f else (sa.currentPosition - inicio).toFloat() / n
                if (tt >= 1f || !sa.isPlaying) break
                val p = tt.coerceAtLeast(0f)
                sa.volume = curvas.volumen.saleEn(p); sb.volume = curvas.volumen.entraEn(p)
                factor?.let { f ->
                    val (vs, ve) = dev.arranque.musica.domain.IgualarTempo.velocidades(f, p)
                    if (kotlin.math.abs(sa.playbackParameters.speed - vs) > 0.002f) sa.playbackParameters = PlaybackParameters(vs, 1f)
                    if (kotlin.math.abs(sb.playbackParameters.speed - ve) > 0.002f) sb.playbackParameters = PlaybackParameters(ve, 1f)
                }
                aplicarCarriles(procesadorPreA, curvas, p, laQueSale = true)
                aplicarCarriles(procesadorPreB, curvas, p, laQueSale = false)
                progreso(); delay(20)
            }
            sa.stop()
            sb.volume = 1f
            if (factor != null) sb.playbackParameters = PlaybackParameters(1f, 1f)
            quitarCarriles(procesadorPreB)
            // Unos segundos de la que entra, y se apaga suave.
            val finB = SystemClock.elapsedRealtime() + PREESCUCHA_DESPUES_MS
            while (SystemClock.elapsedRealtime() < finB && sb.isPlaying) {
                val r = finB - SystemClock.elapsedRealtime()
                if (r < 600) sb.volume = r / 600f
                progreso(); delay(20)
            }
            detenerPreescucha()
        }
    }

    override fun detenerPreescucha() = detenerPreescucha(reanudar = true)

    private fun detenerPreescucha(reanudar: Boolean) {
        tareaPreescucha?.cancel()
        tareaPreescucha = null
        preA?.release(); preB?.release()
        preA = null; preB = null
        if (_preescucha.value != null) _preescucha.value = null
        if (reanudar && seguirTrasPreescucha) { seguirTrasPreescucha = false; player.play() }
        else if (reanudar) seguirTrasPreescucha = false
    }

    // ---------- Trozo de una canción («Descubrir») ----------

    /*
     * Usa el primer reproductor de la preescucha: entra y sale suave y, al acabar, vuelve a empezar mientras la tarjeta
     * siga a la vista. Lo que sonaba se queda en pausa hasta [detenerPreescucha].
     */
    override fun escucharFragmento(cancion: Cancion, desdeMs: Long, duracionMs: Long) {
        if (!ReglasRed.preescuchaPermitida(FuentesEnLinea.politica?.ahorro == true, listOf(cancion))) return
        // El reproductor del trozo anterior se reutiliza: crear uno (con sus decodificadores) cuesta cada vez.
        tareaPreescucha?.cancel(); tareaPreescucha = null
        preB?.release(); preB = null
        seguirTrasPreescucha = seguirTrasPreescucha || player.isPlaying
        if (player.isPlaying) player.pause()
        val s = preA ?: crearPreescucha(procesadorPreA).also { preA = it }
        procesadorPreA.fijar(_audio.value); procesadorPreA.fijarNormalizacion(0f); quitarCarriles(procesadorPreA)
        val dur = cancion.duracionMs.takeIf { it > 0 } ?: Long.MAX_VALUE
        val desde = desdeMs.coerceIn(0L, (dur - 5_000L).coerceAtLeast(0L))
        val largo = (minOf(desde + duracionMs, dur) - desde).coerceAtLeast(1_000L).toFloat()
        s.setMediaItem(item(FuentesEnLinea.preferirLocal(cancion)), desde)
        s.volume = 0f
        s.prepare()
        s.playWhenReady = true
        _preescucha.value = 0f
        tareaPreescucha = ambito.launch {
            while (true) {
                if (s.playbackState == Player.STATE_IDLE && s.playerError != null) { _preescucha.value = null; break }
                val pos = (s.currentPosition - desde).toFloat()
                if (s.playbackState == Player.STATE_ENDED || pos >= largo) {
                    s.volume = 0f
                    s.seekTo(desde)
                } else {
                    s.volume = minOf(pos / FRAGMENTO_ENTRA_MS, (largo - pos) / FRAGMENTO_SALE_MS).coerceIn(0f, 1f)
                    _preescucha.value = (pos / largo).coerceIn(0f, 1f)
                }
                delay(30)
            }
        }
    }

    override fun pausarFragmento(pausa: Boolean) {
        preA?.playWhenReady = !pausa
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

    /** Con USB bit-perfect se queda como estaba: el DAC espera exactamente el formato pedido. */
    private fun fijarAltaResolucion(a: AjustesAudio) { AltaResolucion.pedida = a.altaResolucion && !a.bitPerfectUsb }

    private fun aplicarBitPerfect() {
        if (android.os.Build.VERSION.SDK_INT < 34) return
        val a = _audio.value
        val frecuencia = player.audioFormat?.sampleRate ?: 0
        val consegui = BitPerfectUsb.aplicar(contexto, a.bitPerfectUsb, salidaFijada, frecuencia)
        // Con ecualizador, balance, mono o normalización el audio ya no sale intacto: no se anuncia como bit-perfect.
        val intacto = !a.activo && a.balance == 0f && !a.mono && a.graves == 0f && a.espacio == 0f && !a.crossfeed && (normalizacionDb == null || normalizacionDb == 0f)
        bitPerfectActivo = a.bitPerfectUsb && consegui && intacto
        publicar()
    }

    override fun fijarVelocidad(velocidad: Float) {
        val v = (Math.round(velocidad.coerceIn(0.5f, 2f) * 20) / 20f)
        prefs.edit().putFloat("velocidad", v).apply()
        player.playbackParameters = PlaybackParameters(v, 1f)   // velocidad sin cambiar el tono
        saliente?.playbackParameters = PlaybackParameters(v, 1f)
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
        fijarAltaResolucion(nuevo)
        procesador.fijar(nuevo)
        procesadorSaliente.fijar(nuevo)
        if (nuevo.saltarSilencios != previo.saltarSilencios) player.skipSilenceEnabled = nuevo.saltarSilencios
        if (nuevo.quitarSilencioFinal && !previo.quitarSilencioFinal) pedirFinesDeSonido()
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
        /** Un corte en un punto elegido: un fundido tan corto que suena a corte, pero sin chasquido. */
        private const val CORTE_CON_PUNTOS_MS = 120L
        /** Ignis Tube TV: canciones que se saltan solas seguidas antes de parar (todas fallan: sin móvil ni red). */
        private const val MAX_SALTOS_SEGUIDOS = 5
        /** Antes de la mezcla: cuándo se carga el saliente y cuándo empieza a sonar en silencio; y cuánto se puede retrasar esta. */
        private const val PREPARAR_MS = 10_000L
        private const val ALINEAR_MS = 7_000L
        private const val ESPERA_MS = 2_000L
        private const val ASENTAR_MS = 800L
        private const val REINTENTO_ADELANTO_MS = 60_000L
        /** Lo que suena de la preescucha antes y después de la mezcla. */
        private const val PREESCUCHA_ANTES_MS = 5000L
        private const val PREESCUCHA_DESPUES_MS = 5000L
        /** Entrada y salida suaves del trozo de «Descubrir». */
        private const val FRAGMENTO_ENTRA_MS = 400f
        private const val FRAGMENTO_SALE_MS = 1500f
        @Volatile private var instancia: MotorMusica? = null
        /** Lo que la app engancha al motor; se fija al arrancar el proceso (en el móvil, `AppMusica`). */
        @Volatile var integraciones: IntegracionesMotor? = null
        private fun archivoCola(contexto: Context) = android.util.AtomicFile(java.io.File(contexto.filesDir, "cola.json"))
        /** Si hay una cola que seguir aunque la app esté cerrada. */
        fun hayColaGuardada(contexto: Context): Boolean = instancia?.cola?.isNotEmpty() == true || archivoCola(contexto).baseFile.exists()
        /** El motor si ya está creado (los widgets no deben crearlo solo para pintarse). */
        fun existente(): MotorMusica? = instancia
        fun obtener(contexto: Context): MotorMusica =
            instancia ?: synchronized(this) { instancia ?: MotorMusica(contexto.applicationContext).also { instancia = it } }
    }
}
