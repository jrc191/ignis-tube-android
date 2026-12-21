package dev.arranque.musica.tele

import android.content.Context
import android.os.Build
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.UriEnLinea
import dev.arranque.musica.player.MotorMusica
import dev.arranque.musica.presentation.ContenedorMusica
import dev.arranque.musica.red.CancionMando
import dev.arranque.musica.red.EstadoTeleRed
import dev.arranque.musica.red.OrdenRed
import dev.arranque.musica.red.TipoOrden
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.UUID

/**
 * Ignis Tube TV como altavoz del móvil: mientras la app está abierta, pide al móvil emparejado sus órdenes (esperando a
 * que haya alguna) y las hace con el reproductor de la tele; y cada pocos segundos le cuenta qué suena, para que el móvil
 * lo enseñe y pueda manejarlo.
 */
internal object MandoTele {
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
    }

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
        when (o.tipoOrden) {
            TipoOrden.REPRODUCIR -> {
                // Las del móvil, como están en la biblioteca de la tele (con su formato); si no, desde lo que mandó.
                val biblioteca = ContenedorMusica.existente()?.biblioteca?.canciones?.let { f -> withTimeoutOrNull(3_000) { f.first() } }.orEmpty().associateBy { it.id }
                val lista: List<Cancion> = o.canciones.mapNotNull { m -> if (m.videoId == null) biblioteca[m.id] ?: m.aDominio(base) else m.aDominio(base) }
                if (lista.isEmpty()) return
                motor.reproducir(lista, o.indice.coerceIn(0, lista.lastIndex))
                if (o.ms > 0) motor.buscar(o.ms)
            }
            TipoOrden.ALTERNAR -> motor.alternar()
            TipoOrden.PAUSAR -> if (motor.estado.value.reproduciendo) motor.alternar()
            TipoOrden.SIGUIENTE -> motor.siguiente()
            TipoOrden.ANTERIOR -> motor.anterior()
            TipoOrden.BUSCAR -> motor.buscar(o.ms)
            null -> Unit   // una orden de una versión más nueva del móvil
        }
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
            val (trozo, indiceTrozo) = dev.arranque.musica.red.ColaTele.trozo(estado.cola.map(CancionMando::de), estado.indice)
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
