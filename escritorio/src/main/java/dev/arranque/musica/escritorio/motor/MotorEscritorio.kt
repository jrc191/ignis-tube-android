package dev.arranque.musica.escritorio.motor

import dev.arranque.musica.domain.AjustesAudio
import dev.arranque.musica.data.ColaEnDisco
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.ColaAnterior
import dev.arranque.musica.domain.ReglasCache
import dev.arranque.musica.domain.VersionesLocales
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.Origen
import dev.arranque.musica.domain.RadioAutomatica
import dev.arranque.musica.domain.Repetir
import dev.arranque.musica.domain.ReproductorControl
import dev.arranque.musica.domain.Transicion
import dev.arranque.musica.domain.AnalisisRepositorio
import dev.arranque.musica.domain.CurvasMezcla
import dev.arranque.musica.domain.EstiloTransicion
import dev.arranque.musica.domain.IgualarTempo
import dev.arranque.musica.domain.Letra
import dev.arranque.musica.domain.MezclaSinPisar
import dev.arranque.musica.domain.ReglasRed
import dev.arranque.musica.domain.TipoSalida
import dev.arranque.musica.domain.TransicionAutomatica
import dev.arranque.musica.domain.TransicionesRepositorio
import dev.arranque.musica.domain.Voces
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlin.concurrent.thread
import kotlin.math.abs

/** Una salida de audio de Windows, como la nombra mpv. */
data class SalidaAudio(val id: String, val nombre: String)

/** Lo que el motor recuerda entre sesiones y lo que pide a la app. */
interface EntornoMotor {
    fun leer(clave: String): String?
    fun guardar(clave: String, valor: String)
    /** La dirección que abre mpv para esta canción: la ruta del archivo o una `ignis://`. */
    fun direccion(c: Cancion): String
    /** Canciones parecidas para cuando se acaba la cola; vacía si la radio está apagada. */
    suspend fun radio(semilla: Cancion): List<Cancion>
    /** La misma canción en YouTube Music, para cuando su archivo no se puede oír; null si no se encuentra. */
    suspend fun respaldo(c: Cancion): Cancion? = null
    /** Lo que suena al pedir `c`: tu archivo, si la de YouTube Music ya está en la biblioteca; si no, la misma. */
    fun preferirLocal(c: Cancion): Cancion = c
    /** Ese archivo no se ha podido abrir: de esa canción suena desde ahora la de YouTube. */
    fun fallida(c: Cancion) {}
    /** Baja entera a la caché la de YouTube que va detrás, si se puede y no está ya. */
    suspend fun adelantar(actual: Cancion, siguiente: Cancion) {}
    /** Se sabe ya que su archivo no va a llegar (el móvil no está): no se espera a que falle. */
    fun inalcanzable(c: Cancion): Boolean = false
    /** Con «Ahorro de datos» no se preescucha nada de YouTube. */
    fun ahorro(): Boolean = false
    /** `ms` más escuchados de la canción; `nueva` cuenta una reproducción. */
    fun escuchado(c: Cancion, ms: Long, nueva: Boolean)
}

