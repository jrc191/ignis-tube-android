package dev.arranque.musica.escritorio

import com.sun.net.httpserver.HttpServer
import dev.arranque.musica.domain.AjustesAudio
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.cancionEnLinea
import dev.arranque.musica.escritorio.motor.EntornoMotor
import dev.arranque.musica.escritorio.motor.LibMpv
import dev.arranque.musica.escritorio.motor.MotorEscritorio
import dev.arranque.musica.escritorio.red.SincroniaMovil
import dev.arranque.musica.red.CentroSesion
import dev.arranque.musica.red.ContratoRed
import dev.arranque.musica.red.EstadoAparatoRed
import dev.arranque.musica.red.EstadoTeleRed
import dev.arranque.musica.red.InfoServidor
import dev.arranque.musica.red.MandoRed
import dev.arranque.musica.red.MandoReproductor
import dev.arranque.musica.red.OrdenRed
import dev.arranque.musica.red.RelevoRed
import dev.arranque.musica.red.RespuestaEmparejar
import dev.arranque.musica.red.RutasMando
import dev.arranque.musica.red.RutasSesion
import dev.arranque.musica.red.SesionRed
import dev.arranque.musica.tele.Emparejado
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.KSerializer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

/** El móvil se va y vuelve: la tele lleva la sesión mientras tanto y el PC cambia de uno a otro sin que se note. */
class RelevoTest {
    @get:Rule val tmp = TemporaryFolder()
    /** Si una se atasca, que diga dónde en vez de parar la CI. */
    @get:Rule val limite: org.junit.rules.Timeout = org.junit.rules.Timeout.builder().withTimeout(90, java.util.concurrent.TimeUnit.SECONDS).withLookingForStuckThread(true).build()
    private val json = ContratoRed.json
    private val yt = (0 until 4).map { cancionEnLinea("video%06d".format(it), "Canción $it", listOf("Artista"), null, 200_000) }

    /** Un aparato que puede llevar la sesión: con `centro` null contesta 503, como la tele cuando está el móvil. */
    private inner class Servidor(val llave: String) {
        @Volatile var centro: CentroSesion? = null
        private var http: HttpServer? = null
        var puerto = 0
        fun abrir() {
            http = HttpServer.create(InetSocketAddress("127.0.0.1", puerto), 0).apply {
                executor = Executors.newCachedThreadPool { Thread(it).apply { isDaemon = true } }
                createContext("/") { x ->
                    try {
                        val q = x.requestURI.query.orEmpty().split('&').filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
                        val cuerpo = String(x.requestBody.readBytes())
                        fun <T : Any> ok(v: T?, s: KSerializer<T>) = if (v == null) x.sendResponseHeaders(503, -1) else json.encodeToString(s, v).toByteArray().let { x.sendResponseHeaders(200, it.size.toLong()); x.responseBody.write(it) }
                        val c = centro
                        when (x.requestURI.path) {
                                                            else -> when {
                                x.requestHeaders.getFirst("Authorization") != "Bearer $llave" -> x.sendResponseHeaders(401, -1)
                                c == null -> x.sendResponseHeaders(503, -1)
                                x.requestURI.path == RutasMando.MANDO -> ok(c.ordenesPara(q["tele"]!!, q["desde"]!!.toLong(), q["espera"]!!.toLong()), MandoRed.serializer())
                                x.requestURI.path == RutasMando.ESTADO_TELE -> { c.recibir(json.decodeFromString(EstadoTeleRed.serializer(), cuerpo)); x.sendResponseHeaders(200, -1) }
                                x.requestURI.path == RutasSesion.SESION -> ok(c.esperarCambio(q["desde"]!!.toLong(), q["espera"]!!.toLong()), SesionRed.serializer())
                                x.requestURI.path == RutasSesion.ORDEN -> { c.ordenar(q["para"]!!, json.decodeFromString(OrdenRed.serializer(), cuerpo)); x.sendResponseHeaders(200, -1) }
                                x.requestURI.path == RutasSesion.PASAR -> x.sendResponseHeaders(if (c.pasar(q["a"]!!)) 200 else 409, -1)
                                else -> x.sendResponseHeaders(404, -1)
                            }
                        }
                    } catch (_: java.io.IOException) {} finally { x.close() }
                }
                start()
            }
            puerto = http!!.address.port
        }
        fun apagar() { centro?.cerrar(); centro = null; http?.stop(0); http = null }
    }

    private val movil = Servidor("m")
    private val tele = Servidor("t")
    private val aLaTele = CopyOnWriteArrayList<OrdenRed>()
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var motor: MotorEscritorio
    private lateinit var sync: SincroniaMovil
    private lateinit var mando: MandoDePrueba
    private val emparejado = MutableStateFlow<Emparejado?>(null)
    private val vistas = CopyOnWriteArrayList<String?>()

    private fun suena(i: Int, si: Boolean = true) = MandoReproductor.estado(EstadoReproductor(yt, i, reproduciendo = si, posicionMs = 20_000, duracionMs = 200_000), null)
    private fun suTele(i: Int, si: Boolean, activo: Boolean = false) = suena(i, si).let { EstadoTeleRed("tv", "Salón", it.cancion, si, 20_000, 200_000, cola = it.cola, indiceCola = i, activo = activo) }

