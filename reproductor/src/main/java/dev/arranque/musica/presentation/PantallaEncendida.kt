package dev.arranque.musica.presentation

import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import java.util.WeakHashMap

/** Cuántos sitios de cada ventana piden que no se apague la pantalla. */
private val peticiones = WeakHashMap<View, Int>()

/**
 * Mientras esté puesto, la pantalla no se apaga. Se puede poner en varios sitios a la vez: solo deja de pedirse cuando se va el
 * último (al cambiar de canción, la vista nueva entra antes de que salga la vieja).
 */
@Composable
fun PantallaEncendida() {
    val vista = LocalView.current
    DisposableEffect(vista) {
        peticiones[vista] = (peticiones[vista] ?: 0) + 1
        vista.keepScreenOn = true
        onDispose {
            val quedan = (peticiones[vista] ?: 1) - 1
            peticiones[vista] = quedan
            if (quedan <= 0) vista.keepScreenOn = false
        }
    }
}
