package dev.arranque.musica.tele

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import dev.arranque.musica.presentation.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.esCristal
import dev.arranque.musica.presentation.esEscena

/**
 * Cómo se ve lo enfocado en la tele. Es lo único que dice dónde se está, así que en cada estilo es siempre igual, en todas
 * las pantallas:
 * - Escena: blanco liso con lo de dentro en negro.
 * - Cristal: vidrio claro que se levanta (crece y da sombra), como en Apple TV.
 * - Material: el color de acento, con las esquinas del estilo.
 */
internal object ColoresTele {
    fun fondo(foco: Boolean, elegida: Boolean, reposo: Color): Color = when {
        foco -> if (esEscena) Color.White else if (esCristal) Paleta.Texto.copy(alpha = 0.94f) else Paleta.Primario
        elegida -> if (esEscena) Color.White else if (esCristal) Paleta.Texto.copy(alpha = 0.24f) else Paleta.ContenedorPrimario
        else -> reposo
    }

    fun tinta(foco: Boolean, elegida: Boolean): Color = when {
        foco -> if (esEscena) Color.Black else if (esCristal) Paleta.Lienzo else Paleta.SobrePrimario
        elegida -> if (esEscena) Color.Black else if (esCristal) Paleta.Texto else Paleta.Secundario
        else -> Paleta.Texto
    }

    /** El fondo de lo que se pulsa cuando no tiene el foco. */
    val reposo: Color get() = if (esEscena) Paleta.Tonal else if (esCristal) Paleta.Texto.copy(alpha = 0.10f) else Paleta.Superficie
}

/** Algo que se pulsa con el mando, con el foco de su estilo. `contenido` recibe el color de lo de dentro. */
@Composable
internal fun PulsableTele(
    descripcion: String?,
    modifier: Modifier = Modifier,
    forma: Shape = RoundedCornerShape(if (esEscena) 6.dp else if (esCristal) 14.dp else 16.dp),
    elegida: Boolean = false,
    reposo: Color = ColoresTele.reposo,
    escala: Float = if (esCristal) 1.1f else 1.06f,
    alMantener: (() -> Unit)? = null,
    alPulsar: () -> Unit,
    contenido: @Composable BoxScope.(tinta: Color, foco: Boolean) -> Unit,
) {
    var foco by remember { mutableStateOf(false) }
    val s by animateFloatAsState(if (foco) escala else 1f, spring(dampingRatio = 0.7f, stiffness = 700f), label = "pulsable-tele")
    Box(
        modifier.graphicsLayer {
            scaleX = s; scaleY = s
            if (esCristal && foco) { shadowElevation = 16.dp.toPx(); shape = forma }
        }
            .onFocusChanged { foco = it.isFocused }
            // En Escena lo elegido ya es blanco: el foco se distingue por un aro separado.
            .then(if (elegida && foco && !esCristal) Modifier.border(2.dp, if (esEscena) Color.White else Paleta.Texto, forma).padding(4.dp) else Modifier)
            .clip(forma).background(ColoresTele.fondo(foco, elegida, reposo))
            .then(if (descripcion != null) Modifier.semantics { contentDescription = descripcion } else Modifier)
            .combinedClickable(interactionSource = null, indication = null, role = Role.Button, onLongClick = alMantener, onClick = alPulsar),
        contentAlignment = Alignment.Center,
    ) { contenido(ColoresTele.tinta(foco, elegida), foco) }
}

/** Un botón redondo con un icono. `activo` (aleatorio, letra, favorita…) lo tiñe del acento, con un punto debajo. */
@Composable
internal fun BotonTele(
    icono: ImageVector, descripcion: String, activo: Boolean, modifier: Modifier = Modifier, lado: Dp = 48.dp, reposo: Color = Color.Transparent,
    forma: Shape = CircleShape, alPulsar: () -> Unit,
) = PulsableTele(descripcion, modifier.size(lado), forma, reposo = reposo, escala = 1.12f, alPulsar = alPulsar) { tinta, foco ->
    Icon(icono, null, Modifier.size(lado * 0.52f), tint = if (activo && !foco) Paleta.Primario else tinta)
    if (activo) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(4.dp).clip(CircleShape).background(if (foco) tinta else Paleta.Primario))
}

/** Una píldora con texto (filtros, atajos, sugerencias). */
@Composable
internal fun PildoraTele(texto: String, elegida: Boolean = false, extra: Modifier = Modifier, icono: ImageVector? = null, reposo: Color = ColoresTele.reposo, alPulsar: () -> Unit) =
    PulsableTele(null, extra, RoundedCornerShape(if (esEscena || esCristal) 50.dp else 14.dp), elegida, reposo, alPulsar = alPulsar) { tinta, _ ->
        Row(Modifier.padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icono != null) { Icon(icono, null, Modifier.size(18.dp), tint = tinta); Spacer(Modifier.width(8.dp)) }
            Text(texto, fontSize = 15.sp, fontWeight = if (esEscena) FontWeight.Bold else FontWeight.SemiBold, color = tinta, maxLines = 1)
        }
    }

/** El título grande de una pantalla de la tele. */
@Composable
internal fun TituloTele(texto: String, modifier: Modifier = Modifier) = Text(
    texto, modifier, fontSize = if (esEscena) 40.sp else 36.sp, fontWeight = if (esEscena) FontWeight.ExtraBold else if (esCristal) FontWeight.Bold else FontWeight.SemiBold,
    fontFamily = dev.arranque.musica.presentation.Manrope, letterSpacing = (-0.8).sp, maxLines = 1,
)
