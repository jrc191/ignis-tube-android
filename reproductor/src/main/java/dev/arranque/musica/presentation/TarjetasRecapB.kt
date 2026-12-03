package dev.arranque.musica.presentation

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.Personalidad
import dev.arranque.musica.domain.Recap
import dev.arranque.musica.domain.conMiles
import dev.arranque.musica.domain.formatearDuracionLarga
import dev.arranque.musica.domain.inicialDiaSemana
import dev.arranque.musica.domain.nombreDiaSemana
import dev.arranque.musica.domain.nombreMes
import dev.arranque.musica.domain.nombreMesCorto
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin

// =====================================================================
// 8. Edad musical
// =====================================================================

@Composable
internal fun TarjetaEpoca(r: Recap) {
    val haptica = LocalHapticFeedback.current
    val anio = r.anioMusical
    // Odómetro: pasa por varias décadas (p. ej. 1974 → 1998 → 2022) y frena clavándose en el año.
    val rueda = remember { Animatable((anio - 45).toFloat()) }
    LaunchedEffect(Unit) {
        delay(ms(RETRASO_ENTRADA + 150).toLong())
        if (!Ajustes.animaciones) rueda.snapTo(anio.toFloat()) else rueda.animateTo(anio.toFloat(), keyframes {
            durationMillis = ms(2300)
            (anio - 21).toFloat() at ms(700)
            (anio + 3).toFloat() at ms(1500) using EaseOutQuint
        })
        haptica.vibrar(HapticFeedbackType.Confirm)
    }
    val decadas = r.decadas.toMap()
    val totalDec = r.decadas.sumOf { it.second }.coerceAtLeast(1)
    val actual = LocalDate.now().year / 10 * 10
    val primera = minOf(r.decadas.minOfOrNull { it.first } ?: 1970, 1970).coerceAtLeast(1950)
    val ejes = (primera..actual step 10).toList()
    val crecer = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(ms(RETRASO_ENTRADA + 300).toLong()); crecer.animateTo(1f, tween(ms(1600), easing = EaseOutCubic)) }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Aparece(0) { Antetitulo("Tu edad musical") }
        Spacer(Modifier.height(8.dp))
        Aparece(1) { Titular("Tu música suena a", 28.sp) }
        Spacer(Modifier.height(8.dp))
        // Dial: marcas de regla arriba y abajo del año.
        Column(Modifier.semantics(mergeDescendants = true) { contentDescription = "Año $anio" }) {
            Regla()
            Odometro(rueda.value, Modifier.padding(vertical = 4.dp))
            Regla()
        }
        Spacer(Modifier.height(10.dp))
        val antiguedad = LocalDate.now().year - anio
        Aparece(3) {
            Secundario(
                when {
                    antiguedad <= 2 -> "Vas a la última: casi todo lo que escuchas es reciente."
                    antiguedad <= 10 -> "Ni muy nuevo ni muy viejo: estás en tu salsa."
                    else -> "Tienes alma clásica: tu música tiene de media $antiguedad años."
                },
            )
        }
        Spacer(Modifier.height(22.dp))
        // Línea temporal en orden cronológico con una aguja en el año medio.
        Box(Modifier.fillMaxWidth().height(130.dp).semantics(mergeDescendants = true) {
            contentDescription = "Reparto por décadas: " + r.decadas.sortedBy { it.first }.joinToString { "${etiquetaDecada(it.first)} ${porcentaje(it.second, totalDec)} %" }
        }) {
            Canvas(Modifier.fillMaxSize()) {
                val n = ejes.size
                val ancho = size.width / n
                val base = size.height - 22.dp.toPx()
                ejes.forEachIndexed { k, d ->
                    val v = (decadas[d] ?: 0L).toFloat() / totalDec
                    val alto = (base - 8.dp.toPx()) * v * crecer.value
                    drawRoundRect(
                        if (v > 0) Acento.copy(alpha = 0.35f + 0.65f * v) else Color.White.copy(alpha = 0.12f),
                        Offset(k * ancho + ancho * 0.2f, base - alto.coerceAtLeast(2.dp.toPx())),
                        Size(ancho * 0.6f, alto.coerceAtLeast(2.dp.toPx())), CornerRadius(4.dp.toPx()),
                    )
                }
                drawLine(Color.White.copy(alpha = 0.35f), Offset(0f, base), Offset(size.width, base), 1.dp.toPx())
                // Aguja: posición del año dentro del eje (centro de cada década = año medio de esa década).
                val x = (((rueda.value - primera) / 10f).coerceIn(0f, n - 0.001f)) * ancho
                drawLine(Color.White, Offset(x, 0f), Offset(x, base), 2.dp.toPx(), StrokeCap.Round)
                drawCircle(Color.White, 5.dp.toPx(), Offset(x, 4.dp.toPx()))
            }
            Row(Modifier.fillMaxWidth().align(Alignment.BottomCenter)) {
                ejes.forEach { Text(etiquetaDecada(it), Modifier.weight(1f), color = TextoSecRecap, fontSize = 11.sp, textAlign = TextAlign.Center) }
            }
        }
        r.cancionMasAntigua?.let { c ->
            Spacer(Modifier.height(14.dp))
            Aparece(5) { Secundario("Tu tema más antiguo del año: «${c.titulo}» (${c.anio}).", tam = 14.sp) }
        }
    }
}

