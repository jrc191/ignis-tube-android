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
import dev.arranque.musica.presentation.Text
import dev.arranque.musica.presentation.esCristal
import dev.arranque.musica.presentation.esEscena
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.TextUnit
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
 * Reproductor de Ignis Tube TV. Hace lo mismo en los tres estilos y se maneja igual: el foco empieza en reproducir, izquierda
 * y derecha sobre la barra avanzan o retroceden 10 s y, a los pocos segundos sin tocar el mando, los controles se apartan
 * (la primera pulsación solo los trae). Cambia cómo se ve:
 * - Escena: la portada a sangre a la derecha, fundida con el negro, y el título enorme abajo.
 * - Cristal: como Apple TV, la portada en el centro sobre ella misma difuminada y los controles en una cápsula de vidrio.
 * - Material: la portada grande a un lado y, al otro, el título, una barra gruesa y botones expresivos.
 */
@Composable
internal fun ReproductorTele(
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
    val alfa = animateFloatAsState(if (visibles) 1f else 0f, tween(if (visibles) 160 else 600), label = "controles-tele")
    LaunchedEffect(Unit) {
        androidx.compose.runtime.withFrameNanos { }
        androidx.compose.runtime.withFrameNanos { }
        runCatching { reproducir.requestFocus() }
    }
    val favoritos by rep.favoritos.collectAsState()
    val p = Mandos(c, e, rep, letraVisible, c.id in favoritos, reproducir, Modifier.graphicsLayer { alpha = alfa.value }, alCola, alArtista, alMenu, alLetra, letra)

    Box(
        Modifier.fillMaxSize().then(if (esEscena) Modifier.background(Color.Black) else Modifier)
            // Ocultos, la primera pulsación solo los vuelve a mostrar (no pausa ni salta sin querer).
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val estaban = visibles
                toques++
                !estaban && ev.key != Key.Back
            }
            .focusProperties { onEnter = { runCatching { reproducir.requestFocus() } } }
            .focusGroup(),
    ) { if (esEscena) DisposicionEscena(p) else if (esCristal) DisposicionCristal(p) else DisposicionMaterial(p) }
}

/** Lo que necesitan las tres disposiciones. `alApartarse` se pone a lo que se va al no tocar el mando. */
private class Mandos(
    val c: Cancion, val e: EstadoReproductor, val rep: ReproductorViewModel, val conLetra: Boolean, val favorita: Boolean,
    val foco: FocusRequester, val alApartarse: Modifier,
    val alCola: () -> Unit, val alArtista: () -> Unit, val alMenu: () -> Unit, val alLetra: () -> Unit, val letra: @Composable () -> Unit,
) {
    val detalle: String get() = listOfNotNull(c.artista.takeIf { it.isNotBlank() }, c.albumConocido).joinToString(" · ")
}

/** Favorita e ir al artista. */
@Composable
private fun BotonesCancion(p: Mandos, reposo: Color = Color.Transparent, forma: Shape = CircleShape) {
    BotonTele(if (p.favorita) Iconos.Corazon else Iconos.CorazonVacio, if (p.favorita) "Quitar de favoritas" else "Añadir a favoritas", p.favorita, reposo = reposo, forma = forma) { p.rep.alternarFavorito(p.c.id) }
    BotonTele(Iconos.Persona, "Ir al artista", false, reposo = reposo, forma = forma, alPulsar = p.alArtista)
}

/** Letra, cola y más opciones. */
@Composable
private fun BotonesVistas(p: Mandos, reposo: Color = Color.Transparent, forma: Shape = CircleShape) {
    BotonTele(Iconos.Letra, "Letra", p.conLetra, reposo = reposo, forma = forma, alPulsar = p.alLetra)
    BotonTele(Iconos.ColaMusica, "Cola de reproducción", false, reposo = reposo, forma = forma, alPulsar = p.alCola)
    // Con el móvil emparejado: en qué aparato suena, y para cambiarlo.
    val emparejado by Tele.emparejado.collectAsState()
    if (emparejado != null) {
        var eligiendo by remember { mutableStateOf(false) }
        val otro = dev.arranque.musica.presentation.rememberOtroAparato()
        BotonTele(dev.arranque.musica.tube.iconoAparato(otro?.aparato ?: dev.arranque.musica.red.EstadoTeleRed.APARATO_TELE), "Dónde suena", otro != null, reposo = reposo, forma = forma) { eligiendo = true }
        if (eligiendo) dev.arranque.musica.tube.DialogoAparatosTele { eligiendo = false }
    }
    BotonTele(Iconos.Mas3, "Más opciones", false, reposo = reposo, forma = forma, alPulsar = p.alMenu)
}

