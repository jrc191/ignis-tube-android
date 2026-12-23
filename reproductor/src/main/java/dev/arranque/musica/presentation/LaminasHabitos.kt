package dev.arranque.musica.presentation

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import dev.arranque.musica.domain.nombreMesCorto
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ---------- Época ----------

@Composable
internal fun LaminaEpoca(r: Recap) {
    val e = LocalEsquema.current
    val haptica = LocalHapticFeedback.current
    val sube = alEntrar(500, 1200)
    val total = r.decadas.sumOf { it.second }.coerceAtLeast(1)
    val por = r.decadas.toMap()
    val actual = LocalDate.now().year / 10 * 10
    val ejes = remember(r) { (minOf(r.decadas.minOf { it.first }, actual - 30)..actual step 10).toList() }
    val maximo = r.decadas.maxOf { it.second }.coerceAtLeast(1)
    val antiguedad = LocalDate.now().year - r.anioMusical
    Lamina {
        Aparece(0) { Frase("Tu música suena a") }
        GiganteQueCuenta(r.anioMusical.toLong(), desde = r.anioMusical - 45L, duracion = 2000, formato = { "$it" }) { haptica.vibrar(HapticFeedbackType.Confirm) }
        Aparece(1) {
            Nota(
                when {
                    antiguedad <= 2 -> "Vas a la última: casi todo lo que escuchas es reciente."
                    antiguedad <= 10 -> "Ni muy nueva ni muy vieja: tu música ya ha demostrado que aguanta."
                    else -> "De media, tus canciones tienen $antiguedad años."
                },
                color = e.tinta,
            )
        }
        Row(
            Modifier.fillMaxWidth().weight(1f).padding(top = 24.dp).semantics(mergeDescendants = true) {
                contentDescription = "Reparto por décadas: " + r.decadas.sortedBy { it.first }.joinToString { "años ${it.first}, ${porcentaje(it.second, total)} %" }
            },
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom,
        ) {
            ejes.forEach { d ->
                val v = por[d] ?: 0L
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
                    val pct = porcentaje(v, total)
                    Text(if (v > 0) "${pct.coerceAtLeast(1)} %" else "", color = e.tinta, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, style = Tnum)
                    Spacer(Modifier.height(6.dp))
                    // El hueco de arriba baja según crece la barra.
                    val f = (v.toFloat() / maximo * sube.value).coerceIn(0.012f, 1f)
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxWidth().fillMaxHeight(f).clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)).background(if (v == maximo) e.a else e.tinta))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("${(d % 100).toString().padStart(2, '0')}s", color = e.tinta, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        r.cancionMasAntigua?.let { c -> Aparece(4, Modifier.padding(top = 16.dp)) { Nota("La más antigua: «${c.titulo}», de ${c.anio}.", tam = 15.sp) } }
    }
}

// ---------- Momentos ----------

private fun nombreFranja(h: Int) = when (h) { in 6..11 -> "la mañana"; in 12..15 -> "el mediodía"; in 16..20 -> "la tarde"; in 21..23 -> "la noche"; else -> "la madrugada" }