private fun etiquetaDecada(d: Int) = "${(d % 100).toString().padStart(2, '0')}s"

@Composable
private fun Regla() {
    Canvas(Modifier.fillMaxWidth().height(10.dp)) {
        val n = 40
        for (i in 0..n) {
            val x = size.width * i / n
            val largo = if (i % 5 == 0) size.height else size.height * 0.45f
            drawLine(Color.White.copy(alpha = if (i % 5 == 0) 0.45f else 0.22f), Offset(x, 0f), Offset(x, largo), 1.dp.toPx())
        }
    }
}

/** Cuatro ruedas de dígitos; cada una gira cuando la de su derecha pasa del 9 al 0 (como un cuentakilómetros). */
@Composable
private fun Odometro(valor: Float, modifier: Modifier = Modifier) {
    Row(modifier.clearAndSetSemantics { }) {
        for (k in 3 downTo 0) {
            val escala = 10.0.pow(k).toFloat()
            val c = valor / escala
            val digito = floor(c).toInt().mod(10)
            val f = c - floor(c)
            // La unidad gira continua; las demás solo en el último 10 % de su vuelta.
            val giro = if (k == 0) f else ((f * 10f) - 9f).coerceIn(0f, 1f)
            Box(Modifier.height(96.dp).clipToBounds()) {
                DigitoRueda(digito, Modifier.graphicsLayer { translationY = -giro * size.height })
                DigitoRueda((digito + 1) % 10, Modifier.graphicsLayer { translationY = (1f - giro) * size.height })
            }
        }
    }
}

@Composable
private fun DigitoRueda(d: Int, modifier: Modifier) =
    Text("$d", modifier, color = Acento, fontSize = 88.sp, lineHeight = 96.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope, style = Tnum)

// =====================================================================
// 9. Momentos
// =====================================================================

private enum class Franja(val texto: String) { MANANA("por la mañana"), MEDIODIA("a mediodía"), TARDE("por la tarde"), NOCHE("por la noche"), MADRUGADA("de madrugada") }

private fun franjaDe(h: Int) = when (h) { in 6..11 -> Franja.MANANA; in 12..15 -> Franja.MEDIODIA; in 16..20 -> Franja.TARDE; in 21..23 -> Franja.NOCHE; else -> Franja.MADRUGADA }

