package dev.arranque.musica.compartir

import android.graphics.RectF
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.arranque.musica.domain.Encuadre
import dev.arranque.musica.presentation.BotonSobreImagen
import dev.arranque.musica.presentation.Iconos
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * La tarjeta de compartir a pantalla completa, para verla de cerca antes de mandarla: se amplía pellizcando, se arrastra y con
 * dos toques va a la parte que interesa (`interes`, en puntos de la tarjeta) y vuelve. En horizontal, donde entera se ve
 * pequeña, empieza ya en ella. No cambia lo que se comparte.
 */
@Composable
internal fun TarjetaAmpliada(interes: RectF, alCerrar: () -> Unit, tarjeta: @Composable () -> Unit) {
    Dialog(alCerrar, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            val densidad = LocalDensity.current
            val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
            val entero = remember(w, h) { Encuadre.entero(w, h, TarjetaCancion.ANCHO.toFloat() / TarjetaCancion.ALTO) }
            val cerca = remember(entero, interes) {
                entero.enfocar(interes.left / TarjetaCancion.ANCHO, interes.top / TarjetaCancion.ALTO, interes.right / TarjetaCancion.ANCHO, interes.bottom / TarjetaCancion.ALTO)
            }
            var e by remember(entero) { mutableStateOf(if (w > h) cerca else entero) }
            val ambito = rememberCoroutineScope()
            var viaje by remember { mutableStateOf<Job?>(null) }
            fun ir(a: Encuadre) {
                viaje?.cancel()
                val de = e
                viaje = ambito.launch {
                    Animatable(0f).animateTo(1f, tween(260)) { e = a.copy(escala = lerp(de.escala, a.escala, value), x = lerp(de.x, a.x, value), y = lerp(de.y, a.y, value)) }
                }
            }
            Box(
                Modifier.fillMaxSize()
                    .pointerInput(entero) {
                        detectTransformGestures { centro, mover, zoom, _ ->
                            viaje?.cancel()
                            e = e.mover(zoom, mover.x, mover.y, centro.x - size.width / 2f, centro.y - size.height / 2f)
                        }
                    }
                    .pointerInput(entero, cerca) { detectTapGestures(onDoubleTap = { ir(if (e.escala > 1.02f) entero else cerca) }) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    with(densidad) { Modifier.size(entero.ancho.toDp(), entero.alto.toDp()) }
                        .graphicsLayer { scaleX = e.escala; scaleY = e.escala; translationX = e.x; translationY = e.y },
                    contentAlignment = Alignment.Center,
                ) { tarjeta() }
            }
            BotonSobreImagen(Iconos.Reducir, "Cerrar la vista ampliada", Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(12.dp), alCerrar)
        }
    }
}
