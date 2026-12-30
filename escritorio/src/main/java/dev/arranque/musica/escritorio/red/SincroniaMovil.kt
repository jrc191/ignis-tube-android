package dev.arranque.musica.escritorio.red

import android.content.SharedPreferences
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.Origen
import dev.arranque.musica.escritorio.motor.MotorEscritorio
import dev.arranque.musica.red.CambiosReproductor
import dev.arranque.musica.red.CancionMando
import dev.arranque.musica.red.ClienteRed
import dev.arranque.musica.red.ColaTele
import dev.arranque.musica.red.ContratoRed
import dev.arranque.musica.red.Empalme
import dev.arranque.musica.red.EnlaceSesion
import dev.arranque.musica.red.EstadoTeleRed
import dev.arranque.musica.red.MandoReproductor
import dev.arranque.musica.red.OrdenRed
import dev.arranque.musica.red.RelevoRed
import dev.arranque.musica.red.SesionVista
import dev.arranque.musica.tele.ClienteMovil
import dev.arranque.musica.tele.Emparejado
import dev.arranque.musica.tele.ErrorMovil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.UUID

/** Quién lleva la sesión: el móvil o, si no está, la tele. */
class Centro(val nombre: String, base: String, token: String, val esMovil: Boolean) {
    internal val cliente = ClienteMovil(base, token)
}

enum class Conexion { SIN_EMPAREJAR, BUSCANDO, CONECTADO, SIN_PERMISO }

/**
 * La unión con el móvil por la red de casa. El móvil es el servidor (el mismo que usa la tele) y este PC, su cliente:
 *  - pregunta sin parar qué le ordenan y lo hace en [motor] ([escuchar]);
 *  - le cuenta qué suena aquí ([contar]);
 *  - sigue la sesión de todos los aparatos, que lleva el móvil ([seguir]), y les manda órdenes ([ordenar], [pasar]);
 * Si el móvil no está, la sesión la lleva la tele y el PC va a ella solo, con la llave que le dejó el móvil ([relevo]). De buscar
 * quién la lleva en cada momento ([centro]) se encarga [vigilar].
 * Su biblioteca la trae `Tele`, como en la tele. Nada sale de la red de casa.
 */
