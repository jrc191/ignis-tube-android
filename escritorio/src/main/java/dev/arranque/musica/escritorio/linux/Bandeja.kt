@file:Suppress("FunctionName")

package dev.arranque.musica.escritorio.linux

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.arranque.musica.escritorio.ENTRADA
import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.Struct
import org.freedesktop.dbus.Tuple
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.annotations.Position
import org.freedesktop.dbus.interfaces.DBus
import org.freedesktop.dbus.interfaces.DBusInterface
import org.freedesktop.dbus.interfaces.Properties
import org.freedesktop.dbus.messages.DBusSignal
import org.freedesktop.dbus.types.UInt32
import org.freedesktop.dbus.types.Variant
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.geom.Ellipse2D
import java.awt.geom.Rectangle2D
import java.awt.image.BufferedImage
import java.io.File
import java.util.concurrent.CountDownLatch
import javax.swing.SwingUtilities

/** Una opción del menú del icono de la bandeja. */
internal class LineaBandeja(val texto: String, val activa: Boolean = true, val hacer: () -> Unit)

@DBusInterfaceName("org.kde.StatusNotifierWatcher")
internal interface VigilanteBandeja : DBusInterface { fun RegisterStatusNotifierItem(servicio: String) }

@DBusInterfaceName("org.kde.StatusNotifierItem")
internal interface IconoBandeja : DBusInterface {
    fun Activate(x: Int, y: Int)
    fun SecondaryActivate(x: Int, y: Int)
    fun ContextMenu(x: Int, y: Int)
    fun Scroll(cuanto: Int, direccion: String)
    class NewTitle(ruta: String) : DBusSignal(ruta)
    class NewToolTip(ruta: String) : DBusSignal(ruta)
}

internal class Imagen(@field:Position(0) @JvmField val ancho: Int, @field:Position(1) @JvmField val alto: Int, @field:Position(2) @JvmField val argb: ByteArray) : Struct()
internal class Rotulo(@field:Position(0) @JvmField val icono: String, @field:Position(1) @JvmField val imagenes: List<Imagen>, @field:Position(2) @JvmField val titulo: String, @field:Position(3) @JvmField val texto: String) : Struct()
internal class Nodo(@field:Position(0) @JvmField val id: Int, @field:Position(1) @JvmField val datos: Map<String, Variant<*>>, @field:Position(2) @JvmField val hijos: List<Variant<*>>) : Struct()
internal class DatosNodo(@field:Position(0) @JvmField val id: Int, @field:Position(1) @JvmField val datos: Map<String, Variant<*>>) : Struct()
internal class Pulsado(@field:Position(0) @JvmField val id: Int, @field:Position(1) @JvmField val que: String, @field:Position(2) @JvmField val datos: Variant<*>, @field:Position(3) @JvmField val hora: UInt32) : Struct()
internal class Arbol<A, B>(@field:Position(0) @JvmField val version: A, @field:Position(1) @JvmField val raiz: B) : Tuple()

@DBusInterfaceName("com.canonical.dbusmenu")
internal interface MenuBandeja : DBusInterface {
    fun GetLayout(padre: Int, niveles: Int, cuales: List<String>): Arbol<UInt32, Nodo>
    fun GetGroupProperties(ids: List<Int>, cuales: List<String>): List<DatosNodo>
    fun GetProperty(id: Int, cual: String): Variant<*>
    fun Event(id: Int, que: String, datos: Variant<*>, hora: UInt32)
    fun EventGroup(eventos: List<Pulsado>): List<Int>
    fun AboutToShow(id: Int): Boolean
    class LayoutUpdated(ruta: String, val version: UInt32, val padre: Int) : DBusSignal(ruta, version, padre)
}

/**
 * El icono junto al reloj, como lo piden KDE y GNOME (StatusNotifierItem): la app dice qué icono y qué menú, y los pinta el escritorio
 * con su tamaño y sus colores.
 */
