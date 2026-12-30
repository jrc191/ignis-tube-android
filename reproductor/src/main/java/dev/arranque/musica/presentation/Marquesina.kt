package dev.arranque.musica.presentation

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Un título que se desliza si no cabe, desvaneciéndose en los dos extremos en vez de cortarse en seco contra lo que tiene al
 * lado. A la izquierda la franja del desvanecido (`borde`) va por fuera de su sitio: quieto, empieza donde siempre y se lee
 * entero. A la derecha apenas sobresale (`fuera`), porque ahí suele haber un botón que la taparía.
 */
@OptIn(ExperimentalFoundationApi::class)
internal fun Modifier.marquesina(borde: Dp = 14.dp, fuera: Dp = 4.dp): Modifier = layout { texto, l ->
    val b = borde.roundToPx()
    val mas = b + fuera.roundToPx()
    val p = texto.measure(
        l.copy(minWidth = if (l.minWidth > 0) l.minWidth + mas else 0, maxWidth = if (l.hasBoundedWidth) l.maxWidth + mas else l.maxWidth),
    )
    layout((p.width - mas).coerceAtLeast(0), p.height) { p.place(-b, 0) }
}
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val f = (borde.toPx() / size.width).coerceIn(0f, 0.5f)
        // Curva suave en los dos extremos: no se nota dónde empieza a desvanecerse.
        val curva = (0..6).map { i -> (i / 6f).let { it * f to Color.Black.copy(alpha = it * it * (3 - 2 * it)) } }
        drawRect(Brush.horizontalGradient(*(curva + curva.reversed().map { (x, c) -> 1f - x to c }).toTypedArray()), blendMode = BlendMode.DstIn)
    }
    .basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1500, repeatDelayMillis = 1500)
    // Dentro de lo que se desliza: en reposo, las franjas caen en este hueco y no sobre las letras.
    .padding(horizontal = borde)
