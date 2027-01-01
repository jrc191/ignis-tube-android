package dev.arranque.musica.escritorio

import android.content.res.Configuration
import android.view.View
import android.widget.Toast
import androidx.activity.compose.Atras
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.isTraySupported
import androidx.compose.ui.window.rememberTrayState
import dev.arranque.musica.escritorio.linux.Bandeja
import dev.arranque.musica.escritorio.linux.Bus
import dev.arranque.musica.escritorio.linux.LineaBandeja
import dev.arranque.musica.escritorio.linux.Linux
import dev.arranque.musica.escritorio.motor.MotorEscritorio
import dev.arranque.musica.intro.ConIntro
import dev.arranque.musica.intro.Intro
import dev.arranque.musica.intro.Tutorial
import dev.arranque.musica.presentation.Actualizaciones
import dev.arranque.musica.presentation.Ajustes
import dev.arranque.musica.presentation.AvisoActualizacion
import dev.arranque.musica.presentation.ColorPortada
import dev.arranque.musica.presentation.MusicaApp
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.TemaMusica
import dev.arranque.musica.presentation.Text
import dev.arranque.musica.presentation.esCristal
import dev.arranque.musica.tube.Aperturas
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import java.awt.Dimension
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/** Cómo se llama la app para el escritorio de Linux: su `.desktop` y su icono. */
internal val ENTRADA = if (DE_PRUEBA) "ignis-tube-prueba" else "ignis-tube"

/** Avisos de otro arranque de la app: se enseña la ventana de la que ya está abierta en vez de abrir otra. */
internal object UnaSola {
    private val PUERTO = if (DE_PRUEBA) 47_330 else 47_329
    val mostrar = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** false si ya había una abierta (y se le ha avisado). Solo escucha dentro de este PC. */
    fun soyLaPrimera(acceso: String?): Boolean = try {
        val s = ServerSocket(PUERTO, 4, InetAddress.getLoopbackAddress())
        thread(isDaemon = true, name = "una-sola") { while (true) try {
            // Lo que se ha pedido al abrirla otra vez, si es que se ha pedido algo.
            s.accept().use { c -> c.soTimeout = 1_000; Aperturas.pedir(try { c.getInputStream().bufferedReader().readLine() } catch (_: java.io.IOException) { null }) }
            mostrar.tryEmit(Unit)
        } catch (_: Exception) {} }
        true
    } catch (_: Exception) {
        try { Socket(InetAddress.getLoopbackAddress(), PUERTO).use { if (acceso != null) it.getOutputStream().write("$acceso\n".toByteArray()) }; false } catch (_: Exception) { true }
    }
}