    private fun llegaElMovil() {
        movil.centro = CentroSesion("movil", "Pixel", "movil", {}, { c, _ -> c.videoId != null }) {}.also { it.contarme(EstadoAparatoRed(volumen = 50)); it.relevo = RelevoRed("tv", "Salón", "127.0.0.1", tele.puerto, "t") }
        movil.abrir()
    }
    private fun laLlevaLaTele(i: Int, si: Boolean, activo: Boolean) {
        tele.centro = CentroSesion("tv", "Salón", "tele", { aLaTele += it }, { c, _ -> c.videoId != null }) {}.also { it.contarme(suena(i, si), activo) }
    }

    @Before fun preparar() = runBlocking {
        Assume.assumeTrue(try { LibMpv.lib; true } catch (_: Throwable) { false })
        motor = MotorEscritorio(object : EntornoMotor {
            override fun leer(clave: String): String? = null
            override fun guardar(clave: String, valor: String) {}
            override fun direccion(c: Cancion) = "av://lavfi:anullsrc=d=200"
            override suspend fun radio(semilla: Cancion) = emptyList<Cancion>()
            override fun escuchado(c: Cancion, ms: Long, nueva: Boolean) {}
        }, AjustesAudio(), { "" }, mapOf("ao" to "null"))
        tele.abrir(); llegaElMovil()
        sync = SincroniaMovil(ambito, android.content.Context(tmp.root, "prueba").getSharedPreferences("s", 0), emparejado, motor, "Mi PC", { emparejado.value = it }, { m -> m.aDominio(emparejado.value?.base) }).also { it.iniciar() }
        mando = MandoDePrueba(ambito, motor, sync)
        emparejado.value = Emparejado("abc", "Pixel", "127.0.0.1", movil.puerto, "m")
        hasta("entra") { sync.vista.value?.sesion?.de(sync.yo) != null && sync.centro.value?.esMovil == true }
    }

    @After fun cerrar() { ambito.cancel(); movil.apagar(); tele.apagar(); if (::motor.isInitialized) motor.cerrar() }

    private suspend fun hasta(que: String, cond: () -> Boolean) = try { withTimeout(15_000) { while (!cond()) delay(20) } } catch (_: kotlinx.coroutines.TimeoutCancellationException) { throw AssertionError("No llegó: $que") }

    @Test fun elMovilSeVaYVuelveYElPcNoDejaDeManejarLaTele() = runBlocking {
        movil.centro!!.recibir(suTele(1, true))
        hasta("se ve la tele") { mando.otro.value?.id == "tv" }
        ambito.launch { mando.otro.map { it?.id }.distinctUntilChanged().collect { vistas += it } }
        movil.apagar()
        hasta("lo nota") { sync.centro.value == null }
        mando.rep.siguiente()   // justo en el hueco
        delay(1_500); laLlevaLaTele(1, true, activo = true)
        hasta("va a la tele") { sync.centro.value?.esMovil == false }
        hasta("la orden no se pierde") { aLaTele.any { it.tipo == "SIGUIENTE" } }
        // Pasar la música y manejarla sin el móvil.
        mando.elegir(tele.centro!!.foto().de(sync.yo) ?: run { hasta("el PC entra") { tele.centro!!.foto().de(sync.yo) != null }; tele.centro!!.foto().de(sync.yo)!! })
        hasta("suena en el PC") { motor.estado.value.let { it.reproduciendo && it.actual?.id == yt[1].id } }
        assertEquals("PAUSAR", aLaTele.last().tipo)
        // Vuelve el móvil: la tele la suelta y el PC, que está sonando, sigue siendo donde se escucha.
        llegaElMovil(); tele.centro!!.cerrar(); tele.centro = null; movil.centro!!.recibir(suTele(1, false))
        hasta("vuelve al móvil") { sync.centro.value?.esMovil == true && movil.centro!!.foto().activo == sync.yo }
        assertTrue(motor.estado.value.reproduciendo)
        delay(300)
        assertEquals("la ventana no parpadeó", listOf("tv", null), vistas.toList())
    }

    @Test fun enPausaTambienSeRecuerdaDondeSeEscuchaba() = runBlocking {
        motor.reproducir(yt, 2); hasta("activo") { movil.centro!!.foto().activo == sync.yo }
        motor.alternar(); hasta("en pausa") { movil.centro!!.foto().de(sync.yo)!!.estado.reproduciendo.not() }
        hasta("lo sabe el PC") { sync.vista.value?.sesion?.activo == sync.yo }
        movil.apagar(); laLlevaLaTele(0, false, activo = false)
        hasta("sigue siendo el PC") { tele.centro!!.foto().activo == sync.yo }
        // Y una segunda vez, de vuelta.
        hasta("lo sabe el PC") { sync.centro.value?.esMovil == false && sync.vista.value?.sesion?.activo == sync.yo }; delay(300); llegaElMovil(); tele.centro!!.cerrar(); tele.centro = null
        hasta("y en el móvil también") { movil.centro!!.foto().activo == sync.yo }
        assertNull(mando.otro.value)
    }

    @Test fun siElMovilOlvidaElPcTampocoEntraPorLaTele() = runBlocking {
        val p = movil.puerto; movil.apagar()
        val otro = Servidor("otra-llave").also { it.puerto = p; it.centro = CentroSesion("movil", "Pixel", "movil", {}, { _, _ -> true }) {}; it.abrir() }
        hasta("sin permiso") { sync.conexion.value == dev.arranque.musica.escritorio.red.Conexion.SIN_PERMISO }
        otro.apagar(); laLlevaLaTele(1, true, activo = true); delay(1_500)
        assertNull(sync.centro.value); assertFalse(tele.centro!!.foto().aparatos.any { it.id == sync.yo })
    }
}
