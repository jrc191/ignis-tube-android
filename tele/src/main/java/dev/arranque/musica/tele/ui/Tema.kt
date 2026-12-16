package dev.arranque.musica.tele.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Colores de la tele: fondo casi negro (se ve bien en cualquier tele) y el rojo de Ignis Tube como acento. */
object ColoresTele {
    val Fondo = Color(0xFF0E1014)
    val Superficie = Color(0xFF1A1D24)
    val Elevada = Color(0xFF2A303B)
    val Primario = Color(0xFFFF4D4D)
    val SobrePrimario = Color.White
    val Texto = Color(0xFFF2F4F7)
    val TextoSec = Color(0xFFAEB4BF)
    val Foco = Color.White
}

@Composable
fun TemaTele(contenido: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = ColoresTele.Primario, onPrimary = ColoresTele.SobrePrimario,
            background = ColoresTele.Fondo, onBackground = ColoresTele.Texto,
            surface = ColoresTele.Superficie, onSurface = ColoresTele.Texto,
            surfaceVariant = ColoresTele.Elevada, onSurfaceVariant = ColoresTele.TextoSec,
        ),
        content = contenido,
    )
}

/**
 * Lo que se puede elegir con el mando: crece un poco, se ilumina y lleva un borde blanco cuando tiene el foco (en la
 * tele no hay dedo: el foco es lo único que dice dónde se está).
 */
fun Modifier.enfocable(forma: Shape = RoundedCornerShape(12.dp), fondo: Color = Color.Transparent, alPulsar: () -> Unit): Modifier = composed {
    var foco by remember { mutableStateOf(false) }
    val escala by animateFloatAsState(if (foco) 1.04f else 1f, label = "escala-foco")
    val color by animateColorAsState(if (foco) ColoresTele.Elevada else fondo, label = "fondo-foco")
    this
        .graphicsLayer { scaleX = escala; scaleY = escala }
        .onFocusChanged { foco = it.isFocused }
        .border(if (foco) 3.dp else 0.dp, if (foco) ColoresTele.Foco else Color.Transparent, forma)
        .clip(forma)
        .background(color)
        .clickable(onClick = alPulsar)
}

/** Botón de texto (con icono opcional) para el mando. */
@Composable
fun BotonTele(texto: String, icono: ImageVector? = null, principal: Boolean = false, modifier: Modifier = Modifier, alPulsar: () -> Unit) {
    Row(
        modifier.enfocable(RoundedCornerShape(50), if (principal) ColoresTele.Primario else ColoresTele.Superficie, alPulsar)
            .padding(horizontal = 22.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (icono != null) {
            Icon(icono, null, Modifier.size(22.dp), tint = ColoresTele.Texto)
            Spacer(Modifier.width(8.dp))
        }
        Text(texto, color = ColoresTele.Texto, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Botón redondo con solo icono (controles del reproductor). */
@Composable
fun BotonIcono(icono: ImageVector, descripcion: String, activo: Boolean = false, grande: Boolean = false, alPulsar: () -> Unit) {
    val lado = if (grande) 76.dp else 56.dp
    Box(
        Modifier.size(lado).enfocable(CircleShape, if (grande) ColoresTele.Primario else ColoresTele.Superficie, alPulsar),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icono, descripcion, Modifier.size(if (grande) 40.dp else 28.dp), tint = if (activo) ColoresTele.Primario else ColoresTele.Texto)
    }
}

/** Iconos de Material que no trae material-icons-core. */
object IconosTele {
    private fun icono(nombre: String, ruta: String): ImageVector = ImageVector.Builder(nombre, 24.dp, 24.dp, 24f, 24f).apply {
        addPath(PathParser().parsePathString(ruta).toNodes(), fill = SolidColor(Color.Black))
    }.build()

    val Reproducir = icono("play", "M8 5v14l11-7z")
    val Pausa = icono("pause", "M6 19h4V5H6v14zm8-14v14h4V5h-4z")
    val Siguiente = icono("next", "M6 18l8.5-6L6 6v12zM16 6v12h2V6h-2z")
    val Anterior = icono("prev", "M6 6h2v12H6zm3.5 6l8.5 6V6z")
    val Aleatorio = icono(
        "shuffle",
        "M10.59 9.17L5.41 4 4 5.41l5.17 5.17 1.42-1.41zM14.5 4l2.04 2.04L4 18.59 5.41 20 17.96 7.46 20 9.5V4h-5.5zm.33 9.41l-1.41 1.41 3.13 3.13L14.5 20H20v-5.5l-2.04 2.04-3.13-3.13z",
    )
    val Repetir = icono("repeat", "M7 7h10v3l4-4-4-4v3H5v6h2V7zm10 10H7v-3l-4 4 4 4v-3h12v-6h-2v4z")
    val RepetirUna = icono("repeat-one", "M7 7h10v3l4-4-4-4v3H5v6h2V7zm10 10H7v-3l-4 4 4 4v-3h12v-6h-2v4zm-4-2V9h-1l-2 1v1h1.5v4H13z")
    val Nota = icono("note", "M12 3v10.55c-.59-.34-1.27-.55-2-.55-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4V7h4V3h-6z")
    val Biblioteca = icono(
        "library",
        "M20 2H8c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm-2 5h-3v5.5c0 1.38-1.12 2.5-2.5 2.5S10 13.88 10 12.5s1.12-2.5 2.5-2.5c.57 0 1.08.19 1.5.51V5h4v2zM4 6H2v14c0 1.1.9 2 2 2h14v-2H4V6z",
    )
    val Explorar = icono(
        "explore",
        "M12 10.9c-.61 0-1.1.49-1.1 1.1s.49 1.1 1.1 1.1c.61 0 1.1-.49 1.1-1.1s-.49-1.1-1.1-1.1zM12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm2.19 12.19L6 18l3.81-8.19L18 6l-3.81 8.19z",
    )
    val Ecualizador = icono("graphic-eq", "M7 18h2V6H7v12zm4 4h2V2h-2v20zm-8-8h2v-4H3v4zm12 4h2V6h-2v12zm4-8v4h2v-4h-2z")
}
