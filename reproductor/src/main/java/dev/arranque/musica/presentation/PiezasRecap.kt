package dev.arranque.musica.presentation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.arranque.musica.domain.nombreMes
import kotlinx.coroutines.delay
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlin.math.sin

// ---------- Curvas y cifras ----------

/** Cifras de ancho fijo: los números no «bailan» mientras cuentan. */
internal val Tnum = TextStyle(fontFeatureSettings = "tnum")

internal fun lerpColor(a: Color, b: Color, t: Float): Color = androidx.compose.ui.graphics.lerp(a, b, t.coerceIn(0f, 1f))

internal val EaseOutExpo: Easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
internal val EaseOutCubic: Easing = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)
internal val EaseOutQuint: Easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
/** La pantalla nueva empieza a entrar cuando la anterior ya ha salido (transición en dos tiempos). */
internal const val RETRASO_ENTRADA = 110

// ---------- Texto ----------

/** Aparece desde abajo, con un retraso según su orden. Con `visible = false` espera (para coreografías por fases). */
@Composable
internal fun Aparece(orden: Int, modifier: Modifier = Modifier, visible: Boolean = true, paso: Int = 110, desplazamiento: Dp = 24.dp, contenido: @Composable () -> Unit) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        delay(ms(RETRASO_ENTRADA + paso * orden).toLong())
        a.animateTo(1f, tween(ms(460), easing = EaseOutCubic))
    }
    Box(modifier.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * desplazamiento.toPx() }) { contenido() }
}

internal fun fechaLarga(d: LocalDate) = "${d.dayOfMonth} de ${nombreMes(d.monthValue)}"
internal fun fechaCorta(d: LocalDate) = "${d.dayOfMonth} ${nombreMes(d.monthValue).take(3)}"
internal fun porcentaje(parte: Long, total: Long) = if (total <= 0) 0 else (parte * 100.0 / total).roundToInt()

/** Mini ecualizador de 3 barras (suena el fragmento de esta canción). */
@Composable
internal fun MiniEcualizador(modifier: Modifier = Modifier, color: Color) {
    val t = rememberInfiniteTransition(label = "ecualizador")
    val f by t.bucle(0f, (2 * Math.PI).toFloat(), 900, "eq", LinearEasing)
    Canvas(modifier.size(14.dp).semantics { contentDescription = "Sonando" }) {
        val w = size.width / 5f
        for (i in 0 until 3) {
            val alto = size.height * (0.35f + 0.65f * ((sin(f + i * 2.1f) + 1f) / 2f))
            drawRect(color, Offset(w * (i * 2), size.height - alto), androidx.compose.ui.geometry.Size(w, alto))
        }
    }
}
