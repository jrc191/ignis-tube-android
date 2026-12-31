package dev.arranque.musica.escena

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import dev.arranque.musica.presentation.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.presentation.Paleta

/**
 * Barra de pestañas del estilo Escena en el móvil: sin fondo propio, un degradado que oscurece lo que pasa por debajo
 * hasta el negro. Sin marca ni píldora: la pestaña elegida va en blanco y las demás en gris. Al pulsar, el icono se
 * encoge un poco y vuelve.
 */
@Composable
fun BarraPestanasEscena(iconos: List<ImageVector>, titulos: List<String>, seleccionada: Int?, alElegir: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(0f to Color.Transparent, 0.35f to Paleta.Lienzo.copy(alpha = 0.86f), 1f to Paleta.Lienzo))
            .navigationBarsPadding().padding(top = 14.dp).height(58.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        iconos.forEachIndexed { i, ic -> PestanaEscena(ic, titulos[i], i == seleccionada, Modifier.weight(1f).fillMaxHeight()) { alElegir(i) } }
    }
}

/** La misma barra en horizontal: a un lado, sin fondo ni marca, con la pestaña elegida en blanco. */
@Composable
fun RielEscena(iconos: List<ImageVector>, titulos: List<String>, seleccionada: Int?, alElegir: (Int) -> Unit) {
    Column(
        Modifier.fillMaxHeight().background(Paleta.Lienzo).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical)).width(84.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) { iconos.forEachIndexed { i, ic -> PestanaEscena(ic, titulos[i], i == seleccionada, Modifier.fillMaxWidth().height(62.dp).padding(top = 6.dp)) { alElegir(i) } } }
}

@Composable
private fun PestanaEscena(icono: ImageVector, titulo: String, activa: Boolean, modifier: Modifier, alPulsar: () -> Unit) {
    val fuente = remember { MutableInteractionSource() }
    val pulsada by fuente.collectIsPressedAsState()
    val escala by animateFloatAsState(if (pulsada) 0.86f else 1f, label = "pestana-escena")
    val color = if (activa) Paleta.Texto else Paleta.TextoSec
    Column(
        modifier.clickable(fuente, indication = null, role = Role.Tab, onClickLabel = titulo, onClick = alPulsar),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icono, null, Modifier.size(26.dp).graphicsLayer { scaleX = escala; scaleY = escala }, tint = color)
        Spacer(Modifier.height(4.dp))
        Text(titulo, fontSize = 11.sp, color = color, fontWeight = if (activa) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
    }
}
