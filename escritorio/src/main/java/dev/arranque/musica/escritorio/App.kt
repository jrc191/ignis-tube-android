package dev.arranque.musica.escritorio

import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.Letra
import dev.arranque.musica.enlinea.YouTubeMusic
import dev.arranque.musica.player.FuentesEnLinea
import dev.arranque.musica.player.MotorMusica
import dev.arranque.musica.presentation.Ajustes
import dev.arranque.musica.presentation.BibliotecaViewModel
import dev.arranque.musica.presentation.ContenedorMusica
import dev.arranque.musica.presentation.ReproductorViewModel
import dev.arranque.musica.tele.Tele
import dev.arranque.musica.trabajo.AnalisisBiblioteca
import dev.arranque.musica.trabajo.AvisoVersiones
import dev.arranque.musica.tube.Aperturas
import dev.arranque.musica.tube.RedYouTube
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.awt.Desktop
import java.io.File
import java.net.URI

/** La versión de la app; la pone Gradle al empaquetar. Con `ejecucion` es la de prueba que hace la CI, que vive junto a la de siempre. */
val DE_PRUEBA: Boolean = (System.getProperty("ignis.ejecucion")?.toIntOrNull() ?: 0) > 0

/**
 * Dónde guarda la app sus cosas: `%LOCALAPPDATA%\IgnisTube` (o `~/.local/share` al desarrollar en Linux). La de prueba, aparte. Nunca
 * donde está instalada (`%LOCALAPPDATA%\Ignis Tube`): al actualizar, Windows vacía esa carpeta.
 */
internal val CARPETA: File = System.getProperty("ignis.datos")?.let(::File) ?: System.getenv("LOCALAPPDATA")?.let { local ->
    val nueva = File(local, "IgnisTube/" + if (DE_PRUEBA) "prueba" else "datos")
    val vieja = File(local, if (DE_PRUEBA) "Ignis Tube Prueba" else "Ignis Tube")
    if (!nueva.exists()) try {
        nueva.mkdirs()
        // Lo que se guardaba junto al programa, si sigue ahí.
        for (n in listOf("databases", "shared_prefs", "files", "ignis.db", "ignis-antigua.db")) File(vieja, n).takeIf { it.exists() }?.renameTo(File(nueva, n))
    } catch (_: Exception) {}
    nueva
} ?: File(System.getProperty("user.home"), ".local/share/ignis-tube")

/** Lo que en el móvil hacen el proceso y la actividad: enciende las piezas de la app en su orden y las apaga al salir. */
internal class App {
    val contexto = Context(CARPETA, "dev.arranque.tube.pc" + if (DE_PRUEBA) ".prueba" else "").apply { alAbrir = ::abrir }
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    /** Cierra la app entera; lo pone la ventana. */
    @Volatile var alSalir: () -> Unit = {}
    val bib: BibliotecaViewModel
    val rep: ReproductorViewModel
    val contenedor: ContenedorMusica

    /** El verso que suena, para el título de la ventana (Ajustes → Letra); null si no hay o está apagado. */
    val verso = MutableStateFlow<String?>(null)

    init {
        contexto.cacheDir.listFiles { f -> f.name.startsWith("pcm") || f.name.startsWith("videoclip") }?.forEach { it.delete() }
        Migracion.hacer(contexto)
        Ajustes.iniciar(contexto)
        FuentesEnLinea.resolutor = YouTubeMusic
        YouTubeMusic.alturaVideo = 1080
        RedYouTube.iniciar(contexto)
        Tele.iniciar(contexto)
        contenedor = ContenedorMusica.obtener(contexto)
        bib = BibliotecaViewModel(contenedor)
        rep = ReproductorViewModel(contenedor)
        AnalisisBiblioteca.programar(contexto, Ajustes.analisisAlCargar)
        if (Ajustes.analisisAlCargar) AnalisisBiblioteca.alActualizar(contexto)
        AvisoVersiones.programar(contexto, Ajustes.avisarVersiones)
        UltimaCola(contexto, contenedor.motor, ambito)
        ambito.launch { seguirVerso() }
        ambito.launch { delay(2_000); contenedor.biblioteca.sincronizar() }
    }

