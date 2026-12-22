package dev.arranque.musica.tele

import dev.arranque.musica.domain.albumConocido
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.Repetir
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Manrope
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.Portada
import dev.arranque.musica.presentation.ReproductorViewModel
import dev.arranque.musica.domain.formatearTiempo
import kotlinx.coroutines.delay

/** Tras este tiempo sin tocar el mando, los controles se apartan y queda la portada con el título, como un salvapantallas. */
private const val OCULTAR_MS = 7_000L
/** Lo que avanzan o retroceden izquierda y derecha sobre la barra de progreso. */
private const val SALTO_MS = 10_000L

/**
 * Reproductor de Ignis Tube TV en el estilo Escena, como el de las apps de música de la tele: la portada a lo grande a la
 * derecha, fundida con el negro; abajo a la izquierda la portada pequeña con el título enorme y el artista; debajo, la
 * barra de progreso (izquierda y derecha avanzan o retroceden 10 s) y una fila de botones redondos con el de reproducir
 * blanco en el centro. Con el foco, cada botón se vuelve un círculo blanco con el icono en negro. Con la letra, ocupa la
 * parte de arriba. A los pocos segundos sin tocar el mando los controles se apartan; la primera pulsación solo los trae.
 */
@Composable
internal fun ReproductorTeleEscena(
    c: Cancion,
    e: EstadoReproductor,
    rep: ReproductorViewModel,
    letraVisible: Boolean,
    alCola: () -> Unit,
    alArtista: () -> Unit,
    alMenu: () -> Unit,
    alLetra: () -> Unit,
    letra: @Composable () -> Unit,
) {
    val reproducir = remember { FocusRequester() }
    var toques by remember { mutableIntStateOf(0) }
    var visibles by remember { mutableStateOf(true) }
    LaunchedEffect(toques, letraVisible) { visibles = true; delay(OCULTAR_MS); visibles = false }
    val alfa by animateFloatAsState(if (visibles) 1f else 0f, tween(if (visibles) 160 else 600), label = "controles-tele")
    LaunchedEffect(Unit) {
        androidx.compose.runtime.withFrameNanos { }
        androidx.compose.runtime.withFrameNanos { }
        runCatching { reproducir.requestFocus() }
    }
    val favoritos by rep.favoritos.collectAsState()
    val favorita = c.id in favoritos

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            // Ocultos, la primera pulsación solo los vuelve a mostrar (no pausa ni salta sin querer).
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val estaban = visibles
                toques++
                !estaban && ev.key != Key.Back
            }
            .focusProperties { onEnter = { runCatching { reproducir.requestFocus() } } }
            .focusGroup(),
    ) {
        FondoPortada(c.uri)
        Column(Modifier.fillMaxSize().padding(start = 56.dp, end = 56.dp, top = 36.dp, bottom = 30.dp)) {
            Row(Modifier.graphicsLayer { alpha = alfa }, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(Paleta.Primario))
                Spacer(Modifier.width(10.dp))
                Text("REPRODUCIENDO", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Paleta.Texto, letterSpacing = 1.5.sp)
                if (e.cola.size > 1) Text("  ·  ${e.indice + 1} de ${e.cola.size}", fontSize = 13.sp, color = Paleta.TextoSec)
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(letraVisible, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(140)) }, label = "letra-tele") { conLetra ->
                    if (conLetra) Box(Modifier.fillMaxHeight().fillMaxWidth(0.62f).padding(top = 12.dp)) { letra() }
                    else Box(Modifier.fillMaxSize())
                }
            }
            // Portada pequeña, título y artista.
            Row(verticalAlignment = Alignment.Bottom) {
                Portada(c.uri, 132.dp, Modifier, lado = 400, esquina = 6.dp)
                Spacer(Modifier.width(24.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        c.titulo, Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2000, repeatDelayMillis = 2000),
                        fontSize = 46.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope, maxLines = 1, letterSpacing = (-1).sp, lineHeight = 52.sp,
                    )
                    Text(
                        listOfNotNull(c.artista.takeIf { it.isNotBlank() }, c.albumConocido).joinToString(" · "),
                        fontSize = 20.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(22.dp))
            Column(Modifier.graphicsLayer { alpha = alfa }) {
                BarraProgresoTele(e, rep)
                Spacer(Modifier.height(18.dp))
                Box(Modifier.fillMaxWidth()) {
                    Row(Modifier.align(Alignment.CenterStart), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        BotonTele(if (favorita) Iconos.Corazon else Iconos.CorazonVacio, if (favorita) "Quitar de favoritas" else "Añadir a favoritas", favorita) { rep.alternarFavorito(c.id) }
                        BotonTele(Iconos.Persona, "Ir al artista", false, alPulsar = alArtista)
                    }
                    Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        BotonTele(Iconos.Aleatorio, "Aleatorio", e.aleatorio, alPulsar = rep::aleatorio)
                        BotonTele(Iconos.Anterior, "Anterior", false, 56.dp, rep::anterior)
                        BotonReproducirTele(e.reproduciendo, Modifier.focusRequester(reproducir), rep::alternar)
                        BotonTele(Iconos.Siguiente, "Siguiente", false, 56.dp, rep::siguiente)
                        BotonTele(if (e.repetir == Repetir.UNA) Iconos.RepetirUna else Iconos.Repetir, "Repetir", e.repetir != Repetir.NO, alPulsar = rep::repetir)
                    }
                    Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        BotonTele(Iconos.Letra, "Letra", letraVisible, alPulsar = alLetra)
                        BotonTele(Iconos.ColaMusica, "Cola de reproducción", false, alPulsar = alCola)
                        BotonTele(Iconos.Mas3, "Más opciones", false, alPulsar = alMenu)
                    }
                }
            }
        }
    }
}