fun main(args: Array<String>) {
    // Para la CI: cambiarse por ese instalador, como si se hubiera descargado.
    args.firstOrNull { it.startsWith("--instalar=") }?.let { check(Actualizador.preparar(java.io.File(it.substringAfter('=')), false)); return }
    if (PrepararArranque.OPCION in args) { PrepararArranque.hacer(); return }
    if ("--comprobar" in args) { Comprobacion.hacer(); return }
    val acceso = args.firstOrNull { it.startsWith(AccesosWindows.OPCION) }?.substringAfter('=')
    if (!UnaSola.soyLaPrimera(acceso)) return
    Aperturas.pedir(acceso)
    PrepararArranque.adelantar()
    if (Linux.es) Linux.ponerNombre(ENTRADA)
    AccesosWindows.iniciar()
    val app = App()
    PrepararArranque.siHaceFalta(app)
    if (Linux.es) thread(isDaemon = true, name = "bandeja", block = Bandeja::iniciar)
    if (Linux.es) thread(isDaemon = true, name = "escritorio") { app.enElEscritorio(); Bus.seguirAspecto() }
    alVolverDeActualizar(args, app)
    Intro.preparar(recreada = false, conDestino = false)
    val marco = Marco(app.contexto)
    application {
        var visible by remember { mutableStateOf(true) }
        val icono = painterResource("icono.svg")
        val bandeja = rememberTrayState()
        fun salir() { app.cerrar(); exitApplication() }
        app.alSalir = ::salir
        LaunchedEffect(Unit) { UnaSola.mostrar.collect { visible = true } }
        val e by app.rep.estadoSinPosicion.collectAsState()
        val verso by app.verso.collectAsState()
        val rep = app.contenedor.reproductor
        var alPulsarAviso by remember { mutableStateOf<android.content.Intent?>(null) }
        LaunchedEffect(Unit) {
            App.alNotificar { t, x, i ->
                if (!Linux.es || !Bus.avisar(t, x, ENTRADA) { visible = true; UnaSola.mostrar.tryEmit(Unit); i?.let(app.contexto::startActivity) }) { alPulsarAviso = i; bandeja.sendNotification(Notification(t, x)) }
            }
        }
        fun abrir() { visible = true; UnaSola.mostrar.tryEmit(Unit) }
        val menu = buildList {
            add(LineaBandeja("Abrir Ignis Tube") { abrir() })
            add(null)
            add(LineaBandeja(if (e.reproduciendo) "Pausa" else "Reproducir", e.actual != null) { rep.alternar() })
            add(LineaBandeja("Siguiente", e.actual != null) { rep.siguiente() })
            add(LineaBandeja("Anterior", e.actual != null) { rep.anterior() })
            add(null)
            // Los mismos accesos que con el botón derecho en la barra de tareas; «Seguir» ya es el de arriba.
            for (a in Aperturas.Acceso.entries) if (a != Aperturas.Acceso.SEGUIR) add(LineaBandeja(a.etiqueta) { abrir(); Aperturas.acceso.value = a })
            add(null)
            add(LineaBandeja("Salir") { salir() })
        }
        val suena = e.actual?.let { "${it.titulo} · ${it.artista}" } ?: "Ignis Tube"
        // En Linux, el icono lo pinta el escritorio; el de Java sale recortado y con el fondo negro. Solo queda para los que no tienen otra cosa.
        if (Linux.es) SideEffect { Bandeja.poner(suena, menu, ::abrir) }
        if ((!Linux.es || Bandeja.hay == false) && isTraySupported) Tray(icono, bandeja, suena, onAction = { abrir(); alPulsarAviso?.let(app.contexto::startActivity); alPulsarAviso = null }) {
            for (l in menu) if (l == null) Separator() else Item(l.texto, enabled = l.activa, onClick = l.hacer)
        }
        // Escondida no se compone nada: junto al reloj solo queda el motor.
        if (visible) {
            val estado = remember { marco.estado() }
            Window(
                onCloseRequest = { marco.guardar(estado); if (!Ajustes.pararAlQuitar && (Bandeja.hay == true || isTraySupported)) visible = false else salir() }, state = estado,
                title = verso ?: e.actual?.takeIf { e.reproduciendo }?.let { "${it.titulo} · ${it.artista}" } ?: "Ignis Tube", icon = icono,
                onPreviewKeyEvent = { teclaSiempre(it, estado) }, onKeyEvent = { atajo(it, app) },
            ) {
                // Con la escala de Windows al 125 %, entre lo que se pinta y el borde queda a veces un píxel del fondo de la ventana, que es blanco.
                LaunchedEffect(Paleta.Lienzo) { val f = java.awt.Color(Paleta.Lienzo.toArgb()); for (x in listOf(window, window.rootPane, window.layeredPane, window.contentPane)) x.background = f }
                LaunchedEffect(Unit) { window.minimumSize = Dimension(360, 480); UnaSola.mostrar.collect { estado.isMinimized = false; window.toFront(); window.requestFocus() } }
                LaunchedEffect(Paleta.datos.oscuro) { if (MotorEscritorio.esWindows) BarraWindows.oscura(window, Paleta.datos.oscuro) }
                val vista = remember { View(app.contexto).apply { alEncender = PantallaDespierta::pedir } }
                val d = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides if (Linux.es) Density(d.density * Linux.escala, d.fontScale) else d) { Interfaz(app, vista) }
            }
        }
    }
}

