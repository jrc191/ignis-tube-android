package dev.arranque.musica.escritorio.red

import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.Letra
import dev.arranque.musica.domain.ListaReproduccion
import dev.arranque.musica.domain.Origen
import dev.arranque.musica.escritorio.datos.Biblioteca
import dev.arranque.musica.escritorio.motor.MotorEscritorio
import dev.arranque.musica.red.BibliotecaRed
import dev.arranque.musica.red.CambiosReproductor
import dev.arranque.musica.red.CancionMando
import dev.arranque.musica.red.ClienteRed
import dev.arranque.musica.red.ColaTele
import dev.arranque.musica.red.ContratoRed
import dev.arranque.musica.red.EnlaceSesion
import dev.arranque.musica.red.EstadoTeleRed
import dev.arranque.musica.red.MandoReproductor
import dev.arranque.musica.red.OrdenRed
import dev.arranque.musica.red.SesionVista
import dev.arranque.musica.tele.ClienteMovil
import dev.arranque.musica.tele.ErrorMovil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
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
import kotlinx.serialization.Serializable
import java.io.File
import java.io.IOException
import java.util.UUID

/** El móvil emparejado y la llave que dio. */
@Serializable
data class Emparejado(val id: String, val nombre: String, val host: String, val puerto: Int, val token: String) {
    val base: String get() = ClienteRed.base(host, puerto)
}

enum class Conexion { SIN_EMPAREJAR, BUSCANDO, CONECTADO, SIN_PERMISO }

/** Una lista del móvil con sus canciones. */
@Serializable
private data class ListaMovil(val id: Long, val nombre: String, val descripcion: String, val canciones: List<CancionMando>)

@Serializable
private data class CopiaMovil(val biblioteca: BibliotecaRed, val listas: List<ListaMovil>)

/**
 * La unión con el móvil por la red de casa. El móvil es el servidor (el mismo que usa la tele) y este PC, su cliente:
 *  - pregunta sin parar qué le ordenan y lo hace en [motor] ([escuchar]);
 *  - le cuenta qué suena aquí ([contar]);
 *  - sigue la sesión de todos los aparatos, que lleva el móvil ([seguir]), y les manda órdenes ([ordenar], [pasar]);
 *  - copia su biblioteca y sus listas ([copiar]).
 * Nada sale de la red de casa.
 */
class SincroniaMovil(private val ambito: CoroutineScope, private val b: Biblioteca, private val motor: MotorEscritorio, carpeta: File, private val nombrePc: String) : EnlaceSesion {
    private val json = ContratoRed.json
    private val copia = File(carpeta, "movil.json")
    override val yo = b.ajuste("pcId") ?: UUID.randomUUID().toString().also { b.fijarAjuste("pcId", it) }

    private val _emparejado = MutableStateFlow(b.ajuste("emparejado")?.takeIf { it.isNotEmpty() }?.let { try { json.decodeFromString(Emparejado.serializer(), it) } catch (_: Exception) { null } })
    val emparejado: StateFlow<Emparejado?> = _emparejado.asStateFlow()
    private val _conexion = MutableStateFlow(if (_emparejado.value == null) Conexion.SIN_EMPAREJAR else Conexion.BUSCANDO)
    val conexion: StateFlow<Conexion> = _conexion.asStateFlow()
    private val _vista = MutableStateFlow<SesionVista?>(null)
    /** Los aparatos conectados y lo que suena en ellos; null sin móvil o si su app no la conoce todavía. */
    override val vista: StateFlow<SesionVista?> = _vista.asStateFlow()
    private val _avisos = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val avisos: SharedFlow<String> = _avisos
    private val _sinActualizar = MutableStateFlow(false)
    /** El móvil está conectado, pero su app es anterior a esta función. */
    val sinActualizar: StateFlow<Boolean> = _sinActualizar.asStateFlow()
    private val _canciones = MutableStateFlow<List<Cancion>>(emptyList())
    val canciones: StateFlow<List<Cancion>> = _canciones.asStateFlow()
    private val _listas = MutableStateFlow<List<ListaReproduccion>>(emptyList())
    val listas: StateFlow<List<ListaReproduccion>> = _listas.asStateFlow()
    private var deLista: Map<Long, List<Cancion>> = emptyMap()

