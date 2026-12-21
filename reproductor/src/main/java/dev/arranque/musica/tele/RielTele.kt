package dev.arranque.musica.tele

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Manrope
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.Portada
import dev.arranque.musica.presentation.vidrio

/** Ancho de la barra plegada (solo iconos) y desplegada (con los nombres). */
private val ANCHO_PLEGADA = 56.dp
private val ANCHO_ABIERTA = 228.dp
/** Hueco que ocupa en la fila: la barra plegada y su margen. Desplegada, pasa por encima del contenido sin moverlo. */
private val HUECO = ANCHO_PLEGADA + 14.dp

/**
 * Barra lateral de Ignis Tube TV, al estilo de las apps de música de la tele: de cristal, fina y solo con iconos; cuando
 * el foco entra en ella se despliega con los nombres **por encima** del contenido (desplazarlo a cada entrada y salida
 * obligaba a recolocar toda la pantalla y se notaba a tirones). Abajo, lo que suena (abre el reproductor) y el modo: con
 * el móvil emparejado o solo en la tele. Al entrar, el foco va a la pestaña en la que se está, no a la primera.
 */
@Composable
fun RielTele(
    iconos: List<ImageVector>,
    titulos: List<String>,
    seleccionada: Int?,
    sonando: Cancion?,
    alElegir: (Int) -> Unit,
    alAbrirReproductor: () -> Unit,
    /** Pestañas que no salen (en la tele, «Canciones»: lo mismo que Biblioteca). Se conservan los índices. */
    ocultas: Set<Int> = emptySet(),
) {
    var abierta by remember { mutableStateOf(false) }
    val emparejado by Tele.emparejado.collectAsState()
    val estado by Tele.estado.collectAsState()
    val ancho by animateDpAsState(if (abierta) ANCHO_ABIERTA else ANCHO_PLEGADA, tween(140), label = "ancho-riel-tele")
    val pestanas = remember(iconos.size) { List(iconos.size) { FocusRequester() } }
    Box(Modifier.width(HUECO).fillMaxHeight().zIndex(1f)) {
        Column(
            Modifier.wrapContentWidth(Alignment.Start, unbounded = true).fillMaxHeight().padding(start = 8.dp, top = 10.dp, bottom = 10.dp)
                .onFocusChanged { abierta = it.hasFocus }
                // Entrar desde el contenido lleva a la pestaña actual.
                .focusProperties { onEnter = { (seleccionada?.let { pestanas.getOrNull(it) })?.requestFocus() } }
                .focusGroup()
                .width(ancho).vidrio(RoundedCornerShape(24.dp)).padding(vertical = 14.dp, horizontal = 6.dp),
        ) {
            Row(Modifier.height(40.dp).padding(start = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Iconos.Llama, null, Modifier.size(26.dp), tint = Paleta.Primario)
                if (abierta) {
                    Spacer(Modifier.width(12.dp))
                    Text("Ignis Tube", fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, maxLines = 1)
                }
            }
            Spacer(Modifier.height(14.dp))
            iconos.forEachIndexed { i, ic ->
                if (i !in ocultas) ElementoRiel(ic, titulos[i], i == seleccionada, abierta, Modifier.focusRequester(pestanas[i])) { alElegir(i) }
            }
            Spacer(Modifier.weight(1f))
            // Lo que suena: pulsarlo abre el reproductor (con la letra y la cola).
            if (sonando != null) Sonando(sonando, abierta, alAbrirReproductor)
            // El modo: con la biblioteca del móvil o solo YouTube Music en la tele.
            if (abierta) {
                Spacer(Modifier.height(8.dp))
                val e = emparejado
                Text(
                    when {
                        e == null -> "Solo en la tele"
                        estado is EstadoMovil.Conectado -> "Con ${e.nombre}"
                        else -> "${e.nombre} · sin conexión"
                    },
                    Modifier.padding(start = 10.dp), fontSize = 12.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Una pestaña: con el foco se rellena del color de acento y lleva un borde, para verla desde el sofá. */
@Composable
private fun ElementoRiel(icono: ImageVector, titulo: String, activa: Boolean, abierta: Boolean, extra: Modifier, alPulsar: () -> Unit) {
    var foco by remember { mutableStateOf(false) }
    val forma = RoundedCornerShape(14.dp)
    val fondo = when {
        foco -> Paleta.Primario.copy(alpha = 0.28f)
        activa -> Paleta.Texto.copy(alpha = 0.10f)
        else -> Color.Transparent
    }
    val tinte = if (foco || activa) Paleta.Primario else Paleta.Texto
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp).height(44.dp).then(extra)
            .onFocusChanged { foco = it.isFocused }
            .clip(forma).background(fondo).then(if (foco) Modifier.border(2.dp, Paleta.Primario, forma) else Modifier)
            .clickable(interactionSource = null, indication = null, onClick = alPulsar)
            .padding(start = 11.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icono, titulo, Modifier.size(22.dp), tint = tinte)
        if (abierta) {
            Spacer(Modifier.width(14.dp))
            Text(titulo, fontSize = 16.sp, color = tinte, fontWeight = if (activa || foco) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
        }
    }
}

@Composable
private fun Sonando(c: Cancion, abierta: Boolean, alPulsar: () -> Unit) {
    var foco by remember { mutableStateOf(false) }
    val forma = RoundedCornerShape(14.dp)
    val lado: Dp = 36.dp
    Row(
        Modifier.fillMaxWidth().onFocusChanged { foco = it.isFocused }.clip(forma)
            .background(if (foco) Paleta.Primario.copy(alpha = 0.28f) else Color.Transparent)
            .then(if (foco) Modifier.border(2.dp, Paleta.Primario, forma) else Modifier)
            .clickable(interactionSource = null, indication = null, onClick = alPulsar).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Start,
    ) {
        Portada(c.uri, lado, lado = 160, esquina = 8.dp)
        if (abierta) {
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("SIGUE ESCUCHANDO", fontSize = 10.sp, color = Paleta.TextoSec, fontWeight = FontWeight.Bold)
                Text(c.titulo, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(c.artista, fontSize = 12.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
