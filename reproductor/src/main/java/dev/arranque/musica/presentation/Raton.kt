package dev.arranque.musica.presentation

import androidx.compose.foundation.ScrollState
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

/** [LazyRow] que en el PC se puede arrastrar con el ratón. */
@Composable
fun FilaDeslizante(
    modifier: Modifier = Modifier, state: LazyListState = rememberLazyListState(), contentPadding: PaddingValues = PaddingValues(0.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start, verticalAlignment: Alignment.Vertical = Alignment.Top,
    flingBehavior: FlingBehavior = ScrollableDefaults.flingBehavior(), content: LazyListScope.() -> Unit,
) = LazyRow(modifier.arrastrarConRaton(state), state, contentPadding, horizontalArrangement = horizontalArrangement, verticalAlignment = verticalAlignment, flingBehavior = flingBehavior, content = content)

/** `horizontalScroll` que en el PC se puede arrastrar con el ratón. */
@Composable
fun Modifier.deslizableEnFila(estado: ScrollState = rememberScrollState()): Modifier = arrastrarConRaton(estado).horizontalScroll(estado)
