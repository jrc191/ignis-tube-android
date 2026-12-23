package dev.arranque.musica.escritorio

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import java.awt.Window

/** La barra de título de Windows, oscura o clara según el tema de la app (Windows 10 2004 y posteriores). */
internal object BarraWindows {
    @Suppress("FunctionName")
    private interface Dwm : Library { fun DwmSetWindowAttribute(ventana: Pointer, atributo: Int, valor: IntByReference, tamano: Int): Int }
    private val dwm by lazy { Native.load("dwmapi", Dwm::class.java) }
    private const val MODO_OSCURO = 20

    fun oscura(w: Window, oscura: Boolean) {
        try { dwm.DwmSetWindowAttribute(Native.getComponentPointer(w), MODO_OSCURO, IntByReference(if (oscura) 1 else 0), 4) } catch (_: Throwable) {}
    }
}
