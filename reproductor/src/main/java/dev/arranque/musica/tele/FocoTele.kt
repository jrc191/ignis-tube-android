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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.dp
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.esCristal
import dev.arranque.musica.presentation.esEscena
import kotlinx.coroutines.launch

/**
 * Foco de Ignis Tube TV para todo lo que se pulsa. Hay dos caminos y los dos tienen que verse desde el sofá:
 * - lo hecho con `clickable` usa la indicación ([IndicacionFoco]);
 * - los componentes de Material (botones, chips, menús, interruptores) no la usan: dibujan su propio ripple, cuyo foco
 *   es un velo del 10 % que en una tele no se distingue. Se sube a un velo blanco bien visible (uno del color de acento
 *   no se veía sobre los botones que ya son de ese color, como los del reproductor).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FocoTele(contenido: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalIndication provides IndicacionFoco,
        LocalBringIntoViewSpec provides PivoteTele,
        LocalRippleConfiguration provides RippleConfiguration(
            color = Color.White,
            rippleAlpha = RippleAlpha(draggedAlpha = 0.20f, focusedAlpha = 0.32f, hoveredAlpha = 0.10f, pressedAlpha = 0.26f),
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
 * Indicación de la tele: en la tele no hay dedo y el foco del mando es lo único que dice dónde se está. Lo enfocado lleva
 * un aro grueso del color de acento con las esquinas redondeadas, sin tapar lo que hay dentro:
 * - en las tarjetas (portadas, discos, artistas), el contenido encoge un poco y deja un hueco hasta el aro, como en las
 *   apps de la tele (antes el aro y un velo se pintaban encima: tapaban el borde del texto y apagaban la portada);
 * - en filas y botones, que son bajos para encoger, el aro va al borde y el tinte va por detrás del contenido.
 * Aparece y se va con un fundido corto.
 */
object IndicacionFoco : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = Nodo(interactionSource)
    override fun hashCode(): Int = -0x7e1e
    override fun equals(other: Any?): Boolean = other === this

    /** A partir de este lado, lo enfocado se trata como tarjeta y encoge dentro del aro. */
    private val LADO_TARJETA = 100.dp
    private val GROSOR = 3.dp
    private val HUECO = 7.dp

    private class Nodo(private val fuente: InteractionSource) : Modifier.Node(), DrawModifierNode {
        private var pulsado = false
        private val foco = androidx.compose.animation.core.Animatable(0f)

        override fun onAttach() {
            coroutineScope.launch {
                fuente.interactions.collect { i ->
                    when (i) {
                        is FocusInteraction.Focus -> animar(1f)
                        is FocusInteraction.Unfocus -> animar(0f)
                        is PressInteraction.Press -> { pulsado = true; invalidateDraw() }
                        is PressInteraction.Release, is PressInteraction.Cancel -> { pulsado = false; invalidateDraw() }
                    }
                }
            }
        }

        private fun animar(hasta: Float) {
            coroutineScope.launch {
                foco.animateTo(hasta, androidx.compose.animation.core.tween(if (hasta > 0f) 110 else 80)) { invalidateDraw() }
            }
        }

        override fun ContentDrawScope.draw() {
            val f = foco.value
            // El color del foco, el del estilo: blanco en Escena y Cristal (allí sin el aro grueso), el acento en Material.
            val acento = if (esEscena || esCristal) Paleta.Texto else Paleta.Primario
            if (f <= 0f && !pulsado) { drawContent(); return }
            // Los botones cuadrados pequeños suelen ser redondos (iconos, reproducir): su aro es un círculo.
            val redondo = kotlin.math.abs(size.width - size.height) < 2f && size.width <= 72.dp.toPx()
            val radio = CornerRadius(if (redondo) size.minDimension / 2 else minOf(14.dp.toPx(), size.minDimension / 2))
            val grosor = if (esCristal) 2.dp.toPx() else GROSOR.toPx()
            val tarjeta = size.minDimension >= LADO_TARJETA.toPx()
            if (tarjeta) {
                // El contenido encoge hacia su centro lo justo para dejar el hueco y el aro alrededor.
                val hueco = HUECO.toPx()
                val s = 1f - (1f - minOf((size.width - 2 * hueco) / size.width, (size.height - 2 * hueco) / size.height)) * f
                scale(s, s) { this@draw.drawContent() }
            } else {
                drawRoundRect(acento.copy(alpha = (if (esCristal) 0.22f else 0.18f) * f), cornerRadius = radio)
                drawContent()
            }
            if (pulsado) drawRoundRect(acento.copy(alpha = 0.30f), cornerRadius = radio)
            if (f > 0f) {
                drawRoundRect(
                    acento.copy(alpha = if (esCristal) 0.8f * f else f), topLeft = Offset(grosor / 2, grosor / 2), size = Size(size.width - grosor, size.height - grosor),
                    cornerRadius = radio, style = Stroke(grosor),
                )
                // Una línea blanca fina por dentro: así el aro se ve también sobre lo que ya es del color de acento.
                val fina = 1.5.dp.toPx()
                if (!esEscena && !esCristal) drawRoundRect(
                    Color.White.copy(alpha = 0.9f * f), topLeft = Offset(grosor + fina / 2, grosor + fina / 2),
                    size = Size(size.width - 2 * grosor - fina, size.height - 2 * grosor - fina),
                    cornerRadius = CornerRadius((radio.x - grosor).coerceAtLeast(0f)), style = Stroke(fina),
                )
            }
        }
    }
}
