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
import dev.arranque.musica.tube.Aparatos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.UUID

/**
 * Ignis Tube TV en la sesión que lleva el móvil. Mientras la app está abierta:
 *  - pide al móvil emparejado las órdenes para la tele (esperando a que haya alguna) y las hace con su reproductor ([escuchar]);
 *  - le cuenta qué suena aquí ([contar]);
 *  - sigue la sesión ([seguir]), para enseñar y manejar lo que suena en el móvil o en el PC.
 */
internal object MandoTele : Aparatos.Via {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val contarYa = Channel<Unit>(Channel.CONFLATED)
    @Volatile private var iniciado = false
    private lateinit var app: Context
    private lateinit var id: String

    fun iniciar(contexto: Context) {
        if (iniciado) return
        iniciado = true
        app = contexto.applicationContext
        val prefs = app.getSharedPreferences("tele_movil_id", Context.MODE_PRIVATE)
        id = prefs.getString("id", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("id", it).apply() }
        ambito.launch { escuchar() }
        ambito.launch { contar() }
        ambito.launch { seguir() }
        // De una en una y en orden.
        ambito.launch { for ((para, o) in ordenes) try { cliente()?.ordenar(para, o) } catch (_: IOException) {} }
        // Lo que se toca en la tele se cuenta enseguida: los demás aparatos lo están viendo.
        ambito.launch(Dispatchers.Main) {
            MotorMusica.obtener(app).estado.map { listOf(it.actual?.id, it.reproduciendo, it.cola.size, it.aleatorio, it.repetir) }.distinctUntilChanged().collect { contarYa.trySend(Unit) }
        }
    }

    // ---------- La sesión ----------

    private val ordenes = Channel<Pair<String, OrdenRed>>(Channel.UNLIMITED)

    override val yo: String get() = id
    override fun ordenar(para: String, orden: OrdenRed) { ordenes.trySend(para to orden) }
    override suspend fun pasar(a: String): Boolean = withContext(Dispatchers.IO) { try { cliente()?.pasar(a) == true } catch (_: IOException) { false } }
    override fun ver(c: CancionMando): Cancion? = c.aDominio(Tele.emparejado.value?.base)
    private fun cliente(): ClienteMovil? = Tele.emparejado.value?.let { ClienteMovil(it.base, it.token) }

    private suspend fun seguir() {
        var desde = -1L
        var base: String? = null
        var fallos = 0
        while (true) {
            val e = Tele.emparejado.value
            if (e == null) { Aparatos.desconectar(); delay(5_000); continue }
            if (e.base != base) { base = e.base; desde = -1 }
            try {
                val s = ClienteMovil(e.base, e.token).sesion(desde, if (desde < 0) 0 else ESPERA_MS)
                // Un móvil sin actualizar: la tele va por su cuenta, como antes.
                if (s == null) { Aparatos.desconectar(); delay(60_000); continue }
                desde = s.seq
                fallos = 0
                Aparatos.publicar(this, s)
            } catch (_: IOException) {
                // Un corte corto no deshace la sesión.
                if (++fallos > 2) Aparatos.desconectar()
                desde = -1
                delay(3_000)
            }
        }
    }

    // ---------- Lo que suena aquí ----------

    private suspend fun escuchar() {
        var desde = -1L
        var base: String? = null
        while (true) {
            val e = Tele.emparejado.value
            if (e == null) { desde = -1; delay(5_000); continue }
            // Otro móvil u otra dirección: se empieza de cero (sin repetir órdenes viejas).
            if (e.base != base) { base = e.base; desde = -1 }
            try {
                val r = ClienteMovil(e.base, e.token).mando(id, desde, if (desde < 0) 0 else ESPERA_MS)
                if (desde >= 0 && r.ordenes.isNotEmpty()) {
                    withContext(Dispatchers.Main) { r.ordenes.forEach { aplicar(it, e.base) } }
                    contarYa.trySend(Unit)
                }
                desde = r.ultima
            } catch (x: ErrorMovil) {
                delay(if (x.sinPermiso) 30_000 else 5_000)
            } catch (_: IOException) {
                delay(5_000)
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
        while (true) {
            withTimeoutOrNull(3_000) { contarYa.receive() }
            val e = Tele.emparejado.value ?: continue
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
                ClienteMovil(e.base, e.token).estado(
                    EstadoTeleRed(
                        tele = id,
                        nombre = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Tele",
                        cancion = actual?.let(CancionMando::de),
                        reproduciendo = estado.reproduciendo,
                        posicionMs = estado.posicionMs,
                        duracionMs = estado.duracionMs,
                        uri = actual?.uri?.takeIf { it.startsWith(UriEnLinea.ESQUEMA) },
                        cola = if (conCola) trozo else null, indiceCola = indiceTrozo, firmaCola = firma,
                        desdeCola = if (indiceTrozo < 0) 0 else estado.indice - indiceTrozo,
                        aleatorio = estado.aleatorio, repetir = estado.repetir.name,
                    ),
                )
                if (conCola) { firmaEnviada = firma; enviadaMs = ahora }
            } catch (_: IOException) {
                // El móvil no responde: se volverá a intentar.
            }
        }
    }

    private const val ESPERA_MS = 20_000L
}