@Composable
internal fun LaminaMomentos(r: Recap) {
    val e = LocalEsquema.current
    val h = r.horaPico
    val abre = alEntrar(150, 1500)
    val sube = alEntrar(900, 900)
    val maximo = (r.msPorHora.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val maxDia = (r.msPorDiaSemana.maxOrNull() ?: 0L).coerceAtLeast(1L)
    Lamina {
        Aparece(0) { Frase("Lo tuyo es") }
        Aparece(1) { Gigante(nombreFranja(h), maximo = 84.sp, color = e.a) }
        // Un reloj de 24 horas: cada barra sale tanto como escuchas a esa hora.
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
            val lado = minOf(maxWidth, maxHeight)
            Canvas(Modifier.size(lado).semantics { contentDescription = "Reloj de escucha: la hora con más música son las $h:00" }) {
                val fuera = size.minDimension / 2 - 24.dp.toPx()
                val dentro = fuera * 0.42f
                val grosor = (2 * PI * dentro / 24 * 0.74).toFloat()
                for (k in 0 until 24) {
                    val ang = -PI / 2 + 2 * PI * k / 24
                    val f = ((abre.value * 1.7f) - 0.7f * k / 24).coerceIn(0f, 1f)
                    val v = r.msPorHora[k].toFloat() / maximo
                    val largo = (fuera - dentro) * v * f
                    val d = Offset(cos(ang).toFloat(), sin(ang).toFloat())
                    drawLine(e.tinta.copy(alpha = 0.12f), center + d * dentro, center + d * fuera, grosor, StrokeCap.Round)
                    if (v > 0) drawLine(if (k == h) e.a else e.b, center + d * dentro, center + d * (dentro + largo), grosor, StrokeCap.Round)
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clearAndSetSemantics { }) {
                Text("$h:00", color = e.tinta, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope, style = Tnum)
                Text("tu hora", color = e.suave, fontSize = 13.sp)
            }
            for ((t, donde) in listOf("0" to Alignment.TopCenter, "6" to Alignment.CenterEnd, "12" to Alignment.BottomCenter, "18" to Alignment.CenterStart))
                Box(Modifier.size(lado)) { Text(t, Modifier.align(donde).clearAndSetSemantics { }, color = e.suave, fontSize = 14.sp, fontWeight = FontWeight.Bold, style = Tnum) }
        }
        Aparece(3) { Frase("Y tu día, el ${nombreDiaSemana(r.diaSemanaPico)}", tam = 20.sp) }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().height(92.dp).clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            repeat(7) { k ->
                val pico = k == r.diaSemanaPico
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxWidth().fillMaxHeight((r.msPorDiaSemana[k].toFloat() / maxDia * sube.value).coerceIn(0.03f, 1f)).clip(RoundedCornerShape(8.dp)).background(if (pico) e.a else e.b))
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(inicialDiaSemana(k), color = if (pico) e.a else e.suave, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ---------- Días ----------

/** El color de un día: el del fondo un poco oscurecido sin música y, con ella, más vivo cuanto más sonó. */
private fun colorDia(e: Esquema, v: Long, maximo: Long): Color =
    if (v <= 0) e.tinta.copy(alpha = 0.07f) else lerpColor(e.a.copy(alpha = 0.28f), e.a, 0.15f + 0.85f * v / maximo)

@Composable
internal fun LaminaDias(r: Recap) {
    val e = LocalEsquema.current
    val desde = r.rango.desde
    val maximo = (r.msPorDiaTramo.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val record = r.diaRecord?.first
    val ola = alEntrar(300, 1300)
    fun ms(d: LocalDate) = r.msPorDiaTramo.getOrElse((d.toEpochDay() - desde).toInt()) { 0L }
    Lamina {
        r.diaRecord?.let { (d, t) ->
            Aparece(0) { Frase("Tu gran día fue el") }
            Aparece(1) { Gigante(fechaLarga(d), maximo = 72.sp, color = e.tinta) }
            Aparece(2) { Nota("${formatearDuracionLarga(t)} de música en un solo día.", color = e.tinta) }
        }
        Spacer(Modifier.height(20.dp))
        val calendario = Modifier.fillMaxWidth().weight(1f).semantics(mergeDescendants = true) { contentDescription = "Calendario del ${r.tramo}: ${r.diasActivos} días con música" }
        // Del año, solo los meses desde que hay historial: los de antes estarían vacíos.
        val meses = remember(r) {
            val hoy = YearMonth.from(LocalDate.ofEpochDay(r.rango.hasta))
            generateSequence(YearMonth.from(LocalDate.ofEpochDay(maxOf(desde, r.primerDiaHistorial)))) { it.plusMonths(1) }.takeWhile { it <= hoy }.toList()
        }
        if (meses.size == 1) MesGrande(meses[0], record, { ms(it) }, maximo, ola.value, calendario)
        else Meses(meses, record, { ms(it) }, maximo, ola.value, calendario)
        Spacer(Modifier.height(18.dp))
        Aparece(4) {
            Row(Modifier.fillMaxWidth()) {
                Dato("${r.diasActivos}", if (r.diasActivos == 1) "día con música" else "días con música", Modifier.weight(1f))
                Dato("${r.rachaMax}", if (r.rachaMax == 1) "día de racha" else "días seguidos", Modifier.weight(1f))
            }
        }
    }
}

/** El mes, como en un calendario de pared: cada día con su número. */
@Composable
private fun MesGrande(mes: YearMonth, record: LocalDate?, ms: (LocalDate) -> Long, maximo: Long, t: Float, modifier: Modifier) {
    val e = LocalEsquema.current
    val salto = mes.atDay(1).dayOfWeek.value - 1
    val semanas = (salto + mes.lengthOfMonth() + 6) / 7
    Column(modifier) {
        Row(Modifier.fillMaxWidth()) { repeat(7) { Text(inicialDiaSemana(it), Modifier.weight(1f), color = e.suave, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) } }
        Spacer(Modifier.height(6.dp))
        repeat(semanas) { s ->
            Row(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 70.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(7) { k ->
                    val n = s * 7 + k - salto + 1
                    val f = ((t * 1.5f) - 0.5f * n / 31f).coerceIn(0f, 1f)
                    if (n !in 1..mes.lengthOfMonth()) Spacer(Modifier.weight(1f)) else {
                        val d = mes.atDay(n)
                        val v = ms(d)
                        val es = d == record
                        Box(
                            Modifier.weight(1f).fillMaxHeight().padding(vertical = 2.5.dp).graphicsLayer { val q = 0.6f + 0.4f * f; scaleX = q; scaleY = q; alpha = f }
                                .clip(RoundedCornerShape(11.dp)).background(if (es) e.b else colorDia(e, v, maximo)),
                            contentAlignment = Alignment.Center,
                        ) { Text("$n", color = if (es) e.fondo else e.tinta.copy(alpha = if (v > 0) 1f else 0.5f), fontSize = 15.sp, fontWeight = FontWeight.Bold, style = Tnum) }
                    }
                }
            }
        }
    }
}

/** Los meses del año, más grandes cuantos menos sean. */
@Composable
private fun Meses(meses: List<YearMonth>, record: LocalDate?, ms: (LocalDate) -> Long, maximo: Long, t: Float, modifier: Modifier) {
    val e = LocalEsquema.current
    val columnas = if (meses.size <= 2) 1 else if (meses.size <= 6) 2 else 3
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        meses.chunked(columnas).forEachIndexed { fila, deLaFila ->
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                deLaFila.forEachIndexed { col, mes ->
                    val f = ((t * 2f) - (fila * columnas + col).toFloat() / meses.size).coerceIn(0f, 1f)
                    Column(Modifier.weight(1f).graphicsLayer { alpha = f }) {
                        Text(nombreMesCorto(mes.monthValue), color = e.tinta, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Canvas(Modifier.fillMaxWidth().weight(1f)) {
                            val paso = minOf(size.width / 7f, size.height / 6f)
                            val q = paso * 0.82f
                            val salto = mes.atDay(1).dayOfWeek.value - 1
                            for (n in 1..mes.lengthOfMonth()) {
                                val d = mes.atDay(n)
                                val k = salto + n - 1
                                drawRoundRect(if (d == record) e.b else colorDia(e, ms(d), maximo), Offset(k % 7 * paso, k / 7 * paso), Size(q, q), CornerRadius(q * 0.28f))
                            }
                        }
                    }
                }
                repeat(columnas - deLaFila.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

// ---------- Descubrimientos ----------

@Composable
internal fun LaminaDescubrimientos(r: Recap) {
    val e = LocalEsquema.current
    val (uno, t1) = r.descubrimientos.first()
    val resto = r.descubrimientos.drop(1).take(3)
    Lamina {
        Aparece(0) { Frase("Hasta este ${r.tramo} no conocías a") }
        Spacer(Modifier.height(6.dp))
        Aparece(1) { Gigante(uno, maximo = 84.sp, minimo = 36.sp, color = e.a) }
        Spacer(Modifier.height(14.dp))
        val (dia, puerta) = r.primerEncuentro[uno] ?: (null to null)
        Aparece(2, Modifier.fillMaxWidth().weight(1f)) { FotoLamina(uno, Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)), respaldo = puerta?.uri, lado = 800) }
        Spacer(Modifier.height(12.dp))
        Aparece(3) {
            Nota(
                (if (dia != null) "Desde el ${fechaLarga(dia)}" + (if (puerta != null) ", con «${puerta.titulo}»." else ".") else "") + " Ya van ${formatearDuracionLarga(t1)}.",
                color = e.tinta,
            )
        }
        if (resto.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            resto.forEachIndexed { i, (a, t) ->
                val (d, c) = r.primerEncuentro[a] ?: (null to null)
                Aparece(4 + i, paso = 90) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                        FotoLamina(a, Modifier.size(50.dp).clip(CircleShape), respaldo = c?.uri)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a, color = e.tinta, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (d != null) Text("desde el ${fechaCorta(d)}", color = e.suave, fontSize = 14.sp)
                        }
                        Text(formatearDuracionLarga(t), color = e.tinta, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, style = Tnum)
                    }
                }
            }
        }
    }
}

// ---------- Calidad de sonido ----------

@Composable
internal fun LaminaCalidad(r: Recap) {
    val e = LocalEsquema.current
    val pct = porcentaje(r.msSinPerdida, r.totalMs)
    val llena = alEntrar(200, 1500)
    val onda = remember { val g = java.util.Random(11); FloatArray(64) { 0.18f + 0.82f * g.nextFloat() } }
    Lamina {
        Aparece(0) { Frase("De todo lo que ha sonado, un") }
        GiganteQueCuenta(pct.toLong(), duracion = 1500, formato = { "$it %" })
        Aparece(1) { Frase("iba sin pérdida") }
        // La onda de una canción: en color, la parte sin pérdida.
        Canvas(Modifier.fillMaxWidth().weight(1f).padding(vertical = 24.dp).clearAndSetSemantics { }) {
            val paso = size.width / onda.size
            onda.forEachIndexed { k, v ->
                val f = ((llena.value * 1.6f) - 0.6f * k / onda.size).coerceIn(0f, 1f)
                val alto = size.height / 2 * v * f
                drawLine(if ((k + 0.5f) / onda.size <= pct / 100f) e.a else e.tinta.copy(alpha = 0.22f), Offset((k + 0.5f) * paso, center.y - alto), Offset((k + 0.5f) * paso, center.y + alto), paso * 0.62f, StrokeCap.Round)
            }
        }
        Aparece(3) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                r.msPorFormato.take(3).forEach { (f, t) ->
                    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
                        Text(f, Modifier.weight(1f), color = e.tinta, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("${porcentaje(t, r.totalMs)} %", color = e.tinta, fontSize = 18.sp, fontWeight = FontWeight.Bold, style = Tnum)
                    }
                }
            }
        }
        if (r.msDsd > 0) Aparece(4, Modifier.padding(top = 10.dp)) { Nota("Y ${formatearDuracionLarga(r.msDsd)} en DSD.") }
    }
}

// ---------- Personalidad ----------

/** Inclinación del móvil (en grados, ±4) a partir de la gravedad. Se escucha solo mientras la lámina está a la vista. */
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
        if (sensor != null && Ajustes.animaciones) sm?.registerListener(oyente, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm?.unregisterListener(oyente) }
    }
    return estado
}