/** La app del móvil dentro de la ventana, del tamaño que tenga: por debajo de cierta anchura es un móvil en vertical. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun Interfaz(app: App, vista: View) = BoxWithConstraints(
    Modifier.fillMaxSize().background(Color.Black).onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { if (it.button == PointerButton.Back) Atras.pulsar() },
) {
    val oscuro = (if (Linux.es) Bus.oscuro else null) ?: isSystemInDarkTheme()
    val ancho = maxWidth; val alto = maxHeight
    val c = remember(ancho, alto, oscuro) {
        Configuration(
            if (ancho > alto && ancho >= 600.dp) Configuration.ORIENTATION_LANDSCAPE else Configuration.ORIENTATION_PORTRAIT, ancho.value.toInt(), alto.value.toInt(),
            if (oscuro) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO,
        ).also { app.contexto.resources.configuration = it }
    }
    CompositionLocalProvider(LocalContext provides app.contexto, LocalConfiguration provides c, LocalView provides vista) {
        val uri by app.rep.uriActual.collectAsState()
        var acento by remember { mutableStateOf<Color?>(null) }
        LaunchedEffect(uri, Ajustes.colorSegunCancion) { acento = if (!Ajustes.colorSegunCancion) null else uri?.let { ColorPortada.deUri(app.contexto, it) } ?: acento.takeIf { uri != null } }
        LaunchedEffect(Unit) { Actualizaciones.enPantalla = true; try { while (true) { Actualizaciones.alVolver(app.contexto); delay(3_600_000) } } finally { Actualizaciones.enPantalla = false } }
        TemaMusica(acento) {
            // En Cristal y en Prisma, lo que hay detrás de un diálogo o una hoja se ve a través de ellos.
            val radio by animateDpAsState(if (android.view.Window.detras > 0 && esCristal) 22.dp else 0.dp, label = "detras")
            Box(Modifier.fillMaxSize().background(Paleta.Lienzo).blur(radio)) {
                ConIntro(alTerminar = {}) { MusicaApp(app.bib, app.rep, alSalir = {}) }
            }
            if (!Intro.visible && !Tutorial.visible) AvisoActualizacion()
            Avisos()
        }
    }
}

/** Si acaba de actualizarse, lo dice y sigue sonando lo que sonaba; si no se pudo, ofrece el instalador. */
private fun alVolverDeActualizar(args: Array<String>, app: App) {
    val bien = args.firstOrNull { it.startsWith(Actualizador.BIEN) }
    val mal = args.firstOrNull { it.startsWith(Actualizador.MAL) }
    if (mal != null) Actualizador.abrirInstalador() else Actualizador.limpiar()
    if (bien == null && mal == null) return
    thread(isDaemon = true, name = "actualizada") {
        if (bien?.endsWith("1") == true) app.contenedor.reproductor.alternar()
        Thread.sleep(2_500)   // con la ventana ya a la vista
        val texto = if (bien != null) "Ignis Tube se ha actualizado a la versión ${Actualizaciones.versionInstalada(app.contexto)}" else "No se ha podido actualizar sola (${mal!!.substringAfter('=')}). " + if (Linux.es) "Sigue la versión que tenías" else "Sigue los pasos del instalador"
        Toast.makeText(app.contexto, texto, Toast.LENGTH_LONG).show()
    }
}

/** Los avisos cortos del móvil (Toast), abajo en la ventana. */
@Composable
private fun Avisos() {
    var texto by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { Toast.avisos.collect { texto = it; visible = true; delay(if (it.length > 60) 4_500 else 2_600); visible = false } }
    Box(Modifier.fillMaxSize().padding(bottom = 110.dp), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
            Text(texto, Modifier.padding(horizontal = 24.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xF0303034)).padding(horizontal = 20.dp, vertical = 12.dp), color = Color.White, fontSize = 14.sp)
        }
    }
}

