package dev.arranque.musica.tele

import android.content.Context
import android.os.Build
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.UriEnLinea
import dev.arranque.musica.player.MotorMusica
import dev.arranque.musica.presentation.ContenedorMusica
import dev.arranque.musica.red.CancionMando
import dev.arranque.musica.red.EstadoTeleRed
import dev.arranque.musica.red.MandoReproductor
import dev.arranque.musica.red.OrdenRed
import dev.arranque.musica.red.RelevoRed
import dev.arranque.musica.red.SesionRed
import dev.arranque.musica.compartir.SesionPropia
import dev.arranque.musica.tube.Aparatos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.security.SecureRandom
import java.util.UUID

/**
 * Ignis Tube TV en la sesión de todos los aparatos. Mientras la app está abierta y el móvil está ([movil]):
 *  - le pide las órdenes para la tele (esperando a que haya alguna) y las hace con su reproductor ([escuchar]);
 *  - le cuenta qué suena aquí ([contar]);
 *  - sigue la sesión ([seguir]), para enseñar y manejar lo que suena en el móvil o en el PC.
 * Si el móvil falta, la sesión la lleva la tele ([propia]) y el PC entra en ella por el [servidor]. Cuando el móvil vuelve, se le
 * devuelve. De decidirlo se encarga [vigilar].
 */
internal object MandoTele : Aparatos.Via {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val contarYa = Channel<Unit>(Channel.CONFLATED)
    @Volatile private var iniciado = false
    private lateinit var app: Context
    private lateinit var prefs: android.content.SharedPreferences
    private lateinit var id: String
    private val nombre = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Tele"

    fun iniciar(contexto: Context) {
        if (iniciado) return
        iniciado = true
        app = contexto.applicationContext
        prefs = app.getSharedPreferences("tele_movil_id", Context.MODE_PRIVATE)
        id = prefs.getString("id", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("id", it).apply() }
        servidor = ServidorRelevo.abrir(::clave) { propia?.centro }
        ambito.launch { vigilar() }
        ambito.launch { contar() }
        // De una en una y en orden.
        ambito.launch { for ((para, o) in ordenes) entregar(para, o) }
        ambito.launch(Dispatchers.Main) { ContenedorMusica.obtener(app).sincronia.seguir { movil.value?.let { cliente(it) to it.id } } }
        // Lo que se toca en la tele se cuenta enseguida: los demás aparatos lo están viendo.
        ambito.launch(Dispatchers.Main) {
            MotorMusica.obtener(app).estado.map { listOf(it.actual?.id, it.reproduciendo, it.cola.size, it.aleatorio, it.repetir) }.distinctUntilChanged().collect { contarYa.trySend(Unit) }
        }
    }

    // ---------- Quién lleva la sesión ----------

    /** El móvil que la lleva ahora; null si no está. */
    private val movil = MutableStateFlow<Emparejado?>(null)
    /** La que lleva la tele mientras falta el móvil. */
    @Volatile private var propia: SesionPropia? = null
    private var servidor: ServidorRelevo? = null
    /** Se escuchaba aquí en la sesión que se acaba de dejar: hay que decirlo en la nueva. */
    @Volatile private var eraActivo = false

