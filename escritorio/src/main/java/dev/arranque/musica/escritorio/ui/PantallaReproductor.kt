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
import dev.arranque.musica.escritorio.datos.Estilo
import dev.arranque.musica.escritorio.motor.Videoclip
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** El videoclip de lo que suena, al compás; null mientras no lo haya. Solo se carga con el reproductor grande abierto. */
@Composable
private fun rememberVideoclip(c: Cancion?): ImageBitmap? {
    val app = LocalApp.current
    val activo = app.ajustes.video && !app.ajustes.ahorroDatos
    var imagen by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(c?.id, activo) {
        imagen = null
        if (c == null || !activo) return@LaunchedEffect
        delay(1_200)   // al pasar canciones deprisa no se pide el vídeo de cada una
        try {
            val v = withContext(Dispatchers.IO) { app.video.videos.videoMusical(c.titulo, c.artistas) } ?: return@LaunchedEffect
            val clip = withContext(Dispatchers.IO) { Videoclip(v, app.video) }
            try {
                kotlinx.coroutines.coroutineScope {
                    launchDirecto { clip.imagen.collect { imagen = it } }
                    clip.seguir(c, { app.mando.estado.value.reproduciendo }, { app.mando.estado.value.velocidad }) { app.mando.refrescar(); app.mando.posicionMs() }
                }
            } finally { imagen = null; withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { clip.close() } }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { imagen = null }
    }
    return imagen
}

/** El fondo: el vídeo o la portada muy ampliada y desenfocada, oscurecidos para que se lea lo de encima. */
@Composable
private fun Fondo(c: Cancion?, video: ImageBitmap?, oscurecer: Brush) {
    val portada = rememberImagen(c?.uri, 48)
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (video != null) Image(video, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.Low)
        else if (portada != null) Image(portada, null, Modifier.fillMaxSize().blur(48.dp), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
        Box(Modifier.fillMaxSize().background(oscurecer))
    }
}

/**
 * El reproductor a toda la ventana. Cada estilo a su manera, con lo mismo: Escena, la imagen de fondo y los controles abajo;
 * Material, la portada (o el vídeo) en una tarjeta; Cristal, un panel de vidrio flotando sobre el vídeo.
 */
@Composable
fun PantallaReproductor() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val e by app.mando.estado.collectAsState()
    val c = e.actual
    if (c == null) { LaunchedEffect(Unit) { nav.reproductor = false }; return }
    val video = rememberVideoclip(c)
    var conLetra by remember { mutableStateOf(false) }
    // Quieto unos segundos, se quedan solo el vídeo y la letra.
    var movido by remember { mutableStateOf(0) }
    var visibles by remember { mutableStateOf(true) }
    LaunchedEffect(movido) { visibles = true; delay(4_000); visibles = false }
    val alfa by androidx.compose.animation.core.animateFloatAsState(if (visibles || video == null) 1f else 0f)
    Box(Modifier.fillMaxSize().alMover { movido++ }) {
        when (app.ajustes.estilo) {
            Estilo.ESCENA -> {
                Fondo(c, video, Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.35f), 0.45f to Color.Black.copy(alpha = if (conLetra) 0.55f else 0.1f), 1f to Color.Black.copy(alpha = 0.92f)))
                if (conLetra) LetraViva(c, 0, app.ajustes.letraGrande * 1.25f, Modifier.fillMaxSize().padding(start = 64.dp, end = 64.dp, top = 90.dp, bottom = 230.dp))
                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().alpha(alfa).padding(horizontal = 56.dp, vertical = 32.dp)) {
                    if (!conLetra) Row(verticalAlignment = Alignment.Bottom) {
                        Portada(c.uri, Modifier.size(148.dp), lado = 544)
                        Spacer(Modifier.width(26.dp))
                        Datos(c, e.infoAudio, 46, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(20.dp))
                    Progreso(Modifier.fillMaxWidth(), 5.dp)
                    Controles(c, conLetra) { conLetra = !conLetra }
                }
            }
            Estilo.MATERIAL -> {
                Box(Modifier.fillMaxSize().background(Paleta.Lienzo))
                Row(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 72.dp, bottom = 32.dp), horizontalArrangement = Arrangement.spacedBy(48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            val lado = minOf(maxWidth, maxHeight)
                            if (video != null) Image(video, null, minOf(maxWidth, maxHeight * 16 / 9).let { Modifier.size(it, it * 9 / 16) }.clip(RoundedCornerShape(32.dp)), contentScale = ContentScale.Crop)
                            else Portada(c.uri, Modifier.size(lado), lado = 720, forma = RoundedCornerShape(32.dp))
                        }
                        Spacer(Modifier.height(24.dp))
                        Datos(c, e.infoAudio, 34, Modifier.fillMaxWidth())
                        Spacer(Modifier.height(10.dp))
                        Progreso(Modifier.fillMaxWidth(), 6.dp)
                        Controles(c, conLetra) { conLetra = !conLetra }
                    }
                    if (conLetra) Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(32.dp)).background(Paleta.Superficie).padding(horizontal = 28.dp, vertical = 12.dp)) { LetraViva(c, 0, app.ajustes.letraGrande.toFloat(), Modifier.fillMaxSize()) }
                }
            }
            Estilo.CRISTAL -> {
                Fondo(c, video, Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.25f), 1f to Color.Black.copy(alpha = if (conLetra || video == null) 0.5f else 0.35f)))
                Column(Modifier.fillMaxSize().padding(top = 72.dp, bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (conLetra) LetraViva(c, 0, app.ajustes.letraGrande * 1.2f, Modifier.fillMaxHeight().widthIn(max = 860.dp).padding(horizontal = 32.dp), centrada = true)
                        else if (video == null) Portada(c.uri, Modifier.size(minOf(maxHeight, 460.dp) - 24.dp), lado = 720, forma = RoundedCornerShape(22.dp))
                    }
                    Spacer(Modifier.height(20.dp))
                    val forma = RoundedCornerShape(30.dp)
                    Column(Modifier.alpha(alfa).padding(horizontal = 32.dp).widthIn(max = 780.dp).fillMaxWidth().clip(forma).background(Color(0x99202024)).border(1.dp, Color.White.copy(alpha = 0.18f), forma).padding(horizontal = 26.dp, vertical = 16.dp)) {
                        Datos(c, e.infoAudio, 24, Modifier.fillMaxWidth())
                        Progreso(Modifier.fillMaxWidth(), 5.dp)
                        Controles(c, conLetra) { conLetra = !conLetra }
                    }
                }
            }
        }
        Row(Modifier.align(Alignment.TopStart).fillMaxWidth().alpha(alfa).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            BotonIcono(Iconos.Abajo, "Cerrar el reproductor", tamano = 42.dp, lado = 26.dp, color = Paleta.Texto) { nav.atras() }
            Spacer(Modifier.weight(1f))
            BotonIcono(if (nav.pantallaCompleta) Iconos.Reducir else Iconos.Ampliar, "Pantalla completa", tamano = 42.dp, lado = 24.dp, color = Paleta.Texto) { nav.pantallaCompleta = !nav.pantallaCompleta }
        }
    }
}