    private suspend fun seguirVerso() {
        var id: String? = null
        var letra: Letra? = null
        while (true) {
            val e = contenedor.reproductor.estado.value
            val c = e.actual?.takeIf { e.reproduciendo && Ajustes.letraFuera }
            if (c == null) { verso.value = null; delay(1_000); continue }
            if (c.id != id) { id = c.id; letra = contenedor.letraLista(c)?.takeIf { it.sincronizada } }
            contenedor.reproductor.refrescarPosicion()
            val ms = contenedor.reproductor.estado.value.posicionMs + Ajustes.letraDesfaseMs
            verso.value = letra?.lineas?.lastOrNull { it.ms <= ms }?.texto?.replace(Regex("\\s*\\n\\s*"), " / ")?.takeIf { it.isNotBlank() }
            delay(if (letra == null) 1_000 else 250)
        }
    }

    /** Enlaces en el navegador, los instaladores y las carpetas con lo suyo, y las notificaciones en la propia app. */
    private fun abrir(i: Intent) {
        val u = i.data
        val f = u?.archivo
        when {
            i.action == "abrir" -> { Aperturas.desde(i); if (i.getBooleanExtra(AvisoVersiones.EXTRA, false)) ambito.launch(Dispatchers.Main) { dev.arranque.musica.presentation.Actualizaciones.comprobar(contexto, aMano = true) } }
            // Una versión nueva ya descargada: se instala sola y la app se vuelve a abrir.
            f != null && f.extension == "msi" && Actualizador.preparar(f, contenedor.motor.estado.value.reproduciendo) -> alSalir()
            f != null -> try { Desktop.getDesktop().open(f) } catch (_: Exception) { throw ActivityNotFoundException() }
            u != null && u.scheme in setOf("https", "http", "mailto") -> try { Desktop.getDesktop().browse(URI(u.toString())) } catch (_: Exception) { throw ActivityNotFoundException() }
            i.action == "android.settings.panel.action.VOLUME" -> abrir(Intent("ms-settings:sound"))
            i.action?.startsWith("ms-settings:") == true -> try { Desktop.getDesktop().browse(URI(i.action!!)) } catch (_: Exception) { throw ActivityNotFoundException() }
            else -> throw ActivityNotFoundException()
        }
    }

    fun cerrar() {
        ambito.cancel()
        UltimaCola.guardarPosicion(contexto, contenedor.motor)
        contenedor.motor.pc.cerrar()
        android.content.Guardado.terminar()
    }

    companion object { fun alNotificar(f: (titulo: String, texto: String, abrir: Intent?) -> Unit) { NotificationManager.alAvisar = { f(it.titulo, it.texto, it.abrir) } } }
}

/** La cola con la que se cerró la app: al volver está en pausa donde se quedó. */
internal class UltimaCola(private val contexto: Context, private val motor: MotorMusica, ambito: CoroutineScope) {
    @Serializable
    private data class Guardada(
        val id: String, val uri: String, val titulo: String, val artista: String, val album: String, val duracionMs: Long, val pista: Int, val formato: String, val carpeta: String, val anio: Int = 0, val genero: String = "",
    ) {
        fun aCancion() = Cancion(id, uri, titulo, artista, album, duracionMs, pista, formato, carpeta, null, 0, anio, genero)
    }
    @Serializable
    private data class Cola(val canciones: List<Guardada>, val indice: Int)

    private val archivo = File(contexto.filesDir, "cola.json")

    init {
        try {
            if (archivo.isFile) Json.decodeFromString(Cola.serializer(), archivo.readText()).let { c ->
                val prefs = contexto.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val i = prefs.getInt("indice", c.indice)
                motor.pc.restaurar(c.canciones.map { it.aCancion() }, i, prefs.getLong("posicion", 0))
            }
        } catch (_: Exception) {}
        motor.pc.alCambiarCola = { l, i -> ambito.launch(Dispatchers.IO) { guardar(l, i) } }
        // Por si Windows se apaga con la app abierta.
        ambito.launch { while (true) { delay(20_000); if (motor.estado.value.reproduciendo) guardarPosicion(contexto, motor) } }
    }