    fun iniciar() {
        ambito.launch(Dispatchers.IO) { leerCopia() }
        ambito.launch(Dispatchers.IO) { escuchar() }
        ambito.launch(Dispatchers.IO) { contar() }
        ambito.launch(Dispatchers.IO) { seguir() }
        // Un corte corto (el móvil cambia de antena, se duerme un momento) no deshace la sesión.
        ambito.launch {
            conexion.collectLatest { c ->
                if (c == Conexion.CONECTADO) return@collectLatest
                if (c == Conexion.BUSCANDO) delay(CORTE_MS)
                if (_vista.value?.sesion?.let { it.activo != null && it.activo != yo } == true) _avisos.tryEmit("Se ha perdido la conexión con el móvil")
                _vista.value = null
            }
        }
        ambito.launch(Dispatchers.IO) { while (true) { esperarConexion(); copiar(); withTimeoutOrNull(CADA_COPIA_MS) { copiarYa.receive() } } }
    }

    private fun cliente(): ClienteMovil? = _emparejado.value?.let { ClienteMovil(it.base, it.token) }

    /** Dirección y cabeceras del audio de una canción del móvil. */
    fun audio(id: String): Pair<String, Map<String, String>>? {
        val e = _emparejado.value ?: return null
        return (e.base + ContratoRed.Rutas.audio(id)) to ClienteMovil(e.base, e.token).cabeceras()
    }
    fun portada(id: String, lado: Int): Pair<String, Map<String, String>>? = cliente()?.takeIf { _conexion.value == Conexion.CONECTADO }?.let { it.urlPortada(id, lado) to it.cabeceras() }
    suspend fun letra(c: Cancion): Letra? = withContext(Dispatchers.IO) { cliente()?.letra(c.uri.removePrefix(Biblioteca.ESQUEMA_MOVIL))?.aDominio() }
    fun cancionesDe(lista: Long): List<Cancion> = deLista[lista].orEmpty()

    // ---------- Emparejar ----------

    /** Empareja con el código que enseña el móvil. Lanza [IOException] con el mensaje para enseñar. */
    suspend fun emparejar(host: String, puerto: Int, codigo: String) = withContext(Dispatchers.IO) {
        val c = ClienteMovil(ClienteRed.base(host, puerto), null)
        val info = try { c.info() } catch (e: ErrorMovil) { throw e } catch (e: IOException) {
            throw IOException("No responde $host. Comprueba que el móvil está en la misma Wi-Fi y con «Compartir» activado.", e)
        }
        if (!ClienteRed.compatible(info.version)) throw IOException("Ese móvil usa otra versión de Ignis: actualiza las dos apps.")
        val e = Emparejado(info.id, info.nombre, host, puerto, c.emparejar(ClienteRed.limpiarCodigo(codigo), nombrePc))
        guardar(e)
        _conexion.value = Conexion.BUSCANDO
        copiarYa.trySend(Unit); contarYa.trySend(Unit)
    }

    private fun guardar(e: Emparejado?) {
        b.fijarAjuste("emparejado", e?.let { json.encodeToString(Emparejado.serializer(), it) }.orEmpty())
        _emparejado.value = e
    }

    fun olvidar() {
        guardar(null)
        _conexion.value = Conexion.SIN_EMPAREJAR
        _vista.value = null
        _canciones.value = emptyList(); _listas.value = emptyList(); deLista = emptyMap()
        copia.delete()
    }

    // ---------- Conexión ----------

    private suspend fun esperarConexion() { _conexion.first { it == Conexion.CONECTADO } }

    private fun conectado() {
        if (_emparejado.value == null || _conexion.value == Conexion.CONECTADO) return
        _conexion.value = Conexion.CONECTADO
        contarYa.trySend(Unit)   // para salir enseguida entre los aparatos
    }

    /** Apunta que el móvil no contesta y espera; mientras, lo busca por si ha cambiado de dirección. */
    private suspend fun perdido(e: IOException, busca: Boolean = false) {
        if (_emparejado.value == null) return
        if (e is ErrorMovil && e.sinPermiso) { _conexion.value = Conexion.SIN_PERMISO; delay(30_000); return }
        _conexion.value = Conexion.BUSCANDO
        if (busca) {
            val e2 = _emparejado.value ?: return
            BuscadorRed.buscar().firstOrNull { it.id == e2.id }?.let { v ->
                if (v.host != e2.host || v.puerto != e2.puerto) guardar(e2.copy(host = v.host, puerto = v.puerto, nombre = v.nombre))
            }
        }
        delay(4_000)
    }

