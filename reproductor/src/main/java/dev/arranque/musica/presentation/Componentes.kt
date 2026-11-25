package dev.arranque.musica.presentation

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.formatearTiempo

/** Alto de las barras de abajo: las listas lo suman a su final para que lo último no quede tapado por la barra translúcida. */
val LocalRellenoInferior = androidx.compose.runtime.compositionLocalOf { 0.dp }

@Composable
fun conInferior(p: PaddingValues = PaddingValues()): PaddingValues {
    val d = androidx.compose.ui.platform.LocalLayoutDirection.current
    return PaddingValues(p.calculateStartPadding(d), p.calculateTopPadding(), p.calculateEndPadding(d), p.calculateBottomPadding() + LocalRellenoInferior.current)
}

/**
 * Diálogo con campos de texto. En vertical es un cuadro normal; en horizontal (donde el teclado ocupa casi toda la altura)
 * pasa a pantalla completa con «Cancelar» y «Guardar» arriba, siempre a la vista, y el contenido se ajusta al hueco que deja el teclado.
 */
@Composable
fun DialogoFormulario(
    titulo: String, alCerrar: () -> Unit, alGuardar: () -> Unit, guardarHabilitado: Boolean = true, textoGuardar: String = "Guardar",
    contenido: @Composable ColumnScope.(horizontal: Boolean) -> Unit,
) {
    val horizontal = androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    if (!horizontal) {
        AlertDialog(
            onDismissRequest = alCerrar, containerColor = Paleta.Elevada, title = { Text(titulo) },
            text = { Column { contenido(false) } },
            confirmButton = { TextButton(enabled = guardarHabilitado, onClick = alGuardar) { Text(textoGuardar) } },
            dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
        )
        return
    }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = alCerrar,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = Paleta.Elevada) {
            // safeDrawing incluye el teclado: lo de abajo sube y nada queda tapado.
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = alCerrar) { Text("Cancelar") }
                    Text(titulo, Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    TextButton(enabled = guardarHabilitado, onClick = alGuardar) { Text(textoGuardar, fontWeight = FontWeight.Bold) }
                }
                Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) { contenido(true) }
            }
        }
    }
}

/** Una acción de la hoja de opciones de una canción. */
class Accion(val texto: String, val icono: ImageVector, val alPulsar: () -> Unit)

/** Insignia de formato (FLAC, MP3, DSD). */
@Composable
fun Insignia(texto: String, modifier: Modifier = Modifier) {
    Text(
        texto, modifier.clip(RoundedCornerShape(4.dp)).background(Paleta.Elevada).padding(horizontal = 6.dp, vertical = 1.dp),
        color = Paleta.Secundario, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1,
    )
}

/** Fila de canción de 64 dp. La que suena lleva barra verde lateral y título verde. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FilaCancion(
    c: Cancion,
    sonando: Boolean,
    alPulsar: () -> Unit,
    alMenu: (() -> Unit)?,
    modifier: Modifier = Modifier,
    alMantener: (() -> Unit)? = null,
    numero: Int? = null,
    seleccionado: Boolean? = null,
    /** Fila baja y sin portada: caben muchas más canciones en pantalla. */
    compacta: Boolean = false,
) {
    val fondo = if (sonando || seleccionado == true) Paleta.Superficie else Color.Transparent
    val tiempo = remember(c.duracionMs) { formatearTiempo(c.duracionMs) }
    val descripcion = remember(c.titulo, c.artista, sonando) { "${c.titulo}, ${c.artista}${if (sonando) ", sonando" else ""}" }
    Row(
        modifier.fillMaxWidth().height(if (compacta) 48.dp else 64.dp).background(fondo)
            .drawBehind { if (sonando) drawRect(Paleta.Primario, Offset.Zero, Size(2.dp.toPx(), size.height)) }
            .combinedClickable(onClick = alPulsar, onLongClick = alMantener)
            .semantics { contentDescription = descripcion }
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (seleccionado != null) {
            Casilla(seleccionado)
            Spacer(Modifier.width(12.dp))
        }
        if (numero != null) {
            Text(
                "%02d".format(numero), Modifier.width(28.dp), color = if (sonando) Paleta.Primario else Paleta.TextoSec,
                fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            )
        } else if (!compacta) {
            Portada(c.uri, 44.dp, lado = 96)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(c.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = if (compacta) 15.sp else 16.sp, color = if (sonando) Paleta.Primario else Paleta.Texto)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (numero == null && !compacta) { Insignia(c.etiquetaFormato); Spacer(Modifier.width(6.dp)) }
                Text(
                    "${c.artista} · $tiempo", maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontSize = 12.sp, color = Paleta.TextoSec,
                )
            }
        }
        if (alMenu != null) IconButton(onClick = alMenu) { Icon(Iconos.Mas3, "Opciones de ${c.titulo}", tint = Paleta.TextoSec) }
        else Spacer(Modifier.width(12.dp))
    }
}