@Composable
internal fun LaminaPersonalidad(r: Recap) {
    val e = LocalEsquema.current
    val carta = Esquemas.portada
    val haptica = LocalHapticFeedback.current
    val giro = remember { Animatable(180f) }
    LaunchedEffect(Unit) {
        delay(ms(RETRASO_ENTRADA + 500).toLong())
        giro.animateTo(0f, resorte(0.72f, Spring.StiffnessLow))
        haptica.vibrar(HapticFeedbackType.Confirm)
    }
    val inc by inclinacion()
    Lamina {
        Aparece(0) { Frase("Si tu forma de escuchar fuera un personaje, sería") }
        Spacer(Modifier.height(18.dp))
        Box(
            Modifier.fillMaxWidth().weight(1f).graphicsLayer { rotationY = giro.value + inc.x; rotationX = inc.y; cameraDistance = 14f * density }
                .clip(RoundedCornerShape(30.dp)).background(carta.fondo),
        ) {
            CompositionLocalProvider(LocalEsquema provides carta) {
                if (giro.value > 90f) Surcos(Offset(0.5f, 0.5f), 0.5f) else {
                    Column(Modifier.fillMaxSize().padding(22.dp)) {
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Surcos(Offset(0.5f, 0.5f), 0.66f, anillos = 5)
                            Canvas(Modifier.size(152.dp).clearAndSetSemantics { }) { drawCircle(carta.tinta); emblema(r.personalidad, carta) }
                        }
                        Gigante(r.personalidad.titulo, maximo = 64.sp, minimo = 30.sp)
                        Spacer(Modifier.height(6.dp))
                        Nota(r.personalidad.texto, color = carta.tinta)
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                            Dato("${r.horaPico}:00", "tu hora", tam = 24.sp)
                            Dato(nombreDiaSemana(r.diaSemanaPico), "tu día", tam = 24.sp)
                            Dato("${r.rachaMax}", if (r.rachaMax == 1) "día de racha" else "días de racha", tam = 24.sp)
                        }
                    }
                }
            }
        }
    }
}

