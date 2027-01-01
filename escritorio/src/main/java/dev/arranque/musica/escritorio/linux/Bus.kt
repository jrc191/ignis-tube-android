@file:Suppress("FunctionName")

package dev.arranque.musica.escritorio.linux

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.connections.impl.DBusConnectionBuilder
import org.freedesktop.dbus.interfaces.DBusInterface
import org.freedesktop.dbus.messages.DBusSignal
import org.freedesktop.dbus.types.UInt32
import org.freedesktop.dbus.types.Variant
import java.awt.SecondaryLoop
import java.awt.Toolkit
import java.io.File
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.swing.SwingUtilities

@DBusInterfaceName("org.freedesktop.Notifications")
internal interface Notificaciones : DBusInterface {
    fun Notify(app: String, sustituye: UInt32, icono: String, titulo: String, texto: String, acciones: List<String>, detalles: Map<String, Variant<*>>, ms: Int): UInt32
    class ActionInvoked(ruta: String, val id: UInt32, val accion: String) : DBusSignal(ruta, id, accion)
}

@DBusInterfaceName("org.freedesktop.ScreenSaver")
internal interface Salvapantallas : DBusInterface {
    fun Inhibit(app: String, motivo: String): UInt32
    fun UnInhibit(galleta: UInt32)
}

@DBusInterfaceName("org.freedesktop.portal.Settings")
internal interface AjustesPortal : DBusInterface {
    fun Read(grupo: String, clave: String): Variant<*>
    class SettingChanged(ruta: String, val grupo: String, val clave: String, val valor: Variant<*>) : DBusSignal(ruta, grupo, clave, valor)
}

@DBusInterfaceName("org.freedesktop.portal.FileChooser")
internal interface SelectorPortal : DBusInterface {
    fun OpenFile(ventana: String, titulo: String, opciones: Map<String, Variant<*>>): DBusPath
    fun SaveFile(ventana: String, titulo: String, opciones: Map<String, Variant<*>>): DBusPath
}

@DBusInterfaceName("org.freedesktop.portal.Request")
internal interface PeticionPortal : DBusInterface {
    class Response(ruta: String, val codigo: UInt32, val resultado: Map<String, Variant<*>>) : DBusSignal(ruta, codigo, resultado)
}

/**
 * Con lo que la app habla con el escritorio (KDE, GNOME…): sus notificaciones, su selector de archivos, su tema y su salvapantallas.
 * Son servicios comunes a todos, así que no hay que saber cuál es. Lo que un escritorio no tenga se queda sin hacer.
 */
internal object Bus {
    val conexion: DBusConnection? by lazy { if (!Linux.es) null else try { DBusConnectionBuilder.forAddress(System.getenv("DBUS_SESSION_BUS_ADDRESS") ?: "unix:path=${System.getenv("XDG_RUNTIME_DIR")}/bus").withShared(false).build() } catch (e: Exception) { System.err.println("Sin D-Bus: $e"); null } }

    fun cerrar() { try { conexion?.disconnect() } catch (_: Exception) {} }

    private inline fun <reified T : DBusInterface> servicio(nombre: String, ruta: String): T? = try { conexion?.getRemoteObject(nombre, ruta, T::class.java) } catch (_: Exception) { null }
    private inline fun <reified T : DBusInterface> portal(): T? = servicio("org.freedesktop.portal.Desktop", "/org/freedesktop/portal/desktop")

    // --- Notificaciones

    private val alPulsar = ConcurrentHashMap<Int, () -> Unit>()
    private val oyeAvisos by lazy {
        try { conexion?.addSigHandler(Notificaciones.ActionInvoked::class.java) { s -> alPulsar.remove(s.id.toInt())?.let { f -> SwingUtilities.invokeLater { f() } } } } catch (_: Exception) {}
    }

    /** false si este escritorio no enseña notificaciones. */
    fun avisar(titulo: String, texto: String, icono: String, pulsar: () -> Unit): Boolean = try {
        oyeAvisos
        // El texto admite etiquetas: un «&» suelto lo dejaría en blanco.
        val limpio = texto.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        val id = servicio<Notificaciones>("org.freedesktop.Notifications", "/org/freedesktop/Notifications")!!
            .Notify("Ignis Tube", UInt32(0), icono, titulo, limpio, listOf("default", "Abrir"), mapOf("desktop-entry" to Variant(icono)), -1)
        alPulsar[id.toInt()] = pulsar
        true
    } catch (_: Exception) { false }

