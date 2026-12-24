@file:Suppress("unused")

package androidx.activity.compose

import androidx.activity.BackEventCompat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

/** «Atrás» en el PC: Esc, Alt+← y el botón del ratón. El último que se puso y está activo es quien lo recibe, como en Android. */
object Atras {
    private class Puesto(val activo: () -> Boolean, val hacer: () -> Unit)
    private val pila = ArrayList<Puesto>()
    /** false si no había a dónde volver. */
    fun pulsar(): Boolean = pila.lastOrNull { it.activo() }?.hacer?.invoke() != null
    internal fun poner(activo: () -> Boolean, hacer: () -> Unit): () -> Unit { val p = Puesto(activo, hacer); pila += p; return { pila -= p } }
}

@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    val si by rememberUpdatedState(enabled)
    val f by rememberUpdatedState(onBack)
    DisposableEffect(Unit) { val quitar = Atras.poner({ si }) { f() }; onDispose { quitar() } }
}

@Composable
fun PredictiveBackHandler(enabled: Boolean = true, onBack: suspend (Flow<BackEventCompat>) -> Unit) {
    val si by rememberUpdatedState(enabled)
    val f by rememberUpdatedState(onBack)
    val ambito = rememberCoroutineScope()
    DisposableEffect(Unit) { val quitar = Atras.poner({ si }) { ambito.launch { f(emptyFlow()) } }; onDispose { quitar() } }
}