@Composable
internal fun TarjetaMomentos(r: Recap) {
    val h = r.horaPico
    val d = r.diaSemanaPico
    val franja = franjaDe(h)
    val ola = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(ms(RETRASO_ENTRADA + 350).toLong()); ola.animateTo(1f, tween(ms(1100), easing = LinearEasing)) }
    val t = rememberInfiniteTransition(label = "momentos")
    val pulso by t.bucle(0f, 1f, 1800, "pulso", LinearEasing, reposo = 1f)
    val estrellas by t.bucle(0f, (2 * PI).toFloat(), 5000, "estrellas", LinearEasing)
    var consulta by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val pausar = LocalPausaRecap.current

    Column(Modifier.fillMaxSize()) {
        // Ambientación según la franja ganadora.
        Canvas(Modifier.fillMaxWidth().weight(1f).clearAndSetSemantics { }) { motivo(franja, estrellas) }
        Aparece(0) { Antetitulo("Tus momentos") }
        Spacer(Modifier.height(8.dp))
        Aparece(1) { Titular("Lo tuyo es escuchar ${franja.texto}", 32.sp) }
        Spacer(Modifier.height(8.dp))
        Aparece(2) { Secundario("Tu hora punta son las $h:00 y tu día, el ${nombreDiaSemana(d)}.") }
        Spacer(Modifier.height(20.dp))
        val maximo = (r.mapaCalor.maxOrNull() ?: 0L).coerceAtLeast(1L)
        Box {
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.width(20.dp)) {
                    repeat(7) { k ->
                        Box(Modifier.height(16.dp), contentAlignment = Alignment.CenterStart) {
                            Text(
                                inicialDiaSemana(k), color = if (k == d) Acento else TextoSecRecap, fontSize = if (k == d) 12.sp else 10.sp,
                                fontWeight = if (k == d) FontWeight.ExtraBold else FontWeight.Normal, lineHeight = 12.sp,
                            )
                        }
                    }
                }
                // El mapa: se «enciende» en ola de 0 h a 23 h; mantener pulsado muestra el dato de la celda.
                Canvas(
                    Modifier.weight(1f).height(112.dp)
                        .semantics { contentDescription = "Mapa de escucha por día y hora. Pico el ${nombreDiaSemana(d)} a las $h:00." }
                        .pointerInput(r) {
                            awaitEachGesture {
                                val abajo = awaitFirstDown()
                                abajo.consume()
                                pausar(true)
                                fun celda(p: Offset) = (p.y / (size.height / 7f)).toInt().coerceIn(0, 6) to (p.x / (size.width / 24f)).toInt().coerceIn(0, 23)
                                consulta = celda(abajo.position)
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val c = ev.changes.firstOrNull() ?: break
                                    if (!c.pressed) break
                                    c.consume()
                                    consulta = celda(c.position)
                                }
                                consulta = null
                                pausar(false)
                            }
                        },
                ) {
                    val hueco = 2.dp.toPx()
                    val cw = (size.width - hueco * 23) / 24
                    val ch = (size.height - hueco * 6) / 7
                    for (dia in 0 until 7) for (hora in 0 until 24) {
                        val v = r.mapaCalor[dia * 24 + hora]
                        val local = ((ola.value * 24f) - hora).coerceIn(0f, 1f)
                        if (local <= 0f) continue
                        val esc = 0.6f + 0.4f * local
                        val intens = if (v <= 0) 0f else 0.18f + 0.82f * v.toFloat() / maximo
                        val c = if (v <= 0) Color.White.copy(alpha = 0.08f * local) else Acento.copy(alpha = intens * local)
                        val x = hora * (cw + hueco) + cw * (1 - esc) / 2
                        val y = dia * (ch + hueco) + ch * (1 - esc) / 2
                        drawRoundRect(c, Offset(x, y), Size(cw * esc, ch * esc), CornerRadius(2.dp.toPx()))
                    }
                    // Celda récord: borde luminoso y una onda que se expande cuando la ola llega a ella.
                    if (ola.value * 24f >= h + 1) {
                        val cx = h * (cw + hueco) + cw / 2
                        val cy = d * (ch + hueco) + ch / 2
                        drawRoundRect(Color.White, Offset(cx - cw / 2 - 1.5f, cy - ch / 2 - 1.5f), Size(cw + 3f, ch + 3f), CornerRadius(3.dp.toPx()), style = Stroke(1.5.dp.toPx()))
                        drawCircle(Color.White.copy(alpha = 0.5f * (1f - pulso)), cw * (0.8f + 2.6f * pulso), Offset(cx, cy), style = Stroke(1.dp.toPx()))
                    }
                    consulta?.let { (dia, hora) ->
                        drawRoundRect(Color.White, Offset(hora * (cw + hueco), dia * (ch + hueco)), Size(cw, ch), CornerRadius(2.dp.toPx()), style = Stroke(2.dp.toPx()))
                    }
                }
            }
            consulta?.let { (dia, hora) ->
                Text(
                    "${nombreDiaSemana(dia).replaceFirstChar { it.uppercase() }.take(3)} ${hora}:00 · ${formatearDuracionLarga(r.mapaCalor[dia * 24 + hora])}",
                    Modifier.align(Alignment.TopCenter).offset(y = (-30).dp).clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.7f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    color = Color.White, fontSize = 12.sp, style = Tnum,
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("0 h", "6 h", "12 h", "18 h", "24 h").forEach { Text(it, color = TextoSecRecap, fontSize = 10.sp) }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** Luna y estrellas (noche/madrugada), sol naciente (mañana), sol alto (mediodía) u horizonte cálido (tarde). */
private fun DrawScope.motivo(f: Franja, fase: Float) {
    val c = Offset(size.width * 0.72f, size.height * 0.45f)
    val r = size.minDimension * 0.22f
    when (f) {
        Franja.NOCHE, Franja.MADRUGADA -> {
            val luna = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }
            val sombra = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c + Offset(r * 0.45f, -r * 0.25f), r * 0.95f)) }
            drawPath(Path.combine(PathOperation.Difference, luna, sombra), Acento.copy(alpha = 0.9f))
            val semillas = listOf(0.12f to 0.2f, 0.25f to 0.6f, 0.4f to 0.15f, 0.5f to 0.75f, 0.08f to 0.85f, 0.33f to 0.38f, 0.9f to 0.12f, 0.6f to 0.3f)
            semillas.forEachIndexed { i, (x, y) ->
                val a = 0.35f + 0.45f * ((sin(fase + i * 1.7f) + 1f) / 2f)
                drawCircle(Color.White.copy(alpha = a), (1.2f + i % 3).dp.toPx(), Offset(size.width * x, size.height * y))
            }
        }
        Franja.MANANA -> {
            val horizonte = size.height * 0.78f
            drawCircle(Brush.radialGradient(listOf(Acento.copy(alpha = 0.5f), Color.Transparent), Offset(c.x, horizonte), r * 2.4f), r * 2.4f, Offset(c.x, horizonte))
            drawArc(Acento, 180f, 180f, true, Offset(c.x - r, horizonte - r), Size(r * 2, r * 2))
            for (k in 0 until 7) {
                val ang = PI + PI * k / 6
                val p0 = Offset(c.x + (cos(ang) * r * 1.3f).toFloat(), horizonte + (sin(ang) * r * 1.3f).toFloat())
                val p1 = Offset(c.x + (cos(ang) * r * (1.6f + 0.1f * sin(fase))).toFloat(), horizonte + (sin(ang) * r * (1.6f + 0.1f * sin(fase))).toFloat())
                drawLine(Acento.copy(alpha = 0.8f), p0, p1, 2.dp.toPx(), StrokeCap.Round)
            }
            drawLine(Color.White.copy(alpha = 0.4f), Offset(0f, horizonte), Offset(size.width, horizonte), 1.dp.toPx())
        }
        Franja.MEDIODIA -> {
            drawCircle(Brush.radialGradient(listOf(Acento.copy(alpha = 0.55f), Color.Transparent), c, r * 2.6f), r * 2.6f, c)
            drawCircle(Acento, r, c)
        }
        Franja.TARDE -> {
            val horizonte = size.height * 0.7f
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFDBA74).copy(alpha = 0.6f), Color.Transparent), Offset(c.x, horizonte), r * 3f), r * 3f, Offset(c.x, horizonte))
            drawArc(Color(0xFFFDBA74), 180f, 180f, true, Offset(c.x - r, horizonte - r), Size(r * 2, r * 2))
            for (k in 0 until 4) {
                val y = horizonte + (k + 1) * 9.dp.toPx()
                drawLine(Color.White.copy(alpha = 0.35f - k * 0.07f), Offset(size.width * (0.2f + k * 0.05f), y), Offset(size.width * (0.95f - k * 0.05f), y), 1.5.dp.toPx())
            }
        }
    }
}