@Composable
private fun BotonAleatorio(p: Mandos, reposo: Color = Color.Transparent, forma: Shape = CircleShape) = BotonTele(Iconos.Aleatorio, "Aleatorio", p.e.aleatorio, reposo = reposo, forma = forma, alPulsar = p.rep::aleatorio)

@Composable
private fun BotonRepetir(p: Mandos, reposo: Color = Color.Transparent, forma: Shape = CircleShape) =
    BotonTele(if (p.e.repetir == Repetir.UNA) Iconos.RepetirUna else Iconos.Repetir, "Repetir", p.e.repetir != Repetir.NO, reposo = reposo, forma = forma, alPulsar = p.rep::repetir)

/** El título, que se desliza solo si no cabe. */
@Composable
private fun TituloCancion(p: Mandos, tamano: TextUnit, grosor: FontWeight, modifier: Modifier = Modifier) = Text(
    p.c.titulo, modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2000, repeatDelayMillis = 2000),
    fontSize = tamano, fontWeight = grosor, fontFamily = Manrope, maxLines = 1, letterSpacing = (-0.8).sp, lineHeight = tamano * 1.15f,
)

@Composable
private fun DisposicionEscena(p: Mandos) {
    val e = p.e
    FondoPortada(p.c.uri)
    Column(Modifier.fillMaxSize().padding(start = 56.dp, end = 56.dp, top = 36.dp, bottom = 30.dp)) {
        Row(p.alApartarse, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(Paleta.Primario))
            Spacer(Modifier.width(10.dp))
            val otro = dev.arranque.musica.presentation.rememberOtroAparato()
            Text(otro?.let { "EN ${it.nombre.uppercase()}" } ?: "REPRODUCIENDO", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Paleta.Texto, letterSpacing = 1.5.sp)
            if (e.cola.size > 1) Text("  ·  ${e.indice + 1} de ${e.cola.size}", fontSize = 13.sp, color = Paleta.TextoSec)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AnimatedContent(p.conLetra, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(140)) }, label = "letra-tele") { conLetra ->
                if (conLetra) Box(Modifier.fillMaxHeight().fillMaxWidth(0.66f).padding(top = 8.dp, bottom = 12.dp)) { p.letra() }
                else Box(Modifier.fillMaxSize())
            }
        }
        // Portada pequeña, título y artista.
        Row(verticalAlignment = Alignment.Bottom) {
            // Con la letra, la ficha encoge y le deja el sitio a los versos.
            Portada(p.c.uri, if (p.conLetra) 64.dp else 132.dp, Modifier, lado = 400, esquina = 6.dp)
            Spacer(Modifier.width(24.dp))
            Column(Modifier.weight(1f)) {
                TituloCancion(p, if (p.conLetra) 26.sp else 46.sp, FontWeight.ExtraBold)
                Text(p.detalle, fontSize = if (p.conLetra) 16.sp else 20.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(22.dp))
        Column(p.alApartarse) {
            BarraProgresoTele(e, p.rep, 4.dp, 8.dp)
            Spacer(Modifier.height(18.dp))
            Box(Modifier.fillMaxWidth()) {
                Row(Modifier.align(Alignment.CenterStart), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { BotonesCancion(p) }
                Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    BotonAleatorio(p)
                    BotonTele(Iconos.Anterior, "Anterior", false, lado = 56.dp, alPulsar = p.rep::anterior)
                    BotonReproducirEscena(e.reproduciendo, Modifier.focusRequester(p.foco), p.rep::alternar)
                    BotonTele(Iconos.Siguiente, "Siguiente", false, lado = 56.dp, alPulsar = p.rep::siguiente)
                    BotonRepetir(p)
                }
                Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { BotonesVistas(p) }
            }
        }
    }
}