    @Synchronized
    private fun guardar(l: List<Cancion>, i: Int) {
        val desde = (i - 50).coerceAtLeast(0)
        val c = Cola(l.drop(desde).take(500).map { Guardada(it.id, it.uri, it.titulo, it.artista, it.album, it.duracionMs, it.pista, it.formato, it.carpeta, it.anio, it.genero) }, i - desde)
        try { archivo.writeText(Json.encodeToString(Cola.serializer(), c)) } catch (_: Exception) {}
        guardarPosicion(contexto, motor)
    }

    companion object {
        private const val PREFS = "cola"
        fun guardarPosicion(contexto: Context, motor: MotorMusica) {
            val e = motor.estado.value
            contexto.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("indice", (e.indice - (e.indice - 50).coerceAtLeast(0)).coerceAtLeast(0)).putLong("posicion", e.posicionMs).apply()
        }
    }
}

/** Lo que guardó la primera app de Windows (carpetas y móvil emparejado), para no tener que ponerlo otra vez. */
internal object Migracion {
    fun hacer(c: Context) {
        val vieja = File(CARPETA, "ignis.db")
        if (!vieja.isFile) return
        try {
            java.sql.DriverManager.getConnection("jdbc:sqlite:${vieja.path}").use { con ->
                fun leer(sql: String): List<String> = con.createStatement().use { s -> s.executeQuery(sql).use { r -> buildList { while (r.next()) add(r.getString(1)) } } }
                leer("SELECT valor FROM ajuste WHERE clave='emparejado'").firstOrNull()?.takeIf { it.isNotEmpty() }?.let { org.json.JSONObject(it) }?.let { e ->
                    c.getSharedPreferences("tele_movil", Context.MODE_PRIVATE).edit().putString("id", e.getString("id")).putString("nombre", e.getString("nombre")).putString("host", e.getString("host"))
                        .putInt("puerto", e.getInt("puerto")).putString("token", e.getString("token")).apply()
                }
                leer("SELECT valor FROM ajuste WHERE clave='pcId'").firstOrNull()?.let { c.getSharedPreferences("pc_sesion", Context.MODE_PRIVATE).edit().putString("id", it).apply() }
                val base = dev.arranque.musica.data.BaseMusica(c)
                val db = base.writableDatabase
                fun valores(vararg v: Pair<String, Any?>) = android.content.ContentValues().apply { v.forEach { (k, x) -> valores[k] = x } }
                for (r in leer("SELECT ruta FROM carpeta")) db.insertWithOnConflict("carpetas", null, valores("uri" to android.net.Uri.fromFile(File(r)).toString()), 4)
                // Las listas y favoritas de YouTube Music; las de archivos del PC tienen aquí otro identificador.
                con.createStatement().use { s -> s.executeQuery("SELECT id,uri,titulo,artista,album,duracion FROM cancion WHERE uri LIKE 'yt://%'").use { r -> while (r.next()) db.insertWithOnConflict("canciones", null, valores("id" to r.getString(1), "uri" to r.getString(2), "titulo" to r.getString(3), "artista" to r.getString(4), "album" to r.getString(5), "duracion" to r.getLong(6), "pista" to 0, "formato" to "YT", "carpeta" to dev.arranque.musica.domain.UriEnLinea.CARPETA, "modificado" to 0L, "tamano" to 0L, "anio" to 0, "genero" to ""), 4) } }
                val deYt = "IN (SELECT id FROM cancion WHERE uri LIKE 'yt://%')"
                for (f in leer("SELECT cancion FROM favorita WHERE cancion $deYt")) db.insertWithOnConflict("favoritos", null, valores("cancion_id" to f, "fecha" to System.currentTimeMillis()), 4)
                for (l in leer("SELECT id FROM lista")) {
                    val id = db.insert("listas", null, valores("nombre" to leer("SELECT nombre FROM lista WHERE id=$l").first()))
                    leer("SELECT cancion FROM lista_cancion WHERE lista=$l AND cancion $deYt ORDER BY posicion").forEachIndexed { i, x -> db.insertWithOnConflict("lista_canciones", null, valores("lista_id" to id, "cancion_id" to x, "orden" to i), 4) }
                }
                base.close()
            }
        } catch (_: Exception) {
            // Era de prueba: si no se puede leer, se empieza de cero.
        }
        // Se aparta, no se borra.
        vieja.renameTo(File(CARPETA, "ignis-antigua.db"))
    }
}
