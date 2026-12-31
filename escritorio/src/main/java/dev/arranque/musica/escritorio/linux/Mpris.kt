@file:Suppress("FunctionName")

package dev.arranque.musica.escritorio.linux

import android.content.Context
import android.graphics.Bitmap
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.Repetir
import dev.arranque.musica.domain.albumConocido
import dev.arranque.musica.presentation.CachePortadas
import dev.arranque.musica.presentation.ContenedorMusica
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.interfaces.DBusInterface
import org.freedesktop.dbus.interfaces.Properties
import org.freedesktop.dbus.messages.DBusSignal
import org.freedesktop.dbus.types.Variant
import java.io.File
import javax.swing.SwingUtilities
import kotlin.math.abs

@DBusInterfaceName("org.mpris.MediaPlayer2")
internal interface MprisApp : DBusInterface {
    fun Raise()
    fun Quit()
}

@DBusInterfaceName("org.mpris.MediaPlayer2.Player")
internal interface MprisPlayer : DBusInterface {
    fun Next()
    fun Previous()
    fun Pause()
    fun PlayPause()
    fun Stop()
    fun Play()
    fun Seek(us: Long)
    fun SetPosition(pista: DBusPath, us: Long)
    fun OpenUri(uri: String)
    class Seeked(ruta: String, val us: Long) : DBusSignal(ruta, us)
}

/**
 * Las teclas multimedia, los auriculares y la tarjeta de «reproduciendo» del escritorio (en KDE, junto al volumen y en la pantalla
 * de bloqueo). En Windows lo hace mpv; en Linux es un servicio del bus que atiende la propia app. Enseña y maneja lo que suena en
 * la sesión, también si suena en el móvil o en la tele.
 */
internal class Mpris(private val contexto: Context, private val contenedor: ContenedorMusica, private val ambito: CoroutineScope, private val entrada: String, private val mostrar: () -> Unit, private val salir: () -> Unit) : MprisApp, MprisPlayer, Properties {
    private val rep = contenedor.reproductor
    private var antes: EstadoReproductor? = null
    private var hora = 0L
    @Volatile private var portada: Pair<String, File?>? = null
    private var bajando: Job? = null

    fun iniciar() {
        val con = Bus.conexion ?: return
        try {
            con.exportObject(RUTA, this)
            // Con el número de proceso detrás si ya hay otra: la de prueba y la de siempre pueden estar abiertas a la vez.
            try { con.requestBusName(NOMBRE) } catch (_: Exception) { con.requestBusName("$NOMBRE.instance${ProcessHandle.current().pid()}") }
        } catch (e: Exception) { System.err.println("Sin teclas multimedia: $e"); return }
        ambito.launch(Dispatchers.Main) { rep.estado.collect(::seguir) }
        ambito.launch { contenedor.motor.pc.volumen.collect { avisar(listOf("Volume")) } }
    }

    private fun seguir(e: EstadoReproductor) {
        val a = antes; val ahora = System.currentTimeMillis()
        antes = e; val pasado = if (a?.reproduciendo == true) ahora - hora else 0; hora = ahora
        val c = e.actual
        if (c?.uri != portada?.first) {
            portada = c?.uri?.let { it to null }
            bajando?.cancel()
            if (c != null) bajando = ambito.launch(Dispatchers.IO) { buscarPortada(c.uri) }
        }
        // Mientras suena, el escritorio cuenta el tiempo él solo: solo se le dice lo que cambia.
        if (a == null || a.actual != c || a.duracionMs != e.duracionMs || a.reproduciendo != e.reproduciendo || a.repetir != e.repetir || a.aleatorio != e.aleatorio) avisar(CAMBIAN)
        else if (abs(e.posicionMs - a.posicionMs - pasado) > 1_500) try { Bus.conexion?.sendMessage(MprisPlayer.Seeked(RUTA, e.posicionMs * 1_000)) } catch (_: Exception) {}
    }

    /** El escritorio lee la portada de un archivo. Con otro nombre cada vez: si no, mostraría la anterior. */
    private suspend fun buscarPortada(uri: String) {
        try {
            val b = CachePortadas.obtener(contexto, uri, 600) ?: return
            val dir = File(contexto.cacheDir, "mpris").apply { mkdirs() }
            val f = File(dir, "${Integer.toHexString(uri.hashCode())}.jpg")
            f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            dir.listFiles()?.filter { it != f }?.forEach { it.delete() }
            if (portada?.first == uri) { portada = uri to f; avisar(listOf("Metadata")) }
        } catch (e: CancellationException) { throw e } catch (_: Exception) {}
    }

    private fun avisar(cuales: List<String>) {
        try { Bus.conexion?.sendMessage(Properties.PropertiesChanged(RUTA, PLAYER, cuales.associateWith { valor(PLAYER, it)!! }, emptyList())) } catch (_: Exception) {}
    }

