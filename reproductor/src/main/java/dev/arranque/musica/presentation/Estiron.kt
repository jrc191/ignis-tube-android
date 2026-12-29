package dev.arranque.musica.presentation

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import kotlin.math.abs

/**
 * Se estira como una goma hacia donde se arrastra: crece sobre todo por ese lado y un poco de alto. `cuanto` va de -1
 * (izquierda) a 1 (derecha); al volver a 0 con un muelle, rebota. Crece en proporción al `margen` que tiene a cada lado, así
 * que nunca toca el borde de la pantalla.
 */
internal fun Modifier.estirar(margen: Dp, cuanto: () -> Float): Modifier = graphicsLayer {
    val f = cuanto()
    if (size.width <= 0f || size.height <= 0f) return@graphicsLayer
    val m = margen.toPx()
    // De lo que crece, 0,55 márgenes por el lado del dedo y 0,2 por el otro.
    scaleX = 1f + 0.75f * m * abs(f) / size.width
    scaleY = 1f + 0.12f * m * abs(f) / size.height
    translationX = 0.175f * m * f
}

/** Una luz suave que sigue al dedo por dentro del vidrio mientras se arrastra. `x`: dónde está el dedo. */
internal fun Modifier.luzDelDedo(fuerza: () -> Float, x: () -> Float): Modifier = drawWithContent {
    val a = fuerza().coerceIn(0f, 1f)
    if (a > 0f) drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.18f * a), Color.Transparent), Offset(x(), size.height / 2), size.width * 0.45f))
    drawContent()
}

/** Lo que cede la goma al arrastrar `dx`, de -1 a 1: al principio sigue al dedo y cada vez cuesta más. `suelto`: con cuánto cede la mitad. */
internal fun goma(dx: Float, suelto: Float): Float = dx / (abs(dx) + suelto)
