package dev.arranque.musica.presentation

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier

@OptIn(ExperimentalSharedTransitionApi::class)
internal val LocalTransicionCompartida = compositionLocalOf<SharedTransitionScope?> { null }
internal val LocalVisibilidadAnimada = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** La misma pieza en dos pantallas seguidas viaja de una posición a la otra. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.compartido(clave: String): Modifier {
    val s = LocalTransicionCompartida.current ?: return this
    val v = LocalVisibilidadAnimada.current ?: return this
    return with(s) { this@compartido.sharedElement(rememberSharedContentState(clave), v) }
}
