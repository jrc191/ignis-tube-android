package dev.arranque.musica.tele

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.dp
import dev.arranque.musica.presentation.Paleta
import kotlinx.coroutines.launch

/**
 * Foco de Ignis Tube TV para todo lo que se pulsa. Hay dos caminos y los dos tienen que verse desde el sofá:
 * - lo hecho con `clickable` usa la indicación ([IndicacionFoco]);
 * - los componentes de Material (botones, chips, menús, interruptores) no la usan: dibujan su propio ripple, cuyo foco
 *   es un velo del 10 % que en una tele no se distingue. Se sube a un velo claro del color de acento.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FocoTele(contenido: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalIndication provides IndicacionFoco,
        LocalBringIntoViewSpec provides PivoteTele,
        LocalRippleConfiguration provides RippleConfiguration(
            color = Paleta.Primario,
            rippleAlpha = RippleAlpha(draggedAlpha = 0.24f, focusedAlpha = 0.38f, hoveredAlpha = 0.12f, pressedAlpha = 0.30f),
        ),
        content = contenido,
    )
}

/**
 * Al mover el foco por una lista o una fila, lo enfocado se queda hacia el centro (al 40 %) y la lista se desplaza por
 * debajo, como en las apps de la tele. Por defecto la lista solo se movía lo justo y lo enfocado iba pegado al borde,
 * medio tapado por el degradado o la barra, y costaba saber dónde se estaba.
 */
@OptIn(ExperimentalFoundationApi::class)
private object PivoteTele : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        // Lo que no cabe entero se alinea por su principio.
        if (size >= containerSize) return offset
        return offset - (containerSize - size) * 0.4f
    }
}

/**
 * Indicación de la tele: en la tele no hay dedo y el foco del mando es lo único que dice dónde se está, así que lo
 * enfocado se tiñe del color de acento y lleva un borde grueso con las esquinas redondeadas (casi todo lo que se pulsa
 * en la app tiene esquinas: un rectángulo recto quedaba cortado por el recorte y apenas se veía).
 */
object IndicacionFoco : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = Nodo(interactionSource)
    override fun hashCode(): Int = -0x7e1e
    override fun equals(other: Any?): Boolean = other === this

    private class Nodo(private val fuente: InteractionSource) : Modifier.Node(), DrawModifierNode {
        private var foco = false
        private var pulsado = false

        override fun onAttach() {
            coroutineScope.launch {
                fuente.interactions.collect { i ->
                    when (i) {
                        is FocusInteraction.Focus -> foco = true
                        is FocusInteraction.Unfocus -> foco = false
                        is PressInteraction.Press -> pulsado = true
                        is PressInteraction.Release, is PressInteraction.Cancel -> pulsado = false
                    }
                    invalidateDraw()
                }
            }
        }

        override fun ContentDrawScope.draw() {
            drawContent()
            if (!foco && !pulsado) return
            val radio = CornerRadius(minOf(14.dp.toPx(), size.minDimension / 2))
            drawRoundRect(Paleta.Primario.copy(alpha = if (pulsado) 0.34f else 0.24f), cornerRadius = radio)
            if (foco) {
                val grosor = 3.dp.toPx()
                drawRoundRect(
                    Paleta.Primario, topLeft = Offset(grosor / 2, grosor / 2), size = Size(size.width - grosor, size.height - grosor),
                    cornerRadius = radio, style = Stroke(grosor),
                )
            }
        }
    }
}
