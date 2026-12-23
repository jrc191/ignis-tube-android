package dev.arranque.musica.escritorio.motor

import dev.arranque.musica.domain.AjustesAudio
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.CurvaFundido
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.Origen
import dev.arranque.musica.domain.RadioAutomatica
import dev.arranque.musica.domain.Repetir
import dev.arranque.musica.domain.ReproductorControl
import dev.arranque.musica.domain.Transicion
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

    private var cola = ColaReproduccion.VACIA.conAleatorio(entorno.leer("aleatorio") == "true")
    private var repetir = Repetir.entries.firstOrNull { it.name == entorno.leer("repetir") } ?: Repetir.NO
    private var salida = entorno.leer("salida")
    private var velocidad = 1f
    private var puntoA = -1L
    private var puntoB = -1L

    /** Un mpv y lo que tiene cargado. */
    private inner class Platina {
        val mpv = Mpv(OPCIONES + opcionesExtra + inicial(), listOf("pause", "duration", "audio-params/samplerate", "audio-device-list", "paused-for-cache")) { e -> ambito.launch { alEvento(this@Platina, e) } }
        /** Id de lo que suena o está cargado, y de lo que va detrás en la lista de mpv. */
        var cargada: String? = null
        var encadenada: String? = null
        var listo = false
        /** Salto pedido antes de que se abriera: se hace en cuanto se abra (-1 = ninguno). */
        var saltoMs = -1L
        /** 0 a 1: el fundido de esta platina. */
        var nivel = 1.0

        fun cargar(c: Cancion, desdeMs: Long, pausa: Boolean) {
            cargada = c.id; encadenada = null; listo = false; saltoMs = -1
            mpv.poner("pause", if (pausa) "yes" else "no")
            mpv.poner("force-media-title", titulo(c))
            mpv.poner("start", if (desdeMs > 0) "%.3f".format(java.util.Locale.ROOT, desdeMs / 1000.0) else "none")
            mpv.orden("loadfile", entorno.direccion(c), "replace")
        }
        fun saltar(ms: Long) { if (listo) mpv.orden("seek", "%.3f".format(java.util.Locale.ROOT, ms / 1000.0), "absolute") else saltoMs = ms }
        fun parar() { mpv.orden("stop"); cargada = null; encadenada = null; listo = false }
        fun volumen() = mpv.poner("volume", FiltrosMpv.volumen(Math.pow(_volumen.value / 100.0, 3.0) * nivel * factorTemporizador))
    }

    private fun titulo(c: Cancion) = if (c.artista.isBlank()) c.titulo else "${c.artista} — ${c.titulo}"

    private fun inicial(): Map<String, String> = buildMap {
        put("volume", FiltrosMpv.volumen(Math.pow(_volumen.value / 100.0, 3.0)))
        val a = _audio.value
        FiltrosMpv.cadena(a).takeIf { it.isNotEmpty() }?.let { put("af", it) }
        put("replaygain", FiltrosMpv.replayGain(a.normalizacion))
        if (a.bitPerfectUsb) put("audio-exclusive", "yes")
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
        // Teclas de medios y tarjeta de Windows: mpv las recibe y las devuelve como mensajes.
        it.mpv.orden("keybind", "NEXT", "script-message siguiente"); it.mpv.orden("keybind", "PREV", "script-message anterior")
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
            // Un final que llega cuando ya se ha pedido otra canción es de la anterior.
            is EventoMpv.Fin -> if (p === activa) { if (e.error != null || p.listo) alAcabar(p, e.error) } else if (e.error != null) { p.cargada = null; preparada = null; sinFundirPara = cola.actual?.id }
            is EventoMpv.Cambio -> if (p === activa) { if (e.propiedad == "audio-device-list") leerSalidas(p) else publicar() }
            is EventoMpv.Mensaje -> when (e.texto) { "siguiente" -> pasar(false); "anterior" -> irAnterior() }
        }
    }

    private var saltosSeguidos = 0

    private fun alAcabar(p: Platina, error: String?) {
        if (error != null) {
            val c = cola.actual
            // Si lo que falló es la encadenada, mpv ya había pasado a ella.
            // En pausa (la cola de la última vez, recién abierta la app) no se salta: al darle a reproducir se vuelve a intentar.
            if (p.mpv.leer("pause") == "yes") { p.parar(); publicar(); return }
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
        if (p.encadenada == c.id) {
            // mpv ya la está abriendo: solo hay que apuntarlo.
            cola = cola.en(sig)
            p.cargada = c.id; p.encadenada = null; p.listo = false
            p.mpv.poner("force-media-title", titulo(c))
            limpiarBucle(); publicar()
        } else irA(sig)
    }

    private fun prepararSiguienteEnPausa() {
        cola.siguiente(if (repetir == Repetir.UNA) Repetir.NO else repetir)?.let { irA(it, pausa = true) } ?: publicar()
    }

    /** Pone detrás, en la lista de mpv, la canción que toca; o quita la que ya no toca. */
    private fun encadenar() {
        val p = activa ?: return
        if (!p.listo) return
        val sig = cola.siguiente(repetir)?.takeIf { repetir != Repetir.UNA && _audio.value.fundidoSeg == 0 && !finPista }?.let { cola.canciones[it] }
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
        cola = ColaReproduccion.de(canciones.take(MAX_COLA), indice, cola.aleatorio)
        radioPara = null; saltosSeguidos = 0
        irA(cola.indice)
        guardarCola()
    }

    /** La cola de la sesión anterior, en pausa donde se quedó. */
    fun restaurar(canciones: List<Cancion>, indice: Int, posicionMs: Long) = hacer {
        if (canciones.isEmpty() || cola.canciones.isNotEmpty()) return@hacer
        cola = ColaReproduccion.de(canciones, indice, cola.aleatorio)
        irA(cola.indice, posicionMs, pausa = true)
    }

    private fun trasCambiarCola() { encadenar(); olvidarPreparada(); publicar(); guardarCola(); quizaRadio() }

    override fun anadirALaCola(cancion: Cancion, tras: Boolean) = hacer {
        if (cola.canciones.isEmpty()) { cola = ColaReproduccion.de(listOf(cancion), 0, cola.aleatorio); irA(0); guardarCola(); return@hacer }
        cola = cola.insertar(if (tras) cola.indice + 1 else cola.canciones.size, listOf(cancion)); trasCambiarCola()
    }
    override fun insertarEnCola(posicion: Int, cancion: Cancion) = hacer { cola = cola.insertar(posicion, listOf(cancion)); trasCambiarCola() }
    override fun moverEnCola(desde: Int, hasta: Int) = hacer { cola = cola.mover(desde, hasta); trasCambiarCola() }
    override fun limpiarCola() = hacer { cola = cola.soloActual(); trasCambiarCola() }
    override fun quitarDeCola(indice: Int) = hacer {
        val era = indice == cola.indice
        cola = cola.quitar(indice)
        if (cola.actual == null) { cortarFundido(); activa?.parar() } else if (era) irA(cola.indice, pausa = !_estado.value.reproduciendo)
        trasCambiarCola()
    }

    private fun guardarCola() { alCambiarCola?.invoke(cola.canciones, cola.indice) }
    /** La app la guarda para la próxima vez. */
    var alCambiarCola: ((List<Cancion>, Int) -> Unit)? = null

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

    // ---------- Fundido entre canciones ----------

    private var sinFundirPara: String? = null

    /** Un paso: prepara la siguiente o empieza el fundido. Devuelve cuánto esperar al próximo (ms). */
    private fun paso(): Long {
        val p = activa ?: return 1_000
        val seg = _audio.value.fundidoSeg
        val quieto = 1_000L
        if (seg <= 0 || fundido?.isActive == true || !_estado.value.reproduciendo || !p.listo || repetir == Repetir.UNA || finPista || puntoB >= 0) return quieto
        if (cola.actual?.id == sinFundirPara) return quieto
        val sig = cola.siguiente(repetir) ?: return quieto
        val dur = duracion()
        val n = seg * 1_000L
        if (dur <= 2 * n) return quieto
        val queda = ((dur - posicion()) / velocidad).toLong()
        val c = cola.canciones[sig]
        if (queda in 1 until n + ANTES_MS && preparada != c.id) {
            val o = otra ?: Platina().also { otra = it }
            o.nivel = 0.0; o.volumen()
            o.mpv.poner("loop-file", "no")
            o.cargar(c, 0, pausa = true)
            preparada = c.id
        }
        if (queda in 1..n && preparada == c.id && otra?.listo == true) { fundir(sig, queda); return quieto }
        return if (queda < n + 2_000) 50 else (queda - n - ANTES_MS + 100).coerceIn(50, quieto)
    }

    private fun fundir(indice: Int, duracionMs: Long) {
        val sale = activa ?: return
        val entra = otra ?: return
        contarCancionTemporizador()
        activa = entra; otra = sale
        preparada = null
        cola = cola.en(indice)
        limpiarBucle()
        entra.mpv.poner("pause", "no")
        publicar(); guardarCola(); quizaRadio()
        fundido = ambito.launch {
            var t = 0f
            try {
                while (t < 1f) {
                    entra.nivel = CurvaFundido.entrada(t).toDouble(); sale.nivel = CurvaFundido.salida(t).toDouble()
                    entra.volumen(); sale.volumen()
                    delay(PASO_FUNDIDO_MS)
                    if (_estado.value.reproduciendo) t += PASO_FUNDIDO_MS / duracionMs.toFloat()
                }
            } finally {
                entra.nivel = 1.0; entra.volumen()
                sale.parar()
            }
        }
    }

    private fun cortarFundido() {
        fundido?.cancel(); fundido = null
        olvidarPreparada()
        otra?.parar()
        activa?.let { it.nivel = 1.0; it.volumen() }
    }

    private fun olvidarPreparada() {
        val sig = cola.siguiente(repetir)?.let { cola.canciones[it].id }
        if (preparada != null && preparada != sig) { preparada = null; if (fundido?.isActive != true) otra?.parar() }
    }

    // ---------- Radio al acabar la cola ----------

    private var radioPara: String? = null

    private fun quizaRadio() {
        if (!RadioAutomatica.toca(true, cola.siguiente(repetir) != null, repetir != Repetir.NO)) return
        val semilla = RadioAutomatica.semilla(cola.canciones, cola.indice) ?: return
        if (radioPara == semilla.id) return
        radioPara = semilla.id
        ambito.launch {
            val propuestas = try { withContext(Dispatchers.IO) { entorno.radio(semilla) } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { radioPara = null; emptyList() }
            // Mientras se pedía pudo cambiar la cola.
            if (cola.siguiente(repetir) != null) return@launch
            val nuevas = RadioAutomatica.nuevas(cola.canciones, propuestas)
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
                p.mpv.poner("af", FiltrosMpv.cadena(a))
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
    }

    /** Pide a mpv las salidas que hay, aunque aún no haya sonado nada. */
    fun buscarSalidas() = hacer { leerSalidas(platina()) }

    fun fijarSalidaDe(id: String?) = hacer {
        salida = id?.takeIf { it != "auto" }
        entorno.guardar("salida", salida.orEmpty())
        for (p in listOfNotNull(activa, otra)) p.mpv.poner("audio-device", salida ?: "auto")
        publicar()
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
            entorno.escuchado(c, CUENTA_MS, nueva = ms == 2 * CUENTA_MS)
            val dur = duracion()
            if (_audio.value.recordarPosicion && dur >= LARGA_MS) entorno.guardar("pos_${c.id}", if (dur - posicion() < 15_000) "" else posicion().toString())
        }
    }

    // ---------- Mezcla y preescucha: aún no están en Windows ----------

    override fun recargarTransiciones() {}
    override fun fijarMezclaAutomatica(activa: Boolean) {}
    override val preescucha: StateFlow<Float?> = MutableStateFlow(null)
    override fun preescuchar(de: Cancion, a: Cancion, t: Transicion) {}
    override fun detenerPreescucha() {}
    override fun escucharFragmento(cancion: Cancion, desdeMs: Long, duracionMs: Long) {}
    override fun pausarFragmento(pausa: Boolean) {}

    /** Se corrigieron datos de canciones: la cola los toma sin cortar lo que suena. */
    fun actualizarCanciones(porId: Map<String, Cancion>) = hacer { cola = cola.conDatos { porId[it.id] ?: it }; publicar() }

    fun cerrar() {
        runBlocking { withContext(hilo) { fundido?.cancel() } }
        ambito.cancel()
        activa?.mpv?.close(); otra?.mpv?.close()
    }

    companion object {
        val esWindows = System.getProperty("os.name").orEmpty().startsWith("Windows")
        private const val MAX_COLA = 5_000
        private const val MAX_SALTOS = 5
        private const val ANTES_MS = 8_000L
        private const val PASO_FUNDIDO_MS = 30L
        private const val CUENTA_MS = 5_000L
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