@Composable
private fun DisposicionCristal(p: Mandos) = Column(Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    // La portada en el centro; con la letra, se aparta a la izquierda y le deja el sitio.
    Box(Modifier.weight(1f).fillMaxWidth()) {
        AnimatedContent(p.conLetra, transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(160)) }, label = "letra-tele") { conLetra ->
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val lado = minOf(maxHeight - 84.dp, 300.dp)
                val ficha: @Composable (Modifier, Alignment.Horizontal) -> Unit = { m, a ->
                    Column(m, horizontalAlignment = a) {
                        Portada(p.c.uri, lado, Modifier.shadow(28.dp, RoundedCornerShape(16.dp)), lado = 720, esquina = 16.dp)
                        Spacer(Modifier.height(16.dp))
                        TituloCancion(p, 26.sp, FontWeight.Bold)
                        Text(p.detalle, fontSize = 17.sp, color = Paleta.Texto.copy(alpha = 0.65f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (conLetra) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(48.dp), verticalAlignment = Alignment.CenterVertically) {
                    ficha(Modifier.width(lado), Alignment.Start)
                    Box(Modifier.weight(1f).fillMaxHeight()) { p.letra() }
                } else ficha(Modifier.align(Alignment.Center).widthIn(max = 640.dp), Alignment.CenterHorizontally)
            }
        }
    }
    Column(p.alApartarse.padding(top = 14.dp)) {
        BarraProgresoTele(p.e, p.rep, 5.dp, 9.dp)
        Spacer(Modifier.height(12.dp))
        // De izquierda a derecha, todo en una sola fila: con el mando no hay que buscar nada.
        Row(
            Modifier.align(Alignment.CenterHorizontally).clip(CircleShape).background(Paleta.Texto.copy(alpha = 0.10f)).border(0.5.dp, Paleta.Texto.copy(alpha = 0.16f), CircleShape).padding(horizontal = 14.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            BotonesCancion(p)
            Separador()
            BotonAleatorio(p)
            BotonTele(Iconos.Anterior, "Anterior", false, lado = 54.dp, alPulsar = p.rep::anterior)
            BotonTele(if (p.e.reproduciendo) Iconos.Pausa else Iconos.Reproducir, if (p.e.reproduciendo) "Pausa" else "Reproducir", false, Modifier.focusRequester(p.foco), 62.dp, alPulsar = p.rep::alternar)
            BotonTele(Iconos.Siguiente, "Siguiente", false, lado = 54.dp, alPulsar = p.rep::siguiente)
            BotonRepetir(p)
            Separador()
            BotonesVistas(p)
        }
    }
}

@Composable
private fun Separador() = Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(28.dp).background(Paleta.Texto.copy(alpha = 0.18f)))