    // ---------- Lo que le piden a este PC ----------

    private suspend fun escuchar() {
        var desde = -1L
        var base: String? = null
        while (true) {
            val e = _emparejado.first { it != null } ?: continue
            if (e.base != base) { base = e.base; desde = -1 }
            try {
                val r = ClienteMovil(e.base, e.token).mando(yo, desde, if (desde < 0) 0 else ESPERA_MS)
                conectado()
                if (desde >= 0) r.ordenes.forEach { hacer(it) }
                // Si el móvil se reinició, sus números empiezan de nuevo.
                desde = r.ultima
                if (r.ordenes.isNotEmpty()) contarYa.trySend(Unit)
            } catch (x: IOException) {
                desde = -1
                perdido(x, busca = true)
            }
        }
    }

    private suspend fun hacer(o: OrdenRed) {
        // Las que no son de YouTube pueden ser de este PC (el móvil devuelve su propia cola) o del móvil.
        val propias = b.porIds(o.canciones.filter { it.videoId == null }.map { it.id }).associateBy { it.id }
        val suyas = _canciones.value.associateBy { it.id }
        MandoReproductor.aplicar(o, motor, { m -> if (m.videoId != null) m.aDominio(null) else propias[m.id] ?: suyas[m.id] ?: delMovil(m) }, motor::fijarVolumen)
    }

    /** Una canción de las que manda el móvil, para oírla aquí. */
    private fun delMovil(m: CancionMando): Cancion? = if (m.videoId != null) m.aDominio(null) else m.aDominio("http://movil")?.copy(uri = Biblioteca.ESQUEMA_MOVIL + m.id)

    // ---------- Contarle qué suena aquí ----------

    private val contarYa = Channel<Unit>(Channel.CONFLATED)

    private suspend fun contar() {
        val cambios = CambiosReproductor()
        ambito.launch { motor.estado.collect { if (cambios.hay(it, System.currentTimeMillis())) contarYa.trySend(Unit) } }
        ambito.launch { motor.volumen.collect { contarYa.trySend(Unit) } }
        var firmaEnviada = 0
        var enviadaMs = 0L
        while (true) {
            withTimeoutOrNull(if (motor.estado.value.reproduciendo) 3_000 else 8_000) { contarYa.receive() }
            if (_conexion.value != Conexion.CONECTADO) { firmaEnviada = 0; continue }
            motor.refrescarPosicion()
            delay(30)   // junta los cambios que llegan seguidos y da tiempo a leer la posición
            val e = motor.estado.value
            val (trozo, indice) = ColaTele.trozo(e.cola, e.indice).let { (t, i) -> t.map(CancionMando::de) to i }
            val firma = ColaTele.firma(trozo)
            val ahora = System.currentTimeMillis()
            val conCola = firma != firmaEnviada || ahora - enviadaMs > ColaTele.REPETIR_MS
            try {
                cliente()?.estado(
                    EstadoTeleRed(
                        tele = yo, nombre = nombrePc, cancion = e.actual?.let(CancionMando::de), reproduciendo = e.reproduciendo, posicionMs = e.posicionMs, duracionMs = e.duracionMs,
                        uri = e.actual?.uri?.takeIf { it.startsWith(dev.arranque.musica.domain.UriEnLinea.ESQUEMA) },
                        cola = if (conCola) trozo else null, indiceCola = indice, firmaCola = firma, desdeCola = if (indice < 0) 0 else e.indice - indice,
                        aleatorio = e.aleatorio, repetir = e.repetir.name, volumen = motor.volumen.value, aparato = EstadoTeleRed.APARATO_PC,
                    ),
                )
                if (conCola) { firmaEnviada = firma; enviadaMs = ahora }
            } catch (_: IOException) {
                firmaEnviada = 0   // lo reintenta la siguiente vuelta
            }
        }
    }

    // ---------- La sesión ----------

