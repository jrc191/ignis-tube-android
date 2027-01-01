package dev.arranque.musica.presentation

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import dev.arranque.musica.presentation.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Cómo se alinea la letra (Ajustes → Letra). `horizontal`: a qué lado va su bloque si no se ha movido a mano. */
enum class AlineacionLetra(val etiqueta: String, private val texto: TextAlign?, val horizontal: Float) {
    ESTILO("La del estilo", null, 0f),
    IZQUIERDA("Izquierda", TextAlign.Start, 0f),
    CENTRO("Centrada", TextAlign.Center, 0.5f),
    DERECHA("Derecha", TextAlign.End, 1f),
    JUSTIFICADA("Justificada", TextAlign.Justify, 0f);

    fun texto(delEstilo: TextAlign): TextAlign = texto ?: delEstilo
}

/** Se recuerda un sitio para el móvil en vertical y otro en horizontal, y aparte los de los versos y los de la letra entera. */
@Composable
internal fun claveSitio(que: String): String = que + if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) "_h" else "_v"

/**
 * Mantener pulsado y arrastrar para mover; con el ratón basta con arrastrar, que nadie espera a que «agarre». Mira los toques antes que lo de dentro: hasta que no se cumple el tiempo no toca
 * nada (se puede pulsar un verso o desplazar la letra), y a partir de ahí lo de dentro ya no los recibe.
 */
@Composable
internal fun Modifier.moverPulsando(alEmpezar: () -> Unit, alMover: (Offset) -> Unit, alSoltar: () -> Unit): Modifier {
    val haptica = LocalHapticFeedback.current
    val empezar by rememberUpdatedState(alEmpezar)
    val mover by rememberUpdatedState(alMover)
    val soltar by rememberUpdatedState(alSoltar)
    return pointerInput(Unit) {
        awaitEachGesture {
            val abajo = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val conRaton = abajo.type == PointerType.Mouse
            // Lo que se ha movido el ratón antes de darlo por arrastrado, para que la letra no se quede atrás.
            var yaMovido = Offset.Zero
            val pulsado = if (conRaton) {
                if (currentEvent.buttons.isSecondaryPressed) return@awaitEachGesture
                var recorrido = Offset.Zero
                var agarrado = false
                while (true) {
                    val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == abajo.id } ?: break
                    if (!c.pressed) break
                    recorrido += c.positionChange()
                    if (recorrido.getDistance() > 6.dp.toPx()) { c.consume(); yaMovido = recorrido; agarrado = true; break }
                }
                agarrado
            } else try {
                withTimeout(viewConfiguration.longPressTimeoutMillis) {
                    var recorrido = Offset.Zero
                    while (true) {
                        val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == abajo.id } ?: break
                        recorrido += c.positionChange()
                        if (!c.pressed || recorrido.getDistance() > viewConfiguration.touchSlop) break
                    }
                    false
                }
            } catch (_: PointerEventTimeoutCancellationException) {
                true
            }
            if (!pulsado) return@awaitEachGesture
            haptica.vibrar(HapticFeedbackType.LongPress)
            empezar()
            if (yaMovido != Offset.Zero) mover(yaMovido)
            try {
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val c = ev.changes.firstOrNull { it.id == abajo.id } ?: break
                    val d = c.positionChange()
                    ev.changes.forEach { it.consume() }
                    if (!c.pressed) break
                    mover(d)
                }
            } finally {
                soltar()
            }
        }
    }
}

/** El bloque agarrado se ve sobre un fondo tenue. */
internal fun Modifier.agarrada(si: Boolean): Modifier = if (si) clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.14f)) else this

/** Los bordes de una lista se desvanecen en vez de cortar los versos por la mitad. */
internal fun Modifier.fundirBordes(arriba: Dp, abajo: Dp): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val a = (arriba.toPx() / size.height).coerceIn(0f, 0.3f)
    val b = (abajo.toPx() / size.height).coerceIn(0f, 0.4f)
    drawRect(Brush.verticalGradient(0f to Color.Transparent, a to Color.Black, 1f - b to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
}

/** Las primeras veces, cómo se mueve la letra. Deja de salir en cuanto se mueve una vez. */
@Composable
internal fun PistaMover(modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(Ajustes.tocaPistaMover) }
    LaunchedEffect(Unit) { if (visible) { delay(6000); visible = false; Ajustes.pistaMoverVista() } }
    AnimatedVisibility(visible && Ajustes.tocaPistaMover, modifier, enter = fadeIn(), exit = fadeOut()) {
        Text(
            if (dev.arranque.musica.tele.Tele.enPc) "Arrastra la letra para moverla" else "Mantén pulsada la letra y arrástrala para moverla",
            Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 12.dp, vertical = 5.dp), fontSize = 12.sp, color = Color.White,
        )
    }
}

/**
 * [VersoEnVivo] en la zona libre del reproductor, donde se haya dejado: se mantiene pulsado y se arrastra. El sitio se
 * guarda como parte de lo que hay libre (0 = arriba o a la izquierda, 1 = abajo o a la derecha), así que vale para
 * cualquier tamaño y nunca se sale.
 */
@Composable
internal fun VersoMovible(rep: ReproductorViewModel, modifier: Modifier = Modifier, compacto: Boolean = false, anchoMaximo: Dp = Dp.Unspecified, alAbrir: () -> Unit) {
    if (!hayVersoEnVivo(rep)) return
    val clave = claveSitio("verso")
    val porDefecto = Offset(Ajustes.letraAlineacion.horizontal, 1f)
    var arrastrando by remember(clave) { mutableStateOf<Offset?>(null) }
    var libre by remember { mutableStateOf(IntSize.Zero) }
    Column(
        modifier.fillMaxSize().layout { m, c ->
            val ancho = if (anchoMaximo == Dp.Unspecified) c.maxWidth else minOf(c.maxWidth, anchoMaximo.roundToPx())
            val p = m.measure(c.copy(minWidth = 0, minHeight = 0, maxWidth = ancho))
            libre = IntSize((c.maxWidth - p.width).coerceAtLeast(0), (c.maxHeight - p.height).coerceAtLeast(0))
            layout(c.maxWidth, c.maxHeight) {
                val s = arrastrando ?: Ajustes.sitios[clave] ?: porDefecto
                p.place((s.x * libre.width).toInt(), (s.y * libre.height).toInt())
            }
        }.moverPulsando(
            alEmpezar = { arrastrando = Ajustes.sitios[clave] ?: porDefecto },
            alMover = { d ->
                val s = arrastrando ?: porDefecto
                arrastrando = Offset(
                    if (libre.width > 0) (s.x + d.x / libre.width).coerceIn(0f, 1f) else s.x,
                    if (libre.height > 0) (s.y + d.y / libre.height).coerceIn(0f, 1f) else s.y,
                )
            },
            alSoltar = { arrastrando?.let { Ajustes.fijarSitio(clave, it) }; arrastrando = null },
        ).agarrada(arrastrando != null),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PistaMover(Modifier.padding(bottom = 6.dp))
        VersoEnVivo(rep, compacto = compacto, alAbrir = alAbrir)
    }
}