@Composable
private fun Datos(c: Cancion, info: String?, tamano: Int, modifier: Modifier) {
    val nav = LocalNav.current
    Column(modifier) {
        if (info != null && info.isNotBlank()) Text(info, fontSize = 11.sp, color = Paleta.TextoSec)
        Text(c.titulo, fontFamily = Formas.titulo, fontSize = tamano.sp, lineHeight = (tamano * 1.15f).sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(listOf(c.artista, c.album).filter { it.isNotBlank() }.joinToString(" · "), Modifier.weight(1f).clickable(remember { MutableInteractionSource() }, null) { c.artistas.firstOrNull()?.let { nav.ir(Pantalla.Artista(it)) } }, fontSize = (tamano * 0.36f).coerceAtLeast(14f).sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Controles(c: Cancion, conLetra: Boolean, alLetra: () -> Unit) {
    val app = LocalApp.current
    val nav = LocalNav.current
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f)) {
            BotonFavorita(c, 44.dp)
            BotonIcono(Iconos.ListaMas, "Añadir a una lista", tamano = 44.dp, lado = 24.dp) { nav.paraLista = listOf(c) }
        }
        ControlesPrincipales(grande = true)
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            BotonIcono(Iconos.Letra, "Letra", tamano = 44.dp, lado = 24.dp, activo = conLetra, alPulsar = alLetra)
            BotonIcono(Iconos.ColaMusica, "Cola", tamano = 44.dp, lado = 24.dp, activo = nav.panel == Panel.COLA) { nav.alternar(Panel.COLA) }
            BotonIcono(Iconos.Aparatos, "Aparatos", tamano = 44.dp, lado = 24.dp, activo = nav.panel == Panel.APARATOS) { nav.alternar(Panel.APARATOS) }
            Box {
                BotonIcono(Iconos.Mas3, "Más opciones", tamano = 44.dp, lado = 24.dp) { menu = true }
                MenuReproductor(menu) { menu = false }
            }
        }
    }
}

/** Velocidad, bucle A-B, temporizador y ecualizador. Son de este PC. */
@Composable
private fun MenuReproductor(abierto: Boolean, cerrar: () -> Unit) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val e by app.motor.estado.collectAsState()
    DropdownMenu(abierto, cerrar, shape = RoundedCornerShape(Formas.tarjeta), containerColor = Paleta.Elevada, modifier = Modifier.width(300.dp)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Velocidad", fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf(0.75f, 1f, 1.25f, 1.5f).forEach { v -> Filtro("$v×".replace(".0×", "×").replace('.', ','), e.velocidad == v) { app.motor.fijarVelocidad(v) } } }
            Text("Apagar la música", fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf(15, 30, 60).forEach { m -> Filtro("$m min", e.temporizadorRestanteMs > (m - 1) * 60_000L && e.temporizadorRestanteMs <= m * 60_000L) { app.motor.temporizador(m) } } }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Filtro("Al acabar esta", e.temporizadorFinPista) { app.motor.temporizador(-1) }
                if (e.temporizadorFinPista || e.temporizadorRestanteMs > 0) Filtro("Quitar" + if (e.temporizadorRestanteMs > 0) " (${tiempo(e.temporizadorRestanteMs)})" else "", false) { app.motor.temporizador(0) }
            }
            Text("Repetir un trozo", fontWeight = FontWeight.SemiBold)
            Filtro(when { e.puntoA < 0 -> "Marcar el principio (A)"; e.puntoB < 0 -> "Marcar el final (B)"; else -> "Quitar el bucle" }, e.puntoA >= 0) { app.motor.marcarBucle() }
            Boton("Ecualizador", Modifier.fillMaxWidth(), Iconos.Ecualizador) { cerrar(); nav.ir(Pantalla.Ecualizador) }
        }
    }
}