    // --- Pantalla encendida

    private var galleta: UInt32? = null

    @Synchronized
    fun pantallaDespierta(si: Boolean) {
        if (si == (galleta != null)) return
        try {
            val s = servicio<Salvapantallas>("org.freedesktop.ScreenSaver", "/org/freedesktop/ScreenSaver") ?: return
            galleta = if (si) s.Inhibit("Ignis Tube", "Reproduciendo") else { galleta?.let(s::UnInhibit); null }
        } catch (_: Exception) { galleta = null }
    }

    // --- Tema y color de acento

    private const val ASPECTO = "org.freedesktop.appearance"
    /** Si el escritorio está en oscuro; null si no lo dice. */
    var oscuro by mutableStateOf<Boolean?>(null); private set
    /** Su color de acento; null si no lo dice. */
    var acento by mutableStateOf<Color?>(null); private set

    private fun leer(clave: String, v: Variant<*>) {
        var x: Any? = v
        while (x is Variant<*>) x = x.value
        when (clave) {
            "color-scheme" -> oscuro = when ((x as? Number)?.toInt()) { 1 -> true; 2 -> false; else -> null }
            // Tres números de 0 a 1; fuera de ahí es que no hay ninguno elegido.
            "accent-color" -> acento = (x as? Array<*>)?.map { (it as? Number)?.toFloat() ?: -1f }?.takeIf { it.size == 3 && it.all { n -> n in 0f..1f } }?.let { (r, g, b) -> Color(r, g, b) }
        }
    }

    /** Los lee y sigue sus cambios. */
    fun seguirAspecto() {
        val s = portal<AjustesPortal>() ?: return
        for (clave in listOf("color-scheme", "accent-color")) try { leer(clave, s.Read(ASPECTO, clave)) } catch (_: Exception) {}
        try { conexion?.addSigHandler(AjustesPortal.SettingChanged::class.java) { if (it.grupo == ASPECTO) leer(it.clave, it.valor) } } catch (_: Exception) {}
    }

    // --- Elegir archivos y carpetas

    class Eleccion(val archivo: File?)
    private val numero = AtomicInteger()

    /** El selector del propio escritorio. null si no lo tiene: entonces toca el de Java. Se llama desde el hilo de la ventana, que sigue pintando mientras tanto. */
    fun elegir(titulo: String, carpeta: Boolean, guardarComo: String?): Eleccion? {
        val con = conexion ?: return null
        val p = portal<SelectorPortal>() ?: return null
        var espera: SecondaryLoop? = null
        var contestado = false
        var elegido: File? = null
        val ficha = "ignis${numero.incrementAndGet()}"
        // La ruta en la que va a contestar se sabe de antemano: así no se escapa una respuesta muy rápida.
        val ruta = "/org/freedesktop/portal/desktop/request/${con.uniqueName.removePrefix(":").replace('.', '_')}/$ficha"
        return try {
            con.addSigHandler(PeticionPortal.Response::class.java) { r ->
                if (r.path == ruta) {
                    val uris = r.resultado["uris"]?.value as? Collection<*>
                    val f = uris?.firstOrNull()?.toString()?.takeIf { r.codigo.toInt() == 0 }?.let { File(URI(it)) }
                    // En el hilo de la ventana: así no puede llegar entre mirar si ha contestado y ponerse a esperar.
                    SwingUtilities.invokeLater { elegido = f; contestado = true; espera?.exit() }
                }
            }.use {
                val opciones = HashMap<String, Variant<*>>().apply { put("handle_token", Variant(ficha)); put("modal", Variant(true)) }
                if (guardarComo != null) p.SaveFile("", titulo, opciones.apply { put("current_name", Variant(guardarComo)) }) else p.OpenFile("", titulo, opciones.apply { put("directory", Variant(carpeta)) })
                // Puede volver antes de tiempo (la primera vez, al arrancar la ventana): se espera a que haya respuesta.
                while (!contestado) { espera = Toolkit.getDefaultToolkit().systemEventQueue.createSecondaryLoop(); espera.enter() }
            }
            Eleccion(elegido)
        } catch (e: Exception) { e.printStackTrace(); null }
    }
}