internal object Bandeja {
    private const val VIGILANTE = "org.kde.StatusNotifierWatcher"
    private const val RUTA = "/StatusNotifierItem"
    private const val MENU = "/MenuBar"

    /** Si el escritorio tiene bandeja; null mientras no se sabe. GNOME sin su extensión no tiene. */
    var hay by mutableStateOf<Boolean?>(null); private set

    @Volatile private var titulo = "Ignis Tube"
    @Volatile private var lineas: List<LineaBandeja?> = emptyList()
    @Volatile private var abrir: () -> Unit = {}
    @Volatile private var version = 1L

    private val conMenu = CountDownLatch(1)

    /** Espera a tener el menú: GNOME lo lee nada más apuntarse y, si está vacío, así se queda. */
    fun iniciar() {
        conMenu.await()
        val con = Bus.conexion ?: run { hay = false; return }
        try {
            con.exportObject(RUTA, Icono)
            con.exportObject(MENU, Menu)
            // Se apunta otra vez si el panel se reinicia, o si aparece después que la app.
            con.addSigHandler(DBus.NameOwnerChanged::class.java) { s -> if (s.name == VIGILANTE) { if (s.newOwner.isEmpty()) hay = false else apuntarse() } }
            if (con.getRemoteObject("org.freedesktop.DBus", "/org/freedesktop/DBus", DBus::class.java).NameHasOwner(VIGILANTE)) apuntarse() else hay = false
        } catch (e: Exception) { System.err.println("Sin icono en la bandeja: $e"); hay = false }
    }

    private fun apuntarse() {
        hay = try { Bus.conexion!!.run { getRemoteObject(VIGILANTE, "/StatusNotifierWatcher", VigilanteBandeja::class.java).RegisterStatusNotifierItem(uniqueName) }; true }
        catch (e: Exception) { System.err.println("Sin icono en la bandeja: $e"); false }
    }

    /** Lo que suena y el menú de ahora. */
    fun poner(suena: String, menu: List<LineaBandeja?>, alAbrir: () -> Unit) {
        abrir = alAbrir
        val igual = menu.map { it?.texto to it?.activa } == lineas.map { it?.texto to it?.activa }
        lineas = menu
        val otro = suena != titulo
        titulo = suena
        conMenu.countDown()
        if (hay != true) return
        try {
            if (otro) { Bus.conexion?.sendMessage(IconoBandeja.NewTitle(RUTA)); Bus.conexion?.sendMessage(IconoBandeja.NewToolTip(RUTA)) }
            if (!igual) Bus.conexion?.sendMessage(MenuBandeja.LayoutUpdated(MENU, UInt32(++version), 0))
        } catch (_: Exception) {}
    }

