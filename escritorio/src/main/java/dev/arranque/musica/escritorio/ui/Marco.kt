package dev.arranque.musica.escritorio.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import dev.arranque.musica.domain.*
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import dev.arranque.musica.escritorio.Contenedor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** Toda la ventana: el riel de la izquierda, la pantalla, el panel de la derecha y la barra de abajo. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AppIgnis(app: Contenedor, nav: Navegador) {
    CompositionLocalProvider(LocalApp provides app, LocalNav provides nav, LocalImagenes provides app.imagenes) {
        TemaIgnis(app.ajustes) {
            Box(Modifier.fillMaxSize().background(Paleta.Lienzo).onPointerEvent(PointerEventType.Press) { if (it.button == PointerButton.Back) nav.atras() else if (it.button == PointerButton.Forward) nav.alante() }) {
                if (esCristal) FondoCristal()
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.weight(1f).padding(if (Formas.hueco > 0.dp) PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = if (esCristal) 8.dp else 0.dp) else PaddingValues(0.dp)), horizontalArrangement = Arrangement.spacedBy(Formas.hueco)) {
                        Riel()
                        Lamina(Modifier.weight(1f).fillMaxHeight()) {
                            Column {
                                BarraSuperior()
                                Box(Modifier.weight(1f)) {
                                    val dura = if (app.ajustes.animaciones) 160 else 0
                                    AnimatedContent(nav.actual, transitionSpec = { fadeIn(tween(dura)) togetherWith fadeOut(tween(dura / 2)) }, contentKey = { it }) { Contenido(it) }
                                }
                            }
                        }
                        nav.panel?.takeIf { !nav.reproductor }?.let { p -> Lamina(Modifier.width(360.dp).fillMaxHeight().then(if (esMaterial) Modifier.background(Paleta.Superficie) else Modifier)) { PanelLateral(p) } }
                    }
                    BarraReproduccion()
                }
                AnimatedVisibility(nav.reproductor, enter = slideInVertically(tween(if (app.ajustes.animaciones) 260 else 0)) { it }, exit = slideOutVertically(tween(if (app.ajustes.animaciones) 220 else 0)) { it }) {
                    Row(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f)) { PantallaReproductor() }
                        nav.panel?.takeIf { it != Panel.LETRA }?.let { p -> Box(Modifier.width(360.dp).fillMaxHeight().background(if (esCristal) Color(0xFF1C1C1E) else Paleta.Superficie)) { PanelLateral(p) } }
                    }
                }
                Avisos(app, Modifier.align(Alignment.BottomCenter).padding(bottom = 112.dp))
                nav.paraLista?.let { l -> VentanaListas(l) { nav.paraLista = null } }
                if (nav.nuevaLista) VentanaTexto("Lista nueva", "Nombre", "", alCerrar = { nav.nuevaLista = false }) { t -> app.ambito.launchSeguro { app.biblioteca.crearLista(t) } }
            }
        }
    }
}

@Composable
private fun Contenido(p: Pantalla) = when (p) {
    Pantalla.Inicio -> PantallaInicio()
    Pantalla.Explorar -> PantallaExplorar()
    Pantalla.Biblioteca -> PantallaBiblioteca()
    Pantalla.Ajustes -> PantallaAjustes()
    Pantalla.Historial -> PantallaHistorial()
    Pantalla.Estadisticas -> PantallaEstadisticas()
    Pantalla.Ecualizador -> PantallaEcualizador()
    Pantalla.Favoritas -> PantallaFavoritas()
    is Pantalla.Artista -> PantallaArtista(p.nombre)
    is Pantalla.Disco -> PantallaDisco(p.id)
    is Pantalla.ListaYouTube -> PantallaListaYouTube(p.lista)
    is Pantalla.Genero -> PantallaGenero(p.genero)
    is Pantalla.ListaPropia -> PantallaListaPropia(p.id)
    is Pantalla.ListaMovil -> PantallaListaMovil(p.id)
    is Pantalla.Radio -> PantallaRadio(p.artista)
    is Pantalla.Coleccion -> PantallaColeccion(p)
}