/**
 * Motor de la app de Windows sobre libmpv, con las mismas reglas que el del móvil ([ReproductorControl]). Todo su estado se toca
 * desde un solo hilo ([hilo]); las órdenes se encolan y vuelven al momento.
 *
 * Sin fundido, la siguiente canción se encadena en la lista del propio mpv: la abre por adelantado y pasa a ella sin corte. Con
 * fundido, un segundo mpv («platina») empieza la que entra mientras la otra baja; solo existe si se usa.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MotorEscritorio(
    private val entorno: EntornoMotor, audioGuardado: AjustesAudio, private val escribirAudio: (AjustesAudio) -> String,
    private val opcionesExtra: Map<String, String> = emptyMap(),
) : ReproductorControl {
    private val hilo = Dispatchers.Default.limitedParallelism(1)
    private val ambito = CoroutineScope(SupervisorJob() + hilo)

    private val _estado = MutableStateFlow(EstadoReproductor())
    override val estado: StateFlow<EstadoReproductor> = _estado.asStateFlow()
    private val _audio = MutableStateFlow(audioGuardado)
    override val audio: StateFlow<AjustesAudio> = _audio.asStateFlow()
    private val _volumen = MutableStateFlow(entorno.leer("volumen")?.toIntOrNull()?.coerceIn(0, 100) ?: 80)
    /** De 0 a 100, el de la app (no toca el de Windows). */
    val volumen: StateFlow<Int> = _volumen.asStateFlow()
    private val _cargando = MutableStateFlow(false)
    /** Se ha pedido sonar y aún no llega audio. */
    val cargando: StateFlow<Boolean> = _cargando.asStateFlow()
    private val _avisos = MutableSharedFlow<String>(extraBufferCapacity = 8)
    /** Canciones saltadas y demás avisos para enseñar. */
    val avisos: SharedFlow<String> = _avisos
    private val _salidas = MutableStateFlow<List<SalidaAudio>>(emptyList())
    val salidas: StateFlow<List<SalidaAudio>> = _salidas.asStateFlow()

    /** Lo que hace el botón de reproducir del teclado o de los auriculares; null = alternar. */
    @Volatile var alBoton: (() -> Unit)? = null
    // Los pone la app: con ellos las mezclas salen como en el móvil.
    @Volatile var analisis: AnalisisRepositorio? = null
    @Volatile var transiciones: TransicionesRepositorio? = null
    @Volatile var letras: (suspend (Cancion) -> Letra?)? = null

    private var cola = ColaReproduccion.VACIA.conAleatorio(entorno.leer("aleatorio") == "true")
    private var repetir = Repetir.entries.firstOrNull { it.name == entorno.leer("repetir") } ?: Repetir.NO
    private var salida = entorno.leer("salida")
    private var velocidad = 1f
    private var puntoA = -1L
    private var puntoB = -1L

    /** Un mpv y lo que tiene cargado. */
    private inner class Platina(private val deMuestra: Boolean = false) {
        val mpv = Mpv(OPCIONES + opcionesExtra + inicial() + if (deMuestra) mapOf("media-controls" to "no", "input-media-keys" to "no") else emptyMap(), listOf("pause", "duration", "audio-params/samplerate", "audio-device-list", "paused-for-cache")) { e -> ambito.launch { alEvento(this@Platina, e) } }
        init {
            // Teclas de medios, tarjeta de Windows y botón de los auriculares: mpv los recibe y los devuelve como mensajes.
            if (!deMuestra) mapOf("NEXT" to "siguiente", "PREV" to "anterior", "PLAYPAUSE" to "boton", "PLAYONLY" to "tocar", "PAUSEONLY" to "pausar").forEach { (tecla, m) -> mpv.orden("keybind", tecla, "script-message $m") }
        }
        /** Id de lo que suena o está cargado, y de lo que va detrás en la lista de mpv. */
        var cargada: String? = null
        var encadenada: String? = null
        var listo = false
        /** Salto pedido antes de que se abriera: se hace en cuanto se abra (-1 = ninguno). */
        var saltoMs = -1L
        /** 0 a 1: el fundido de esta platina. */
        var nivel = 1.0
        val esMuestra get() = deMuestra
        /** No se pudo abrir lo que se le pidió. */
        var fallo = false
        /** Llegó al final. */
        var acabada = false
        /** Lleva puestos los filtros de la mezcla (graves y filtro), que se mueven sin volver a montar la cadena. */
        private var conCarriles = false
        private var gravesDb = 0f
        private var corte = 0.5f
        private var ritmo = 1f

        fun cargar(c: Cancion, desdeMs: Long, pausa: Boolean) {
            cargada = c.id; encadenada = null; listo = false; fallo = false; acabada = false; saltoMs = -1
            mpv.poner("pause", if (pausa) "yes" else "no")
            mpv.poner("force-media-title", titulo(c))
            mpv.poner("start", if (desdeMs > 0) "%.3f".format(java.util.Locale.ROOT, desdeMs / 1000.0) else "none")
            mpv.orden("loadfile", entorno.direccion(c), "replace")
        }
        fun saltar(ms: Long) { if (listo) mpv.orden("seek", "%.3f".format(java.util.Locale.ROOT, ms / 1000.0), "absolute") else saltoMs = ms }
        fun parar() { mpv.orden("stop"); cargada = null; encadenada = null; listo = false }

        /** Antes de que haga falta: montar la cadena da un corte mínimo que en silencio no se oye. */
        fun ponerCarriles(si: Boolean) {
            if (si == conCarriles) return
            conCarriles = si; gravesDb = 0f; corte = 0.5f
            mpv.poner("af", filtros())
        }
        fun filtros(): String = FiltrosMpv.cadena(_audio.value).let { if (!conCarriles) it else listOf(it, FiltrosMpv.CARRILES).filter(String::isNotEmpty).joinToString(",") }

        /** Graves y filtro en el punto `t` de la mezcla. */
        fun carriles(c: CurvasMezcla, t: Float, sale: Boolean) {
            if (!conCarriles) return
            if (c.graves.usado) CurvasMezcla.gravesDb(if (sale) c.graves.saleEn(t) else c.graves.entraEn(t)).let { if (abs(it - gravesDb) > 0.05f) { gravesDb = it; FiltrosMpv.mover(mpv, "graves", it.toDouble()) } }
            if (c.filtro.usado) (if (sale) c.filtro.saleEn(t) else c.filtro.entraEn(t)).let { v ->
                if (abs(v - corte) < 0.002f) return@let
                corte = v
                val (bajo, alto) = FiltrosMpv.cortes(v)
                FiltrosMpv.mover(mpv, "bajo", bajo); FiltrosMpv.mover(mpv, "alto", alto)
            }
        }
        /** Su velocidad respecto a la elegida, para igualar el tempo. */
        fun ritmo(v: Float) {
            if (v != 1f && abs(v - ritmo) < 0.002f || v == ritmo) return
            ritmo = v
            mpv.poner("speed", (velocidad * v).toString())
        }
        fun volumen() = mpv.poner("volume", FiltrosMpv.volumen(Math.pow(_volumen.value / 100.0, 3.0) * nivel * factorTemporizador))
    }

    private fun titulo(c: Cancion) = if (c.artista.isBlank()) c.titulo else "${c.artista} — ${c.titulo}"

    private fun inicial(): Map<String, String> = buildMap {
        put("volume", FiltrosMpv.volumen(Math.pow(_volumen.value / 100.0, 3.0)))
        val a = _audio.value
        FiltrosMpv.cadena(a).takeIf { it.isNotEmpty() }?.let { put("af", it) }
        put("replaygain", FiltrosMpv.replayGain(a.normalizacion))
        if (a.bitPerfectUsb) put("audio-exclusive", "yes")
        if (!a.altaResolucion) put("audio-format", "s16")
        salida?.let { put("audio-device", it) }
        if (velocidad != 1f) put("speed", velocidad.toString())
    }

    private var factorTemporizador = 1.0
    private var activa: Platina? = null
    private var otra: Platina? = null
    private var fundido: Job? = null
    /** La canción que ya está cargada en [otra], esperando a que toque fundir. */
    private var preparada: String? = null

    private fun platina(): Platina = activa ?: Platina().also {
        activa = it
        ambito.launch { leerSalidas(it) }
    }

    init {
        ambito.launch { while (isActive) delay(paso()) }
        ambito.launch { contarEscucha() }
    }

    private fun hacer(f: suspend () -> Unit) { ambito.launch { f() } }

    // ---------- Estado ----------

    private fun publicar() {
        val p = activa
        val sonando = p != null && p.cargada != null && p.mpv.leer("pause") == "no"
        val dur = p?.takeIf { it.listo }?.mpv?.ms("duration") ?: cola.actual?.duracionMs ?: 0L
        _cargando.value = sonando && (!p.listo || p.mpv.leer("paused-for-cache") == "yes")
        _estado.update {
            it.copy(
                cola = cola.canciones, indice = cola.indice, siguiente = cola.siguiente(repetir) ?: -1,
                reproduciendo = sonando, posicionMs = posicion(), duracionMs = dur,
                aleatorio = cola.aleatorio, repetir = repetir, velocidad = velocidad, puntoA = puntoA, puntoB = puntoB,
                error = if (sonando && p.listo) null else it.error, infoAudio = info(), salidaId = salida?.hashCode(),
                temporizadorFinPista = finPista, temporizadorRestanteMs = restante(),
                temporizadorCanciones = if (finPista && porCanciones) 1 else cancionesTemporizador,
            )
        }
    }

    private fun posicion(): Long = activa?.let { p -> if (p.listo) p.mpv.ms("time-pos")?.coerceAtLeast(0) else p.saltoMs.takeIf { it > 0 } } ?: 0L
    private fun duracion(): Long = activa?.takeIf { it.listo }?.mpv?.ms("duration") ?: 0L

    /** «FLAC · 44,1 kHz · 24 bits · 1011 kbps», de lo que decodifica mpv. */
    private fun info(): String? {
        val c = cola.actual ?: return null
        val m = activa?.takeIf { it.listo }?.mpv ?: return c.etiquetaFormato.takeIf { it != "YT" }
        val codec = m.leer("audio-codec-name")?.uppercase()?.let { if (it.startsWith("PCM")) c.etiquetaFormato else it } ?: c.etiquetaFormato
        val hz = m.leer("audio-params/samplerate")?.toDoubleOrNull()?.let { "%.1f kHz".format(java.util.Locale.of("es"), it / 1000).replace(",0 ", " ") }
        val bits = when (m.leer("audio-params/format")?.removeSuffix("p")) { "s16" -> "16 bits"; "s32" -> "24 bits"; else -> null }.takeIf { c.sinPerdida }
        val kbps = m.leer("audio-bitrate")?.toDoubleOrNull()?.takeIf { it > 0 }?.let { "${(it / 1000).toInt()} kbps" }
        return listOfNotNull(codec, hz, bits, kbps).joinToString(" · ")
    }

    override fun refrescarPosicion() = hacer { _estado.update { it.copy(posicionMs = posicion(), temporizadorRestanteMs = restante()) } }

    // ---------- Lo que cuenta mpv ----------

    private fun alEvento(p: Platina, e: EventoMpv) {
        when (e) {
            EventoMpv.Cargado -> {
                // Tras encadenar, lo que se acaba de cargar puede ser ya la siguiente.
                p.listo = true
                p.mpv.poner("start", "none")   // solo era para esta: las encadenadas empiezan por el principio
                if (p.saltoMs >= 0) { p.saltar(p.saltoMs); p.saltoMs = -1 }
                if (p === activa) { saltosSeguidos = 0; encadenar(); publicar(); quizaRadio() }
            }
            is EventoMpv.Fin if p.esMuestra -> { if (e.error != null) p.fallo = true else p.acabada = true }
            // Un final que llega cuando ya se ha pedido otra canción es de la anterior.
            is EventoMpv.Fin -> if (p === activa) { if (e.error != null || p.listo) alAcabar(p, e.error) } else if (e.error != null) { p.cargada = null; preparada = null; sinFundirPara = cola.actual?.id }
            is EventoMpv.Cambio -> if (p === activa) { if (e.propiedad == "audio-device-list") leerSalidas(p) else publicar() }
            is EventoMpv.Mensaje -> when (e.texto) { "siguiente" -> pasar(false); "anterior" -> irAnterior()
                "boton" -> alBoton?.invoke() ?: alternar()
                "tocar" -> if (!_estado.value.reproduciendo) alternar()
                "pausar" -> if (_estado.value.reproduciendo) alternar()
            }
        }
    }

    private var saltosSeguidos = 0

    private fun alAcabar(p: Platina, error: String?) {
        if (error != null) {
            val c = cola.actual
            // Si lo que falló es la encadenada, mpv ya había pasado a ella.
            // En pausa (la cola de la última vez, recién abierta la app) no se salta: al darle a reproducir se vuelve a intentar.
            if (p.mpv.leer("pause") == "yes") { p.parar(); publicar(); return }
            if (c != null && (volverAYouTube(c) || buscarRespaldo(c))) return
            saltosSeguidos++
            val sig = cola.siguiente(if (repetir == Repetir.UNA) Repetir.NO else repetir)
            if (sig == null || sig == cola.indice || saltosSeguidos > MAX_SALTOS) {
                p.parar()
                _estado.update { it.copy(error = "No se puede reproducir «${c?.titulo.orEmpty()}»") }
                publicar()
                return
            }
            _avisos.tryEmit("«${c?.titulo.orEmpty()}» no se puede reproducir: se salta")
            irA(sig)
            return
        }
        contarCancionTemporizador()
        if (finPista && cancionesTemporizador == 0 && terminarFinPista()) { p.parar(); prepararSiguienteEnPausa(); return }
        val sig = cola.siguiente(repetir)
        if (sig == null) { p.parar(); publicar(); return }
        val c = cola.canciones[sig]
        // mpv ya la está abriendo: solo hay que apuntarlo.
        if (p.encadenada == c.id) apuntarEncadenada(p, sig) else irA(sig)
    }

    private fun apuntarEncadenada(p: Platina, sig: Int) {
        val c = cola.canciones[sig]
        cola = cola.en(sig)
        p.cargada = c.id; p.encadenada = null; p.listo = false
        p.mpv.poner("force-media-title", titulo(c))
        limpiarBucle(); publicar()
    }

    private val conRespaldo = HashSet<String>()

    /** La canción actual no se puede oír: se busca la misma en YouTube Music y se pone en su sitio. false si ya se intentó. */
    private fun buscarRespaldo(c: Cancion): Boolean {
        if (c.origen == Origen.YOUTUBE || !conRespaldo.add(c.id)) return false
        ambito.launch {
            val yt = try { withContext(Dispatchers.IO) { entorno.respaldo(c) } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
            // Mientras se buscaba pudo cambiar la cola o la canción.
            if (cola.actual?.id != c.id) return@launch
            if (yt == null) { alAcabar(platina(), "sin respaldo"); return@launch }
            cola = cola.cambiarActual(yt)
            _avisos.tryEmit("«${c.titulo}» no llega: suena desde YouTube Music")
            irA(cola.indice); guardarCola()
        }
        return true
    }

    private fun prepararSiguienteEnPausa() {
        cola.siguiente(if (repetir == Repetir.UNA) Repetir.NO else repetir)?.let { irA(it, pausa = true) } ?: publicar()
    }

    /** Pone detrás, en la lista de mpv, la canción que toca; o quita la que ya no toca. */
    private fun encadenar() {
        val p = activa ?: return
        if (!p.listo) return
        val sig = cola.siguiente(repetir)?.takeIf { repetir != Repetir.UNA && !finPista && (solapeMs(transicionConSiguiente()) == 0L || !mezclable()) }?.let { cola.canciones[it] }
        if (sig?.id == p.encadenada) return
        p.mpv.orden("playlist-clear")
        p.encadenada = sig?.id
        if (sig != null) p.mpv.orden("loadfile", entorno.direccion(sig), "append")
    }

    // ---------- Cambiar de canción ----------

    private fun irA(indice: Int, desdeMs: Long = 0, pausa: Boolean = false) {
        cortarFundido()
        cola = cola.en(indice)
        val c = cola.actual ?: return
        limpiarBucle()
        if (!pausa && entorno.inalcanzable(c)) {
            if (volverAYouTube(c)) return
            if (buscarRespaldo(c)) { activa?.parar(); publicar(); return }
        }
        val p = platina()
        p.nivel = 1.0; p.volumen()
        val guardada = if (desdeMs == 0L && _audio.value.recordarPosicion) entorno.leer("pos_${c.id}")?.toLongOrNull() ?: 0L else desdeMs
        p.mpv.poner("loop-file", if (repetir == Repetir.UNA) "inf" else "no")
        p.cargar(c, guardada, pausa)
        _estado.update { it.copy(error = null) }
        publicar()
    }

    private fun pasar(alAcabar: Boolean) {
        val sig = cola.siguiente(if (repetir == Repetir.UNA && !alAcabar) Repetir.TODO else repetir) ?: return
        irA(sig)
    }

    private fun irAnterior() {
        val ant = cola.anterior(repetir)
        // Como casi todos los reproductores: pasados 3 s, vuelve al principio de la canción.
        if (posicion() > 3_000 || ant == null) { activa?.saltar(0); publicar() } else irA(ant)
    }

    override fun reproducir(canciones: List<Cancion>, indice: Int) = hacer {
        if (canciones.isEmpty()) return@hacer
        val antes = retrato()
        val copiasDeAntes = HashMap(deYouTube)
        mezclaAutomatica = false; recargar()
        conRespaldo.clear(); deYouTube.clear()
        // De las que ya tienes en la biblioteca suena tu archivo, vengan de donde vengan.
        val (lista, desde) = VersionesLocales.cambiar(canciones.take(MAX_COLA), indice, ::conCopia)
        if (ColaAnterior.merece(cola.canciones, lista)) { deYouTubeAnterior = copiasDeAntes; _colaAnterior.value = antes }
        colaTocada = false
        cola = ColaReproduccion.de(lista, desde, cola.aleatorio)
        radioPara = null; saltosSeguidos = 0
        irA(cola.indice)
        guardarCola()
    }

    /** La cola de la sesión anterior, en pausa donde se quedó. */
    fun restaurar(g: ColaEnDisco, indice: Int, posicionMs: Long) = hacer {
        if (cola.canciones.isNotEmpty()) return@hacer
        cola = ColaReproduccion.de(g.canciones, indice, cola.aleatorio)
        deYouTube.putAll(g.copias); colaTocada = g.tocada; mezclaAutomatica = g.mezcla
        deYouTubeAnterior = g.copiasAnterior; _colaAnterior.value = g.anterior
        irA(cola.indice, posicionMs, pausa = true)
    }

    private fun trasCambiarCola() { encadenar(); olvidarPreparada(); publicar(); guardarCola(); quizaRadio() }

    override fun anadirALaCola(cancion: Cancion, tras: Boolean) = hacer {
        val suena = conCopia(cancion)
        if (cola.canciones.isEmpty()) { cola = ColaReproduccion.de(listOf(suena), 0, cola.aleatorio); colaTocada = false; irA(0); guardarCola(); return@hacer }
        cola = cola.insertar(if (tras) cola.indice + 1 else cola.canciones.size, listOf(suena)); colaTocada = true; trasCambiarCola()
    }
    override fun insertarEnCola(posicion: Int, cancion: Cancion) = hacer { cola = cola.insertar(posicion, listOf(conCopia(cancion))); trasCambiarCola() }
    override fun moverEnCola(desde: Int, hasta: Int) = hacer { cola = cola.mover(desde, hasta); colaTocada = true; trasCambiarCola() }
    override fun limpiarCola() = hacer {
        recordarCola(listOfNotNull(cola.actual))
        cola = cola.soloActual(); colaTocada = false; trasCambiarCola()
    }
    override fun quitarDeCola(indice: Int) = hacer {
        val era = indice == cola.indice
        cola = cola.quitar(indice); colaTocada = true
        if (cola.actual == null) { cortarFundido(); activa?.parar() } else if (era) irA(cola.indice, pausa = !_estado.value.reproduciendo)
        trasCambiarCola()
    }

    private fun guardarCola() { alCambiarCola?.invoke(ColaEnDisco(cola.canciones, mezclaAutomatica, colaTocada, HashMap(deYouTube), _colaAnterior.value, deYouTubeAnterior)) }
    /** La app la guarda para la próxima vez. */
    @Volatile var alCambiarCola: ((ColaEnDisco) -> Unit)? = null

    // ---------- Tus copias de las canciones de YouTube Music ----------

    /** Las de YouTube Music en cuyo lugar suena tu copia, por el id de la copia: siguen dando radio, y suenan si tu archivo falla. */
    private val deYouTube = java.util.concurrent.ConcurrentHashMap<String, Cancion>()

    private fun conCopia(c: Cancion): Cancion = entorno.preferirLocal(c).also { if (it.id != c.id) deYouTube[it.id] = c }

    /** Tu copia no se puede abrir: suena la de YouTube Music que se había pedido. false si no la hay. */
    private fun volverAYouTube(copia: Cancion): Boolean {
        val yt = deYouTube.remove(copia.id) ?: return false
        entorno.fallida(copia)
        cola = cola.cambiarActual(yt)
        irA(cola.indice); guardarCola()
        return true
    }

    override fun enLineaDe(cancionId: String): Cancion? = deYouTube[cancionId]

    override fun cambiarVersion(enLineaId: String) = hacer {
        for (i in cola.canciones.indices) {
            val antes = cola.canciones[i]
            val yt = if (antes.id == enLineaId) antes else deYouTube[antes.id]?.takeIf { it.id == enLineaId } ?: continue
            val suena = entorno.preferirLocal(yt)
            if (suena.id == antes.id) continue
            val pos = posicion()
            val sonando = _estado.value.reproduciendo
            cola = cola.cambiar(i, suena)
            if (cola.canciones.none { it.id == antes.id }) deYouTube.remove(antes.id)
            if (suena.id != yt.id) deYouTube[suena.id] = yt
            // Una versión más corta puede no llegar a ese punto: entonces, desde el principio.
            if (i == cola.indice) irA(i, if (suena.duracionMs in 1..pos) 0 else pos, pausa = !sonando)
        }
        trasCambiarCola()
    }

    // ---------- La cola de antes ----------

    private val _colaAnterior = MutableStateFlow<ColaAnterior?>(null)
    override val colaAnterior: StateFlow<ColaAnterior?> = _colaAnterior
    private var deYouTubeAnterior: Map<String, Cancion> = emptyMap()
    /** Se añadió, quitó o movió algo en la cola que suena desde que se puso. */
    private var colaTocada = false

    private fun retrato() = ColaAnterior(cola.canciones, cola.indice.coerceAtLeast(0), posicion(), mezclaAutomatica, colaTocada)

    private fun recordarCola(nueva: List<Cancion>) {
        if (!ColaAnterior.merece(cola.canciones, nueva)) return
        deYouTubeAnterior = HashMap(deYouTube); _colaAnterior.value = retrato()
    }

    private fun olvidar() { _colaAnterior.value = null; deYouTubeAnterior = emptyMap() }
    override fun olvidarColaAnterior() = hacer { olvidar(); guardarCola() }

    override fun recuperarCola() = hacer {
        val vuelve = _colaAnterior.value ?: return@hacer
        val copias = deYouTubeAnterior
        olvidar()
        recordarCola(vuelve.canciones)
        val sigue = activa?.cargada != null && activa?.cargada == vuelve.canciones[vuelve.indice].id && cola.actual?.id == activa?.cargada
        val sonando = _estado.value.reproduciendo
        cola = ColaReproduccion.de(vuelve.canciones, vuelve.indice, cola.aleatorio)
        colaTocada = vuelve.tocada; mezclaAutomatica = vuelve.mezcla; recargar()
        deYouTube.clear(); deYouTube.putAll(copias)
        // La misma canción (se limpió la cola, por ejemplo): se cambia lo de alrededor y ella no se corta.
        if (!sigue) irA(cola.indice, vuelve.posicionMs, pausa = !sonando)
        trasCambiarCola()
    }

    // ---------- Lo que viene, por adelantado ----------

    private var adelanto: Job? = null
    private var adelantando: String? = null
    private var adelantadaMs = 0L

    /** Cuando la canción lleva un poco, se baja entera la siguiente: un corte de red no la para. Si se pasa a otra cosa, se deja. */
    private fun adelantar() {
        val c = cola.actual ?: return
        val sig = cola.siguiente(repetir)?.let { cola.canciones[it] }
        if (adelantando != null && sig?.id != adelantando) { adelanto?.cancel(); adelanto = null; adelantando = null }
        val ahora = System.currentTimeMillis()
        if (sig == null || adelanto?.isActive == true || posicion() < ReglasCache.ESPERA_MS || (adelantando == sig.id && ahora - adelantadaMs < REINTENTO_ADELANTO_MS)) return
        adelantando = sig.id; adelantadaMs = ahora
        adelanto = ambito.launch { try { entorno.adelantar(c, sig) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) {} }
    }

    override fun saltarError() = hacer { _estado.update { it.copy(error = null) }; saltosSeguidos = 0; pasar(false) }
    override fun saltarA(indice: Int) = hacer { if (indice in cola.canciones.indices) irA(indice) }
    override fun siguiente() = hacer { pasar(false) }
    override fun anterior() = hacer { irAnterior() }

    override fun alternar() = hacer {
        val p = activa
        if (p?.cargada == null) { if (cola.actual != null) irA(cola.indice); return@hacer }
        val pausa = if (p.mpv.leer("pause") == "no") "yes" else "no"
        p.mpv.poner("pause", pausa)
        if (fundido?.isActive == true) otra?.mpv?.poner("pause", pausa)
        publicar()
    }

    override fun buscar(ms: Long) = hacer {
        val p = activa ?: return@hacer
        cortarFundido()
        p.saltar(ms.coerceAtLeast(0))
        _estado.update { it.copy(posicionMs = ms.coerceAtLeast(0)) }
    }

    override fun aleatorio(activo: Boolean) = hacer { cola = cola.conAleatorio(activo); entorno.guardar("aleatorio", activo.toString()); trasCambiarCola() }
    override fun repetir(modo: Repetir) = hacer {
        repetir = modo
        entorno.guardar("repetir", modo.name)
        activa?.mpv?.poner("loop-file", if (modo == Repetir.UNA) "inf" else "no")
        trasCambiarCola()
    }

    fun fijarVolumen(v: Int) = hacer {
        _volumen.value = v.coerceIn(0, 100)
        entorno.guardar("volumen", _volumen.value.toString())
        activa?.volumen(); otra?.volumen()
    }

    // ---------- Mezcla entre canciones ----------

    private var sinFundirPara: String? = null

    /** Lo que se solapan la que suena y la siguiente: la transición elegida para las dos o, si no hay, el fundido de Ajustes. */
    private fun solapeMs(tr: Transicion?): Long = when {
        tr == null -> _audio.value.fundidoSeg * 1_000L
        // Un corte con puntos elegidos es una mezcla cortísima: así salta justo en el punto y entra donde toca.
        tr.estilo == EstiloTransicion.CORTE && tr.conPuntos -> CORTE_CON_PUNTOS_MS
        else -> tr.solapeMs
    }
    private fun mezclable() = repetir != Repetir.UNA && !finPista && puntoB < 0 && cola.actual?.id != sinFundirPara

    /** Un paso: prepara la siguiente o empieza la mezcla. Devuelve cuánto esperar al próximo (ms). */
    private fun paso(): Long {
        val p = activa ?: return 1_000
        val quieto = 1_000L
        if (fundido?.isActive == true || !_estado.value.reproduciendo || !p.listo) return quieto
        val sig = cola.siguiente(repetir)
        if (sig == null && !_audio.value.quitarSilencioFinal) return quieto
        val tr = transicionConSiguiente()
        val n = solapeMs(tr)
        val durReal = duracion()
        val dur = finEfectivo(durReal)
        val pos = posicion()
        if (dur < durReal && pos >= dur && (n <= 0 || !mezclable())) { saltarSilencioFinal(durReal); return 100 }
        if (sig == null || !mezclable() || n <= 0 || dur <= 2 * n) return if (dur < durReal) ((dur - pos) / velocidad).toLong().coerceIn(20, 500) else 500
        val c = cola.canciones[sig]
        // Con un punto de salida elegido, la mezcla empieza ahí (nunca tan tarde que quede a medias).
        val inicio = if (tr != null && tr.conPuntos) minOf(tr.inicioEn(dur), dur - n) else dur - n
        val falta = ((inicio - pos) / velocidad).toLong()
        if (falta < ANTES_MS && pos < inicio + 300 && preparada != c.id) {
            val o = otra ?: Platina().also { otra = it }
            val curvas = tr?.curvasEfectivas() ?: EstiloTransicion.FUNDIDO.curvas()
            val usa = curvas.graves.usado || curvas.filtro.usado
            p.ponerCarriles(usa); o.ponerCarriles(usa)
            o.nivel = 0.0; o.volumen()
            o.mpv.poner("loop-file", "no")
            o.cargar(c, tr?.entradaEn(c.duracionMs) ?: 0, pausa = true)
            preparada = c.id
            preparadaCon = tr
        }
        if (falta <= 0 && preparada == c.id && otra?.listo == true) {
            if (pos < inicio + 1_500) mezclar(sig, inicio, n, preparadaCon) else sinFundirPara = cola.actual?.id
            return 100
        }
        return if (falta < ANTES_MS) 10L.coerceAtLeast(minOf(falta, 100)) else (falta - ANTES_MS).coerceIn(50, quieto)
    }
    private var preparadaCon: Transicion? = null

    private fun mezclar(indice: Int, inicio: Long, n: Long, tr: Transicion?) {
        val sale = activa ?: return
        val entra = otra ?: return
        val curvas = tr?.curvasEfectivas() ?: EstiloTransicion.FUNDIDO.curvas()
        // El tempo se iguala en las transiciones que empiezan en un compás, no en el fundido simple de Ajustes.
        val factor = factorTempoPar.takeIf { tr != null && tr.estilo != EstiloTransicion.CORTE && n >= 2_000 }
        contarCancionTemporizador()
        activa = entra; otra = sale
        preparada = null
        cola = cola.en(indice)
        limpiarBucle()
        fun poner(t: Float) {
            entra.nivel = curvas.volumen.entraEn(t).toDouble(); sale.nivel = curvas.volumen.saleEn(t).toDouble()
            entra.volumen(); sale.volumen()
            entra.carriles(curvas, t, false); sale.carriles(curvas, t, true)
            factor?.let { val (vs, ve) = IgualarTempo.velocidades(it, t); sale.ritmo(vs); entra.ritmo(ve) }
        }
        poner(0f)
        entra.mpv.poner("pause", "no")
        publicar(); guardarCola(); quizaRadio()
        fundido = ambito.launch {
            try {
                while (true) {
                    // Manda por dónde va la que se va; si se acaba antes, aquí se termina.
                    val t = if (sale.listo && !sale.acabada && sale.cargada != null) ((sale.mpv.ms("time-pos") ?: break) - inicio) / n.toFloat() else break
                    if (t >= 1f) break
                    poner(t.coerceAtLeast(0f))
                    delay(PASO_FUNDIDO_MS)
                }
            } finally {
                entra.nivel = 1.0; entra.volumen(); entra.ritmo(1f)
                sale.parar(); sale.ritmo(1f); sale.ponerCarriles(false); entra.ponerCarriles(false)
            }
            encadenar()
        }
    }

    private fun cortarFundido() {
        fundido?.cancel(); fundido = null
        preparada = null
        otra?.let { it.parar(); it.ritmo(1f) }
        activa?.let { it.nivel = 1.0; it.volumen(); it.ritmo(1f); it.ponerCarriles(false) }
    }

    private fun olvidarPreparada() {
        val sig = cola.siguiente(repetir)?.let { cola.canciones[it].id }
        if (preparada != null && preparada != sig) { preparada = null; if (fundido?.isActive != true) otra?.parar() }
    }

    // ---------- Qué transición toca ----------

    private var parPedido: String? = null
    private var parListo: String? = null
    private var transicionPar: Transicion? = null
    private var factorTempoPar: Double? = null
    /** En una cola mezclada, la transición automática por tempo y tonalidad donde no se eligió otra. */
    private var mezclaAutomatica = false

    override fun fijarMezclaAutomatica(activa: Boolean) = hacer { if (activa != mezclaAutomatica) { mezclaAutomatica = activa; recargar(); encadenar(); guardarCola() } }
    override fun recargarTransiciones() = hacer { recargar(); encadenar() }
    private fun recargar() { parPedido = null; parListo = null }

    /** La de la canción actual a la siguiente (null = la de Ajustes). Si aún no se ha leído, se pide. */
    private fun transicionConSiguiente(): Transicion? {
        val repo = transiciones ?: return null
        val de = cola.actual ?: return null
        val a = cola.siguiente(repetir)?.let { cola.canciones[it] } ?: return null
        val seg = _audio.value.fundidoSeg
        val clave = "${de.id}|${a.id}|$seg|${_audio.value.igualarTempo}"
        if (clave == parListo) return transicionPar
        if (clave == parPedido) return null
        parPedido = clave
        ambito.launch {
            suspend fun <T> probar(f: suspend () -> T?): T? = try { f() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
            val elegida = probar { repo.entre(de.id, a.id) }
            val auto = if (elegida == null) probar { automatica(de, a, null, null) } else null
            val factor = if (_audio.value.igualarTempo) probar { IgualarTempo.factor(analisis?.guardado(de.id)?.bpm, analisis?.guardado(a.id)?.bpm) } else null
            if (parPedido != clave) return@launch
            parListo = clave; transicionPar = elegida ?: auto; factorTempoPar = factor
            encadenar()
            // La elegida a mano se respeta; las demás se colocan para que no canten las dos a la vez.
            if (elegida != null || auto == null && seg <= 0) return@launch
            val sinPisar = probar { sinPisarVoces(de, a, seg, auto != null) } ?: return@launch
            if (parPedido == clave && preparada == null && fundido?.isActive != true) { transicionPar = sinPisar; if (auto == null) factorTempoPar = null }
        }
        return null
    }

    private suspend fun automatica(de: Cancion, a: Cancion, vozDe: Voces?, vozA: Voces?): Transicion? {
        if (!mezclaAutomatica) return null
        val repo = analisis ?: return null
        return TransicionAutomatica.elegir(repo.guardado(de.id), repo.guardado(a.id), de.duracionMs, _audio.value.igualarTempo, vozDe, vozA)?.transicion
    }

    private suspend fun sinPisarVoces(de: Cancion, a: Cancion, seg: Int, esAutomatica: Boolean): Transicion? {
        val pedir = letras ?: return null
        val vozA = Voces.de(pedir(a), a.duracionMs) ?: return null
        val vozDe = Voces.de(pedir(de), de.duracionMs) ?: return null
        if (esAutomatica) return automatica(de, a, vozDe, vozA)
        val r = MezclaSinPisar.ajustar(Transicion(EstiloTransicion.FUNDIDO, seg, duracionMs = seg * 1_000L), vozDe, vozA, finEfectivo(duracion().takeIf { it > 0 } ?: de.duracionMs))
        return r.transicion.takeIf { r.cambio != MezclaSinPisar.Cambio.NINGUNO }
    }

    // ---------- Quitar el silencio del final ----------

    private val finesSonido = HashMap<String, Long>()

    /** Donde deja de sonar la canción actual, si se quita el silencio y ya se sabe; si no, su final. */
    private fun finEfectivo(dur: Long): Long {
        if (!_audio.value.quitarSilencioFinal) return dur
        val c = cola.actual ?: return dur
        for (x in listOfNotNull(c, cola.siguiente(repetir)?.let { cola.canciones[it] })) if (x.id !in finesSonido) {
            finesSonido[x.id] = -1
            ambito.launch { try { analisis?.analizar(x)?.finSonidoMs?.let { finesSonido[x.id] = it } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) {} }
        }
        val fin = finesSonido.getValue(c.id)
        // Solo si sobra al menos un segundo, y nunca antes de la mitad: una pista oculta tras un silencio largo se respeta.
        return if (fin > dur / 2 && dur - fin >= 1_000) fin else dur
    }

    private fun saltarSilencioFinal(durReal: Long) {
        val p = activa ?: return
        if (finPista) return   // el temporizador espera al final de verdad
        if (repetir == Repetir.UNA) { p.saltar(0); return }
        val sig = cola.siguiente(repetir)
        if (sig == null) { p.saltar(durReal); return }
        contarCancionTemporizador()
        if (p.encadenada == cola.canciones[sig].id) { p.mpv.orden("playlist-next", "force"); apuntarEncadenada(p, sig) } else irA(sig)
    }

    // ---------- Radio al acabar la cola ----------

    private var radioPara: String? = null

    private fun quizaRadio() {
        if (!RadioAutomatica.toca(true, cola.siguiente(repetir) != null, repetir != Repetir.NO)) return
        val semilla = RadioAutomatica.semilla(cola.canciones.map { deYouTube[it.id] ?: it }, cola.indice) ?: return
        if (radioPara == semilla.id) return
        radioPara = semilla.id
        ambito.launch {
            val propuestas = try { withContext(Dispatchers.IO) { entorno.radio(semilla) } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { radioPara = null; emptyList() }
            // Mientras se pedía pudo cambiar la cola.
            if (cola.siguiente(repetir) != null) return@launch
            val nuevas = RadioAutomatica.nuevas(cola.canciones, propuestas.map(::conCopia))
            if (nuevas.isNotEmpty()) { cola = cola.insertar(cola.canciones.size, nuevas); trasCambiarCola() }
        }
    }

    // ---------- Sonido ----------

    private var aplicarAudio: Job? = null

    override fun actualizarAudio(cambio: (AjustesAudio) -> AjustesAudio) {
        _audio.update(cambio)
        // Rehacer los filtros corta un instante: al arrastrar un control, solo cuando se deja quieto.
        aplicarAudio?.cancel()
        aplicarAudio = ambito.launch {
            delay(120)
            val a = _audio.value
            entorno.guardar("audio", escribirAudio(a))
            for (p in listOfNotNull(activa, otra)) {
                p.mpv.poner("af", p.filtros())
                p.mpv.poner("audio-format", if (a.altaResolucion) "no" else "s16")
                p.mpv.poner("replaygain", FiltrosMpv.replayGain(a.normalizacion))
                p.mpv.poner("audio-exclusive", if (a.bitPerfectUsb) "yes" else "no")
            }
            encadenar()
        }
    }

    private fun leerSalidas(p: Platina) {
        val n = p.mpv.leer("audio-device-list/count")?.toIntOrNull() ?: return
        _salidas.value = (0 until n).mapNotNull { i ->
            val id = p.mpv.leer("audio-device-list/$i/name") ?: return@mapNotNull null
            SalidaAudio(id, p.mpv.leer("audio-device-list/$i/description") ?: id)
        }.filter { it.id == "auto" || !esWindows || it.id.startsWith("wasapi/") }
        revisarSalida()
    }

    /** Pide a mpv las salidas que hay, aunque aún no haya sonado nada. */
    fun buscarSalidas() = hacer { leerSalidas(platina()) }

    fun fijarSalidaDe(id: String?) = hacer {
        salida = id?.takeIf { it != "auto" }
        entorno.guardar("salida", salida.orEmpty())
        for (p in listOfNotNull(activa, otra)) p.mpv.poner("audio-device", salida ?: "auto")
        revisarSalida()
        publicar()
    }

    /** El ecualizador de cada salida se pone solo al cambiar de una a otra. */
    private fun revisarSalida() {
        val id = salida ?: activa?.mpv?.leer("audio-out-params/device") ?: "auto"
        val nueva = tipoDe(_salidas.value.firstOrNull { it.id == id }?.nombre.orEmpty())
        if (nueva != _audio.value.salidaActual) actualizarAudio { it.cambiarSalida(nueva) }
    }

    override fun fijarSalida(id: Int?) = fijarSalidaDe(_salidas.value.firstOrNull { it.id.hashCode() == id }?.id)

    override fun fijarVelocidad(velocidad: Float) = hacer {
        this.velocidad = velocidad.coerceIn(0.5f, 2f)
        for (p in listOfNotNull(activa, otra)) p.mpv.poner("speed", this.velocidad.toString())
        publicar()
    }

    override fun marcarBucle() = hacer {
        val pos = posicion()
        when {
            puntoA < 0 -> { puntoA = pos; activa?.mpv?.poner("ab-loop-a", (pos / 1000.0).toString()) }
            puntoB < 0 && pos > puntoA + 500 -> { puntoB = pos; activa?.mpv?.poner("ab-loop-b", (pos / 1000.0).toString()) }
            else -> limpiarBucle()
        }
        publicar()
    }
    override fun quitarBucle() = hacer { limpiarBucle(); publicar() }

    private fun limpiarBucle() {
        if (puntoA < 0 && puntoB < 0) return
        puntoA = -1; puntoB = -1
        activa?.mpv?.poner("ab-loop-a", "no"); activa?.mpv?.poner("ab-loop-b", "no")
    }

    // ---------- Temporizador de apagado ----------

    private var finTemporizadorMs = 0L
    private var tareaTemporizador: Job? = null
    private var finPista = false
    private var porCanciones = false
    private var cancionesTemporizador = 0

    private fun restante() = if (finTemporizadorMs == 0L) 0L else (finTemporizadorMs - System.currentTimeMillis()).coerceAtLeast(0)

    private fun quitarTemporizador() {
        tareaTemporizador?.cancel(); tareaTemporizador = null
        finTemporizadorMs = 0; finPista = false; porCanciones = false; cancionesTemporizador = 0
        factorTemporizador = 1.0; activa?.volumen()
    }

    override fun temporizador(minutos: Int) = hacer {
        quitarTemporizador()
        if (minutos == -1) finPista = true
        else if (minutos > 0) {
            finTemporizadorMs = System.currentTimeMillis() + minutos * 60_000L
            tareaTemporizador = ambito.launch {
                while (restante() > 0) {
                    val r = restante()
                    if (_audio.value.apagadoSuave && r < 30_000) { factorTemporizador = r / 30_000.0; activa?.volumen() }
                    _estado.update { it.copy(temporizadorRestanteMs = r) }
                    delay(if (r < 30_000) 250 else minOf(r - 30_000 + 1, 10_000))
                }
                activa?.mpv?.poner("pause", "yes"); otra?.mpv?.poner("pause", "yes")
                quitarTemporizador(); publicar()
            }
        }
        encadenar(); publicar()
    }

    override fun temporizadorCanciones(canciones: Int) = hacer {
        quitarTemporizador()
        if (canciones == 1) { finPista = true; porCanciones = true } else if (canciones > 1) cancionesTemporizador = canciones
        encadenar(); publicar()
    }

    private fun contarCancionTemporizador() {
        if (cancionesTemporizador <= 0) return
        if (--cancionesTemporizador <= 1) { cancionesTemporizador = 0; finPista = true; porCanciones = true; recienUltima = true }
    }
    /** La cuenta acaba de llegar a la última: esa aún tiene que sonar entera. */
    private var recienUltima = false
    private fun terminarFinPista(): Boolean {
        if (recienUltima) { recienUltima = false; return false }
        quitarTemporizador()
        return true
    }

    // ---------- Lo escuchado ----------

    /** Cada 5 s sonando: suma el tiempo a la canción (cuenta como reproducción a los 10 s) y recuerda por dónde van las largas. */
    private suspend fun contarEscucha() {
        var id: String? = null
        var ms = 0L
        while (true) {
            delay(CUENTA_MS)
            val c = cola.actual ?: continue
            if (!_estado.value.reproduciendo || activa?.listo != true) continue
            if (c.id != id) { id = c.id; ms = 0 }
            ms += CUENTA_MS
            adelantar()
            entorno.escuchado(c, CUENTA_MS, nueva = ms == 2 * CUENTA_MS)
            val dur = duracion()
            if (_audio.value.recordarPosicion && dur >= LARGA_MS) entorno.guardar("pos_${c.id}", if (dur - posicion() < 15_000) "" else posicion().toString())
        }
    }

    // ---------- Preescucha de una transición y trozos de «Descubrir» ----------

    /*
     * Otras dos platinas tocan el final de una canción y la entrada de la otra con las mismas curvas que la mezcla de verdad. La
     * cola no se toca: lo que sonaba se queda en pausa y sigue al acabar.
     */
    private val _preescucha = MutableStateFlow<Float?>(null)
    override val preescucha: StateFlow<Float?> = _preescucha.asStateFlow()
    private var preA: Platina? = null
    private var preB: Platina? = null
    private var tareaPreescucha: Job? = null
    private var seguirTrasPreescucha = false

    private fun pausarPorPreescucha() {
        tareaPreescucha?.cancel(); tareaPreescucha = null
        cortarFundido()
        if (_estado.value.reproduciendo) { seguirTrasPreescucha = true; activa?.mpv?.poner("pause", "yes"); publicar() }
    }
    private fun Platina.suena(c: Cancion, desdeMs: Long) { nivel = 0.0; volumen(); mpv.poner("loop-file", "no"); cargar(c, desdeMs, pausa = true) }
    private suspend fun esperar(vararg p: Platina): Boolean {
        var ms = 0
        while (p.any { !it.listo && !it.fallo } && ms < 8_000) { delay(20); ms += 20 }
        return p.all { it.listo && !it.fallo }
    }

    override fun preescuchar(de: Cancion, a: Cancion, t: Transicion) = hacer {
        if (!ReglasRed.preescuchaPermitida(entorno.ahorro(), listOf(de, a))) return@hacer
        pausarPorPreescucha()
        val n = if (t.estilo == EstiloTransicion.CORTE) CORTE_CON_PUNTOS_MS else t.solapeMs
        val durA = de.duracionMs.takeIf { it > 0 } ?: Long.MAX_VALUE
        val inicio = minOf(t.inicioEn(durA), durA - n).coerceAtLeast(0)
        val antes = minOf(PREESCUCHA_MS, inicio)
        val total = (antes + n + PREESCUCHA_MS).toFloat()
        val curvas = t.curvasEfectivas()
        val pa = preA ?: Platina(true).also { preA = it }
        val pb = preB ?: Platina(true).also { preB = it }
        pa.ponerCarriles(curvas.graves.usado || curvas.filtro.usado); pb.ponerCarriles(curvas.graves.usado || curvas.filtro.usado)
        pa.suena(de, inicio - antes); pb.suena(a, t.entradaEn(a.duracionMs))
        _preescucha.value = 0f
        tareaPreescucha = ambito.launch {
            val factor = if (_audio.value.igualarTempo && t.estilo != EstiloTransicion.CORTE && n >= 2_000) IgualarTempo.factor(analisis?.guardado(de.id)?.bpm, analisis?.guardado(a.id)?.bpm) else null
            if (!esperar(pa, pb)) { acabarPreescucha(true); return@launch }
            fun poner(x: Float) {
                pa.nivel = curvas.volumen.saleEn(x).toDouble(); pb.nivel = curvas.volumen.entraEn(x).toDouble(); pa.volumen(); pb.volumen()
                pa.carriles(curvas, x, true); pb.carriles(curvas, x, false)
                factor?.let { val (vs, ve) = IgualarTempo.velocidades(it, x); pa.ritmo(vs); pb.ritmo(ve) }
            }
            poner(0f)
            pa.mpv.poner("pause", "no")
            val desde = System.nanoTime()
            fun progreso() { _preescucha.value = ((System.nanoTime() - desde) / 1_000_000 / total).coerceIn(0f, 1f) }
            fun pos() = if (pa.acabada) Long.MAX_VALUE else pa.mpv.ms("time-pos") ?: 0
            while (pos() < inicio) { progreso(); delay(20) }
            pb.mpv.poner("pause", "no")
            while (true) { val x = (pos() - inicio) / n.toFloat(); if (x >= 1f) break; poner(x.coerceAtLeast(0f)); progreso(); delay(20) }
            pa.parar(); pb.ritmo(1f); pb.ponerCarriles(false)
            var queda = PREESCUCHA_MS
            while (queda > 0 && !pb.acabada) { pb.nivel = minOf(1.0, queda / 600.0); pb.volumen(); progreso(); delay(20); queda -= 20 }
            acabarPreescucha(true)
        }
    }

    override fun detenerPreescucha() = hacer { tareaPreescucha?.cancel(); acabarPreescucha(true) }

    private fun acabarPreescucha(seguir: Boolean) {
        tareaPreescucha = null
        // Se sueltan: solo hacen falta con el editor o «Descubrir» delante.
        listOfNotNull(preA, preB).forEach { p -> p.parar(); thread(isDaemon = true) { p.mpv.close() } }
        preA = null; preB = null
        _preescucha.value = null
        if (seguir && seguirTrasPreescucha) { activa?.mpv?.poner("pause", "no"); publicar() }
        seguirTrasPreescucha = false
    }

    override fun escucharFragmento(cancion: Cancion, desdeMs: Long, duracionMs: Long) = hacer {
        if (!ReglasRed.preescuchaPermitida(entorno.ahorro(), listOf(cancion))) return@hacer
        pausarPorPreescucha()
        val p = preA ?: Platina(true).also { preA = it }
        val dur = cancion.duracionMs.takeIf { it > 0 } ?: Long.MAX_VALUE
        val desde = desdeMs.coerceIn(0, (dur - 5_000).coerceAtLeast(0))
        val largo = (minOf(desde + duracionMs, dur) - desde).coerceAtLeast(1_000).toFloat()
        val suena = entorno.preferirLocal(cancion)
        p.suena(suena, desde)
        _preescucha.value = 0f
        tareaPreescucha = ambito.launch {
            if (!esperar(p)) { _preescucha.value = null; return@launch }
            p.mpv.poner("pause", "no")
            // Entra y sale suave y, al acabar, vuelve a empezar mientras la tarjeta siga a la vista.
            while (true) {
                val pos = ((p.mpv.ms("time-pos") ?: desde) - desde).toFloat()
                if (p.acabada) p.suena(suena, desde).also { esperar(p); p.mpv.poner("pause", "no") }
                else if (pos >= largo) p.saltar(desde)
                else { p.nivel = minOf(pos / 400f, (largo - pos) / 1_500f).coerceIn(0f, 1f).toDouble(); p.volumen(); _preescucha.value = (pos / largo).coerceIn(0f, 1f) }
                delay(30)
            }
        }
    }
    override fun pausarFragmento(pausa: Boolean) = hacer { preA?.mpv?.poner("pause", if (pausa) "yes" else "no") }

    /** Se corrigieron datos de canciones: la cola los toma sin cortar lo que suena. */
    fun actualizarCanciones(porId: Map<String, Cancion>) = hacer { cola = cola.conDatos { porId[it.id] ?: it }; publicar() }

    fun cerrar() {
        runBlocking { withContext(hilo) { fundido?.cancel() } }
        ambito.cancel()
        listOfNotNull(activa, otra, preA, preB).forEach { it.mpv.close() }
    }

    companion object {
        /** Por el nombre que le da Windows. */
        fun tipoDe(nombre: String): TipoSalida = nombre.lowercase().let { n ->
            when {
                "bluetooth" in n || "buds" in n || "airpods" in n || "hands-free" in n -> TipoSalida.BLUETOOTH
                "usb" in n || "dac" in n -> TipoSalida.USB
                "auricular" in n || "headphone" in n || "headset" in n || "cascos" in n -> TipoSalida.CABLE
                else -> TipoSalida.ALTAVOZ
            }
        }
        val esWindows = System.getProperty("os.name").orEmpty().startsWith("Windows")
        private const val MAX_COLA = 5_000
        private const val MAX_SALTOS = 5
        private const val ANTES_MS = 8_000L
        private const val PASO_FUNDIDO_MS = 30L
        private const val CORTE_CON_PUNTOS_MS = 120L
        private const val PREESCUCHA_MS = 5_000L
        private const val CUENTA_MS = 5_000L
        private const val REINTENTO_ADELANTO_MS = 60_000L
        private const val LARGA_MS = 20 * 60_000L

        /** mpv para música: sin vídeo ni ventana, sin guiones ni archivos de configuración, y con poca memoria reservada. */
        private val OPCIONES = mapOf(
            "vid" to "no", "vo" to "null", "force-window" to "no", "audio-display" to "no", "config" to "no", "load-scripts" to "no", "ytdl" to "no",
            "osc" to "no", "terminal" to "no", "idle" to "yes", "sub-auto" to "no", "audio-file-auto" to "no", "cover-art-auto" to "no",
            "gapless-audio" to "weak", "prefetch-playlist" to "yes", "audio-pitch-correction" to "yes",
            "cache" to "yes", "demuxer-max-bytes" to "12MiB", "demuxer-max-back-bytes" to "4MiB",
            "audio-client-name" to "Ignis Tube", "media-controls" to "yes", "input-default-bindings" to "yes", "input-media-keys" to "yes",
        )
    }
}