    /** La nota sola, por si el escritorio no encuentra el icono instalado. Los colores van en orden de red. */
    private val imagenes by lazy {
        listOf(22, 32, 48, 64).map { n ->
            val b = BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB)
            b.createGraphics().apply {
                setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                transform(AffineTransform.getScaleInstance(n / 24.0, n / 24.0)); color = Color(0x97FF8A)
                fill(Ellipse2D.Double(6.0, 13.0, 8.0, 8.0)); fill(Rectangle2D.Double(12.0, 3.0, 2.0, 14.0)); fill(Rectangle2D.Double(12.0, 3.0, 6.0, 4.0)); dispose()
            }
            Imagen(n, n, java.nio.ByteBuffer.allocate(n * n * 4).apply { for (y in 0 until n) for (x in 0 until n) putInt(b.getRGB(x, y)) }.array())
        }
    }
    private val carpetaIconos: String by lazy { System.getProperty("jpackage.app-path")?.let { File(it).parentFile.parentFile.path }.orEmpty() }

    private abstract class Objeto(private val ruta: String) : Properties {
        abstract val todo: Map<String, () -> Variant<*>>
        @Suppress("UNCHECKED_CAST")
        override fun <A : Any?> Get(interfaz: String, cual: String): A = (todo[cual]?.invoke() ?: throw org.freedesktop.dbus.errors.UnknownProperty(cual)) as A
        override fun GetAll(interfaz: String): Map<String, Variant<*>> = todo.mapValues { it.value() }
        override fun <A : Any?> Set(interfaz: String, cual: String, valor: A) {}
        override fun isRemote() = false
        override fun getObjectPath() = ruta
    }

    private object Icono : Objeto(RUTA), IconoBandeja {
        override val todo = mapOf<String, () -> Variant<*>>(
            "Category" to { Variant("ApplicationStatus") }, "Id" to { Variant(ENTRADA) }, "Title" to { Variant(titulo) }, "Status" to { Variant("Active") },
            "WindowId" to { Variant(0) }, "ItemIsMenu" to { Variant(false) }, "Menu" to { Variant(DBusPath(MENU)) },
            "IconName" to { Variant("$ENTRADA-symbolic") }, "IconThemePath" to { Variant(carpetaIconos) }, "IconPixmap" to { Variant(imagenes, "a(iiay)") },
            "OverlayIconName" to { Variant("") }, "AttentionIconName" to { Variant("") },
            "ToolTip" to { Variant(Rotulo("", emptyList(), "Ignis Tube", titulo.takeIf { it != "Ignis Tube" }?.replace("&", "&amp;")?.replace("<", "&lt;").orEmpty()), "(sa(iiay)ss)") },
        )
        override fun Activate(x: Int, y: Int) = SwingUtilities.invokeLater { abrir() }
        override fun SecondaryActivate(x: Int, y: Int) = SwingUtilities.invokeLater { lineas.getOrNull(2)?.takeIf { it.activa }?.hacer?.invoke() }   // botón central: pausa
        override fun ContextMenu(x: Int, y: Int) {}
        override fun Scroll(cuanto: Int, direccion: String) {}
    }

    // Los números van con el sitio en la lista, desde el 1; el 0 es el menú entero.
    private object Menu : Objeto(MENU), MenuBandeja {
        override val todo = mapOf<String, () -> Variant<*>>("Version" to { Variant(UInt32(3)) }, "TextDirection" to { Variant("ltr") }, "Status" to { Variant("normal") }, "IconThemePath" to { Variant(emptyList<String>(), "as") })
        private fun datos(id: Int): Map<String, Variant<*>> {
            if (id == 0) return mapOf("children-display" to Variant("submenu"))
            val l = lineas.getOrNull(id - 1) ?: return mapOf("type" to Variant("separator"), "visible" to Variant(id <= lineas.size))
            return mapOf("label" to Variant(l.texto.replace("_", "__")), "enabled" to Variant(l.activa), "visible" to Variant(true))
        }
        override fun GetLayout(padre: Int, niveles: Int, cuales: List<String>): Arbol<UInt32, Nodo> = Arbol(
            UInt32(version),
            Nodo(padre, datos(padre), if (padre != 0 || niveles == 0) emptyList() else lineas.indices.map { Variant(Nodo(it + 1, datos(it + 1), emptyList()), "(ia{sv}av)") }),
        )
        override fun GetGroupProperties(ids: List<Int>, cuales: List<String>) = ids.ifEmpty { (0..lineas.size).toList() }.map { DatosNodo(it, datos(it)) }
        override fun GetProperty(id: Int, cual: String): Variant<*> = datos(id)[cual] ?: Variant("")
        override fun Event(id: Int, que: String, datos: Variant<*>, hora: UInt32) { if (que == "clicked") lineas.getOrNull(id - 1)?.takeIf { it.activa }?.let { SwingUtilities.invokeLater(it.hacer) } }
        override fun EventGroup(eventos: List<Pulsado>): List<Int> { eventos.forEach { Event(it.id, it.que, it.datos, it.hora) }; return emptyList() }
        override fun AboutToShow(id: Int) = false
    }
}