    private suspend fun seguir() {
        while (true) {
            esperarConexion()
            var desde = -1L
            while (_conexion.value == Conexion.CONECTADO) {
                try {
                    val s = cliente()?.sesion(desde, if (desde < 0) 0 else ESPERA_MS)
                    _sinActualizar.value = s == null
                    if (s == null) { _vista.value = null; delay(60_000); continue }
                    desde = s.seq
                    if (_emparejado.value != null) _vista.value = SesionVista(s, System.currentTimeMillis())
                } catch (_: IOException) {
                    delay(2_000)   // de la conexión se encarga `escuchar`
                }
            }
        }
    }

    /** Las órdenes van de una en una y en orden. */
    private val ordenes = Channel<Pair<String, OrdenRed>>(Channel.UNLIMITED).also { c ->
        ambito.launch(Dispatchers.IO) { for ((para, o) in c) try { cliente()?.ordenar(para, o) } catch (_: IOException) {} }
    }
    override fun ordenar(para: String, orden: OrdenRed) { ordenes.trySend(para to orden) }

    /** Pasa lo que suena al aparato `a`, por donde va. false si allí no se puede oír. */
    suspend fun pasar(a: String): Boolean = withContext(Dispatchers.IO) { cliente()?.pasar(a) == true }

    override fun ver(c: CancionMando): Cancion =
        (if (c.videoId == null) _canciones.value.firstOrNull { it.id == c.id } else null) ?: delMovil(c)
            ?: Cancion(c.id, "remota:${c.id}", c.titulo, c.artista, c.album, c.duracionMs, 0, "", "", null)

    /** Los archivos de este PC no se pueden oír en los demás aparatos: se quitan y se avisa. */
    override fun transferibles(canciones: List<Cancion>): List<Cancion> {
        val valen = canciones.filter { it.origen == Origen.YOUTUBE || it.uri.startsWith(Biblioteca.ESQUEMA_MOVIL) }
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

    // ---------- Su biblioteca ----------

    private val copiarYa = Channel<Unit>(Channel.CONFLATED)
    private var biblioteca: BibliotecaRed? = null

    fun refrescar() { copiarYa.trySend(Unit) }

    private fun leerCopia() {
        if (_emparejado.value == null || !copia.isFile) return
        try { copia.readText().let { json.decodeFromString(CopiaMovil.serializer(), it) }.let(::poner) } catch (_: Exception) {}
    }

    private fun poner(c: CopiaMovil) {
        biblioteca = c.biblioteca
        val canciones = c.biblioteca.canciones.map { it.aDominio("http://movil").copy(uri = Biblioteca.ESQUEMA_MOVIL + it.id, carpeta = Biblioteca.CARPETA_MOVIL) }
        val porId = canciones.associateBy { it.id }
        deLista = c.listas.associate { l -> l.id to l.canciones.mapNotNull { m -> porId[m.id] ?: delMovil(m) } }
        _canciones.value = canciones
        _listas.value = c.listas.map { l -> deLista.getValue(l.id).let { s -> ListaReproduccion(l.id, l.nombre, s.size, s.sumOf { it.duracionMs }, l.descripcion, portadaUri = s.firstOrNull()?.uri) } }
    }

    private suspend fun copiar() {
        val c = cliente() ?: return
        try {
            val nueva = ClienteRed.aplicar(biblioteca, c.canciones(ClienteRed.desde(biblioteca)))
            val porId = nueva.canciones.associateBy { it.id }
            val listas = c.listas().map { l ->
                val d = c.lista(l.id)
                val yt = d.deYouTube.associateBy { it.id }
                ListaMovil(l.id, l.nombre, l.descripcion, d.canciones.mapNotNull { i -> yt[i] ?: porId[i]?.let { CancionMando(it.id, it.titulo, it.artista, it.album, it.duracionMs) } })
            }
            val todo = CopiaMovil(nueva, listas)
            if (todo.biblioteca.rev != biblioteca?.rev || listas.map { it.canciones.size to it.nombre } != _listas.value.map { it.canciones to it.nombre }) {
                val tmp = File(copia.path + ".tmp")
                tmp.writeText(json.encodeToString(CopiaMovil.serializer(), todo))
                java.nio.file.Files.move(tmp.toPath(), copia.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            }
            poner(todo)
        } catch (_: IOException) {
            // Se reintenta en la próxima copia; mientras, vale la de antes.
        }
    }

    private companion object {
        const val ESPERA_MS = 20_000L
        const val CORTE_MS = 12_000L
        const val CADA_COPIA_MS = 10 * 60_000L
    }
}
