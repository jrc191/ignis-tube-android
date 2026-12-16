package dev.arranque.musica.tele

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.dp
import dev.arranque.musica.presentation.Paleta
import kotlinx.coroutines.launch

/**
 * Indicación de Ignis Tube TV: en la tele no hay dedo y el foco del mando es lo único que dice dónde se está, así que
 * lo enfocado se aclara y lleva un borde del color de acento (el ripple del móvil apenas se ve en una tele).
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
            if (pulsado) drawRect(Paleta.Primario.copy(alpha = 0.22f))
            if (foco) {
                drawRect(Paleta.Texto.copy(alpha = 0.10f))
                drawRect(Paleta.Primario, style = Stroke(3.dp.toPx()))
            }
        }
    }
}