/** El emblema de cada personaje, en la tinta de la carta. */
private fun DrawScope.emblema(p: Personalidad, e: Esquema) {
    val c = center
    val r = size.minDimension / 2
    val tono = e.fondo
    val trazo = Stroke(7.dp.toPx(), cap = StrokeCap.Round)
    when (p) {
        Personalidad.NOCTAMBULO -> {
            val luna = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r * 0.56f)) }
            val sombra = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c + Offset(r * 0.3f, -r * 0.18f), r * 0.5f)) }
            drawPath(Path.combine(PathOperation.Difference, luna, sombra), tono)
            listOf(Offset(0.38f, -0.34f), Offset(0.5f, 0.06f)).forEach { drawCircle(e.a, r * 0.07f, c + it * r) }
        }
        Personalidad.MADRUGADOR -> {
            drawCircle(e.a, r * 0.3f, c)
            for (k in 0 until 10) {
                val a = 2 * PI * k / 10
                val d = Offset(cos(a).toFloat(), sin(a).toFloat())
                drawLine(tono, c + d * r * 0.46f, c + d * r * 0.66f, 7.dp.toPx(), StrokeCap.Round)
            }
        }
        Personalidad.FIN_DE_SEMANA -> for (k in 0 until 7)
            drawRoundRect(if (k >= 5) e.a else tono, Offset(c.x - r * 0.62f + k * r * 0.18f, c.y - if (k >= 5) r * 0.42f else r * 0.1f), Size(r * 0.13f, if (k >= 5) r * 0.8f else r * 0.48f), CornerRadius(r * 0.065f))
        Personalidad.FIEL -> {
            val corazon = Path().apply {
                moveTo(c.x, c.y + r * 0.5f)
                cubicTo(c.x - r * 0.98f, c.y - r * 0.05f, c.x - r * 0.38f, c.y - r * 0.8f, c.x, c.y - r * 0.24f)
                cubicTo(c.x + r * 0.38f, c.y - r * 0.8f, c.x + r * 0.98f, c.y - r * 0.05f, c.x, c.y + r * 0.5f)
            }
            drawPath(corazon, e.a)
        }
        Personalidad.EXPLORADOR -> {
            drawCircle(tono, r * 0.58f, c, style = trazo)
            drawPath(Path().apply { moveTo(c.x + r * 0.26f, c.y - r * 0.32f); lineTo(c.x + r * 0.12f, c.y + r * 0.12f); lineTo(c.x - r * 0.12f, c.y - r * 0.12f); close() }, e.a)
            drawPath(Path().apply { moveTo(c.x - r * 0.26f, c.y + r * 0.32f); lineTo(c.x + r * 0.12f, c.y + r * 0.12f); lineTo(c.x - r * 0.12f, c.y - r * 0.12f); close() }, tono)
        }
        Personalidad.REPETIDOR -> {
            drawArc(tono, 150f, 250f, false, c - Offset(r * 0.5f, r * 0.5f), Size(r, r), style = trazo)
            drawCircle(e.a, r * 0.13f, c + Offset(cos(Math.toRadians(40.0)).toFloat(), sin(Math.toRadians(40.0)).toFloat()) * r * 0.5f)
        }
        Personalidad.CONSTANTE -> for (k in 0 until 5)
            drawRoundRect(if (k == 4) e.a else tono, Offset(c.x - r * 0.56f + k * r * 0.24f, c.y + r * 0.42f - r * (0.3f + k * 0.14f)), Size(r * 0.16f, r * (0.3f + k * 0.14f)), CornerRadius(r * 0.06f))
        Personalidad.ECLECTICO -> for (k in 0 until 6) {
            val a = 2 * PI * k / 6
            drawCircle(listOf(tono, e.a, e.c)[k % 3], r * 0.2f, c + Offset(cos(a).toFloat(), sin(a).toFloat()) * r * 0.42f)
        }
    }
}

