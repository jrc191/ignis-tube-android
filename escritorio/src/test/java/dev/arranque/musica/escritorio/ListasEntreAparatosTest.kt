package dev.arranque.musica.escritorio

import android.content.Context
import android.net.Uri
import com.sun.net.httpserver.HttpServer
import dev.arranque.musica.compartir.SincroniaListas
import dev.arranque.musica.data.BaseMusica
import dev.arranque.musica.data.RepositorioSqlite
import dev.arranque.musica.domain.cancionEnLinea
import dev.arranque.musica.red.ContratoRed
import dev.arranque.musica.red.DiarioListas
import dev.arranque.musica.tele.ClienteMovil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetSocketAddress

/** La base de datos y las listas de verdad (las del móvil, sobre SQLite en el PC): se guardan, se ponen al día y se sincronizan. */
class ListasEntreAparatosTest {
    @get:Rule val tmp = TemporaryFolder()
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val yt = (0 until 5).map { cancionEnLinea("video%06d".format(it), "Canción $it", listOf("Artista"), null, 200_000) }

    private inner class Aparato(nombre: String) {
        val contexto = Context(File(tmp.root, nombre), "prueba")
        val repo = RepositorioSqlite(contexto, BaseMusica(contexto))
        val sync = SincroniaListas(contexto, repo, ambito)
        /** «Gym: 0 1 | favoritas: 0». */
        fun ver() = repo.leerListas().sortedBy { it.nombre }.joinToString(" | ") { l -> "${l.nombre}: " + l.canciones.joinToString(" ") { it.takeLast(1) } } + " | fav: " + repo.leerFavoritas().sorted().joinToString(" ") { it.takeLast(1) }
        suspend fun lista(nombre: String, vararg i: Int) = repo.crear(nombre).also { id -> repo.guardarEnLinea(i.map { yt[it] }); i.forEach { repo.anadir(id, yt[it].id) } }
        fun id(nombre: String) = repo.leerListas().first { it.nombre == nombre }.id
    }

    private val movil by lazy { Aparato("movil") }
    private val pc by lazy { Aparato("pc") }
    private var sabe = true
    private val servidor = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { x ->
            val d = ContratoRed.json.decodeFromString(DiarioListas.serializer(), String(x.requestBody.readBytes()))
            if (!sabe || x.requestURI.path != DiarioListas.RUTA) x.sendResponseHeaders(404, -1)
            else ContratoRed.json.encodeToString(DiarioListas.serializer(), runBlocking { movil.sync.recibir(d) }).toByteArray().let { x.sendResponseHeaders(200, it.size.toLong()); x.responseBody.write(it) }
            x.close()
        }
        start()
    }
    private suspend fun sincronizar() = pc.sync.con(ClienteMovil("http://127.0.0.1:${servidor.address.port}", "x"), "elMovil")

    @After fun cerrar() { ambito.cancel(); servidor.stop(0) }

    @Test fun lasMismasListasEnLosDos() = runBlocking {
        movil.lista("Gym", 0, 1); movil.lista("Coche", 2); movil.repo.alternarFavorito(yt[0].id)
        pc.lista("gym", 3); pc.lista("Solo PC", 4)
        assertTrue(sincronizar())
        val todo = "Coche: 2 | Gym: ${if (movil.ver().contains("Gym: 3 0 1")) "3 0 1" else "0 1 3"} | Solo PC: 4 | fav: 0"
        assertEquals(todo, movil.ver()); assertEquals(todo, pc.ver())
        // Cada uno cambia lo suyo sin verse, y se juntan.
        delay(5)
        movil.repo.anadir(movil.id("Coche"), yt[2].id); movil.repo.renombrar(movil.id("Coche"), "Viajes"); movil.repo.quitar(movil.id("Gym"), yt[0].id)
        pc.repo.eliminar(pc.id("Solo PC")); pc.repo.anadir(pc.id("Coche"), yt[1].id); pc.repo.alternarFavorito(yt[0].id); pc.repo.alternarFavorito(yt[3].id)
        delay(5); assertTrue(sincronizar())
        assertEquals(movil.ver(), pc.ver())
        assertTrue(pc.ver(), pc.ver().startsWith("Gym:") && "Viajes: 2 1" in pc.ver() && pc.ver().endsWith("fav: 3") && "Solo" !in pc.ver())
        // Las de YouTube que llegan se ven con sus datos.
        assertEquals(listOf("Canción 2", "Canción 1"), pc.repo.cancionesDe(pc.id("Viajes")).first().map { it.titulo })
        assertEquals(movil.sync.rev.value, pc.sync.rev.value)
    }

    @Test fun lasQueSoloEstanEnUnAparatoNoSePierden() = runBlocking {
        val l = movil.repo.crear("Mezcla"); movil.lista("Otra", 1)
        movil.repo.anadir(l, "archivo-del-movil"); movil.repo.guardarEnLinea(listOf(yt[0])); movil.repo.anadir(l, yt[0].id)
        sincronizar()
        assertEquals(listOf("Canción 0"), pc.repo.cancionesDe(pc.id("Mezcla")).first().map { it.titulo })
        assertEquals(1, pc.repo.listas.first().first { it.nombre == "Mezcla" }.canciones)
        pc.repo.guardarEnLinea(listOf(yt[2])); pc.repo.anadir(pc.id("Mezcla"), yt[2].id); pc.repo.mover(pc.id("Mezcla"), 1, 0)
        delay(5); sincronizar()
        assertEquals(listOf("archivo-del-movil", yt[2].id, yt[0].id), movil.repo.leerListas().first { it.nombre == "Mezcla" }.canciones)
    }

    @Test fun conUnMovilSinActualizarNoSeTocaNada() = runBlocking {
        sabe = false; pc.lista("Mía", 1)
        assertFalse(sincronizar()); assertEquals("Mía: 1 | fav: ", pc.ver())
    }

    @Test fun laCarpetaSePoneAlDia() = runBlocking {
        val m = tmp.newFolder("musica ñ")
        File(m, "Vera Solmar - Faro.mp3").writeText("no es un mp3 de verdad"); File(m, "notas.txt").writeText("x")
        val dentro = File(m, "disco").apply { mkdir() }
        pc.repo.anadirCarpeta(Uri.fromFile(m).toString()); pc.repo.sincronizar()
        assertEquals("Faro" to "Vera Solmar", pc.repo.canciones.first().single().let { it.titulo to it.artista })
        File(dentro, "Otra.flac").writeText("x"); File(m, "Vera Solmar - Faro.mp3").delete(); pc.repo.sincronizar()
        assertEquals("Otra", pc.repo.canciones.first().single().titulo)
        assertEquals(File(dentro, "Otra.flac"), Uri.parse(pc.repo.canciones.first().single().uri).archivo)
    }
}
