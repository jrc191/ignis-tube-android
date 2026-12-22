package dev.arranque.musica.presentation

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Algo que se quita deslizándolo hacia abajo: sigue al dedo y, al soltar, se va o vuelve a su sitio. Si dentro hay una
 * lista, primero se desplaza ella y, cuando ya está arriba del todo, baja el conjunto.
 */
@Stable
class DeslizarQuitar internal constructor(
    private val ambito: CoroutineScope, private val haptica: HapticFeedback, private val distancia: Float, private val rapidez: Float,
    inicial: Float, private val alQuitar: () -> Unit,
) : NestedScrollConnection {
    /** Lo bajado, en píxeles. */
    var y by mutableFloatStateOf(inicial); private set
    internal var alto = inicial.coerceAtLeast(1f)
    private val umbral = Umbral()
    private var animacion: Job? = null
    private var quitando = false

    internal fun mover(d: Float): Float {
        if (quitando) return 0f
        animacion?.cancel()
        val antes = y
        y = (y + d).coerceAtLeast(0f)
        umbral.actualizar(haptica, y > distancia)
        return y - antes
    }

    internal fun soltar(velocidad: Float) {
        if (quitando) return
        umbral.reiniciar()
        // Un gesto rápido hacia abajo basta aunque sea corto; uno hacia arriba se arrepiente aunque ya hubiera bajado mucho.
        if (velocidad > rapidez || (y > distancia && velocidad > -rapidez)) quitar(velocidad) else colocar(velocidad)
    }

    /** A su sitio: al abrirse, o al soltar sin llegar. */
    fun colocar(velocidad: Float = 0f) = mover(0f, velocidad, resorte(0.9f, Spring.StiffnessMediumLow)) {}

    fun quitar(velocidad: Float = 0f) {
        if (quitando) return
        quitando = true
        mover(alto, velocidad, if (Ajustes.animaciones) tween(ms(220), easing = FastOutSlowInEasing) else androidx.compose.animation.core.snap(), alQuitar)
    }

    private fun mover(hasta: Float, velocidad: Float, spec: androidx.compose.animation.core.AnimationSpec<Float>, alAcabar: () -> Unit) {
        animacion?.cancel()
        animacion = ambito.launch {
            animate(y, hasta, velocidad, spec) { v, _ -> y = v.coerceAtLeast(0f) }
            alAcabar()
        }
    }

    // Solo cuenta el dedo: que la letra avance sola con la canción no mueve nada.
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        if (source == NestedScrollSource.UserInput && y > 0f && available.y < 0f) Offset(0f, mover(available.y)) else Offset.Zero

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (source == NestedScrollSource.UserInput && available.y > 0f) Offset(0f, mover(available.y)) else Offset.Zero

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (y <= 0f) return Velocity.Zero
        soltar(available.y)
        return available
    }
}

/** `inicial`: cuánto está bajado al aparecer (0 = ya en su sitio). */
@Composable
fun rememberDeslizarQuitar(inicial: Float = 0f, alQuitar: () -> Unit): DeslizarQuitar {
    val ambito = rememberCoroutineScope()
    val haptica = LocalHapticFeedback.current
    val densidad = LocalDensity.current
    val quitar by rememberUpdatedState(alQuitar)
    return remember { with(densidad) { DeslizarQuitar(ambito, haptica, 100.dp.toPx(), 700.dp.toPx(), inicial) { quitar() } } }
}

/** Los gestos de [DeslizarQuitar]: en cualquier parte, también sobre las listas de dentro. Moverlo es cosa de quien lo usa. */
@Composable
fun Modifier.gestosQuitar(d: DeslizarQuitar): Modifier = onSizeChanged { d.alto = it.height.toFloat().coerceAtLeast(1f) }
    .nestedScroll(d)
    .draggable(rememberDraggableState { d.mover(it) }, Orientation.Vertical, onDragStopped = { d.soltar(it) })

/** Se quita deslizando hacia abajo y se desvanece por el camino. */
@Composable
fun Modifier.quitarDeslizando(alQuitar: () -> Unit): Modifier {
    val d = rememberDeslizarQuitar(alQuitar = alQuitar)
    return gestosQuitar(d).graphicsLayer {
        translationY = d.y
        alpha = 1f - (d.y / d.alto).coerceIn(0f, 1f)
    }
}