@Composable
fun Casilla(marcada: Boolean) {
    Box(
        Modifier.size(22.dp).clip(RoundedCornerShape(4.dp))
            .background(if (marcada) Paleta.Primario else Paleta.Elevada)
            .then(if (marcada) Modifier else Modifier.border(2.dp, Paleta.Borde, RoundedCornerShape(4.dp))),
        contentAlignment = Alignment.Center,
    ) { if (marcada) Icon(Iconos.Check, null, Modifier.size(16.dp), tint = Paleta.SobrePrimario) }
}

/** Chip de filtro o de orden; el seleccionado lleva borde verde. */
@Composable
fun ChipFiltro(texto: String, seleccionado: Boolean, icono: ImageVector? = null, relleno: Boolean = false, alPulsar: () -> Unit) {
    val forma = RoundedCornerShape(50)
    val fondo = if (relleno) Paleta.Primario else Paleta.Superficie
    val color = if (relleno) Paleta.Lienzo else if (seleccionado) Paleta.Texto else Paleta.TextoSec
    Row(
        Modifier.height(36.dp).clip(forma).background(fondo)
            .border(1.dp, if (seleccionado && !relleno) Paleta.Primario else Paleta.Borde.copy(alpha = if (relleno) 0f else 0.7f), forma)
            .clickable(onClick = alPulsar).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icono != null) { Icon(icono, null, Modifier.size(18.dp), tint = color); Spacer(Modifier.width(6.dp)) }
        Text(texto, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Índice alfabético lateral: arrastrar o tocar salta a la letra. */
@Composable
fun IndiceAlfabetico(alLetra: (Char) -> Unit, modifier: Modifier = Modifier) {
    val letras = remember { listOf('#') + ('A'..'Z').toList() }
    var alto by remember { mutableIntStateOf(1) }
    fun letraEn(y: Float) = letras[((y / alto) * letras.size).toInt().coerceIn(0, letras.lastIndex)]
    Column(
        modifier.width(24.dp).fillMaxHeight().padding(vertical = 8.dp)
            .pointerInput(Unit) { detectVerticalDragGestures(onDragStart = { alLetra(letraEn(it.y)) }) { cambio, _ -> alLetra(letraEn(cambio.position.y)) } }
            .pointerInput(Unit) { detectTapGestures { alLetra(letraEn(it.y)) } }
            .androidxOnSize { alto = it },
        verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally,
    ) { letras.forEach { Text(it.toString(), fontSize = 10.sp, color = Paleta.TextoSec) } }
}

private fun Modifier.androidxOnSize(f: (Int) -> Unit): Modifier = this.then(Modifier.onSizeChanged { f(it.height) })

/** Primera letra para el índice: sin tildes, y «#» para lo que no empieza por letra. */
fun letraIndice(titulo: String): Char {
    val c = java.text.Normalizer.normalize(titulo.trim().take(1), java.text.Normalizer.Form.NFD).firstOrNull()?.uppercaseChar() ?: '#'
    return if (c in 'A'..'Z') c else '#'
}

/** Mini reproductor: toque abre, deslizar a los lados cambia de canción, deslizar hacia arriba abre. */
@Composable
fun MiniReproductor(e: EstadoReproductor, rep: ReproductorViewModel) {
    val c = e.actual ?: return
    var dx by remember { mutableFloatStateOf(0f) }
    Column(
        Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Paleta.Elevada.copy(alpha = 0.88f))
            .border(1.dp, Paleta.Borde.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .clickable { rep.abrirReproductor(true) }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(onDragEnd = { if (dx > 90) rep.anterior() else if (dx < -90) rep.siguiente(); dx = 0f }, onDragCancel = { dx = 0f }) { _, d -> dx += d }
            }
            .pointerInput(Unit) { var dy = 0f; detectVerticalDragGestures(onDragEnd = { if (dy < -40) rep.abrirReproductor(true); dy = 0f }) { _, d -> dy += d } },
    ) {
        LinearProgressIndicator(
            progress = { if (e.duracionMs > 0) (e.posicionMs.toFloat() / e.duracionMs).coerceIn(0f, 1f) else 0f },
            Modifier.fillMaxWidth().height(3.dp), color = Paleta.Primario, trackColor = Paleta.Borde,
        )
        Row(Modifier.padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Portada(c.uri, 44.dp, lado = 96)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(c.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Paleta.Primario, fontWeight = FontWeight.SemiBold)
                Text("${c.artista} • ${c.album}", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = Paleta.TextoSec)
            }
            IconButton(onClick = rep::anterior) { Icon(Iconos.Anterior, "Anterior") }
            BotonPlay(e.reproduciendo, 44, rep::alternar)
            IconButton(onClick = rep::siguiente) { Icon(Iconos.Siguiente, "Siguiente") }
        }
    }
}

