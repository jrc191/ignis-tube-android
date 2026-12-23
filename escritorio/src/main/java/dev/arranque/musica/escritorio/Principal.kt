package dev.arranque.musica.escritorio

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.isTraySupported
import androidx.compose.ui.window.rememberWindowState
import dev.arranque.musica.escritorio.motor.MotorEscritorio
import dev.arranque.musica.escritorio.ui.AppIgnis
import dev.arranque.musica.escritorio.ui.Navegador
import dev.arranque.musica.escritorio.ui.Paleta
import dev.arranque.musica.escritorio.ui.atajo
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import java.awt.Dimension
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/** Avisos de otro arranque de la app: se enseña la ventana de la que ya está abierta en vez de abrir otra. */
private object UnaSola {
    private val PUERTO = if (DE_PRUEBA) 47_330 else 47_329
    val mostrar = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** false si ya había una abierta (y se le ha avisado). Solo escucha dentro de este PC. */
    fun soyLaPrimera(): Boolean = try {
        val s = ServerSocket(PUERTO, 4, InetAddress.getLoopbackAddress())
        thread(isDaemon = true, name = "una-sola") { while (true) try { s.accept().close(); mostrar.tryEmit(Unit) } catch (_: Exception) {} }
        true
    } catch (_: Exception) {
        try { Socket(InetAddress.getLoopbackAddress(), PUERTO).close(); false } catch (_: Exception) { true }
    }
}

fun main(args: Array<String>) {
    if ("--comprobar" in args) { Comprobacion.hacer(); return }
    if (!UnaSola.soyLaPrimera()) return
    val app = Contenedor()
    val nav = Navegador()
    application {
        var visible by remember { mutableStateOf(true) }
        val icono = painterResource("icono.svg")
        fun salir() { app.cerrar(); exitApplication() }
        LaunchedEffect(Unit) { UnaSola.mostrar.collect { visible = true } }
        LaunchedEffect(Unit) { while (true) { if (app.ajustes.buscarVersiones && Actualizaciones.comprobar()) app.avisar("Hay una versión nueva en Ajustes"); delay(12 * 3_600_000L) } }
        val e by app.mando.estado.collectAsState()
        Tray(icono, tooltip = e.actual?.let { "${it.titulo} · ${it.artista}" } ?: "Ignis Tube", onAction = { visible = true }) {
            Item("Abrir Ignis Tube") { visible = true }
            Separator()
            Item(if (e.reproduciendo) "Pausa" else "Reproducir", enabled = e.actual != null) { app.mando.alternar() }
            Item("Siguiente", enabled = e.actual != null) { app.mando.siguiente() }
            Item("Anterior", enabled = e.actual != null) { app.mando.anterior() }
            Separator()
            Item("Salir") { salir() }
        }
        // Escondida no se compone nada: junto al reloj solo queda el motor.
        if (visible) {
            val estado = rememberWindowState(position = WindowPosition(androidx.compose.ui.Alignment.Center), size = DpSize(1280.dp, 820.dp))
            Window(
                onCloseRequest = { if (app.ajustes.cerrarABandeja && isTraySupported) visible = false else salir() }, state = estado, title = e.actual?.takeIf { e.reproduciendo }?.let { "${it.titulo} · ${it.artista}" } ?: "Ignis Tube", icon = icono,
                onPreviewKeyEvent = { atajo(it, app, nav) },
            ) {
                LaunchedEffect(Unit) { window.minimumSize = Dimension(980, 640); UnaSola.mostrar.collect { estado.isMinimized = false; window.toFront(); window.requestFocus() } }
                LaunchedEffect(nav.pantallaCompleta) { estado.placement = if (nav.pantallaCompleta) WindowPlacement.Fullscreen else if (estado.placement == WindowPlacement.Fullscreen) WindowPlacement.Floating else estado.placement }
                LaunchedEffect(Paleta.Oscuro) { if (MotorEscritorio.esWindows) BarraWindows.oscura(window, Paleta.Oscuro) }
                AppIgnis(app, nav)
            }
        }
    }
}
