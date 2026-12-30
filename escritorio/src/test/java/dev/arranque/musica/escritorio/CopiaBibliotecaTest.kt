package dev.arranque.musica.escritorio

import android.content.Context
import android.net.Uri
import com.sun.net.httpserver.HttpServer
import dev.arranque.musica.compartir.CopiaBiblioteca
import dev.arranque.musica.data.BaseMusica
import dev.arranque.musica.data.RepositorioSqlite
import dev.arranque.musica.presentation.Ajustes
import dev.arranque.musica.red.BibliotecaRed
import dev.arranque.musica.red.CancionRed
import dev.arranque.musica.red.ContratoRed
import dev.arranque.musica.red.Copias
import dev.arranque.musica.red.PlanCopias
import dev.arranque.musica.red.RespuestaCopias
import dev.arranque.musica.tele.ClienteMovil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetSocketAddress
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** La misma música en el PC y en el móvil, contra un móvil que habla el contrato por HTTP. */
class CopiaBibliotecaTest {
    @get:Rule val tmp = TemporaryFolder()
    private val json = ContratoRed.json
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val archivos = (1..3).associate { "m$it" to ByteArray(200_000 * it) { i -> (i * it).toByte() } }
    private val suyas = archivos.map { (id, b) -> CancionRed(id, "Ñu $id", "Pixel/Band", "Disco", 200_000, 1, "mp3", bytes = b.size.toLong()) } + CancionRed("rota", "Rota", "X", "Y", 1_000, 0, "mp3")
    private val recibidas = ConcurrentHashMap<String, ByteArray>()
    @Volatile private var bajadas = 0
    private val movil = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        executor = Executors.newCachedThreadPool { Thread(it).apply { isDaemon = true } }
        createContext("/") { x ->
            val ruta = x.requestURI.path
            val cuerpo = x.requestBody.readBytes()
            fun ok(b: ByteArray) { x.sendResponseHeaders(200, b.size.toLong()); x.responseBody.write(b) }
            when {
                ruta == ContratoRed.Rutas.CANCIONES -> ok(json.encodeToString(BibliotecaRed.serializer(), BibliotecaRed("r", canciones = suyas)).toByteArray())
                ruta == Copias.PLAN -> ok(json.encodeToString(RespuestaCopias.serializer(), RespuestaCopias(json.decodeFromString(PlanCopias.serializer(), String(cuerpo)).canciones.map { it.id }.filter { !recibidas.containsKey(it) }, true, Long.MAX_VALUE)).toByteArray())
                x.requestMethod == "PUT" -> { val c = json.decodeFromString(CancionRed.serializer(), String(Base64.getDecoder().decode(x.requestHeaders.getFirst(Copias.CABECERA)))); recibidas[c.id] = cuerpo; ok(ByteArray(0)) }
                ruta.startsWith("/v1/audio/") -> archivos[ruta.substringAfterLast('/')]?.let { bajadas++; ok(it) } ?: x.sendResponseHeaders(404, -1)
                else -> x.sendResponseHeaders(404, -1)
            }
            x.close()
        }
        start()
    }

    @After fun cerrar() { ambito.cancel(); movil.stop(0) }

    @Test fun lasMismasEnLosDosYSinRepetir() = runBlocking {
        System.setProperty("ignis.datos", tmp.root.path)
        val contexto = Context(File(tmp.root, "app"), "dev.arranque.tube.pc.prueba")
        Ajustes.iniciar(contexto); Ajustes.fijarMismasCanciones(true)
        val repo = RepositorioSqlite(contexto, BaseMusica(contexto))
        val local = File(tmp.newFolder("local"), "Vera - Solo aquí.mp3").apply { writeBytes(ByteArray(70_000) { 7 }) }
        repo.anadirCarpeta(Uri.fromFile(local.parentFile).toString()); repo.sincronizar()
        val copia = CopiaBiblioteca(contexto, repo, ambito)
        val cliente = ClienteMovil("http://127.0.0.1:${movil.address.port}", "x")
        suspend fun pasada() { copia.parar(); copia.empezar(cliente); withTimeout(15_000) { copia.estado.first { !it.copiando && (it.alDia || it.error != null) } } }

        pasada()
        assertEquals("Una canción no se ha podido copiar", copia.estado.value.error)
        val aqui = repo.canciones.first().associateBy { it.id }
        for ((id, b) in archivos) assertArrayEquals(b, Uri.parse(aqui.getValue(id).uri).archivo!!.readBytes())
        assertArrayEquals(local.readBytes(), recibidas.values.single()); assertTrue(aqui.size == 4 && copia.enElMovil == recibidas.keys.toSet())
        assertTrue(File(tmp.root, "musica").walk().none { it.name.endsWith(".parcial") })

        // Otra vez: nada que hacer. Aunque se elija esa misma carpeta de música, no salen dos veces.
        pasada(); assertEquals(3, bajadas)
        repo.anadirCarpeta(Uri.fromFile(File(tmp.root, "musica")).toString()); repo.sincronizar(); assertEquals(4, repo.canciones.first().size)
        // Una borrada a mano vuelve; al quitarlas, solo se van las que vinieron del móvil.
        Uri.parse(aqui.getValue("m1").uri).archivo!!.delete(); pasada(); assertEquals(4, bajadas)
        copia.quitar()
        assertEquals(listOf("Solo aquí"), repo.canciones.first().map { it.titulo }); assertTrue(File(tmp.root, "musica").walk().none { it.isFile } && local.isFile)
    }
}