// =====================================================================
// 10. Días
// =====================================================================

@Composable
internal fun TarjetaDias(r: Recap) {
    val meses = r.porMes
    val pico = meses.maxByOrNull { it.second }
    val mesRecord = r.diaRecord?.first?.let { java.time.YearMonth.from(it) }
    val barras = remember { meses.map { Animatable(0f) } }
    var olaTerminada by remember { mutableStateOf(false) }
    val destello = remember { Animatable(0f) }
    val haptica = LocalHapticFeedback.current
    LaunchedEffect(Unit) {
        delay(ms(RETRASO_ENTRADA + 300).toLong())
        val trabajos = barras.mapIndexed { k, a -> launch { delay(ms(45 * k).toLong()); a.animateTo(1f, tween(ms(520), easing = EaseOutBackSuave)) } }
        trabajos.forEach { it.join() }
        olaTerminada = true
        destello.animateTo(1f, tween(ms(260))); destello.animateTo(0.6f, tween(ms(400)))
    }
    var llama by remember { mutableStateOf(false) }
    val tramo = when { r.rango.dias in 360..366 || r.rango.titulo.endsWith("en música") -> "del año"; r.rango.dias in 28..31 -> "del mes"; else -> "de tus días" }
    val media = if (meses.isEmpty()) 0L else meses.sumOf { it.second } / meses.size
    val maximo = (pico?.second ?: 0L).coerceAtLeast(1L)

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Aparece(0) { Antetitulo("Tus días") }
        Spacer(Modifier.height(8.dp))
        r.diaRecord?.let { (d, ms) ->
            Aparece(1) { Titular("El ${fechaLarga(d)} fue tu día récord", 32.sp) }
            Spacer(Modifier.height(6.dp))
            Aparece(2) { Secundario("${formatearDuracionLarga(ms)} de música en un solo día.") }
        }
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Contador(r.rachaMax.toLong(), 30.sp, retraso = RETRASO_ENTRADA + 300, duracion = 900) { llama = true; haptica.vibrar(HapticFeedbackType.SegmentTick) }
                    Spacer(Modifier.width(4.dp))
                    val enc = remember { Animatable(0f) }
                    LaunchedEffect(llama) { if (llama) enc.animateTo(1f, resorte(0.45f)) }
                    Icon(Iconos.Llama, null, Modifier.size(22.dp).graphicsLayer { scaleX = 0.6f + 0.4f * enc.value; scaleY = 0.6f + 0.4f * enc.value },
                        tint = lerpColor(Color.White.copy(alpha = 0.3f), Color(0xFFFB923C), enc.value))
                }
                Text(if (r.rachaMax == 1) "día de racha" else "días seguidos", color = TextoSecRecap, fontSize = 13.sp)
            }
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Contador(r.diasActivos.toLong(), 30.sp, retraso = RETRASO_ENTRADA + 300, duracion = 900)
                Text("días con música", color = TextoSecRecap, fontSize = 13.sp)
            }
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Contador(porcentaje(r.diasActivos.toLong(), r.rango.dias).toLong(), 30.sp, retraso = RETRASO_ENTRADA + 300, duracion = 900, formato = { "$it %" })
                Text(tramo, color = TextoSecRecap, fontSize = 13.sp)
            }
        }
        if (meses.size >= 2) {
            Spacer(Modifier.height(26.dp))
            Aparece(3) { Text("Tu escucha mes a mes", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
            Spacer(Modifier.height(30.dp))
            Box(Modifier.fillMaxWidth().height(140.dp).semantics(mergeDescendants = true) {
                contentDescription = "Escucha mes a mes. Mes con más escucha: ${pico?.first?.let { nombreMes(it.monthValue) }}."
            }) {
                Row(Modifier.fillMaxSize().padding(bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
                    meses.forEachIndexed { k, (m, v) ->
                        val esPico = m == pico?.first
                        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                            val f = (v.toFloat() / maximo).coerceAtLeast(if (v > 0) 0.03f else 0f) * barras[k].value
                            Box(
                                Modifier.fillMaxWidth().fillMaxHeight(f.coerceIn(0f, 1.05f)).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .background(if (esPico && olaTerminada) lerpColor(Acento, Color.White, destello.value * 0.5f) else Acento.copy(alpha = 0.45f)),
                            )
                            // Punto sobre el mes del día récord.
                            if (m == mesRecord && olaTerminada) {
                                Box(Modifier.align(Alignment.TopCenter).offset(y = (-2).dp).size(6.dp).clip(CircleShape).background(Color.White))
                            }
                        }
                    }
                }
                // Media mensual (línea punteada).
                Canvas(Modifier.fillMaxSize().padding(bottom = 18.dp)) {
                    val y = size.height * (1f - media.toFloat() / maximo)
                    drawLine(Color.White.copy(alpha = 0.18f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                }
                Row(Modifier.fillMaxWidth().align(Alignment.BottomCenter), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    meses.forEach { (m, _) ->
                        Text(nombreMesCorto(m.monthValue).take(1).uppercase(), Modifier.weight(1f), color = if (m == pico?.first) Acento else TextoSecRecap, fontSize = 10.sp, textAlign = TextAlign.Center)
                    }
                }
                // Píldora «Mes top» encima de la barra más alta.
                if (pico != null && olaTerminada) {
                    val k = meses.indexOfFirst { it.first == pico.first }
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val anchoBarra = maxWidth / meses.size
                        Text(
                            "Mes top · ${nombreMesCorto(pico.first.monthValue).replaceFirstChar { it.uppercase() }}",
                            Modifier.offset(x = (anchoBarra * k + anchoBarra / 2 - 44.dp).coerceIn(0.dp, maxWidth - 88.dp), y = (-28).dp)
                                .width(88.dp).clip(CircleShape).background(Acento).padding(vertical = 3.dp),
                            color = Color(0xFF1B1B1F), fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

// =====================================================================
// 11. Descubrimientos
// =====================================================================

@Composable
internal fun TarjetaDescubrimientos(r: Recap) {
    val brillo = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(ms(RETRASO_ENTRADA + 140 * r.descubrimientos.size + 500).toLong()); brillo.animateTo(1f, tween(ms(900), easing = LinearEasing)) }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Aparece(0) { Antetitulo("Descubrimientos") }
        Spacer(Modifier.height(8.dp))
        Aparece(1) { Titular("Artistas que entraron en tu vida", 32.sp) }
        Spacer(Modifier.height(18.dp))
        r.descubrimientos.forEachIndexed { i, (a, ms) ->
            val giro = remember { Animatable(0f) }
            LaunchedEffect(Unit) { delay(ms(RETRASO_ENTRADA + 200 + 140 * i).toLong()); giro.animateTo(1f, resorte(0.7f, Spring.StiffnessMediumLow)) }
            val (dia, puerta) = r.primerEncuentro[a] ?: (null to null)
            val destacado = i == 0
            Box(
                Modifier.padding(vertical = 5.dp).graphicsLayer {
                    rotationX = -12f * (1f - giro.value); translationY = 24.dp.toPx() * (1f - giro.value); alpha = giro.value
                    cameraDistance = 12f * density
                },
            ) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.10f))
                        .border(if (destacado) 1.5.dp else 1.dp, if (destacado) Acento else Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                        .reflejo({ if (destacado) brillo.value else 0f }, 0.25f)
                        .padding(12.dp).semantics(mergeDescendants = true) {},
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AvatarRecap(a, 52.dp, respaldo = puerta?.uri)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(a, Modifier.weight(1f, fill = false), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (destacado) {
                                Spacer(Modifier.width(8.dp))
                                Text("Mayor flechazo", Modifier.clip(CircleShape).background(Acento).padding(horizontal = 8.dp, vertical = 2.dp), color = Color(0xFF1B1B1F), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (dia != null) Text("1.ª escucha · ${fechaCorta(dia)}", color = TextoSecRecap, fontSize = 13.sp)
                        if (puerta != null) Text("Empezaste con «${puerta.titulo}»", color = TextoSecRecap, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(formatearDuracionLarga(ms), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, style = Tnum)
                }
            }
        }
    }
}

// =====================================================================
// 12. Calidad de sonido
// =====================================================================

@Composable
internal fun TarjetaCalidad(r: Recap) {
    val pct = porcentaje(r.msSinPerdida, r.totalMs)
    val barrido = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(ms(RETRASO_ENTRADA + 200).toLong()); barrido.animateTo(pct / 100f, tween(ms(1500), easing = EaseOutCubic)) }
    val t = rememberInfiniteTransition(label = "onda")
    val fase by t.bucle(0f, (2 * PI).toFloat(), 2400, "fase", LinearEasing)
    val alturas = remember { val g = java.util.Random(11); FloatArray(120) { 0.25f + 0.75f * g.nextFloat() } }
    Column(Modifier.fillMaxSize()) {
        // Onda partida: la parte sin pérdida, fina, densa y dorada; la comprimida, gruesa y apagada.
        Canvas(Modifier.fillMaxWidth().weight(1f).clearAndSetSemantics { }) {
            val medio = size.height / 2
            val corte = size.width * pct / 100f
            val linea = size.width * barrido.value
            var x = 0f
            var k = 0
            while (x < size.width) {
                val sinPerdida = x < corte
                val paso = if (sinPerdida) 5.dp.toPx() else 11.dp.toPx()
                val grosor = if (sinPerdida) 1.6.dp.toPx() else 5.dp.toPx()
                val vib = 1f + 0.12f * sin(fase + k * 0.45f)
                val alto = size.height * 0.42f * alturas[k % alturas.size] * vib * (if (sinPerdida) 1f else 0.7f)
                val encendida = x <= linea
                val color = when {
                    sinPerdida && encendida -> Acento
                    sinPerdida -> Acento.copy(alpha = 0.25f)
                    else -> Color.White.copy(alpha = 0.22f)
                }
                drawLine(color, Offset(x, medio - alto), Offset(x, medio + alto), grosor, StrokeCap.Round)
                x += paso; k++
            }
            drawLine(Color.White, Offset(linea, size.height * 0.08f), Offset(linea, size.height * 0.92f), 1.5.dp.toPx())
        }
        Aparece(0) { Antetitulo("Calidad de sonido") }
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "$pct % sin pérdida" }) {
            Text("${(barrido.value * 100).toInt()}", color = Acento, fontSize = 88.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope, style = Tnum)
            Text(" %", color = Acento, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(bottom = 14.dp))
        }
        Aparece(1) { Titular("de tu música sonó sin pérdida", 28.sp) }
        Spacer(Modifier.height(10.dp))
        Aparece(2) {
            Secundario(
                when {
                    r.msDsd > 0 -> "Y ${formatearDuracionLarga(r.msDsd)} en DSD. Oído de audiófilo."
                    pct >= 70 -> "FLAC y compañía: tus oídos lo agradecen."
                    else -> "Hay margen: tus FLAC te esperan."
                },
            )
        }
        Spacer(Modifier.height(16.dp))
        // Reparto real por formato, en píldoras que entran con un rebote.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            r.msPorFormato.take(4).forEachIndexed { i, (f, ms) ->
                val e = remember { Animatable(0f) }
                LaunchedEffect(Unit) { delay(ms(RETRASO_ENTRADA + 1500 + 100 * i).toLong()); e.animateTo(1f, resorte(0.45f, Spring.StiffnessMedium)) }
                Text(
                    "$f · ${porcentaje(ms, r.totalMs)} %",
                    Modifier.graphicsLayer { scaleX = e.value; scaleY = e.value; alpha = e.value.coerceIn(0f, 1f) }
                        .clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, style = Tnum,
                )
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

// =====================================================================
// 13. Personalidad
// =====================================================================

/** Inclinación del móvil (en grados, ±4) a partir de la gravedad. Se escucha solo mientras la tarjeta está a la vista. */
@Composable
private fun inclinacion(): State<Offset> {
    val ctx = LocalContext.current
    val estado = remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(ctx) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val oyente = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val gx = (e.values[0] / SensorManager.GRAVITY_EARTH).coerceIn(-1f, 1f)
                val gy = ((e.values[1] - SensorManager.GRAVITY_EARTH * 0.7f) / SensorManager.GRAVITY_EARTH).coerceIn(-1f, 1f)
                val p = estado.value
                estado.value = Offset(p.x + (-gx * 4f - p.x) * 0.15f, p.y + (gy * 4f - p.y) * 0.15f)
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (sensor != null) sm?.registerListener(oyente, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm?.unregisterListener(oyente) }
    }
    return estado
}

@Composable
internal fun TarjetaPersonalidad(r: Recap) {
    val haptica = LocalHapticFeedback.current
    val giro = remember { Animatable(180f) }
    val holo = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(ms(RETRASO_ENTRADA + 500).toLong())
        giro.animateTo(0f, resorte(0.72f, Spring.StiffnessLow))
        haptica.vibrar(HapticFeedbackType.Confirm)
        holo.animateTo(1f, tween(ms(1000), easing = LinearEasing))
    }
    val inc by inclinacion()
    val t = rememberInfiniteTransition(label = "dorso")
    val latido by t.bucle(0.5f, 1f, 700, "latido", modo = RepeatMode.Reverse, reposo = 1f)
    val anio = LocalDate.ofEpochDay(r.rango.hasta).year
    val rasgos = buildList {
        add("Pico ${r.horaPico}:00")
        add(nombreDiaSemana(r.diaSemanaPico).replaceFirstChar { it.uppercase() } + if (nombreDiaSemana(r.diaSemanaPico).endsWith("s")) "" else "s")
        r.topGeneros.firstOrNull()?.let { (g, v) -> add("$g ${porcentaje(v, r.topGeneros.sumOf { it.second })} %") }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Aparece(0) { Antetitulo("Tu personalidad de oyente") }
        Spacer(Modifier.height(18.dp))
        val forma = RoundedCornerShape(28.dp)
        Box(
            Modifier.fillMaxWidth(0.92f).aspectRatio(0.68f)
                .graphicsLayer { rotationY = giro.value + inc.x; rotationX = inc.y; cameraDistance = 14f * density }
                .clip(forma),
        ) {
            if (giro.value > 90f) {
                // Dorso: silueta y un brillo central que late.
                Box(
                    Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF1E1B4B), Color(0xFF4C1D95))))
                        .border(1.5.dp, Brush.linearGradient(listOf(Acento, Color(0xFFC4B5FD))), forma),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(160.dp).graphicsLayer { alpha = latido }.background(Brush.radialGradient(listOf(Acento.copy(alpha = 0.6f), Color.Transparent))))
                    Text("?", color = Color.White.copy(alpha = 0.8f), fontSize = 64.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope)
                }
            } else {
                Column(
                    Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.06f))))
                        .border(1.5.dp, Brush.linearGradient(listOf(Acento, Color(0xFFF9A8D4), Color(0xFF7DD3FC))), forma)
                        // Brillo holográfico diagonal, que también se mueve con la inclinación.
                        .reflejo({ if (holo.value in 0.01f..0.99f) holo.value else (0.5f + inc.x / 10f).coerceIn(0.02f, 0.98f) }, if (holo.value < 1f) 0.35f else 0.10f)
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(Modifier.fillMaxWidth()) {
                        Text("IGNIS · $anio", Modifier.weight(1f), color = TextoSecRecap, fontSize = 11.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                        Text("ARQUETIPO", color = TextoSecRecap, fontSize = 11.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.weight(1f))
                    Canvas(Modifier.size(120.dp).clearAndSetSemantics { }) { emblema(r.personalidad) }
                    Spacer(Modifier.height(14.dp))
                    Titular(r.personalidad.titulo, 40.sp)
                    Spacer(Modifier.height(10.dp))
                    Text(r.personalidad.texto, color = TextoSecRecap, fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rasgos.forEach {
                            Text(
                                it, Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.25f)).border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, style = Tnum,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Emblema geométrico de cada arquetipo. */
private fun DrawScope.emblema(p: Personalidad) {
    val c = center
    val r = size.minDimension / 2
    val trazo = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round)
    drawCircle(Acento.copy(alpha = 0.18f), r, c)
    drawCircle(Acento.copy(alpha = 0.6f), r * 0.98f, c, style = Stroke(1.dp.toPx()))
    when (p) {
        Personalidad.NOCTAMBULO -> {
            val luna = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r * 0.5f)) }
            val sombra = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c + Offset(r * 0.25f, -r * 0.15f), r * 0.45f)) }
            drawPath(Path.combine(PathOperation.Difference, luna, sombra), Acento)
            val estrellas = listOf(Offset(-0.55f, -0.45f), Offset(0.5f, -0.6f), Offset(0.6f, 0.4f), Offset(-0.4f, 0.55f))
            estrellas.forEach { drawCircle(Color.White, 2.5.dp.toPx(), c + it * r) }
            for (k in 0 until estrellas.size - 1) drawLine(Color.White.copy(alpha = 0.4f), c + estrellas[k] * r, c + estrellas[k + 1] * r, 1.dp.toPx())
        }
        Personalidad.MADRUGADOR -> {
            drawCircle(Acento, r * 0.3f, c)
            for (k in 0 until 12) {
                val a = 2 * PI * k / 12
                drawLine(Acento, c + Offset(cos(a).toFloat(), sin(a).toFloat()) * r * 0.45f, c + Offset(cos(a).toFloat(), sin(a).toFloat()) * r * 0.65f, 2.5.dp.toPx(), StrokeCap.Round)
            }
        }
        Personalidad.FIN_DE_SEMANA -> {
            val w = r * 1.0f
            drawRoundRect(Acento, c - Offset(w / 2, w / 2.4f), Size(w, w / 1.2f), CornerRadius(8.dp.toPx()), style = trazo)
            drawLine(Acento, c + Offset(-w / 2, -w / 6), c + Offset(w / 2, -w / 6), 2.dp.toPx())
            drawCircle(Acento, r * 0.09f, c + Offset(w * 0.2f, w * 0.1f)); drawCircle(Acento, r * 0.09f, c + Offset(-w * 0.05f, w * 0.1f))
        }
        Personalidad.FIEL -> {
            val corazon = Path().apply {
                moveTo(c.x, c.y + r * 0.45f)
                cubicTo(c.x - r * 0.9f, c.y - r * 0.05f, c.x - r * 0.35f, c.y - r * 0.75f, c.x, c.y - r * 0.25f)
                cubicTo(c.x + r * 0.35f, c.y - r * 0.75f, c.x + r * 0.9f, c.y - r * 0.05f, c.x, c.y + r * 0.45f)
            }
            drawPath(corazon, Acento)
        }
        Personalidad.EXPLORADOR -> {
            drawCircle(Acento, r * 0.55f, c, style = trazo)
            val aguja = Path().apply { moveTo(c.x, c.y - r * 0.5f); lineTo(c.x + r * 0.12f, c.y); lineTo(c.x, c.y + r * 0.5f); lineTo(c.x - r * 0.12f, c.y); close() }
            drawPath(aguja, Acento)
        }
        Personalidad.REPETIDOR -> {
            drawArc(Acento, 200f, 290f, false, c - Offset(r * 0.5f, r * 0.5f), Size(r, r), style = trazo)
            val punta = c + Offset(cos(Math.toRadians(130.0)).toFloat(), sin(Math.toRadians(130.0)).toFloat()) * r * 0.5f
            drawLine(Acento, punta, punta + Offset(r * 0.2f, r * 0.02f), 2.5.dp.toPx(), StrokeCap.Round)
            drawLine(Acento, punta, punta + Offset(r * 0.05f, -r * 0.2f), 2.5.dp.toPx(), StrokeCap.Round)
        }
        Personalidad.CONSTANTE -> {
            for (k in 0 until 5) drawRoundRect(Acento.copy(alpha = 0.4f + 0.12f * k), Offset(c.x - r * 0.55f + k * r * 0.24f, c.y - r * 0.1f - k * r * 0.08f), Size(r * 0.16f, r * 0.35f + k * r * 0.08f), CornerRadius(3.dp.toPx()))
        }
        Personalidad.ECLECTICO -> {
            for (k in 0 until 6) {
                val a = 2 * PI * k / 6
                drawCircle(Tintes[k % Tintes.size], r * 0.18f, c + Offset(cos(a).toFloat(), sin(a).toFloat()) * r * 0.42f)
            }
            drawCircle(Color.White, r * 0.12f, c)
        }
    }
}

