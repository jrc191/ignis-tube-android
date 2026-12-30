package dev.arranque.musica.escena

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.presentation.PortadaLlena

/** Lo que ocupa el fundido de cada borde, respecto al lado del vídeo. */
private const val FUNDIDO = 0.09f

/**
 * Funde con lo de detrás los bordes que no llegan al del `sitio`: los de los lados o, en un vídeo más alargado que la
 * pantalla, los de arriba y abajo. La curva es suave en los dos extremos, para que no se note dónde empieza.
 */
internal fun Modifier.fundirBordes(sitio: () -> IntSize): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val s = sitio()
    val pasos = 8
    val curva = (0..pasos).map { i -> (i / pasos.toFloat()).let { it * FUNDIDO to Color.Black.copy(alpha = it * it * (3 - 2 * it)) } }
    val tonos = (curva + curva.reversed().map { (x, c) -> 1f - x to c }).toTypedArray()
    if (s.width - size.width > 2f) drawRect(Brush.horizontalGradient(*tonos), blendMode = BlendMode.DstIn)
    if (s.height - size.height > 2f) drawRect(Brush.verticalGradient(*tonos), blendMode = BlendMode.DstIn)
}

/** Lo que hay detrás del vídeo entero: la portada desenfocada y oscurecida. */
@Composable
internal fun DetrasDelVideo(c: Cancion) {
    // Antes de Android 12 no hay desenfoque: negro, que una portada nítida a los lados distrae.
    if (Build.VERSION.SDK_INT >= 31) PortadaLlena(c.uri, Modifier.fillMaxSize().blur(48.dp), lado = 160)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (Build.VERSION.SDK_INT >= 31) 0.45f else 1f)))
}