    /** La llave del servidor de relevo: una por móvil emparejado, para que al cambiar de móvil deje de valer la anterior. */
    private fun clave(): String? {
        val m = Tele.emparejado.value ?: return null
        val k = "clave_" + m.id
        return prefs.getString(k, null) ?: synchronized(this) {
            prefs.getString(k, null) ?: ByteArray(32).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }.also { prefs.edit().putString(k, it).apply() }
        }
    }

    private suspend fun vigilar() {
        var fallos = 0
        while (true) {
            val e = Tele.emparejado.value
            val m = movil.value
            when {
                e == null -> { perder(m); soltar(); Aparatos.desconectar(); fallos = 0; Tele.emparejado.first { it != null } }
                m != null && m != e -> perder(m)   // otro móvil u otra dirección
                m != null -> withTimeoutOrNull(5_000) { movil.first { it != m } }
                else -> try {
                    val s = ClienteMovil(e.base, e.token).sesion(-1, 0)
                    fallos = 0
                    volver(e, s)
                } catch (x: IOException) {
                    if (x is ErrorMovil && x.sinPermiso) { soltar(); Aparatos.desconectar(); delay(30_000); continue }
                    // Un corte corto no hace cambiar nada. Mientras falta, se busca por si ha cambiado de dirección.
                    if (++fallos >= 2 && propia == null) withContext(Dispatchers.Main) { llevar() }
                    Tele.buscador.empezar()
                    if (!Tele.relocalizar(Tele.buscador.vistos.value)) delay(if (propia == null) 1_000 else 3_000)
                }
            }
        }
    }

    /** El móvil `m` ha dejado de contestar: [vigilar] comprueba si es un corte o si hay que relevarlo. */
    private fun perder(m: Emparejado?) { if (m != null) movil.compareAndSet(m, null) }

    private fun apuntar() { eraActivo = Aparatos.vista.value?.sesion?.activo == id }

    private fun llevar() {
        apuntar()
        Aparatos.cambiaCentro()
        val base = Tele.emparejado.value?.base
        servidor?.anunciar(app, id, nombre)
        propia = SesionPropia(
            app, id, nombre, EstadoTeleRed.APARATO_TELE, MotorMusica.obtener(app),
            resolver = { m -> (if (m.videoId == null) Aparatos.biblioteca[m.id] else null) ?: m.aDominio(base) },
            // Sin el móvil, sus archivos no llegan al PC; la tele los busca en YouTube Music.
            transferible = { m, a -> m.videoId != null || (a == EstadoTeleRed.APARATO_TELE && m.id in Aparatos.biblioteca) },
        ).also { it.iniciar(eraActivo) }
    }

    private fun soltar() { propia?.parar(); propia = null }

    /** El móvil está: la sesión es suya. El PC, al ver que la tele ya no la lleva, también va a él. */
    private fun volver(e: Emparejado, s: SesionRed?) {
        apuntar()
        Aparatos.cambiaCentro()
        soltar()
        Tele.buscador.parar()
        movil.value = e
        contarYa.trySend(Unit)
        ambito.launch { escuchar(e) }
        // Un móvil sin actualizar solo manda: la tele va por su cuenta, como antes.
        if (s == null) Aparatos.desconectar() else { Aparatos.publicar(this, s); ambito.launch { seguir(e, s.seq) } }
    }

    // ---------- La sesión que lleva el móvil ----------

    private val ordenes = Channel<Pair<String, OrdenRed>>(Channel.UNLIMITED)

    override val yo: String get() = id
    override fun ordenar(para: String, orden: OrdenRed) { ordenes.trySend(para to orden) }
    override suspend fun pasar(a: String): Boolean = withContext(Dispatchers.IO) { try { movil.value?.let(::cliente)?.pasar(a) == true } catch (_: IOException) { false } }
    override fun ver(c: CancionMando): Cancion? = c.aDominio(Tele.emparejado.value?.base)
    private fun cliente(e: Emparejado) = ClienteMovil(e.base, e.token)

    /** Manda la orden; si justo falta quien lleva la sesión, espera un momento a que haya otro. */
    private suspend fun entregar(para: String, o: OrdenRed) {
        val m = movil.value
        if (m != null) try { cliente(m).ordenar(para, o); return } catch (x: IOException) { if (x is ErrorMovil) return; perder(m) }
        withTimeoutOrNull(REINTENTO_MS) {
            while (true) {
                propia?.let { it.ordenar(para, o); return@withTimeoutOrNull }
                movil.value?.let { n -> try { cliente(n).ordenar(para, o) } catch (_: IOException) {}; return@withTimeoutOrNull }
                delay(100)
            }
        }
    }

    private suspend fun seguir(e: Emparejado, primera: Long) {
        var desde = primera
        while (movil.value === e) {
            try {
                // En el empalme se pregunta más a menudo: puede acabar sin que cambie nada.
                val s = cliente(e).sesion(desde, if (Aparatos.empalmando) 1_000 else ESPERA_MS) ?: return
                if (movil.value !== e) return
                desde = s.seq
                Aparatos.publicar(this, s)
            } catch (_: IOException) {
                return perder(e)
            }
        }
    }

    // ---------- Lo que suena aquí ----------

    private suspend fun escuchar(e: Emparejado) {
        var desde = -1L
        while (movil.value === e) {
            try {
                val r = cliente(e).mando(id, desde, if (desde < 0) 0 else ESPERA_MS)
                if (movil.value !== e) return
                if (desde >= 0 && r.ordenes.isNotEmpty()) {
                    withContext(Dispatchers.Main) { r.ordenes.forEach { aplicar(it, e.base) } }
                    contarYa.trySend(Unit)
                }
                desde = r.ultima
            } catch (_: IOException) {
                return perder(e)
            }
        }
    }

    private suspend fun aplicar(o: OrdenRed, base: String) {
        val motor = MotorMusica.obtener(app)
        // Las del móvil, como están en la biblioteca de la tele (con su formato); si no, desde lo que mandó.
        val biblioteca = if (o.canciones.none { it.videoId == null }) emptyMap()
        else ContenedorMusica.existente()?.biblioteca?.canciones?.let { f -> withTimeoutOrNull(3_000) { f.first() } }.orEmpty().associateBy { it.id }
        MandoReproductor.aplicar(o, motor, { m -> if (m.videoId == null) biblioteca[m.id] ?: m.aDominio(base) else m.aDominio(base) })
    }

    private suspend fun contar() {
        // La cola se manda solo si cambió o de vez en cuando (el móvil pudo reiniciarse): puede llevar cientos.
        var firmaEnviada = 0
        var enviadaMs = 0L
        var aQuien: Emparejado? = null
        while (true) {
            withTimeoutOrNull(3_000) { contarYa.receive() }
            val e = movil.value ?: continue
            if (e !== aQuien) { aQuien = e; firmaEnviada = 0 }
            val estado = withContext(Dispatchers.Main) {
                val motor = MotorMusica.obtener(app)
                motor.refrescarPosicion()
                motor.estado.value
            }
            val actual = estado.actual
            val (trozo, indiceTrozo) = dev.arranque.musica.red.ColaTele.trozo(estado.cola, estado.indice).let { (t, i) -> t.map(CancionMando::de) to i }
            val firma = dev.arranque.musica.red.ColaTele.firma(trozo)
            val ahora = System.currentTimeMillis()
            val conCola = firma != firmaEnviada || ahora - enviadaMs > dev.arranque.musica.red.ColaTele.REPETIR_MS
            try {
                val era = eraActivo
                cliente(e).estado(
                    EstadoTeleRed(
                        tele = id,
                        nombre = nombre,
                        cancion = actual?.let(CancionMando::de),
                        reproduciendo = estado.reproduciendo,
                        posicionMs = estado.posicionMs,
                        duracionMs = estado.duracionMs,
                        uri = actual?.uri?.takeIf { it.startsWith(UriEnLinea.ESQUEMA) },
                        cola = if (conCola) trozo else null, indiceCola = indiceTrozo, firmaCola = firma,
                        desdeCola = if (indiceTrozo < 0) 0 else estado.indice - indiceTrozo,
                        aleatorio = estado.aleatorio, repetir = estado.repetir.name, activo = era,
                        relevo = servidor?.let { r -> clave()?.let { RelevoRed(id, nombre, "", r.listeningPort, it) } },
                    ),
                )
                if (era) eraActivo = false
                if (conCola) { firmaEnviada = firma; enviadaMs = ahora }
            } catch (x: IOException) {
                // Si no contesta, se nota aquí antes que en las esperas largas.
                if (x !is ErrorMovil) perder(e)
            }
        }
    }

    private const val ESPERA_MS = 20_000L
    private const val REINTENTO_MS = 10_000L
}