@Composable
fun BotonPlay(reproduciendo: Boolean, tamano: Int, alPulsar: () -> Unit) {
    Box(
        Modifier.size(tamano.dp).clip(CircleShape).background(Paleta.Primario).clickable(onClick = alPulsar)
            .semantics { contentDescription = if (reproduciendo) "Pausa" else "Reproducir" },
        contentAlignment = Alignment.Center,
    ) { Icon(if (reproduciendo) Iconos.Pausa else Iconos.Reproducir, null, Modifier.size((tamano * 0.5f).dp), tint = Paleta.SobrePrimario) }
}

/** Aviso de error de reproducción con botón «Saltar». */
@Composable
fun AvisoError(texto: String, alSaltar: () -> Unit) {
    Row(
        Modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Paleta.ErrorFondo)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(Paleta.ErrorFuerte), contentAlignment = Alignment.Center) {
            Icon(Iconos.Aviso, null, tint = Paleta.Texto)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("No se pudo reproducir esta canción", color = Paleta.Error, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(texto, color = Paleta.TextoSec, fontSize = 12.sp)
        }
        TextButton(onClick = alSaltar) { Text("Saltar", color = Paleta.Error) }
    }
}

@Composable
fun BarraSuperior(titulo: String, alAtras: (() -> Unit)? = null, acciones: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().height(64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (alAtras != null) IconButton(onClick = alAtras) { Icon(Iconos.Atras, "Atrás") }
        else Spacer(Modifier.width(8.dp))
        Text(titulo, Modifier.weight(1f), fontSize = if (alAtras == null) 28.sp else 22.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, maxLines = 1, overflow = TextOverflow.Ellipsis)
        acciones()
    }
}

@Composable
fun EstadoVacio(icono: ImageVector, titulo: String, texto: String, boton: String? = null, alBoton: () -> Unit = {}) {
    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icono, null, Modifier.size(48.dp), tint = Paleta.TextoSec)
        Spacer(Modifier.height(12.dp))
        Text(titulo, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(texto, color = Paleta.TextoSec, textAlign = TextAlign.Center)
        if (boton != null) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = alBoton, colors = ButtonDefaults.buttonColors(containerColor = Paleta.Primario, contentColor = Paleta.SobrePrimario)) { Text(boton) }
        }
    }
}

/** Deslizador vertical (bandas del ecualizador): arrastrar o tocar cambia el valor. */
@Composable
fun DeslizadorVertical(valor: Float, rango: ClosedFloatingPointRange<Float>, alCambiar: (Float) -> Unit, modifier: Modifier = Modifier, descripcion: String) {
    var alto by remember { mutableIntStateOf(1) }
    fun aValor(y: Float): Float = rango.endInclusive - (y / alto).coerceIn(0f, 1f) * (rango.endInclusive - rango.start)
    Box(
        modifier.width(48.dp).onSizeChanged { alto = it.height.coerceAtLeast(1) }
            .semantics { contentDescription = descripcion }
            .pointerInput(rango) { detectTapGestures { alCambiar(aValor(it.y)) } }
            .pointerInput(rango) { detectVerticalDragGestures { cambio, _ -> alCambiar(aValor(cambio.position.y)) } }
            .drawBehind {
                val x = size.width / 2
                val frac = ((valor - rango.start) / (rango.endInclusive - rango.start)).coerceIn(0f, 1f)
                val yv = size.height * (1f - frac)
                val yCero = size.height * (1f - ((0f - rango.start) / (rango.endInclusive - rango.start)).coerceIn(0f, 1f))
                drawRoundRect(Paleta.Borde, Offset(x - 2.dp.toPx(), 0f), Size(4.dp.toPx(), size.height), CornerRadius(2.dp.toPx()))
                drawRoundRect(Paleta.Primario, Offset(x - 2.dp.toPx(), minOf(yv, yCero)), Size(4.dp.toPx(), kotlin.math.abs(yCero - yv)), CornerRadius(2.dp.toPx()))
                drawCircle(Paleta.Primario, 11.dp.toPx(), Offset(x, yv))
                drawCircle(Paleta.SobrePrimario, 4.dp.toPx(), Offset(x, yv))
            },
    )
}
