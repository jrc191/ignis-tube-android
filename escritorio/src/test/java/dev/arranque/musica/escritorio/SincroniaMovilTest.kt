package dev.arranque.musica.escritorio

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import dev.arranque.musica.domain.AjustesAudio
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.cancionEnLinea
import dev.arranque.musica.escritorio.datos.Base
import dev.arranque.musica.escritorio.datos.Biblioteca
import dev.arranque.musica.escritorio.motor.EntornoMotor
import dev.arranque.musica.escritorio.motor.LibMpv
import dev.arranque.musica.escritorio.motor.MotorEscritorio
import dev.arranque.musica.escritorio.red.Conexion
import dev.arranque.musica.escritorio.red.SincroniaMovil
import dev.arranque.musica.red.BibliotecaRed
import dev.arranque.musica.red.CancionMando
import dev.arranque.musica.red.CancionRed
import dev.arranque.musica.red.ColaOrdenes
import dev.arranque.musica.red.ContratoRed
import dev.arranque.musica.red.EstadoAparatoRed
import dev.arranque.musica.red.EstadoTeleRed
import dev.arranque.musica.red.InfoServidor
import dev.arranque.musica.red.ListaConCanciones
import dev.arranque.musica.red.ListaRed
import dev.arranque.musica.red.MandoRed
import dev.arranque.musica.red.MandoReproductor
import dev.arranque.musica.red.OrdenRed
import dev.arranque.musica.red.RespuestaEmparejar
import dev.arranque.musica.red.RutasMando
import dev.arranque.musica.red.RutasSesion
import dev.arranque.musica.red.Sesion
import dev.arranque.musica.red.SesionRed
import dev.arranque.musica.red.TipoOrden
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

/** La sesión entre aparatos, contra un móvil que habla el contrato por HTTP y la lleva con las reglas de verdad ([Sesion]), y una tele. */
class SincroniaMovilTest {
    @get:Rule val tmp = TemporaryFolder()
    /** Si una se atasca, que diga dónde en vez de parar la CI. */
    @get:Rule val limite: org.junit.rules.Timeout = org.junit.rules.Timeout.builder().withTimeout(90, java.util.concurrent.TimeUnit.SECONDS).withLookingForStuckThread(true).build()
    private val json = ContratoRed.json
    private val yt = (0 until 4).map { cancionEnLinea("video%06d".format(it), "Canción $it", listOf("Artista"), null, 200_000) }
    private val suya = CancionRed("movil01", "Del móvil", "Vera", "Faro", 180_000, 1, "flac")