    private fun valor(interfaz: String, cual: String): Variant<*>? {
        val e = rep.estado.value
        val c = e.actual
        if (interfaz == APP) return when (cual) {
            "Identity" -> Variant("Ignis Tube")
            "DesktopEntry" -> Variant(entrada)
            "CanQuit", "CanRaise" -> Variant(true)
            "HasTrackList" -> Variant(false)
            "SupportedUriSchemes", "SupportedMimeTypes" -> Variant(emptyList<String>(), "as")
            else -> null
        }
        return when (cual) {
            "PlaybackStatus" -> Variant(if (c == null) "Stopped" else if (e.reproduciendo) "Playing" else "Paused")
            "LoopStatus" -> Variant(when (e.repetir) { Repetir.NO -> "None"; Repetir.UNA -> "Track"; Repetir.TODO -> "Playlist" })
            "Shuffle" -> Variant(e.aleatorio)
            "Rate", "MinimumRate", "MaximumRate" -> Variant(1.0)
            "Volume" -> Variant((rep.otro?.estado?.volumen ?: contenedor.motor.pc.volumen.value) / 100.0)
            "Position" -> { rep.refrescarPosicion(); Variant(rep.estado.value.posicionMs * 1_000) }
            "CanControl" -> Variant(true)
            "CanGoNext", "CanGoPrevious", "CanPlay", "CanPause", "CanSeek" -> Variant(c != null)
            "Metadata" -> Variant(
                buildMap<String, Variant<*>> {
                    put("mpris:trackid", Variant(DBusPath(if (c == null) "/org/mpris/MediaPlayer2/TrackList/NoTrack" else PISTA + Integer.toHexString(c.id.hashCode()))))
                    if (c != null) {
                        put("xesam:title", Variant(c.titulo)); put("xesam:artist", Variant(listOf(c.artista), "as"))
                        c.albumConocido?.let { put("xesam:album", Variant(it)) }
                        (if (e.duracionMs > 0) e.duracionMs else c.duracionMs).takeIf { it > 0 }?.let { put("mpris:length", Variant(it * 1_000)) }
                        portada?.takeIf { it.first == c.uri }?.second?.let { put("mpris:artUrl", Variant(it.toURI().toString().replaceFirst("file:/", "file:///"))) }
                    }
                },
                "a{sv}",
            )
            else -> null
        }
    }

    // Las órdenes llegan en hilos del bus; el reproductor se maneja desde el de la ventana, como con los botones.
    private fun hacer(f: () -> Unit) = SwingUtilities.invokeLater(f)
    private fun sonando(si: Boolean) = hacer { if (rep.estado.value.actual != null && rep.estado.value.reproduciendo != si) rep.alternar() }

    override fun Raise() = hacer(mostrar)
    override fun Quit() = hacer(salir)
    override fun Next() = hacer { rep.siguiente() }
    override fun Previous() = hacer { rep.anterior() }
    override fun Pause() = sonando(false)
    override fun Stop() = sonando(false)
    override fun Play() = sonando(true)
    override fun PlayPause() = hacer { if (rep.estado.value.actual != null) rep.alternar() }
    override fun Seek(us: Long) = hacer { rep.refrescarPosicion(); rep.buscar((rep.estado.value.posicionMs + us / 1_000).coerceAtLeast(0)) }
    override fun SetPosition(pista: DBusPath, us: Long) = hacer { if (pista.path == PISTA + Integer.toHexString(rep.estado.value.actual?.id.hashCode())) rep.buscar(us / 1_000) }
    override fun OpenUri(uri: String) {}

    @Suppress("UNCHECKED_CAST")
    override fun <A : Any?> Get(interfaz: String, cual: String): A = (valor(interfaz, cual) ?: throw org.freedesktop.dbus.errors.UnknownProperty(cual)) as A
    override fun GetAll(interfaz: String): Map<String, Variant<*>> = (if (interfaz == APP) DE_LA_APP else if (interfaz == PLAYER) DEL_PLAYER else emptyList()).associateWith { valor(interfaz, it)!! }
    override fun <A : Any?> Set(interfaz: String, cual: String, valor: A) {
        val v = (valor as? Variant<*>)?.value ?: valor
        hacer {
            when (cual) {
                "Volume" -> (v as? Number)?.let { n -> val x = (n.toDouble() * 100).toInt().coerceIn(0, 100); if (rep.otro?.estado?.volumen != null) rep.volumenDelOtro(x) else contenedor.motor.pc.fijarVolumen(x) }
                "Shuffle" -> (v as? Boolean)?.let(rep::aleatorio)
                "LoopStatus" -> rep.repetir(when (v) { "Track" -> Repetir.UNA; "Playlist" -> Repetir.TODO; else -> Repetir.NO })
            }
        }
    }

    override fun isRemote() = false
    override fun getObjectPath() = RUTA

    private companion object {
        const val RUTA = "/org/mpris/MediaPlayer2"
        const val NOMBRE = "org.mpris.MediaPlayer2.ignistube"
        const val APP = "org.mpris.MediaPlayer2"
        const val PLAYER = "org.mpris.MediaPlayer2.Player"
        const val PISTA = "/dev/arranque/ignistube/pista/"
        val DE_LA_APP = listOf("Identity", "DesktopEntry", "CanQuit", "CanRaise", "HasTrackList", "SupportedUriSchemes", "SupportedMimeTypes")
        val CAMBIAN = listOf("PlaybackStatus", "LoopStatus", "Shuffle", "Metadata", "CanGoNext", "CanGoPrevious", "CanPlay", "CanPause", "CanSeek")
        val DEL_PLAYER = CAMBIAN + listOf("Rate", "MinimumRate", "MaximumRate", "Volume", "Position", "CanControl")
    }
}