@Composable
private fun DisposicionMaterial(p: Mandos) = Row(Modifier.fillMaxSize().padding(36.dp), horizontalArrangement = Arrangement.spacedBy(40.dp), verticalAlignment = Alignment.CenterVertically) {
    BoxWithConstraints(Modifier.fillMaxHeight().width(420.dp), contentAlignment = Alignment.CenterStart) {
        val lado = minOf(maxHeight, maxWidth)
        // La letra ocupa el sitio de la portada, que pasa en pequeño junto al título: al lado no cabían ni dos versos.
        AnimatedContent(p.conLetra, transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(160)) }, label = "letra-tele") { conLetra ->
            if (conLetra) Box(Modifier.size(lado).clip(RoundedCornerShape(40.dp)).background(Paleta.Superficie.copy(alpha = 0.75f)).padding(vertical = 12.dp)) { p.letra() }
            else Portada(p.c.uri, lado, Modifier, lado = 720, esquina = 40.dp)
        }
    }
    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
        if (p.conLetra) {
            Portada(p.c.uri, 112.dp, Modifier, lado = 400, esquina = 24.dp)
            Spacer(Modifier.height(16.dp))
        }
        if (p.e.cola.size > 1) Text(
            "${p.e.indice + 1} de ${p.e.cola.size}",
            p.alApartarse.clip(RoundedCornerShape(10.dp)).background(Paleta.ContenedorPrimario).padding(horizontal = 12.dp, vertical = 5.dp), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Paleta.Secundario,
        )
        Spacer(Modifier.height(12.dp))
        TituloCancion(p, if (p.conLetra) 32.sp else 40.sp, FontWeight.Bold)
        Text(p.detalle, fontSize = 18.sp, color = Paleta.TextoSec, maxLines = if (p.conLetra) 1 else 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(if (p.conLetra) 18.dp else 28.dp))
        Column(p.alApartarse) {
            BarraProgresoTele(p.e, p.rep, 12.dp, 16.dp)
            Spacer(Modifier.height(16.dp))
            // Botones anchos: el de reproducir pasa de píldora a cuadrado con esquinas cuando suena.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BotonAnchoTele(Iconos.Anterior, "Anterior", Modifier.weight(1f), Paleta.Tonal, 32.dp, p.rep::anterior)
                BotonAnchoTele(
                    if (p.e.reproduciendo) Iconos.Pausa else Iconos.Reproducir, if (p.e.reproduciendo) "Pausa" else "Reproducir",
                    Modifier.weight(1.6f).focusRequester(p.foco), Paleta.ContenedorPrimario, if (p.e.reproduciendo) 18.dp else 32.dp, p.rep::alternar,
                )
                BotonAnchoTele(Iconos.Siguiente, "Siguiente", Modifier.weight(1f), Paleta.Tonal, 32.dp, p.rep::siguiente)
            }
            Spacer(Modifier.height(14.dp))
            val forma = RoundedCornerShape(16.dp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                BotonAleatorio(p, Paleta.Superficie, forma)
                BotonRepetir(p, Paleta.Superficie, forma)
                BotonesCancion(p, Paleta.Superficie, forma)
                BotonesVistas(p, Paleta.Superficie, forma)
            }
        }
    }
}

@Composable
private fun BotonAnchoTele(icono: ImageVector, descripcion: String, modifier: Modifier, reposo: Color, esquina: Dp, alPulsar: () -> Unit) =
    PulsableTele(descripcion, modifier.height(64.dp), RoundedCornerShape(esquina), reposo = reposo, alPulsar = alPulsar) { tinta, _ -> Icon(icono, null, Modifier.size(32.dp), tint = tinta) }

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
 * Barra de progreso para el mando: con el foco engorda, toma el color de acento y enseña el punto. Izquierda y
 * derecha retroceden o avanzan [SALTO_MS].
 */
@Composable
private fun BarraProgresoTele(e: EstadoReproductor, rep: ReproductorViewModel, fina: Dp, gruesa: Dp) {
    val posicion by rep.posicion.collectAsState()
    val dur = e.duracionMs.coerceAtLeast(1)
    var foco by remember { mutableStateOf(false) }
    val fraccion = (posicion.toFloat() / dur).coerceIn(0f, 1f)
    val grosor by animateFloatAsState(if (foco) gruesa.value else fina.value, label = "grosor-barra-tele")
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
            Box(Modifier.fillMaxWidth().height(grosor.dp).clip(RoundedCornerShape(50)).background(Paleta.Texto.copy(alpha = 0.22f)))
            Box(Modifier.width(ancho * fraccion).height(grosor.dp).clip(RoundedCornerShape(50)).background(if (foco || (!esEscena && !esCristal)) Paleta.Primario else Paleta.Texto))
            if (foco) Box(Modifier.padding(start = (ancho * fraccion - 9.dp).coerceAtLeast(0.dp)).size(20.dp).clip(CircleShape).background(Paleta.Texto))
        }
        Text(formatearTiempo(e.duracionMs), fontSize = 14.sp, color = Paleta.TextoSec, modifier = Modifier.width(64.dp).padding(start = 14.dp))
    }
}

/** El de reproducir y pausar de Escena: siempre un círculo blanco con el icono negro; con el foco crece y lleva un aro. */
@Composable
private fun BotonReproducirEscena(sonando: Boolean, extra: Modifier, alPulsar: () -> Unit) {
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