/** La portada a la derecha, a toda la altura, fundida con el negro hacia la izquierda y hacia abajo. */
@Composable
private fun FondoPortada(uri: String?) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val lado = maxHeight
        Box(Modifier.align(Alignment.TopEnd).size(lado)) {
            AnimatedContent(uri, transitionSpec = { fadeIn(tween(500)) togetherWith fadeOut(tween(500)) }, label = "portada-fondo-tele") { u ->
                Portada(u, lado, Modifier, lado = 720, esquina = 0.dp)
            }
        }
        Box(
            Modifier.align(Alignment.TopEnd).size(lado * 1.02f)
                .background(Brush.horizontalGradient(0f to Color.Black, 0.45f to Color.Black.copy(alpha = 0.55f), 1f to Color.Transparent)),
        )
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color.Black, 0.42f to Color.Black, 0.62f to Color.Black.copy(alpha = 0.0f))))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.92f))))
    }
}

/**
 * Barra de progreso para el mando: fina y blanca; con el foco engorda, se vuelve verde y enseña el punto. Izquierda y
 * derecha retroceden o avanzan [SALTO_MS].
 */
@Composable
private fun BarraProgresoTele(e: EstadoReproductor, rep: ReproductorViewModel) {
    val posicion by rep.posicion.collectAsState()
    val dur = e.duracionMs.coerceAtLeast(1)
    var foco by remember { mutableStateOf(false) }
    val fraccion = (posicion.toFloat() / dur).coerceIn(0f, 1f)
    val grosor by animateFloatAsState(if (foco) 8f else 4f, label = "grosor-barra-tele")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(formatearTiempo(posicion), fontSize = 14.sp, color = Paleta.TextoSec, modifier = Modifier.width(64.dp))
        BoxWithConstraints(
            Modifier.weight(1f).height(24.dp)
                .onFocusChanged { foco = it.isFocused }
                .onKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (ev.key) {
                        Key.DirectionLeft -> { rep.buscar((posicion - SALTO_MS).coerceAtLeast(0)); true }
                        Key.DirectionRight -> { rep.buscar((posicion + SALTO_MS).coerceAtMost(dur.toLong() - 500)); true }
                        else -> false
                    }
                }
                .semantics { contentDescription = "Posición de la canción. Izquierda y derecha: 10 segundos" }
                .focusable(),
            contentAlignment = Alignment.CenterStart,
        ) {
            val ancho = maxWidth
            Box(Modifier.fillMaxWidth().height(grosor.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.25f)))
            Box(Modifier.width(ancho * fraccion).height(grosor.dp).clip(RoundedCornerShape(50)).background(if (foco) Paleta.Primario else Color.White))
            if (foco) Box(Modifier.padding(start = (ancho * fraccion - 9.dp).coerceAtLeast(0.dp)).size(18.dp).clip(CircleShape).background(Color.White))
        }
        Text(formatearTiempo(e.duracionMs), fontSize = 14.sp, color = Paleta.TextoSec, modifier = Modifier.width(64.dp).padding(start = 14.dp))
    }
}

/** Botón redondo: activo (aleatorio, repetir, favorita, letra) va en verde; con el foco, círculo blanco e icono negro. */
@Composable
private fun BotonTele(icono: ImageVector, descripcion: String, activo: Boolean, lado: Dp = 48.dp, alPulsar: () -> Unit) {
    var foco by remember { mutableStateOf(false) }
    val escala by animateFloatAsState(if (foco) 1.1f else 1f, label = "boton-tele")
    Box(
        Modifier.size(lado).graphicsLayer { scaleX = escala; scaleY = escala }
            .onFocusChanged { foco = it.isFocused }
            .clip(CircleShape).background(if (foco) Color.White else Color.Transparent)
            .clickable(interactionSource = null, indication = null, onClickLabel = descripcion, onClick = alPulsar),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icono, descripcion, Modifier.size(lado * 0.52f), tint = if (foco) Color.Black else if (activo) Paleta.Primario else Color.White)
        if (activo && !foco) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(4.dp).clip(CircleShape).background(Paleta.Primario))
    }
}

/** El de reproducir y pausar: siempre un círculo blanco con el icono negro; con el foco crece y lleva un aro. */
@Composable
private fun BotonReproducirTele(sonando: Boolean, extra: Modifier, alPulsar: () -> Unit) {
    var foco by remember { mutableStateOf(false) }
    val escala by animateFloatAsState(if (foco) 1.12f else 1f, label = "reproducir-tele")
    val descripcion = if (sonando) "Pausa" else "Reproducir"
    Box(
        Modifier.size(76.dp).graphicsLayer { scaleX = escala; scaleY = escala }.then(extra)
            .onFocusChanged { foco = it.isFocused }
            .then(if (foco) Modifier.border(3.dp, Paleta.Primario, CircleShape).padding(5.dp) else Modifier.padding(5.dp))
            .clip(CircleShape).background(Color.White)
            .clickable(interactionSource = null, indication = null, onClickLabel = descripcion, onClick = alPulsar),
        contentAlignment = Alignment.Center,
    ) {
        Icon(if (sonando) Iconos.Pausa else Iconos.Reproducir, descripcion, Modifier.size(34.dp), tint = Color.Black)
    }
}