class SincroniaMovil(
    private val ambito: CoroutineScope, private val prefs: SharedPreferences, private val emparejado: StateFlow<Emparejado?>, private val motor: MotorEscritorio, private val nombrePc: String,
    /** El móvil ha aparecido en otra dirección. */
    private val alMoverse: (Emparejado) -> Unit,
    /** La canción que manda otro aparato, para oírla aquí; null si no se puede. */
    private val resolver: (CancionMando) -> Cancion?,
    /** Si el móvil también tiene su archivo. */
    private val enElMovil: (Cancion) -> Boolean = { false },
) : EnlaceSesion {
    private val json = ContratoRed.json
    override val yo = prefs.getString("id", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("id", it).apply() }

    private val _conexion = MutableStateFlow(if (emparejado.value == null) Conexion.SIN_EMPAREJAR else Conexion.BUSCANDO)
    val conexion: StateFlow<Conexion> = _conexion.asStateFlow()
    private val _vista = MutableStateFlow<SesionVista?>(null)
    /** Los aparatos conectados y lo que suena en ellos; null sin móvil o si su app no la conoce todavía. */
    override val vista: StateFlow<SesionVista?> = _vista.asStateFlow()
    private val _avisos = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val avisos: SharedFlow<String> = _avisos
    private val _sinActualizar = MutableStateFlow(false)
    /** El móvil está conectado, pero su app es anterior a esta función. */
    val sinActualizar: StateFlow<Boolean> = _sinActualizar.asStateFlow()
    fun iniciar() {
        ambito.launch {
            emparejado.collect { e ->
                if (e == null) { relevo = null; _centro.value = null; _vista.value = null; _conexion.value = Conexion.SIN_EMPAREJAR }
                else { if (_centro.value?.esMovil != false) _centro.value = null; _conexion.value = Conexion.BUSCANDO }
            }
        }
        ambito.launch(Dispatchers.IO) { vigilar() }
        ambito.launch(Dispatchers.IO) { contar() }
        // Mientras se busca quién la lleva se sigue viendo lo de antes. Si no aparece nadie, el PC va por su cuenta.
        ambito.launch {
            _centro.collectLatest { c ->
                if (c != null) return@collectLatest
                delay(CORTE_MS)
                if (_vista.value?.sesion?.let { it.activo != null && it.activo != yo } == true) _avisos.tryEmit("Se ha perdido la conexión con los demás aparatos")
                _vista.value = null
            }
        }
    }

    // ---------- Conexión ----------

    private val _centro = MutableStateFlow<Centro?>(null)
    val centro: StateFlow<Centro?> = _centro.asStateFlow()
    /** La tele que lleva la sesión si falta el móvil; la da el móvil. */
    private var relevo: RelevoRed? = prefs.getString("relevo", null)?.let { try { json.decodeFromString(RelevoRed.serializer(), it) } catch (_: Exception) { null } }
        set(v) { if (field != v) { field = v; prefs.edit().putString("relevo", v?.let { json.encodeToString(RelevoRed.serializer(), it) }).apply() } }
    /** Se escuchaba aquí en la sesión que se acaba de dejar: hay que decirlo en la nueva. */
    @Volatile private var eraActivo = false
    @Volatile private var empalme: Empalme? = null

    private suspend fun vigilar() {
        while (true) {
            val e = emparejado.first { it != null } ?: continue
            _centro.first { it == null }
            if (entrar(Centro(e.nombre, e.base, e.token, true))) {
                if (emparejado.value !== e) _centro.value?.let(::perder)   // se ha emparejado otro mientras tanto
                continue
            }
            val r = relevo
            if (r == null || !entrar(Centro(r.nombre, ClienteRed.base(r.host, r.puerto), r.clave, false))) buscar()
        }
    }

    /** Entra en la sesión si `c` la lleva ahora. */
    private suspend fun entrar(c: Centro): Boolean {
        val r = try { c.cliente.mando(yo, -1, 0) } catch (x: IOException) {
            if (c.esMovil) {
                // El móvil ha olvidado este PC: tampoco le toca seguir en la tele.
                if (x is ErrorMovil && x.sinPermiso) { relevo = null; _conexion.value = Conexion.SIN_PERMISO; delay(20_000) } else _conexion.value = Conexion.BUSCANDO
            }
            return false
        }
        if (emparejado.value == null) return false
        eraActivo = _vista.value?.sesion?.activo == yo
        empalme = Empalme(_vista.value?.sesion, System.currentTimeMillis())
        _centro.value = c
        if (c.esMovil) _conexion.value = Conexion.CONECTADO
        contarYa.trySend(Unit)   // para salir enseguida entre los aparatos
        // Cada uno con su centro: una espera que se quede colgada en el de antes no estorba en el nuevo.
        ambito.launch(Dispatchers.IO) { escuchar(c, r.ultima) }
        ambito.launch(Dispatchers.IO) { seguir(c) }
        return true
    }

    /** `c` ha dejado de contestar o ya no la lleva. */
    private fun perder(c: Centro) {
        if (_centro.compareAndSet(c, null) && c.esMovil && _conexion.value == Conexion.CONECTADO) _conexion.value = Conexion.BUSCANDO
    }

    /** Mira si el móvil o la tele han cambiado de dirección. */
    private suspend fun buscar() = coroutineScope {
        val e = emparejado.value ?: return@coroutineScope
        val m = async { BuscadorRed.buscar().firstOrNull { it.id == e.id } }
        val t = relevo?.let { r -> async { BuscadorRed.buscar(tipo = RelevoRed.TIPO_SERVICIO).firstOrNull { it.id == r.id } } }
        m.await()?.let { v -> if ((v.host != e.host || v.puerto != e.puerto) && emparejado.value === e) alMoverse(e.copy(host = v.host, puerto = v.puerto, nombre = v.nombre)) }
        t?.await()?.let { v -> relevo = relevo?.copy(host = v.host, puerto = v.puerto) }
        delay(500)
    }

    // ---------- Lo que le piden a este PC ----------

    private suspend fun escuchar(c: Centro, primera: Long) {
        var desde = primera
        while (_centro.value === c) {
            try {
                val r = c.cliente.mando(yo, desde, ESPERA_MS)
                if (_centro.value !== c) return
                r.ordenes.forEach { hacer(it) }
                desde = r.ultima
                if (r.ordenes.isNotEmpty()) contarYa.trySend(Unit)
            } catch (_: IOException) {
                return perder(c)
            }
        }
    }

    private suspend fun hacer(o: OrdenRed) {
        MandoReproductor.aplicar(o, motor, resolver, motor::fijarVolumen)
    }

    // ---------- Contarle qué suena aquí ----------

    private val contarYa = Channel<Unit>(Channel.CONFLATED)

    private suspend fun contar() {
        val cambios = CambiosReproductor()
        ambito.launch { motor.estado.collect { if (cambios.hay(it, System.currentTimeMillis())) contarYa.trySend(Unit) } }
        ambito.launch { motor.volumen.collect { contarYa.trySend(Unit) } }
        var firmaEnviada = 0
        var enviadaMs = 0L
        var aQuien: Centro? = null
        while (true) {
            withTimeoutOrNull(if (motor.estado.value.reproduciendo) 3_000 else 8_000) { contarYa.receive() }
            val c = _centro.value
            if (c !== aQuien) { aQuien = c; firmaEnviada = 0 }
            if (c == null) continue
            motor.refrescarPosicion()
            delay(30)   // junta los cambios que llegan seguidos y da tiempo a leer la posición
            val e = motor.estado.value
            val (trozo, indice) = ColaTele.trozo(e.cola, e.indice).let { (t, i) -> t.map(CancionMando::de) to i }
            val firma = ColaTele.firma(trozo)
            val ahora = System.currentTimeMillis()
            val conCola = firma != firmaEnviada || ahora - enviadaMs > ColaTele.REPETIR_MS
            try {
                val era = eraActivo
                c.cliente.estado(
                    EstadoTeleRed(
                        tele = yo, nombre = nombrePc, cancion = e.actual?.let(CancionMando::de), reproduciendo = e.reproduciendo, posicionMs = e.posicionMs, duracionMs = e.duracionMs,
                        uri = e.actual?.uri?.takeIf { it.startsWith(dev.arranque.musica.domain.UriEnLinea.ESQUEMA) },
                        cola = if (conCola) trozo else null, indiceCola = indice, firmaCola = firma, desdeCola = if (indice < 0) 0 else e.indice - indice,
                        aleatorio = e.aleatorio, repetir = e.repetir.name, volumen = motor.volumen.value, aparato = EstadoTeleRed.APARATO_PC, activo = era,
                    ),
                )
                if (era && _centro.value === c) eraActivo = false
                if (conCola) { firmaEnviada = firma; enviadaMs = ahora }
            } catch (_: IOException) {
                perder(c)   // si no contesta, se nota aquí antes que en las esperas largas
            }
        }
    }

    // ---------- La sesión ----------

    private suspend fun seguir(c: Centro) {
        var desde = -1L
        while (_centro.value === c) {
            try {
                // En el empalme se pregunta más a menudo: puede acabar sin que cambie nada.
                val enEmpalme = empalme?.abierto(System.currentTimeMillis()) == true
                val s = c.cliente.sesion(desde, if (desde < 0) 0 else if (enEmpalme) 1_000 else ESPERA_MS)
                if (_centro.value !== c) return
                if (c.esMovil) _sinActualizar.value = s == null
                if (s == null) { _vista.value = null; return }
                desde = s.seq
                s.relevo?.let { relevo = it }
                val ahora = System.currentTimeMillis()
                if (empalme?.vale(s, ahora) == false) continue
                empalme = null
                _vista.value = SesionVista(s, ahora)
            } catch (_: IOException) {
                return perder(c)
            }
        }
    }

    /** Las órdenes van de una en una y en orden. */
    private val ordenes = Channel<Pair<String, OrdenRed>>(Channel.UNLIMITED).also { c ->
        ambito.launch(Dispatchers.IO) { for ((para, o) in c) entregar(para, o) }
    }
    override fun ordenar(para: String, orden: OrdenRed) { ordenes.trySend(para to orden) }

    /** Manda la orden; si justo falta quien lleva la sesión, espera un momento a que haya otro. */
    private suspend fun entregar(para: String, o: OrdenRed) {
        val c = _centro.value
        if (c != null) try { c.cliente.ordenar(para, o); return } catch (_: IOException) { perder(c) }
        val otro = withTimeoutOrNull(REINTENTO_MS) { _centro.first { it != null } } ?: return
        try { otro.cliente.ordenar(para, o) } catch (_: IOException) {}
    }

    /** Pasa lo que suena al aparato `a`, por donde va. false si allí no se puede oír. */
    suspend fun pasar(a: String): Boolean = withContext(Dispatchers.IO) { (_centro.value ?: throw IOException("Sin conexión")).cliente.pasar(a) }

    override fun ver(c: CancionMando): Cancion = resolver(c) ?: Cancion(c.id, "remota:${c.id}", c.titulo, c.artista, c.album, c.duracionMs, 0, "", "", null)

    /** Los archivos de este PC no se pueden oír en los demás aparatos: se quitan y se avisa. */
    override fun transferibles(canciones: List<Cancion>): List<Cancion> {
        val valen = canciones.filter { it.origen == Origen.YOUTUBE || it.uri.startsWith("http://") || enElMovil(it) }
        val fuera = canciones.size - valen.size
        if (fuera > 0) _avisos.tryEmit(
            when {
                valen.isEmpty() -> "Los archivos de este PC solo se pueden oír en él"
                fuera == 1 -> "Un archivo de este PC no se puede oír en el otro aparato"
                else -> "$fuera archivos de este PC no se pueden oír en el otro aparato"
            },
        )
        return valen
    }

    private companion object {
        const val ESPERA_MS = 20_000L
        const val CORTE_MS = 20_000L
        const val REINTENTO_MS = 10_000L
    }
}
