package dev.arranque.musica.escritorio

import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import dev.arranque.musica.data.ColaEnDisco
import dev.arranque.musica.escritorio.linux.Bus
import dev.arranque.musica.escritorio.linux.Linux
import dev.arranque.musica.escritorio.linux.Mpris
import dev.arranque.musica.domain.Letra
import dev.arranque.musica.domain.UriEnLinea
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.awt.Desktop
import java.io.File
import java.net.URI

/** La versión de la app; la pone Gradle al empaquetar. Con `ejecucion` es la de prueba que hace la CI, que vive junto a la de siempre. */
val DE_PRUEBA: Boolean = (System.getProperty("ignis.ejecucion")?.toIntOrNull() ?: 0) > 0

/**
 * Dónde guarda la app sus cosas: `%LOCALAPPDATA%\IgnisTube` o, en Linux, `~/.local/share/ignis-tube`. La de prueba, aparte. Nunca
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
} ?: File(System.getenv("XDG_DATA_HOME")?.takeIf { it.startsWith("/") } ?: (System.getProperty("user.home") + "/.local/share"), "ignis-tube/" + if (DE_PRUEBA) "prueba" else "datos")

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
        ambito.launch(Dispatchers.IO) { delay(3_000); adelantarLaActual() }
    }

    /** Pide ya la dirección de la canción con la que se cerró la app: al darle a reproducir, suena sin esperar a YouTube. */
    private suspend fun adelantarLaActual() {
        val id = contenedor.motor.estado.value.actual?.uri?.let(UriEnLinea::videoId) ?: return
        if (RedYouTube.politica.permitida()) try { YouTubeMusic.resolver(id, false) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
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
            f != null && (f.extension == "msi" || f.name.endsWith(".tar.gz")) && Actualizador.preparar(f, contenedor.motor.estado.value.reproduciendo) -> alSalir()
            Linux.es && f != null -> if (!Linux.abrir(f.path)) throw ActivityNotFoundException()
            Linux.es && u != null && u.scheme in setOf("https", "http", "mailto") -> if (!Linux.abrir(u.toString())) throw ActivityNotFoundException()
            Linux.es && i.action in setOf("android.settings.panel.action.VOLUME", "ms-settings:sound") -> if (!Linux.ajustes("kcm_pulseaudio", "sound")) throw ActivityNotFoundException()
            Linux.es && i.action?.startsWith("ms-settings:") == true -> if (!Linux.ajustes("kcm_bluetooth", "bluetooth")) throw ActivityNotFoundException()
            f != null -> try { Desktop.getDesktop().open(f) } catch (_: Exception) { throw ActivityNotFoundException() }
            u != null && u.scheme in setOf("https", "http", "mailto") -> try { Desktop.getDesktop().browse(URI(u.toString())) } catch (_: Exception) { throw ActivityNotFoundException() }
            i.action == "android.settings.panel.action.VOLUME" -> abrir(Intent("ms-settings:sound"))
            i.action?.startsWith("ms-settings:") == true -> try { Desktop.getDesktop().browse(URI(i.action!!)) } catch (_: Exception) { throw ActivityNotFoundException() }
            else -> throw ActivityNotFoundException()
        }
    }

    /** Las teclas multimedia y la tarjeta de lo que suena, en Linux. */
    fun enElEscritorio() = Mpris(contexto, contenedor, ambito, ENTRADA, { UnaSola.mostrar.tryEmit(Unit) }, { alSalir() }).iniciar()

    fun cerrar() {
        ambito.cancel()
        if (Linux.es) Bus.cerrar()
        UltimaCola.guardarPosicion(contexto, contenedor.motor)
        contenedor.motor.pc.cerrar()
        android.content.Guardado.terminar()
    }

    companion object { fun alNotificar(f: (titulo: String, texto: String, abrir: Intent?) -> Unit) { NotificationManager.alAvisar = { f(it.titulo, it.texto, it.abrir) } } }
}

/** La cola con la que se cerró la app: al volver está en pausa donde se quedó, y con la de antes por si se quiere recuperar. */
internal class UltimaCola(private val contexto: Context, private val motor: MotorMusica, ambito: CoroutineScope) {
    private val archivo = File(contexto.filesDir, "cola.json")
    private var tarea: Job? = null

    init {
        try {
            if (archivo.isFile) ColaEnDisco.leer(archivo.readText())?.let { g ->
                val prefs = contexto.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val id = prefs.getString("id", null)
                val apuntada = prefs.getInt("indice", 0)
                val i = if (g.canciones.getOrNull(apuntada)?.id == id) apuntada else g.canciones.indexOfFirst { it.id == id }
                motor.pc.restaurar(g, i.coerceAtLeast(0), if (i >= 0) prefs.getLong("posicion", 0) else 0)
            }
        } catch (_: java.io.IOException) {}
        // Un momento después de cambiar: al ordenarla cambia muchas veces seguidas.
        motor.pc.alCambiarCola = { g -> synchronized(this) { tarea?.cancel(); tarea = ambito.launch(Dispatchers.IO) { delay(400); guardar(g) } } }
        motor.colaPuesta()
        // Por si el PC se apaga con la app abierta.
        ambito.launch { while (true) { delay(20_000); if (motor.estado.value.reproduciendo) guardarPosicion(contexto, motor) } }
    }

    @Synchronized
    private fun guardar(g: ColaEnDisco) {
        try { if (g.canciones.isEmpty()) archivo.delete() else archivo.writeText(g.escribir()) } catch (_: java.io.IOException) {}
        guardarPosicion(contexto, motor)
    }

    companion object {
        private const val PREFS = "cola"
        fun guardarPosicion(contexto: Context, motor: MotorMusica) {
            val e = motor.estado.value
            val id = e.actual?.id ?: return
            contexto.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("id", id).putInt("indice", e.indice).putLong("posicion", e.posicionMs).apply()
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
