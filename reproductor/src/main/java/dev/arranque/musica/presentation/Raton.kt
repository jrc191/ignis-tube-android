package dev.arranque.musica.presentation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.arranque.musica.tele.Tele
import kotlinx.coroutines.launch

/**
 * En el PC, arrastrar con el ratón mueve lo que en el móvil se mueve con el dedo: Compose solo lo hace con pantallas táctiles, y sin
 * una rueda horizontal no se llegaba al final de las filas. `alSoltar`: qué hacer al acabar en vez de frenar poco a poco.
 */
@Composable
fun Modifier.arrastrarConRaton(estado: ScrollableState, alSoltar: (suspend () -> Unit)? = null): Modifier {
    if (!Tele.enPc) return this
    val ambito = rememberCoroutineScope()
    return pointerInput(estado) {
        awaitEachGesture {
            val abajo = awaitFirstDown(requireUnconsumed = false)
            if (abajo.type != PointerType.Mouse) return@awaitEachGesture
            val c = awaitHorizontalTouchSlopOrCancellation(abajo.id) { p, sobra -> p.consume(); estado.dispatchRawDelta(-sobra) } ?: return@awaitEachGesture
            var ultimo = 0f
            horizontalDrag(c.id) { p -> val dx = p.positionChange().x; ultimo = 0.6f * dx + 0.4f * ultimo; p.consume(); estado.dispatchRawDelta(-dx) }
            ambito.launch {
                if (alSoltar != null) alSoltar()
                // Un poco de inercia, como con el dedo.
                else { var v = -ultimo; estado.scrollBy(0f); while (kotlin.math.abs(v) > 0.5f) { androidx.compose.runtime.withFrameNanos { }; if (estado.dispatchRawDelta(v) == 0f) break; v *= 0.92f } }
            }
        }
    }
}

/** En el PC, mover el ratón un poco devuelve los controles escondidos, como en cualquier vídeo. En el móvil no hace nada. */
@Composable
fun Modifier.alMoverRaton(hacer: () -> Unit): Modifier {
    if (!Tele.enPc) return this
    val f by rememberUpdatedState(hacer)
    return pointerInput(Unit) {
        var camino = 0f
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                // Tras pulsar (que los esconde) hay que moverlo de verdad.
                if (e.type != PointerEventType.Move) { camino = 0f; continue }
                camino += e.changes.first().positionChange().getDistance()
                if (camino > 40f) { camino = 0f; f() }
            }
        }
    }
}

/** [LazyRow] que en el PC se puede arrastrar con el ratón y, al pasar por encima, enseña flechas para avanzar (en las filas de tarjetas). */
@Composable
fun FilaDeslizante(
    modifier: Modifier = Modifier, state: LazyListState = rememberLazyListState(), contentPadding: PaddingValues = PaddingValues(0.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start, verticalAlignment: Alignment.Vertical = Alignment.Top,
    flingBehavior: FlingBehavior = ScrollableDefaults.flingBehavior(), content: LazyListScope.() -> Unit,
) {
    if (!Tele.enPc) {
        LazyRow(modifier, state, contentPadding, horizontalArrangement = horizontalArrangement, verticalAlignment = verticalAlignment, flingBehavior = flingBehavior, content = content)
        return
    }
    val encima = remember { MutableInteractionSource() }
    val dentro by encima.collectIsHoveredAsState()
    var alta by remember { mutableStateOf(false) }
    val minimo = with(LocalDensity.current) { 100.dp.roundToPx() }
    val ambito = rememberCoroutineScope()
    Box(modifier.hoverable(encima).onSizeChanged { alta = it.height >= minimo }) {
        LazyRow(Modifier.arrastrarConRaton(state), state, contentPadding, horizontalArrangement = horizontalArrangement, verticalAlignment = verticalAlignment, flingBehavior = flingBehavior, content = content)
        @Composable fun flecha(adelante: Boolean, sitio: Alignment) = AnimatedVisibility(
            dentro && alta && (if (adelante) state.canScrollForward else state.canScrollBackward), Modifier.align(sitio).padding(horizontal = 6.dp), enter = fadeIn(tween(120)), exit = fadeOut(tween(120)),
        ) {
            Box(
                Modifier.size(42.dp).shadow(if (esPrisma) 0.dp else 8.dp, CircleShape).clip(CircleShape).background(Paleta.Elevada).clickable(role = Role.Button, onClickLabel = if (adelante) "Ver más" else "Volver") {
                    ambito.launch { state.animateScrollBy((if (adelante) 1 else -1) * state.layoutInfo.viewportSize.width * 0.8f, tween(ms(380))) }
                },
                contentAlignment = Alignment.Center,
            ) { Icon(Iconos.Chevron, if (adelante) "Ver más" else "Volver", Modifier.size(26.dp).rotate(if (adelante) 0f else 180f), tint = Paleta.Texto) }
        }
        flecha(false, Alignment.CenterStart)
        flecha(true, Alignment.CenterEnd)
    }
}

/** `horizontalScroll` que en el PC se puede arrastrar con el ratón. */
@Composable
fun Modifier.deslizableEnFila(estado: ScrollState = rememberScrollState()): Modifier = arrastrarConRaton(estado).horizontalScroll(estado)

/**
 * Para una fila que se desliza dentro de una pantalla con márgenes: ocupa también los márgenes, así que lo que no cabe se va por el
 * borde de la pantalla en vez de cortarse antes. La fila deja luego el margen por dentro, con su `contentPadding`.
 */
internal fun Modifier.aSangre(margen: Dp = 16.dp): Modifier = layout { m, c ->
    val e = margen.roundToPx()
    val p = m.measure(c.copy(minWidth = c.maxWidth + 2 * e, maxWidth = c.maxWidth + 2 * e))
    layout(p.width - 2 * e, p.height) { p.place(-e, 0) }
}