/** Las que valen también mientras se escribe. */
private fun teclaSiempre(e: KeyEvent, estado: WindowState): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    return when {
        e.key == Key.F11 -> { estado.placement = if (estado.placement == WindowPlacement.Fullscreen) WindowPlacement.Floating else WindowPlacement.Fullscreen; true }
        e.isAltPressed && e.key == Key.DirectionLeft -> Atras.pulsar()
        e.key == Key.Escape && estado.placement == WindowPlacement.Fullscreen -> { estado.placement = WindowPlacement.Floating; true }
        else -> false
    }
}

/** Las demás, solo si nadie las ha usado antes. */
private fun atajo(e: KeyEvent, app: App): Boolean {
    val r = app.contenedor.reproductor
    // Como letra escrita y no como tecla: es la que se quedan los campos de texto, y ahí el espacio es un espacio.
    if (e.type == KeyEventType.Unknown && e.utf16CodePoint == ' '.code && !e.isCtrlPressed) { r.alternar(); return true }
    if (e.type != KeyEventType.KeyDown) return false
    fun volumen(paso: Int): Boolean {
        val otro = r.otro?.estado?.volumen
        if (otro != null) r.volumenDelOtro(otro + paso) else app.contenedor.motor.pc.let { it.fijarVolumen(it.volumen.value + paso) }
        return true
    }
    return when {
        e.key == Key.Escape -> Atras.pulsar()
        e.isCtrlPressed && (e.key == Key.F || e.key == Key.K) -> { Aperturas.acceso.value = Aperturas.Acceso.BUSCAR; true }
        e.isCtrlPressed && e.key == Key.DirectionRight -> { r.siguiente(); true }
        e.isCtrlPressed && e.key == Key.DirectionLeft -> { r.anterior(); true }
        e.isCtrlPressed && e.key == Key.DirectionUp -> volumen(5)
        e.isCtrlPressed && e.key == Key.DirectionDown -> volumen(-5)
        else -> false
    }
}

/** El tamaño y el sitio de la ventana, de una vez para otra. */
private class Marco(contexto: android.content.Context) {
    private val prefs = contexto.getSharedPreferences("ventana", android.content.Context.MODE_PRIVATE)
    fun estado(): WindowState {
        val x = prefs.getInt("x", -1); val y = prefs.getInt("y", -1)
        val entorno = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment()
        val suya = entorno.screenDevices.map { it.defaultConfiguration }.firstOrNull { x >= 0 && it.bounds.contains(x + 40, y + 20) }
        // Lo que deja libre la barra de tareas: en un portátil con la escala alta, el tamaño de siempre no cabe.
        val pantalla = suya ?: entorno.defaultScreenDevice.defaultConfiguration
        val borde = java.awt.Toolkit.getDefaultToolkit().getScreenInsets(pantalla)
        val w = minOf(prefs.getInt("ancho", 1200), pantalla.bounds.width - borde.left - borde.right)
        val h = minOf(prefs.getInt("alto", 780), pantalla.bounds.height - borde.top - borde.bottom)
        // Si la pantalla en la que estaba ya no está o se saldría por abajo, en el centro.
        val cabe = suya != null && y + h <= suya.bounds.y + suya.bounds.height - borde.bottom
        return WindowState(if (prefs.getBoolean("maximizada", false)) WindowPlacement.Maximized else WindowPlacement.Floating, position = if (cabe) WindowPosition(x.dp, y.dp) else WindowPosition(Alignment.Center), size = DpSize(w.dp, h.dp))
    }
    fun guardar(e: WindowState) {
        val ed = prefs.edit().putBoolean("maximizada", e.placement == WindowPlacement.Maximized)
        if (e.placement == WindowPlacement.Floating) ed.putInt("ancho", e.size.width.value.toInt()).putInt("alto", e.size.height.value.toInt()).apply { if (e.position.isSpecified) { putInt("x", e.position.x.value.toInt()); putInt("y", e.position.y.value.toInt()) } }
        ed.apply()
    }
}
