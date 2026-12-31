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

/** «Mantener la pantalla encendida»: mientras se pida, el sistema no apaga la pantalla. */
internal object PantallaDespierta {
    @Suppress("FunctionName")
    private interface Kernel : Library { fun SetThreadExecutionState(estado: Int): Int }
    private val kernel by lazy { Native.load("kernel32", Kernel::class.java) }
    private const val CONTINUO = 0x80000000.toInt()
    private const val PANTALLA = 0x2

    fun pedir(si: Boolean) { if (dev.arranque.musica.escritorio.linux.Linux.es) kotlin.concurrent.thread(isDaemon = true) { dev.arranque.musica.escritorio.linux.Bus.pantallaDespierta(si) } else if (dev.arranque.musica.escritorio.motor.MotorEscritorio.esWindows) try { kernel.SetThreadExecutionState(if (si) CONTINUO or PANTALLA else CONTINUO) } catch (_: Throwable) {} }
}