/** En Cristal, detrás de todo va la portada de lo que suena, muy desenfocada: es lo que da color al vidrio. */
@Composable
private fun FondoCristal() {
    val app = LocalApp.current
    val e by app.mando.estado.collectAsState()
    val i = rememberImagen(e.actual?.uri, 48)
    // Se desenfoca una miniatura diminuta y se estira: el resultado es el mismo que con la grande y no cuesta nada.
    if (i != null) Image(i, null, Modifier.fillMaxSize().blur(64.dp).alpha(if (Paleta.Oscuro) 0.75f else 0.45f), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
    else Box(Modifier.fillMaxSize().background(Brush.linearGradient(if (Paleta.Oscuro) listOf(Color(0xFF1B2440), Color(0xFF0A0A0C), Color(0xFF26183A)) else listOf(Color(0xFFDCE7FF), Color(0xFFF2F2F7), Color(0xFFEFE0FA)))))
}

@Composable
private fun BarraSuperior() {
    val nav = LocalNav.current
    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        BotonIcono(Iconos.Atras, "Atrás", habilitado = nav.puedeAtras) { nav.atras() }
        BotonIcono(Iconos.Flecha, "Adelante", habilitado = nav.puedeAdelante) { nav.alante() }
    }
}

@Composable
private fun Riel() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val abierto = app.ajustes.riel
    val listas by app.biblioteca.listas.collectAsState()
    val delMovil by app.movil.listas.collectAsState()
    val favoritas by app.biblioteca.favoritas.collectAsState()
    Lamina(Modifier.width(if (abierto) 248.dp else 72.dp).fillMaxHeight().then(if (esMaterial) Modifier.background(Paleta.Superficie) else Modifier)) {
        Column(Modifier.fillMaxSize().padding(8.dp)) {
            Row(Modifier.fillMaxWidth().height(48.dp).padding(start = if (abierto) 10.dp else 0.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (abierto) Arrangement.Start else Arrangement.Center) {
                Icon(Iconos.Llama, null, Modifier.size(26.dp).clip(CircleShape).clickable { app.ajustes.riel = !abierto }.semantics { contentDescription = if (abierto) "Estrechar el menú" else "Ensanchar el menú" }, tint = Paleta.Primario)
                if (abierto) { Spacer(Modifier.width(12.dp)); Text("Ignis Tube", fontFamily = Formas.titulo, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold) }
            }
            Destino(Iconos.Inicio, "Inicio", nav.actual == Pantalla.Inicio, abierto) { nav.ir(Pantalla.Inicio) }
            Destino(Iconos.Explorar, "Explorar", nav.actual == Pantalla.Explorar, abierto) { nav.ir(Pantalla.Explorar) }
            Destino(Iconos.Biblioteca, "Biblioteca", nav.actual == Pantalla.Biblioteca, abierto) { nav.ir(Pantalla.Biblioteca) }
            Destino(Iconos.Ajustes, "Ajustes", nav.actual == Pantalla.Ajustes, abierto) { nav.ir(Pantalla.Ajustes) }
            Row(Modifier.fillMaxWidth().padding(start = if (abierto) 12.dp else 0.dp, top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                if (abierto) Text("Tus listas", Modifier.weight(1f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Paleta.TextoSec)
                BotonIcono(Iconos.Mas, "Lista nueva", tamano = 32.dp) { nav.nuevaLista = true }
            }
            LazyColumn(Modifier.weight(1f)) {
                item { FilaLista(null, "Tus favoritas", canciones(favoritas.size), Iconos.Corazon, nav.actual == Pantalla.Favoritas, abierto) { nav.ir(Pantalla.Favoritas) } }
                items(listas, key = { it.id }) { l -> FilaLista(l.portadaUri, l.nombre, canciones(l.canciones), Iconos.ColaMusica, nav.actual == Pantalla.ListaPropia(l.id), abierto) { nav.ir(Pantalla.ListaPropia(l.id)) } }
                items(delMovil, key = { "m${it.id}" }) { l -> FilaLista(l.portadaUri, l.nombre, "En el móvil · ${canciones(l.canciones)}", Iconos.Movil, nav.actual == Pantalla.ListaMovil(l.id), abierto) { nav.ir(Pantalla.ListaMovil(l.id)) } }
            }
        }
    }
}

@Composable
private fun Destino(icono: ImageVector, texto: String, elegido: Boolean, abierto: Boolean, alPulsar: () -> Unit) {
    val i = remember { MutableInteractionSource() }
    val encima by i.collectIsHoveredAsState()
    val fondo = when { elegido && esMaterial -> Paleta.Activo; elegido && esCristal -> Paleta.Activo; encima -> Paleta.Texto.copy(alpha = 0.07f); else -> Color.Transparent }
    val color = when { elegido && !esEscena -> Paleta.Primario; elegido || encima -> Paleta.Texto; else -> Paleta.TextoSec }
    Row(Modifier.fillMaxWidth().height(44.dp).clip(if (esMaterial) CircleShape else RoundedCornerShape(Formas.fila)).background(fondo).clickable(i, null, role = Role.Tab, onClick = alPulsar).semantics { selected = elegido; contentDescription = texto }.padding(horizontal = if (abierto) 14.dp else 0.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (abierto) Arrangement.Start else Arrangement.Center) {
        Icon(icono, null, Modifier.size(24.dp), tint = color)
        if (abierto) { Spacer(Modifier.width(16.dp)); Text(texto, color = color, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun FilaLista(uri: String?, nombre: String, detalle: String, icono: ImageVector, elegida: Boolean, abierto: Boolean, alAbrir: () -> Unit) {
    val i = remember { MutableInteractionSource() }
    val encima by i.collectIsHoveredAsState()
    Row(Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(Formas.fila)).background(if (elegida || encima) Paleta.Texto.copy(alpha = if (elegida) 0.12f else 0.07f) else Color.Transparent).clickable(i, null, onClick = alAbrir).semantics { contentDescription = nombre }.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Portada(uri, Modifier.size(40.dp), lado = 80, forma = RoundedCornerShape(Formas.miniatura), icono = icono)
        if (abierto) { Spacer(Modifier.width(12.dp)); Column { Text(nombre, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium); Text(detalle, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = Paleta.TextoSec) } }
    }
}

@Composable
private fun Avisos(app: Contenedor, modifier: Modifier) {
    var t by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { app.avisos.collectLatest { t = it; delay(3_500); t = null } }
    val e by app.motor.estado.collectAsState()
    AnimatedVisibility(t != null || e.error != null, modifier, enter = fadeIn(), exit = fadeOut()) {
        Row(Modifier.clip(Formas.boton).background(if (Paleta.Oscuro) Color(0xFFF2F2F2) else Color(0xFF202020)).padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t ?: e.error.orEmpty(), color = if (Paleta.Oscuro) Color.Black else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            if (t == null && e.error != null) Text("Saltar", Modifier.padding(start = 14.dp).clickable { app.motor.saltarError() }, color = if (Paleta.Oscuro) Color(0xFF0A7A34) else Paleta.Primario, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
    }
}

/** Atajos de teclado. Los que son letras o espacio no actúan mientras se escribe. */
fun atajo(e: KeyEvent, app: Contenedor, nav: Navegador): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    val m = app.mando
    val v = m.volumen.value
    return when {
        e.key == Key.Escape -> if (nav.pantallaCompleta) { nav.pantallaCompleta = false; true } else if (nav.reproductor) nav.atras() else if (nav.panel != null) { nav.panel = null; true } else false
        e.key == Key.F11 -> { if (app.mando.estado.value.actual != null) { nav.pantallaCompleta = !nav.pantallaCompleta; if (nav.pantallaCompleta) nav.reproductor = true }; true }
        e.isCtrlPressed && (e.key == Key.F || e.key == Key.K) -> { nav.buscar(); true }
        e.isAltPressed && e.key == Key.DirectionLeft -> { nav.atras(); true }
        e.isAltPressed && e.key == Key.DirectionRight -> { nav.alante(); true }
        nav.escribiendo -> false
        e.key == Key.Spacebar -> { m.alternar(); true }
        e.isCtrlPressed && e.key == Key.DirectionRight -> { m.siguiente(); true }
        e.isCtrlPressed && e.key == Key.DirectionLeft -> { m.anterior(); true }
        e.isCtrlPressed && e.key == Key.DirectionUp && v != null -> { m.fijarVolumen((v + 5).coerceAtMost(100)); true }
        e.isCtrlPressed && e.key == Key.DirectionDown && v != null -> { m.fijarVolumen((v - 5).coerceAtLeast(0)); true }
        e.isCtrlPressed && e.key == Key.L -> { nav.alternar(Panel.LETRA); true }
        e.isCtrlPressed && e.key == Key.Q -> { nav.alternar(Panel.COLA); true }
        else -> false
    }
}