// ---------- Final ----------

@Composable
internal fun LaminaFinal(r: Recap, acciones: AccionesRecap, compartiendo: Boolean, elegido: Int) {
    val e = LocalEsquema.current
    val fin = LocalDate.ofEpochDay(r.rango.hasta)
    var listaCreada by remember { mutableStateOf(false) }
    val nombre = if (r.esMes) "${dev.arranque.musica.domain.nombreMes(fin.monthValue)} de ${fin.year}" else "${fin.year}"
    Lamina {
        // El cartel: ocupa todo el alto (al compartir, los botones desaparecen y se estira).
        Column(Modifier.fillMaxWidth().weight(1f)) {
            Aparece(0) { Gigante(r.rango.titulo.replaceFirst("Tu ", "Mi "), maximo = 56.sp, minimo = 26.sp) }
            Spacer(Modifier.height(14.dp))
            // Una portada grande y dos pequeñas, a tope.
            Aparece(1, Modifier.fillMaxWidth().weight(1f)) {
                Row(Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    val c = r.portadasDistintas()
                    val artista = r.topArtistas.firstOrNull()?.first
                    if (artista != null) FotoLamina(artista, Modifier.weight(1.9f).fillMaxHeight(), respaldo = c.firstOrNull()?.uri, lado = 700)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        // Sin foto del artista, la grande ya es la primera portada.
                        val sinFoto = artista != null && dev.arranque.musica.data.FotosArtistas.enMemoria(artista) == null
                        (if (sinFoto && c.size > 1) c.drop(1) else c).take(3).forEach { PortadaLamina(it.uri, it.titulo, Modifier.fillMaxWidth().weight(1f), lado = 300) }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Aparece(2) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Dato(conMiles(r.minutos), "minutos", Modifier.weight(1f), tam = 44.sp)
                    Dato(r.personalidad.titulo, "así escucho", Modifier.weight(1f), tam = if (r.personalidad.titulo.length > 11) 20.sp else 26.sp)
                }
            }
            Spacer(Modifier.height(16.dp))
            Aparece(3) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Puestos("Artistas", r.topArtistas.take(5).map { it.first }, Modifier.weight(1f))
                    Puestos("Canciones", r.topCanciones.take(5).map { it.cancion.titulo }, Modifier.weight(1f))
                }
            }
        }
        // Los controles, que no salen en la imagen.
        if (!compartiendo) {
            Spacer(Modifier.height(16.dp))
            Aparece(5) {
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Esquemas.finales.forEachIndexed { i, (nombreColor, p) ->
                            var centro by remember { mutableStateOf(Offset.Zero) }
                            Box(
                                Modifier.size(44.dp).onGloballyPositioned { centro = it.boundsInRoot().center }.clip(CircleShape)
                                    .clickable(onClickLabel = "Usar color") { acciones.elegirColor(i, centro) }
                                    .semantics { contentDescription = "Color ${nombreColor.lowercase()}" + if (i == elegido) ", elegido" else "" },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (i == elegido) Box(Modifier.size(36.dp).border(2.dp, e.tinta, CircleShape))
                                Box(Modifier.size(28.dp).clip(CircleShape).background(p.fondo).border(1.dp, e.tinta.copy(alpha = 0.35f), CircleShape))
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = acciones.compartir, Modifier.fillMaxWidth().height(54.dp), colors = ButtonDefaults.buttonColors(containerColor = e.tinta, contentColor = e.fondo)) {
                        Icon(Iconos.Compartir, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Compartir", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { acciones.crearLista(); listaCreada = true }, enabled = !listaCreada) {
                            Text(if (listaCreada) "Lista creada" else "Crear lista con mi top", color = e.tinta, fontWeight = FontWeight.SemiBold)
                        }
                        TextButton(onClick = acciones.verDeNuevo) { Text("Ver de nuevo", color = e.tinta, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Puestos(titulo: String, filas: List<String>, modifier: Modifier) {
    val e = LocalEsquema.current
    Column(modifier) {
        Text(titulo, color = e.suave, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(4.dp))
        filas.forEachIndexed { i, t ->
            Row(Modifier.padding(vertical = 1.5.dp)) {
                Text("${i + 1}", Modifier.width(20.dp).alignByBaseline(), color = e.tinta, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, style = Tnum)
                Text(t, Modifier.alignByBaseline(), color = e.tinta, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
