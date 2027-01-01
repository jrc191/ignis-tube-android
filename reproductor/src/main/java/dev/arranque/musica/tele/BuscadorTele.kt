package dev.arranque.musica.tele

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import dev.arranque.musica.presentation.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Manrope
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.esCristal
import dev.arranque.musica.presentation.esEscena
import dev.arranque.musica.presentation.vidrio
import kotlinx.coroutines.delay

/**
 * Buscador de Ignis Tube TV: lo escrito en grande y un teclado en pantalla que se recorre con el mando (sin abrir el de
 * Android, que tapa media pantalla). Cada tecla busca al momento. Si la tele puede, el primer botón es el micrófono y tiene
 * el foco al entrar: basta con pulsar y hablar. El teclado de cada estilo:
 * - Escena: rejilla de seis, a la izquierda, por orden alfabético.
 * - Cristal: todas las letras en una línea, arriba, como en Apple TV.
 * - Material: el de siempre (QWERTY), a la izquierda.
 */
@Composable
internal fun BuscadorTele(
    consulta: String,
    alCambiar: (String) -> Unit,
    recientes: List<String>,
    alElegir: (String) -> Unit,
    dictado: Dictado?,
    modifier: Modifier = Modifier,
) {
    val primera = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        androidx.compose.runtime.withFrameNanos { }
        androidx.compose.runtime.withFrameNanos { }
        runCatching { primera.requestFocus() }
    }
    if (Dictado.pedido) LaunchedEffect(Unit) { Dictado.pedido = false; dictado?.empezar() }
    val alMicro = dictado?.let { Modifier.focusRequester(primera) } ?: Modifier
    val aLetras = if (dictado == null) Modifier.focusRequester(primera) else Modifier
    val espacio = { if (consulta.isNotEmpty() && !consulta.endsWith(' ')) alCambiar("$consulta ") }
    val borrar = { alCambiar(consulta.dropLast(1)) }
    val vaciar = { alCambiar("") }
    val letra: (Char) -> Unit = { alCambiar(consulta + it) }

    if (esCristal) Column(modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, top = 28.dp)) {
        Escrito(consulta, dictado, alMicro)
        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth().vidrio(RoundedCornerShape(22.dp)).padding(horizontal = 10.dp, vertical = 8.dp)) {
            FilaTeclas("abcdefghijklmnñopqrstuvwxyz", letra, aLetras, 38.dp, 19.sp, 1.dp, Color.Transparent)
            Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                "1234567890".forEach { n -> Tecla(n.toString(), Modifier.weight(1f), 36.dp, 17.sp, reposo = Color.Transparent) { letra(n) } }
                TeclaTexto("espacio", Modifier.weight(3.4f), 36.dp, Color.Transparent, espacio)
                TeclaIcono(Iconos.Atras, "Borrar la última letra", Modifier.weight(1.6f), 36.dp, Color.Transparent, borrar)
                TeclaIcono(Iconos.Cerrar, "Borrar todo", Modifier.weight(1.6f), 36.dp, Color.Transparent, vaciar)
            }
        }
        // Las recientes, en una línea: así los resultados quedan cerca.
        if (recientes.isNotEmpty() && consulta.isEmpty()) Row(Modifier.padding(top = 14.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            recientes.take(6).forEach { q -> PildoraTele(q, icono = Iconos.Historial) { alElegir(q) } }
        }
    }
    else Column(modifier.verticalScroll(rememberScrollState()).padding(start = if (esEscena) 28.dp else 24.dp, end = 20.dp, top = 32.dp, bottom = 24.dp)) {
        Escrito(consulta, dictado, alMicro)
        Spacer(Modifier.height(18.dp))
        if (esEscena) {
            listOf("abcdef", "ghijkl", "mnñopq", "rstuvw", "xyz123", "456789").forEachIndexed { n, f -> FilaTeclas(f, letra, if (n == 0) aLetras else Modifier, 44.dp, 20.sp, 6.dp) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Tecla("0", Modifier.weight(1f), 44.dp, 20.sp) { letra('0') }
                TeclaTexto("Espacio", Modifier.weight(3f), 44.dp, alPulsar = espacio)
                TeclaIcono(Iconos.Atras, "Borrar la última letra", Modifier.weight(1f), 44.dp, alPulsar = borrar)
                TeclaIcono(Iconos.Cerrar, "Borrar todo", Modifier.weight(1f), 44.dp, alPulsar = vaciar)
            }
        } else Column(Modifier.clip(RoundedCornerShape(28.dp)).background(Paleta.Superficie).padding(12.dp)) {
            listOf("1234567890", "qwertyuiop", "asdfghjklñ").forEachIndexed { n, f -> FilaTeclas(f, letra, if (n == 1) aLetras else Modifier, 44.dp, 18.sp, 5.dp, Paleta.Elevada) }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(bottom = 5.dp)) {
                "zxcvbnm".forEach { l -> Tecla(l.toString(), Modifier.weight(1f), 44.dp, 18.sp, reposo = Paleta.Elevada) { letra(l) } }
                TeclaIcono(Iconos.Atras, "Borrar la última letra", Modifier.weight(3.2f), 44.dp, Paleta.Tonal, borrar)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                TeclaTexto("Espacio", Modifier.weight(6f), 44.dp, Paleta.Elevada, espacio)
                TeclaTexto("Vaciar", Modifier.weight(3f), 44.dp, Paleta.Tonal, vaciar)
            }
        }
        if (recientes.isNotEmpty()) {
            Text("Búsquedas recientes", Modifier.padding(top = 22.dp, bottom = 8.dp), fontSize = 15.sp, color = Paleta.TextoSec, fontWeight = FontWeight.Bold)
            recientes.take(5).forEach { q ->
                PulsableTele(null, Modifier.fillMaxWidth().padding(vertical = 2.dp), reposo = Color.Transparent, escala = 1.02f, alPulsar = { alElegir(q) }) { tinta, _ ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Iconos.Historial, null, Modifier.size(18.dp), tint = tinta)
                        Spacer(Modifier.width(12.dp))
                        Text(q, fontSize = 15.sp, color = tinta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** El micrófono y lo escrito. Al escuchar, el micrófono late con la voz y se lee lo que se va entendiendo. */
@Composable
private fun Escrito(consulta: String, dictado: Dictado?, alMicro: Modifier) = Column {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (dictado != null) {
            val halo by animateFloatAsState(if (dictado.escuchando) 1.15f + 0.45f * dictado.nivel else 1f, label = "halo-dictado")
            Box(contentAlignment = Alignment.Center) {
                if (dictado.escuchando) Box(Modifier.size(56.dp).graphicsLayer { scaleX = halo; scaleY = halo }.clip(CircleShape).background(Paleta.Primario.copy(alpha = 0.35f)))
                val forma: Shape = if (esEscena || esCristal) CircleShape else RoundedCornerShape(18.dp)
                PulsableTele(if (dictado.escuchando) "Dejar de escuchar" else "Buscar hablando", alMicro.size(56.dp), forma, alPulsar = dictado::pulsar) { tinta, foco ->
                    Icon(Iconos.Microfono, null, Modifier.size(26.dp), tint = if (foco) tinta else Paleta.Primario)
                }
            }
            Spacer(Modifier.width(18.dp))
        }
        val vacio = when {
            dictado?.escuchando == true -> "Te escucho…"
            dictado != null -> "Pulsa y habla, o escribe"
            else -> "Artistas, canciones…"
        }
        Text(
            consulta.ifEmpty { vacio }, Modifier.weight(1f, fill = false),
            fontSize = if (consulta.isEmpty()) 24.sp else 30.sp, fontWeight = if (esEscena) FontWeight.ExtraBold else FontWeight.Bold, fontFamily = Manrope, maxLines = 1,
            overflow = if (consulta.isEmpty()) TextOverflow.Ellipsis else TextOverflow.StartEllipsis,
            color = if (consulta.isEmpty()) Paleta.TextoSec else Paleta.Texto, letterSpacing = (-0.6).sp,
        )
        if (dictado?.escuchando != true) Cursor()
    }
    dictado?.aviso?.let { Text(it, Modifier.padding(top = 8.dp), fontSize = 14.sp, color = Paleta.Error) }
}

/** El cursor que parpadea detrás de lo escrito. */
@Composable
private fun Cursor() {
    var visible by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { while (true) { delay(530); visible = !visible } }
    Box(Modifier.padding(start = 3.dp).width(3.dp).height(30.dp).graphicsLayer { alpha = if (visible) 1f else 0f }.background(Paleta.Primario))
}

@Composable
private fun FilaTeclas(letras: String, alPulsar: (Char) -> Unit, primera: Modifier, alto: Dp, tamano: TextUnit, hueco: Dp, reposo: Color = ColoresTele.reposo) =
    Row(horizontalArrangement = Arrangement.spacedBy(hueco), modifier = Modifier.padding(bottom = hueco)) {
        letras.forEachIndexed { i, l -> Tecla(l.toString(), Modifier.weight(1f).then(if (i == 0) primera else Modifier), alto, tamano, reposo) { alPulsar(l) } }
    }

@Composable
private fun Tecla(texto: String, modifier: Modifier, alto: Dp, tamano: TextUnit, reposo: Color = ColoresTele.reposo, alPulsar: () -> Unit) =
    PulsableTele(null, modifier.height(alto), formaTecla(), reposo = reposo, escala = if (esCristal) 1.3f else 1.1f, alPulsar = alPulsar) { tinta, _ ->
        // Mayúsculas en rejilla, minúsculas en la línea de Cristal, como en cada uno de sus modelos.
        Text(if (esCristal) texto else texto.uppercase(), fontSize = tamano, fontWeight = if (esCristal) FontWeight.Medium else FontWeight.Bold, color = tinta)
    }

@Composable
private fun TeclaTexto(texto: String, modifier: Modifier, alto: Dp, reposo: Color = ColoresTele.reposo, alPulsar: () -> Unit) =
    PulsableTele(null, modifier.height(alto), formaTecla(), reposo = reposo, escala = 1.05f, alPulsar = alPulsar) { tinta, _ -> Text(texto, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = tinta) }

@Composable
private fun TeclaIcono(icono: ImageVector, descripcion: String, modifier: Modifier, alto: Dp, reposo: Color = ColoresTele.reposo, alPulsar: () -> Unit) =
    PulsableTele(descripcion, modifier.height(alto), formaTecla(), reposo = reposo, alPulsar = alPulsar) { tinta, _ -> Icon(icono, null, Modifier.size(20.dp), tint = tinta) }

private fun formaTecla(): Shape = RoundedCornerShape(if (esEscena) 6.dp else if (esCristal) 9.dp else 14.dp)