    // El móvil de mentira.
    private val ordenesAlPc = ColaOrdenes()
    @Volatile private var contado: EstadoTeleRed? = null
    private val ordenes = CopyOnWriteArrayList<Pair<String, OrdenRed>>()
    private val sesion = Sesion(1, { a, o -> if (a in listOf("movil", "tele")) ordenes += a to o else ordenesAlPc.poner(o) }, { c, _ -> c.videoId != null || c.id == "movil01" })
    private fun ahora() = System.currentTimeMillis()
    private fun suena(aparato: String, e: EstadoAparatoRed) = sesion.contar(aparato, if (aparato == "tele") "Salón" else "Pixel", aparato, e, ahora())
    private val servidor = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        executor = Executors.newCachedThreadPool { Thread(it).apply { isDaemon = true } }
        createContext("/") { x -> try { atender(x) } catch (e: Exception) { e.printStackTrace() } finally { x.close() } }
        start()
    }

    private fun <T> HttpExchange.ok(v: T, s: KSerializer<T>) = json.encodeToString(s, v).toByteArray().let { sendResponseHeaders(200, it.size.toLong()); responseBody.write(it) }

    private fun atender(x: HttpExchange) {
        val q = x.requestURI.query.orEmpty().split('&').filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
        val cuerpo = String(x.requestBody.readBytes())
        val ruta = x.requestURI.path
        if (ruta != ContratoRed.Rutas.INFO && ruta != ContratoRed.Rutas.EMPAREJAR && x.requestHeaders.getFirst("Authorization") != "Bearer llave") { x.sendResponseHeaders(401, -1); return }
        fun <T> esperar(leer: () -> T, vale: (T) -> Boolean): T {
            val fin = System.currentTimeMillis() + minOf(q["espera"]!!.toLong(), 1_000)
            while (true) { val v = leer(); if (vale(v) || System.currentTimeMillis() > fin) return v; Thread.sleep(10) }
        }
        when (ruta) {
            ContratoRed.Rutas.INFO -> x.ok(InfoServidor("Pixel", "abc", 1, 1, "r1"), InfoServidor.serializer())
            ContratoRed.Rutas.EMPAREJAR -> if ("123456" in cuerpo) x.ok(RespuestaEmparejar("llave"), RespuestaEmparejar.serializer()) else x.sendResponseHeaders(401, -1)
            RutasMando.MANDO -> x.ok(esperar({ ordenesAlPc.respuesta(q["desde"]!!.toLong()) }) { it.ordenes.isNotEmpty() || q["desde"]!!.toLong() < 0 }, MandoRed.serializer())
            RutasMando.ESTADO_TELE -> { val e = json.decodeFromString(EstadoTeleRed.serializer(), cuerpo); contado = if (e.cola == null) e.copy(cola = contado?.cola) else e
                contado!!.let { c -> sesion.contar(c.tele, c.nombre, c.aparato, EstadoAparatoRed(c.reproduciendo, c.posicionMs, c.duracionMs, c.cola!!, c.indiceCola, c.desdeCola, c.aleatorio, c.repetir, c.volumen), ahora(), c.activo) }
                x.sendResponseHeaders(200, -1) }
            RutasSesion.SESION -> x.ok(esperar({ sesion.foto(ahora()) }) { it.seq != q["desde"]!!.toLong() }, SesionRed.serializer())
            RutasSesion.ORDEN -> { ordenes += q["para"]!! to json.decodeFromString(OrdenRed.serializer(), cuerpo); x.sendResponseHeaders(200, -1) }
            RutasSesion.PASAR -> x.sendResponseHeaders(if (sesion.pasar(q["a"]!!, ahora())) 200 else 409, -1)
            ContratoRed.Rutas.CANCIONES -> x.ok(BibliotecaRed("r1", canciones = listOf(suya)), BibliotecaRed.serializer())
            ContratoRed.Rutas.LISTAS -> x.ok(listOf(ListaRed(5, "Del coche", 2, 380_000)), ListSerializer(ListaRed.serializer()))
            ContratoRed.Rutas.lista(5) -> x.ok(ListaConCanciones(ListaRed(5, "Del coche", 2, 380_000), listOf(yt[0].id, "movil01"), listOf(CancionMando.de(yt[0]))), ListaConCanciones.serializer())
            else -> x.sendResponseHeaders(404, -1)
        }
    }

    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var motor: MotorEscritorio
    private lateinit var sync: SincroniaMovil
    private lateinit var mando: Mando

    @Before fun preparar() = runBlocking {
        Assume.assumeTrue(try { LibMpv.lib; true } catch (_: Throwable) { false })
        val b = Biblioteca(Base(File(tmp.root, "b.db"))).also { it.cargar() }
        // Todo suena desde un silencio generado por mpv: aquí no se prueba el sonido.
        motor = MotorEscritorio(object : EntornoMotor {
            override fun leer(clave: String): String? = null
            override fun guardar(clave: String, valor: String) {}
            override fun direccion(c: Cancion) = "av://lavfi:anullsrc=d=200"
            override suspend fun radio(semilla: Cancion) = emptyList<Cancion>()
            override fun escuchado(c: Cancion, ms: Long, nueva: Boolean) {}
        }, AjustesAudio(), { "" }, mapOf("ao" to "null"))
        suena("movil", EstadoAparatoRed(volumen = 50)); suena("tele", EstadoAparatoRed())
        sync = SincroniaMovil(ambito, b, motor, tmp.root, "Mi PC").also { it.iniciar() }
        mando = Mando(ambito, motor, sync)
        sync.emparejar("127.0.0.1", servidor.address.port, "123 456")
        withTimeout(5_000) { sync.conexion.first { it == Conexion.CONECTADO } }
        withTimeout(5_000) { sync.vista.first { it?.sesion?.de(sync.yo) != null } }
        delay(100)
    }

    @After fun cerrar() { ambito.cancel(); servidor.stop(0); if (::motor.isInitialized) motor.cerrar() }

    private fun aparato(id: String) = sesion.foto(ahora()).de(id)!!

    private suspend fun hasta(que: String, cond: () -> Boolean) = try { withTimeout(6_000) { while (!cond()) delay(20) } } catch (_: kotlinx.coroutines.TimeoutCancellationException) { throw AssertionError("No llegó: $que") }

    @Test fun elMovilPoneMusicaAquiYVeLoQueSuena() = runBlocking {
        ordenesAlPc.poner(TipoOrden.REPRODUCIR, yt.map(CancionMando::de) + CancionMando("movil01", "Del móvil", "Vera"), 1, 60_000)
        hasta("suena en el PC") { motor.estado.value.let { it.reproduciendo && it.indice == 1 && it.cola.size == 5 } }
        assertEquals("movil://movil01", motor.estado.value.cola[4].uri)
        hasta("lo sabe el móvil") { contado?.let { it.reproduciendo && it.cancion?.id == yt[1].id && it.posicionMs >= 60_000 } == true }
        assertEquals("pc" to "Mi PC", contado!!.aparato to contado!!.nombre)
        assertEquals(5, contado!!.cola!!.size)
        // Desde la cola que ve el móvil: saltar, mover, volumen y pausa.
        val t = System.currentTimeMillis()
        ordenesAlPc.poner(OrdenRed(0, TipoOrden.SALTAR.name, indice = 3, cancionId = yt[3].id))
        hasta("salta") { contado?.cancion?.id == yt[3].id }
        assertTrue("tardó ${System.currentTimeMillis() - t} ms", System.currentTimeMillis() - t < 1_500)
        ordenesAlPc.poner(OrdenRed(0, TipoOrden.MOVER.name, indice = 0, valor = 4, cancionId = yt[0].id))
        ordenesAlPc.poner(OrdenRed(0, TipoOrden.VOLUMEN.name, valor = 35))
        ordenesAlPc.poner(TipoOrden.PAUSAR)
        hasta("todo llega") { contado?.let { !it.reproduciendo && it.volumen == 35 && it.cola?.last()?.id == yt[0].id } == true }
    }

    @Test fun elPcVeYManejaLoQueSuenaEnLaTele() = runBlocking {
        val cola = yt + suya.aDominio("x")
        suena("tele", MandoReproductor.estado(EstadoReproductor(cola, 2, reproduciendo = true, posicionMs = 30_000, duracionMs = 200_000), 50).copy(desdeCola = 40))
        hasta("se ve sin tocar nada") { mando.estado.value.actual?.id == yt[2].id && mando.volumen.value == 50 && mando.otro.value?.nombre == "Salón" }
        assertEquals("movil://movil01", mando.estado.value.cola[4].uri)
        delay(300); mando.refrescar(); assertTrue(mando.posicionMs() in 30_200..33_000)
        mando.saltarA(3); mando.quitarDeCola(0); mando.fijarVolumen(70); mando.siguiente(); mando.anadir(listOf(yt[1]), tras = true)
        hasta("llegan las órdenes") { ordenes.size == 5 }
        assertEquals(listOf("SALTAR", "QUITAR", "VOLUMEN", "SIGUIENTE", "ANADIR"), ordenes.map { it.second.tipo }); assertTrue(ordenes.all { it.first == "tele" })
        assertEquals(43, ordenes[0].second.indice); assertEquals(yt[3].id, ordenes[0].second.cancionId); assertEquals(40, ordenes[1].second.indice)
        // Al PC: sigue aquí, donde iba, y la tele se para.
        mando.elegir(aparato(sync.yo))
        hasta("sigue en el PC") { motor.estado.value.let { it.reproduciendo && it.actual?.id == yt[2].id } && mando.otro.value == null }
        assertEquals("tele" to "PAUSAR", ordenes.last().let { it.first to it.second.tipo })
        delay(600); motor.refrescarPosicion(); delay(50)
        assertTrue("va por ${motor.estado.value.posicionMs}", motor.estado.value.posicionMs > 30_000)
    }

    @Test fun delPcALaTelePorDondeIba() = runBlocking {
        val local = Cancion("pc1", "C:\\x.flac", "Solo del PC", "X", "", 1_000, 0, "flac", "C:\\", null)
        motor.reproducir(listOf(local) + yt, 2)
        hasta("suena") { motor.estado.value.let { it.reproduciendo && it.indice == 2 } }
        motor.buscar(90_000); hasta("lo sabe la sesión") { aparato(sync.yo).estado.posicionMs >= 90_000 }
        mando.elegir(aparato("tele"))
        hasta("llega") { ordenes.isNotEmpty() }
        val (a, o) = ordenes.first()
        assertEquals("tele" to "REPRODUCIR", a to o.tipo); assertEquals(4, o.canciones.size)
        assertEquals(yt[1].id, o.canciones[o.indice].id); assertTrue(o.ms >= 90_000)
        hasta("aquí se para y se ve la tele") { !motor.estado.value.reproduciendo && mando.otro.value?.id == "tele" && mando.estado.value.reproduciendo }
        delay(1_000); assertEquals("tele", sesion.foto(ahora()).activo)   // lo que contó el PC mientras paraba no se la devuelve
        // Y si en el móvil se pone algo, la tele se calla y el PC lo enseña.
        suena("movil", MandoReproductor.estado(EstadoReproductor(yt, 0, reproduciendo = true, duracionMs = 200_000), 50))
        hasta("se ve el móvil") { mando.otro.value?.id == "movil" && mando.estado.value.actual?.id == yt[0].id }
        assertEquals("tele" to "PAUSAR", ordenes.last().let { it.first to it.second.tipo })
    }

    @Test fun ponerAlgoEnElPcCallaALosDemas() = runBlocking {
        suena("movil", MandoReproductor.estado(EstadoReproductor(yt, 0, reproduciendo = true, duracionMs = 200_000), 50))
        hasta("se ve el móvil") { mando.otro.value?.id == "movil" }
        motor.reproducir(yt, 3)   // con las teclas del propio PC, no desde la ventana
        hasta("pasa a ser el PC") { mando.otro.value == null && ordenes.any { it.first == "movil" && it.second.tipo == "PAUSAR" } }
        val solo = Cancion("pc1", "C:\\x.flac", "Solo del PC", "X", "", 1_000, 0, "flac", "C:\\", null)
        motor.reproducir(listOf(solo), 0); hasta("se cuenta") { aparato(sync.yo).estado.cancion?.id == "pc1" }
        val aviso = async { withTimeout(5_000) { mando.avisos.first() } }; delay(50)
        mando.elegir(aparato("tele"))
        assertEquals("Lo que suena no se puede oír en Salón", aviso.await()); assertTrue(motor.estado.value.reproduciendo)
    }

    @Test fun copiaLaBibliotecaYLasListasConLasDeYouTube() = runBlocking {
        hasta("listas") { sync.listas.value.isNotEmpty() }
        assertEquals(listOf("Canción 0", "Del móvil"), sync.cancionesDe(5).map { it.titulo })
        assertEquals("movil://movil01", sync.canciones.value.single().uri)
        sync.olvidar()
        assertTrue(sync.listas.value.isEmpty() && sync.conexion.value == Conexion.SIN_EMPAREJAR)
    }
}
