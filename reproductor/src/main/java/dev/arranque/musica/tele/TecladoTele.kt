package dev.arranque.musica.tele

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Manrope
import dev.arranque.musica.presentation.Paleta
import kotlinx.coroutines.delay

/** Teclas en filas de seis, como el teclado en pantalla de las apps de música de la tele (con la ñ). */
private val FILAS = listOf("abcdef", "ghijkl", "mnopqr", "stuvwx", "yzñ123", "456789")

/**
 * Buscador de Ignis Tube TV en el estilo Escena: arriba lo escrito en grande y, debajo, un teclado en rejilla que se
 * recorre con el mando (sin abrir el teclado de Android, que tapa media pantalla). Cada tecla cambia la búsqueda al
 * momento, así que los resultados van apareciendo a la derecha mientras se escribe. Debajo, las búsquedas recientes.
 * Al entrar, el foco va a la «a».
 */
@Composable
internal fun TecladoTele(
    consulta: String,
    alCambiar: (String) -> Unit,
    recientes: List<String>,
    alElegir: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val primera = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        androidx.compose.runtime.withFrameNanos { }
        androidx.compose.runtime.withFrameNanos { }
        runCatching { primera.requestFocus() }
    }
    Column(modifier.verticalScroll(rememberScrollState()).padding(start = 28.dp, end = 20.dp, top = 40.dp, bottom = 24.dp)) {
        Text("Buscar", fontSize = 15.sp, color = Paleta.TextoSec, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                consulta.ifEmpty { "Artistas, canciones…" }, Modifier.weight(1f, fill = false),
                fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope, maxLines = 1, overflow = TextOverflow.StartEllipsis,
                color = if (consulta.isEmpty()) Paleta.TextoSec.copy(alpha = 0.6f) else Paleta.Texto, letterSpacing = (-0.6).sp,
            )
            Cursor()
        }
        Spacer(Modifier.height(18.dp))
        FILAS.forEachIndexed { n, fila ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                fila.forEachIndexed { i, letra ->
                    Tecla(letra.toString(), Modifier.weight(1f).then(if (n == 0 && i == 0) Modifier.focusRequester(primera) else Modifier)) {
                        alCambiar(consulta + letra)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Tecla("0", Modifier.weight(1f)) { alCambiar(consulta + '0') }
            Tecla("Espacio", Modifier.weight(3f), pequena = true) { if (consulta.isNotEmpty() && !consulta.endsWith(' ')) alCambiar("$consulta ") }
            TeclaIcono(Iconos.Atras, "Borrar la última letra", Modifier.weight(1f)) { alCambiar(consulta.dropLast(1)) }
            TeclaIcono(Iconos.Cerrar, "Borrar todo", Modifier.weight(1f)) { alCambiar("") }
        }
        if (recientes.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            Text("Búsquedas recientes", fontSize = 15.sp, color = Paleta.TextoSec, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            recientes.take(5).forEach { q -> FilaReciente(q) { alElegir(q) } }
        }
    }
}

/** El cursor que parpadea detrás de lo escrito. */
@Composable
private fun Cursor() {
    var visible by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { while (true) { delay(530); visible = !visible } }
    Box(Modifier.padding(start = 3.dp).width(3.dp).height(32.dp).graphicsLayer { alpha = if (visible) 1f else 0f }.background(Paleta.Primario))
}

@Composable
private fun RowScope.Tecla(texto: String, modifier: Modifier, pequena: Boolean = false, alPulsar: () -> Unit) {
    BaseTecla(texto, modifier, alPulsar) { foco ->
        Text(
            if (pequena) texto else texto.uppercase(), fontSize = if (pequena) 15.sp else 20.sp, fontWeight = FontWeight.Bold,
            color = if (foco) Color.Black else Paleta.Texto,
        )
    }
}

@Composable
private fun RowScope.TeclaIcono(icono: ImageVector, descripcion: String, modifier: Modifier, alPulsar: () -> Unit) {
    BaseTecla(descripcion, modifier, alPulsar) { foco -> Icon(icono, descripcion, Modifier.size(20.dp), tint = if (foco) Color.Black else Paleta.Texto) }
}

/** Una tecla: gris oscura; con el foco, blanca y algo más grande. */
@Composable
private fun BaseTecla(descripcion: String, modifier: Modifier, alPulsar: () -> Unit, contenido: @Composable (Boolean) -> Unit) {
    var foco by remember { mutableStateOf(false) }
    val escala by animateFloatAsState(if (foco) 1.08f else 1f, label = "tecla-tele")
    Box(
        modifier.height(46.dp).graphicsLayer { scaleX = escala; scaleY = escala }
            .onFocusChanged { foco = it.isFocused }
            .clip(RoundedCornerShape(6.dp)).background(if (foco) Color.White else Paleta.Tonal)
            .clickable(interactionSource = null, indication = null, onClickLabel = descripcion, onClick = alPulsar),
        contentAlignment = Alignment.Center,
    ) { contenido(foco) }
}

@Composable
private fun FilaReciente(q: String, alPulsar: () -> Unit) {
    var foco by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp).onFocusChanged { foco = it.isFocused }
            .clip(RoundedCornerShape(6.dp)).background(if (foco) Color.White else Color.Transparent)
            .clickable(interactionSource = null, indication = null, onClick = alPulsar).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Iconos.Historial, null, Modifier.size(18.dp), tint = if (foco) Color.Black else Paleta.TextoSec)
        Spacer(Modifier.width(12.dp))
        Text(q, fontSize = 15.sp, color = if (foco) Color.Black else Paleta.Texto, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