// =====================================================================
// 14. Final (póster)
// =====================================================================

@Composable
internal fun TarjetaFinal(r: Recap, acciones: AccionesRecap, compartiendo: Boolean, paleta: Int) {
    val anio = LocalDate.ofEpochDay(r.rango.hasta).year
    val entrada = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(ms(RETRASO_ENTRADA).toLong()); entrada.animateTo(1f, resorte(0.75f, Spring.StiffnessLow)) }
    val brilloBoton = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(ms(1500).toLong()); brilloBoton.animateTo(1f, tween(ms(900), easing = LinearEasing)) }
    var listaCreada by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        // Póster: ocupa todo el alto disponible (al compartir, los botones desaparecen y el póster se estira).
        Column(
            Modifier.fillMaxWidth().weight(1f)
                .graphicsLayer { translationY = (1f - entrada.value) * 160.dp.toPx(); rotationZ = -2f * (1f - entrada.value); alpha = entrada.value.coerceIn(0f, 1f) },
        ) {
            Aparece(0, paso = 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(Acento), contentAlignment = Alignment.Center) {
                        Icon(Iconos.Llama, null, Modifier.size(20.dp), tint = Color(0xFF1B1B1F))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("IGNIS MÚSICA", color = TextoSecRecap, fontSize = 11.sp, letterSpacing = 1.6.sp, fontWeight = FontWeight.Bold)
                        Text(r.rango.titulo.replaceFirst("Tu ", "Mi ").uppercase(), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Column(
                Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(28.dp)).background(Color.Black.copy(alpha = 0.28f))
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(28.dp)).padding(18.dp),
                verticalArrangement = Arrangement.SpaceEvenly,
            ) {
                Aparece(1, paso = 260) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Mosaico 2×2 con las portadas del top 4.
                        val cuatro = r.topCanciones.take(4)
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            for (fila in 0 until 2) Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                for (col in 0 until 2) {
                                    val p = cuatro.getOrNull(fila * 2 + col)
                                    if (p != null) PortadaRecap(p.cancion.uri, p.cancion.titulo, 58.dp, esquina = 8.dp, lado = 128)
                                    else Box(Modifier.size(58.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.08f)))
                                }
                            }
                        }
                        Spacer(Modifier.width(16.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Resumen("Minutos", conMiles(r.minutos))
                            Resumen("Personalidad", r.personalidad.titulo)
                        }
                    }
                }
                Aparece(2, paso = 260) {
                    Row(Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text("Artistas", color = TextoSecRecap, fontSize = 13.sp)
                            r.topArtistas.take(5).forEachIndexed { i, (a, _) -> Text("${i + 1}  $a", color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, style = Tnum) }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Canciones", color = TextoSecRecap, fontSize = 13.sp)
                            r.topCanciones.take(5).forEachIndexed { i, p -> Text("${i + 1}  ${p.cancion.titulo}", color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, style = Tnum) }
                        }
                    }
                }
                Aparece(3, paso = 260) {
                    Row(Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) { Resumen("Género", r.topGeneros.firstOrNull()?.first ?: "—") }
                        Column(Modifier.weight(1f)) { Resumen("Edad musical", if (r.anioMusical > 0) "${r.anioMusical}" else "—") }
                        Column(Modifier.weight(1f)) { Resumen("Sin pérdida", "${porcentaje(r.msSinPerdida, r.totalMs)} %") }
                    }
                }
            }
        }
        // Controles (no salen en la imagen).
        if (!compartiendo) {
            Spacer(Modifier.height(14.dp))
            Aparece(4, paso = 260) {
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        PaletasFinal.forEachIndexed { i, (nombre, p) ->
                            var centro by remember { mutableStateOf(Offset.Zero) }
                            Box(
                                Modifier.padding(horizontal = 6.dp).size(30.dp)
                                    .onGloballyPositioned { centro = it.boundsInRoot().center }
                                    .clip(CircleShape).background(Brush.linearGradient(listOf(p.abajo, p.orbe1)))
                                    .border(if (i == paleta) 2.5.dp else 1.dp, if (i == paleta) Color.White else Color.White.copy(alpha = 0.35f), CircleShape)
                                    .clickable(onClickLabel = "Usar fondo $nombre") { acciones.elegirPaleta(i, centro) }
                                    .semantics { contentDescription = "Fondo $nombre" + if (i == paleta) ", elegido" else "" },
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = acciones.compartir, Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(26.dp)).reflejo({ brilloBoton.value }, 0.5f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF1B1B1F)),
                    ) {
                        Icon(Iconos.Compartir, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Compartir mi resumen", fontWeight = FontWeight.SemiBold)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        TextButton(onClick = { if (!listaCreada) { acciones.crearLista(); listaCreada = true } }, enabled = !listaCreada) {
                            Text(if (listaCreada) "Lista creada" else "Crear lista Top $anio", color = Color.White)
                        }
                        Text("·", Modifier.align(Alignment.CenterVertically), color = TextoSecRecap)
                        TextButton(onClick = acciones.verDeNuevo) { Text("Ver de nuevo", color = Color.White) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Resumen(titulo: String, valor: String) {
    Column {
        Text(titulo, color = TextoSecRecap, fontSize = 13.sp)
        Text(valor, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, maxLines = 1, overflow = TextOverflow.Ellipsis, style = Tnum)
    }
}
