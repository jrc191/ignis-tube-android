package dev.arranque.musica.presentation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.arranque.musica.domain.Recap
import dev.arranque.musica.domain.conMiles
import dev.arranque.musica.domain.formatearDuracionLarga
import dev.arranque.musica.domain.nombreMesCorto
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

// =====================================================================
// 1. Portada
// =====================================================================

/** Las dos líneas del título: «Tu 2026» / «en música», o «Tu noviembre» / «de 2026». */
private fun lineasTitulo(t: String): Pair<String, String> = when {
    t.endsWith(" en música") -> t.removeSuffix(" en música") to "en música"
    " de " in t -> t.substringBeforeLast(" de ") to "de " + t.substringAfterLast(" de ")
    else -> t to ""
}

@Composable
internal fun TarjetaPortada(r: Recap) {
    val anio = LocalDate.ofEpochDay(r.rango.hasta).year.toString()
    val (l1, l2) = lineasTitulo(r.rango.titulo)
    val zoom = remember { Animatable(1.08f) }
    LaunchedEffect(Unit) { zoom.animateTo(1f, tween(ms(6000), easing = LinearEasing)) }
    val barrido = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(ms(RETRASO_ENTRADA).toLong()); barrido.animateTo(1f, tween(ms(1100), easing = LinearEasing)) }
    Box(Modifier.fillMaxSize()) {
        // El año gigante en contorno ocupa el tercio de arriba.
        Column(
            Modifier.align(Alignment.TopEnd).padding(top = 8.dp).graphicsLayer { scaleX = zoom.value; scaleY = zoom.value; alpha = 0.32f }
                .clearAndSetSemantics { },
            horizontalAlignment = Alignment.End,
        ) {
            val estilo = TextStyle(drawStyle = Stroke(width = 3f), fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 170.sp, lineHeight = 150.sp, color = Color.White)
            Text(anio.take(2), style = estilo)
            Text(anio.drop(2), style = estilo)
        }
        Column(Modifier.align(Alignment.BottomStart).padding(bottom = 72.dp)) {
            // «IGNIS MÚSICA» con un barrido de luz.
            Box(Modifier.reflejo({ barrido.value }, 0.9f)) { Antetitulo("Ignis Música") }
            Spacer(Modifier.height(14.dp))
            LineaQueEmerge(l1, 1)
            if (l2.isNotEmpty()) LineaQueEmerge(l2, 2)
            Spacer(Modifier.height(18.dp))
            Aparece(4) {
                Row(
                    Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Iconos.Candado, null, Modifier.size(14.dp), tint = Acento)
                    Spacer(Modifier.width(6.dp))
                    Text("100 % local · solo en tu móvil", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            if (r.incompleto && r.primerDiaHistorial >= 0) {
                Spacer(Modifier.height(12.dp))
                Aparece(5) { Secundario("Tu historial empieza el ${fechaLarga(LocalDate.ofEpochDay(r.primerDiaHistorial))}: lo anterior no cuenta.", tam = 14.sp) }
            }
        }
        // Micro-guía de gestos al pie; tras 2 s la flecha derecha late para invitar a avanzar.
        val t = rememberInfiniteTransition(label = "guia")
        val latido by t.bucle(1f, 1.25f, 700, "latido", modo = RepeatMode.Reverse)
        var latir by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { delay(ms(2000).toLong()); latir = true }
        Aparece(6, Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) {
                contentDescription = "Toca a la izquierda para volver, mantén pulsado para pausar y toca a la derecha para avanzar"
            }) {
                Text("‹ Atrás", color = TextoSecRecap, fontSize = 13.sp)
                Text("  ·  Mantén  ·  ", color = TextoSecRecap, fontSize = 13.sp)
                Text("Siguiente ›", Modifier.graphicsLayer { val s = if (latir) latido else 1f; scaleX = s; scaleY = s }, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Una línea del titular que sube desde su línea base, recortada, con un muelle suave. */
@Composable
private fun LineaQueEmerge(texto: String, orden: Int) {
    val a = remember { Animatable(1f) }
    LaunchedEffect(Unit) { delay(ms(RETRASO_ENTRADA + 160 * orden).toLong()); a.animateTo(0f, resorte(0.8f, Spring.StiffnessLow)) }
    Box(Modifier.clipToBounds()) {
        Titular(texto, 52.sp, Modifier.graphicsLayer { translationY = a.value * size.height; alpha = 1f - a.value * 0.6f })
    }
}

// =====================================================================
// 2. Minutos
// =====================================================================

@Composable
internal fun TarjetaMinutos(r: Recap) {
    val haptica = LocalHapticFeedback.current
    var fase by remember { mutableIntStateOf(0) }
    val pop = remember { Animatable(1f) }
    val ambito = rememberCoroutineScope()
    val anillo = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(ms(RETRASO_ENTRADA).toLong()); anillo.animateTo(1f, tween(ms(1100), easing = EaseOutExpo)) }
    val dias = r.totalMs / 86_400_000.0
    Column(Modifier.fillMaxSize()) {
        // Anillo de días: un trazo por día del tramo, más largo cuanto más escuchaste.
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            AnilloDias(r.msPorDiaTramo, anillo.value, Modifier.size(230.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (dias >= 1) String.format(java.util.Locale.ROOT, "%.1f", dias).replace('.', ',') else "${r.totalMs / 3_600_000}",
                    style = Tnum, color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope,
                )
                Text(if (dias >= 1) "días de música" else "horas de música", color = TextoSecRecap, fontSize = 13.sp)
            }
        }
        Aparece(0) { Antetitulo("Tu tiempo") }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) }) {
            Contador(r.minutos, 72.sp, Acento, duracion = 1100, easing = EaseOutExpo, retraso = RETRASO_ENTRADA) {
                haptica.vibrar(HapticFeedbackType.Confirm)
                ambito.launch {
                    pop.animateTo(1.05f, tween(ms(120))); pop.animateTo(1f, resorte(0.5f))
                }
                fase = 1
                ambito.launch { delay(ms(250).toLong()); fase = 2 }
            }
        }
        Aparece(0, visible = true) { Titular("minutos escuchando música", 26.sp) }
        Spacer(Modifier.height(12.dp))
        Aparece(0, visible = fase >= 1, paso = 0) {
            Column {
                Secundario(if (dias >= 1) "Son ${String.format(java.util.Locale.ROOT, "%.1f", dias).replace('.', ',')} días enteros sin parar." else "Son ${r.totalMs / 3_600_000} horas de música.")
                if (r.totalAnteriorMs > 0) {
                    val dif = porcentaje(r.totalMs - r.totalAnteriorMs, r.totalAnteriorMs)
                    Secundario(if (dif >= 0) "Un $dif % más ${r.rango.textoAnterior}." else "Un ${-dif} % menos ${r.rango.textoAnterior}.")
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(r.reproducciones.toLong() to "reproducciones", r.cancionesDistintas.toLong() to "canciones", r.artistasDistintos.toLong() to "artistas")
                .forEachIndexed { i, (v, txt) ->
                    Aparece(i, Modifier.weight(1f), visible = fase >= 2, paso = 90) {
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.08f))
                                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp)).padding(vertical = 12.dp, horizontal = 10.dp)
                                .semantics(mergeDescendants = true) {},
                        ) {
                            Contador(v, 22.sp, duracion = 300, iniciar = fase >= 2, retraso = RETRASO_ENTRADA + 90 * i)
                            Text(txt, color = TextoSecRecap, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
        }
        Spacer(Modifier.height(20.dp))
    }
}

/** Un trazo radial por día; los días sin música quedan apagados. `t` revela el anillo en sentido horario. */
@Composable
private fun AnilloDias(dias: LongArray, t: Float, modifier: Modifier) {
    val maximo = (dias.maxOrNull() ?: 0L).coerceAtLeast(1L)
    Canvas(modifier.semantics { contentDescription = "Anillo con un trazo por cada día; ${dias.count { it > 0 }} días con música" }) {
        val n = dias.size.coerceAtLeast(1)
        val r0 = size.minDimension / 2 * 0.70f
        val largoMax = size.minDimension / 2 * 0.28f
        val visibles = (n * t).toInt()
        for (i in 0 until n) {
            val ang = -PI / 2 + 2 * PI * i / n
            val v = dias.getOrElse(i) { 0L }
            val largo = if (v > 0) largoMax * (0.25f + 0.75f * v.toFloat() / maximo) else largoMax * 0.12f
            val c = if (i > visibles) Color.White.copy(alpha = 0.06f) else if (v > 0) Acento else Color.White.copy(alpha = 0.18f)
            val p0 = Offset(center.x + (cos(ang) * r0).toFloat(), center.y + (sin(ang) * r0).toFloat())
            val p1 = Offset(center.x + (cos(ang) * (r0 + largo)).toFloat(), center.y + (sin(ang) * (r0 + largo)).toFloat())
            drawLine(c, p0, p1, strokeWidth = (if (n > 120) 1.4f else 2.6f).dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

// =====================================================================
// 3. Quiz
// =====================================================================

private val Esmeralda = Color(0xFF065F46)

@Composable
internal fun TarjetaQuiz(r: Recap, respuesta: Int, alResponder: (Int) -> Unit, alSeguir: () -> Unit) {
    val haptica = LocalHapticFeedback.current
    val correcta = r.topCanciones.first().cancion
    // Opciones fijas para este recap (no cambian al volver a la tarjeta): la 1.ª y otras del top, mezcladas.
    val opciones = remember(r) { (listOf(correcta) + r.topCanciones.drop(1).take(3).map { it.cancion }).shuffled(java.util.Random(r.rango.desde)) }
    val iCorrecta = opciones.indexOfFirst { it.id == correcta.id }
    // Reflejo que invita a tocar si en 3 s no has respondido.
    val brillo = remember { Animatable(0f) }
    LaunchedEffect(respuesta, Ajustes.animaciones) {
        if (respuesta >= 0 || !Ajustes.animaciones) { brillo.snapTo(0f); return@LaunchedEffect }
        delay(ms(3000).toLong())
        while (true) { brillo.snapTo(0f); brillo.animateTo(1f, tween(ms(1100), easing = LinearEasing)); delay(ms(1800).toLong()) }
    }
    // Revelado: la correcta se ilumina (si fallas, 180 ms después de la sacudida).
    val revelar = remember { Animatable(if (respuesta >= 0) 1f else 0f) }
    val chispas = remember { Animatable(0f) }
    val sacudida = remember { Animatable(0f) }
    val ambito = rememberCoroutineScope()
    val densidad = LocalDensity.current
    fun responder(i: Int) {
        alResponder(i)
        ambito.launch {
            if (i == iCorrecta) {
                haptica.vibrar(HapticFeedbackType.Confirm)
                launch { chispas.animateTo(1f, tween(ms(700), easing = LinearEasing)) }
                revelar.animateTo(1f, tween(ms(420), easing = EaseOutCubic))
            } else {
                haptica.vibrar(HapticFeedbackType.Reject)
                val d = with(densidad) { 8.dp.toPx() }
                if (Ajustes.animaciones) sacudida.animateTo(0f, keyframes { durationMillis = ms(300); d at ms(40); -d at ms(110); d * 0.6f at ms(180); -d * 0.3f at ms(240); 0f at ms(300) })
                delay(ms(180).toLong())
                revelar.animateTo(1f, tween(ms(420), easing = EaseOutCubic))
            }
        }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Aparece(0) { Antetitulo("Pregunta rápida") }
        Spacer(Modifier.height(8.dp))
        Aparece(1) { Titular("¿Cuál fue tu canción más escuchada?", 30.sp) }
        Spacer(Modifier.height(20.dp))
        opciones.forEachIndexed { i, c ->
            val elegida = respuesta == i
            val esCorrecta = i == iCorrecta
            val apagada = respuesta >= 0 && !elegida && !esCorrecta
            Aparece(2 + i, paso = 70) {
                Box(
                    Modifier.padding(vertical = 5.dp)
                        .graphicsLayer {
                            translationX = if (elegida && !esCorrecta) sacudida.value else 0f
                            val s = if (esCorrecta && elegida) 1f + 0.03f * revelar.value else 1f
                            scaleX = s; scaleY = s
                            alpha = if (apagada) 0.35f else 1f
                        },
                ) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                            .background(Color.White.copy(alpha = if (respuesta < 0) 0.10f else 0.06f))
                            // La correcta se rellena de esmeralda desde la izquierda y se perfila en dorado.
                            .drawBehind {
                                if (esCorrecta && revelar.value > 0f) {
                                    drawRect(Esmeralda, size = Size(size.width * revelar.value, size.height))
                                }
                            }
                            .border(
                                if (esCorrecta && revelar.value > 0f) 1.5.dp else 1.dp,
                                if (esCorrecta && revelar.value > 0f) Acento.copy(alpha = revelar.value) else Color.White.copy(alpha = 0.15f),
                                RoundedCornerShape(18.dp),
                            )
                            .reflejo({ if (respuesta < 0) (brillo.value * 1.4f - i * 0.12f) else 0f }, 0.16f)
                            .clickable(enabled = respuesta < 0, onClickLabel = "Elegir") { responder(i) }
                            .padding(10.dp)
                            .semantics(mergeDescendants = true) {
                                if (respuesta >= 0) contentDescription = "${c.titulo}, ${c.artista}. ${if (esCorrecta) "Correcta" else if (elegida) "Tu respuesta, incorrecta" else ""}"
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(26.dp).clip(CircleShape).border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Text("ABCD"[i].toString(), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        Spacer(Modifier.width(10.dp))
                        PortadaRecap(c.uri, c.titulo, 46.dp, if (esCorrecta && respuesta >= 0) Modifier.compartido("top1-portada") else Modifier, lado = 96)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.titulo, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(c.artista, color = TextoSecRecap, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (esCorrecta && revelar.value > 0f) CheckDibujado(revelar.value)
                        if (elegida && !esCorrecta) Icon(Iconos.Cerrar, null, Modifier.size(20.dp), tint = Color.White)
                    }
                    if (esCorrecta && elegida) Chispas(chispas.value, Modifier.matchParentSize().graphicsLayer { scaleX = 1.4f; scaleY = 2.4f })
                }
            }
        }
        if (respuesta >= 0) {
            Spacer(Modifier.height(16.dp))
            val acierto = respuesta == iCorrecta
            Aparece(0, paso = 0) {
                Text(
                    if (acierto) "¡Exacto! Sonó ${r.topCanciones.first().veces} veces." else "Era «${correcta.titulo}»: sonó ${r.topCanciones.first().veces} veces.",
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(14.dp))
            Aparece(1, paso = 120) {
                Button(
                    onClick = alSeguir, Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF1B1B1F)),
                ) { Text("Ver mi top  →", fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

// =====================================================================
// 4. Top canciones
// =====================================================================

@Composable
internal fun TarjetaCanciones(r: Recap, sonando: String?) {
    val ctx = LocalContext.current.applicationContext
    val uno = r.topCanciones.first()
    val halo by produceState<Color?>(null, uno.cancion.uri) { value = ColorPortada.deUri(ctx, uno.cancion.uri) }
    val entrada = remember { Animatable(0.85f) }
    LaunchedEffect(Unit) { delay(ms(RETRASO_ENTRADA).toLong()); entrada.animateTo(1f, resorte(0.6f, Spring.StiffnessLow)) }
    val luz = ((entrada.value - 0.85f) / 0.15f).coerceIn(0f, 1f)
    Column(Modifier.fillMaxSize()) {
        Aparece(0) { Antetitulo("Tus canciones") }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            // Halo del color de la carátula (o del acento) detrás del #1.
            Box(
                Modifier.size(280.dp).graphicsLayer { alpha = luz }
                    .background(Brush.radialGradient(listOf((halo ?: Acento).copy(alpha = 0.55f), Color.Transparent))),
            )
            Box(Modifier.graphicsLayer { scaleX = entrada.value; scaleY = entrada.value; shadowElevation = 24f; shape = RoundedCornerShape(20.dp); clip = false }) {
                PortadaRecap(uno.cancion.uri, uno.cancion.titulo, 180.dp, Modifier.compartido("top1-portada"), esquina = 20.dp, lado = 512)
                Text(
                    "#1", Modifier.align(Alignment.TopStart).padding(8.dp).clip(RoundedCornerShape(10.dp)).background(Acento).padding(horizontal = 8.dp, vertical = 2.dp),
                    color = Color(0xFF1B1B1F), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Aparece(1) {
            Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(uno.cancion.titulo, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${uno.cancion.artista} · ${uno.veces} veces", color = TextoSecRecap, maxLines = 1, overflow = TextOverflow.Ellipsis, style = Tnum)
                    if (sonando == uno.cancion.uri) { Spacer(Modifier.width(8.dp)); MiniEcualizador() }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        r.topCanciones.drop(1).take(4).forEachIndexed { i, p ->
            FilaRanking(
                orden = 2 + i, puesto = i + 2, fraccion = p.veces.toFloat() / uno.veces.coerceAtLeast(1), paso = 85,
                imagen = { PortadaRecap(p.cancion.uri, p.cancion.titulo, 44.dp, lado = 96) },
                titulo = p.cancion.titulo, subtitulo = p.cancion.artista,
                valor = { a -> "${(p.veces * a).toInt()}×" },
            )
        }
    }
}

/**
 * Fila del 2.º al 5.º: entra deslizándose con su número, y debajo una línea fina proporcional al #1 que se llena
 * mientras el valor sube.
 */
@Composable
private fun FilaRanking(
    orden: Int, puesto: Int, fraccion: Float, paso: Int, imagen: @Composable () -> Unit,
    titulo: String, subtitulo: String?, valor: (Float) -> String,
) {
    val llenado = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(ms(RETRASO_ENTRADA + paso * orden + 200).toLong()); llenado.animateTo(1f, tween(ms(520), easing = EaseOutCubic)) }
    Aparece(orden, paso = paso, desplazamiento = 16.dp) {
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics(mergeDescendants = true) { contentDescription = "$puesto. $titulo, ${valor(1f)}" }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("$puesto", Modifier.width(28.dp), color = Acento, fontSize = 20.sp, fontWeight = FontWeight.Bold, style = Tnum)
                imagen()
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(titulo, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (subtitulo != null) Text(subtitulo, color = TextoSecRecap, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(valor(llenado.value), color = TextoSecRecap, fontSize = 13.sp, style = Tnum)
            }
            Spacer(Modifier.height(6.dp))
            Box(Modifier.padding(start = 28.dp).fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.08f))) {
                Box(Modifier.fillMaxWidth(fraccion.coerceIn(0f, 1f) * llenado.value).fillMaxHeight().background(Acento.copy(alpha = 0.8f)))
            }
        }
    }
}

// =====================================================================
// 5. Top artistas
// =====================================================================

@Composable
internal fun TarjetaArtistas(r: Recap) {
    val (uno, ms) = r.topArtistas.first()
    val pct = porcentaje(ms, r.totalMs)
    val respaldo = r.topCanciones.firstOrNull { p -> p.cancion.artistas.any { dev.arranque.musica.domain.Artistas.clave(it) == dev.arranque.musica.domain.Artistas.clave(uno) } }?.cancion?.uri
    val entrada = remember { Animatable(0.8f) }
    val arco = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(ms(RETRASO_ENTRADA).toLong())
        launch { entrada.animateTo(1f, resorte(0.55f, Spring.StiffnessLow)) }
        delay(ms(200).toLong())
        arco.animateTo(pct / 100f, tween(ms(800), easing = EaseOutCubic))
    }
    Column(Modifier.fillMaxSize()) {
        Aparece(0) { Antetitulo("Tu artista número 1") }
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().graphicsLayer { scaleX = entrada.value; scaleY = entrada.value }, contentAlignment = Alignment.Center) {
            // Anillo con sentido: el arco es exactamente su parte de tu tiempo.
            Canvas(Modifier.size(196.dp)) {
                val grosor = 7.dp.toPx()
                val arcoTam = Size(size.width - grosor, size.height - grosor)
                val tl = Offset(grosor / 2, grosor / 2)
                drawArc(Color.White.copy(alpha = 0.15f), -90f, 360f, false, tl, arcoTam, style = Stroke(grosor))
                drawArc(Acento, -90f, 360f * arco.value, false, tl, arcoTam, style = Stroke(grosor, cap = StrokeCap.Round))
            }
            AvatarRecap(uno, 168.dp, respaldo = respaldo, kenBurns = true)
        }
        Spacer(Modifier.height(14.dp))
        Aparece(1) {
            Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(uno, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    "${formatearDuracionLarga(ms)} · el ${(arco.value * 100).toInt()} % de tu tiempo",
                    style = Tnum, color = TextoSecRecap, textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { contentDescription = "${formatearDuracionLarga(ms)}, el $pct % de tu tiempo" },
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        r.topArtistas.drop(1).take(4).forEachIndexed { i, (a, t) ->
            FilaRanking(
                orden = 2 + i, puesto = i + 2, fraccion = t.toFloat() / ms.coerceAtLeast(1), paso = 80,
                imagen = { AvatarRecap(a, 40.dp) }, titulo = a, subtitulo = null,
                valor = { f -> formatearDuracionLarga((t * f).toLong()) },
            )
        }
    }
}

// =====================================================================
// 6. Carrera de artistas
// =====================================================================

@Composable
internal fun TarjetaCarrera(r: Recap) {
    val meses = r.carrera
    val finales = meses.last().acumulado.map { it.first }
    val colores = remember(r) { finales.mapIndexed { i, n -> n to Tintes[i % Tintes.size] }.toMap() }
    val paso = remember(r) { Animatable(0f) }
    var vuelta by remember { mutableIntStateOf(0) }
    var terminada by remember { mutableStateOf(false) }
    LaunchedEffect(r, vuelta) {
        terminada = false
        paso.snapTo(0f)
        delay(ms(RETRASO_ENTRADA + 350).toLong()) // pausa en el primer mes para ubicar los nombres
        // Arranca con decisión y frena suave al llegar al último mes.
        paso.animateTo((meses.size - 1).toFloat(), tween(ms((750 * (meses.size - 1)).coerceIn(2500, 9000)), easing = CubicBezierEasing(0.3f, 0f, 0.2f, 1f)))
        terminada = true
    }
    val i = paso.value.toInt().coerceIn(0, meses.lastIndex)
    val j = (i + 1).coerceAtMost(meses.lastIndex)
    val frac = paso.value - i
    val a = meses[i].acumulado.toMap()
    val b = meses[j].acumulado.toMap()
    val valores = finales.map { n -> n to ((a[n] ?: 0L) + ((b[n] ?: 0L) - (a[n] ?: 0L)) * frac).toLong() }
    val orden = valores.sortedWith(compareByDescending<Pair<String, Long>> { it.second }.thenBy { finales.indexOf(it.first) }).map { it.first }
    val maximo = valores.maxOf { it.second }.coerceAtLeast(1L)
    val mesActual = if (frac > 0.5f) j else i
    val mes = meses[mesActual].mes

    // Quién más puestos subió entre el primer mes con escucha y el final.
    val resumen = remember(r) {
        val inicio = meses.firstOrNull { m -> m.acumulado.any { it.second > 0 } } ?: meses.first()
        val rangoIni = inicio.acumulado.sortedWith(compareByDescending<Pair<String, Long>> { it.second }.thenBy { finales.indexOf(it.first) }).map { it.first }
        val subida = finales.map { n -> n to (rangoIni.indexOf(n) - finales.indexOf(n)) }.maxByOrNull { it.second }
        if (subida != null && subida.second > 0) "${subida.first} subió ${subida.second} ${if (subida.second == 1) "puesto" else "puestos"}"
        else "${finales.first()} lideró de principio a fin"
    }

    Column(Modifier.fillMaxSize()) {
        Antetitulo("La carrera de tus artistas")
        Spacer(Modifier.height(6.dp))
        Titular("${nombreMesCorto(mes.monthValue).uppercase()} ${mes.year}", 40.sp, Modifier.semantics { contentDescription = "Carrera de artistas mes a mes. Al final gana ${finales.first()}." })
        Spacer(Modifier.height(18.dp))
        val alto = 56.dp
        Box(Modifier.fillMaxWidth().height(alto * finales.size)) {
            valores.forEach { (nombre, v) ->
                val puesto = orden.indexOf(nombre)
                val y by animateDpAsState(alto * puesto, resorte(0.82f, Spring.StiffnessMediumLow), label = "carril")
                val objetivoY = alto * puesto
                // Destello al ganar un puesto.
                val destello = remember { Animatable(0f) }
                val previo = remember { intArrayOf(puesto) }
                LaunchedEffect(puesto) {
                    if (puesto < previo[0]) { destello.snapTo(1f); destello.animateTo(0f, tween(ms(600))) }
                    previo[0] = puesto
                }
                val color = colores[nombre] ?: Acento
                // Carril de alto fijo; quien sube va por encima para que los nombres nunca se monten.
                Column(Modifier.fillMaxWidth().height(alto).offset(y = y).zIndex(if (objetivoY < y) 2f else 1f)) {
                    Text(nombre, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.fillMaxWidth((v.toFloat() / maximo * 0.70f).coerceAtLeast(0.02f)).height(20.dp).clip(RoundedCornerShape(10.dp))
                                .background(lerpColor(color.copy(alpha = if (puesto == 0) 1f else 0.75f), Color.White, destello.value * 0.7f)),
                        )
                        Spacer(Modifier.width(6.dp))
                        AvatarRecap(nombre, 24.dp, acento = color)
                        Spacer(Modifier.width(6.dp))
                        Text("${conMiles(v / 60_000)} min", color = TextoSecRecap, fontSize = 12.sp, maxLines = 1, style = Tnum)
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        // Tira de meses: se ilumina el mes en curso.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            meses.forEachIndexed { k, m ->
                val activo = k == mesActual
                Text(
                    nombreMesCorto(m.mes.monthValue).take(1).uppercase(), color = if (activo) Acento else Color.White.copy(alpha = if (k < mesActual) 0.7f else 0.3f),
                    fontWeight = if (activo) FontWeight.ExtraBold else FontWeight.Normal, fontSize = if (activo) 15.sp else 12.sp,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Aparece(0, visible = terminada, paso = 0) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(resumen, Modifier.weight(1f), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = { vuelta++ }) {
                    Icon(Iconos.Repetir2, null, Modifier.size(18.dp), tint = Color.White)
                    Spacer(Modifier.width(6.dp))
                    Text("Repetir", color = Color.White)
                }
            }
        }
    }
}

internal fun lerpColor(a: Color, b: Color, t: Float): Color = androidx.compose.ui.graphics.lerp(a, b, t.coerceIn(0f, 1f))

// =====================================================================
// 7. Géneros (burbujas)
// =====================================================================

/**
 * Coloca círculos sin solaparse, lo más cerca posible del centro (el mayor en medio). Devuelve centros y radios en unidades.
 * La distancia horizontal cuenta el doble: así el racimo crece hacia arriba y abajo, que es donde la tarjeta tiene sitio.
 */
private fun empaquetar(radios: List<Float>): List<Pair<Offset, Float>> {
    fun coste(p: Offset) = sqrt(p.x * p.x * 4f + p.y * p.y)
    val puestos = ArrayList<Pair<Offset, Float>>()
    val hueco = 0.06f
    for ((k, rad) in radios.withIndex()) {
        if (k == 0) { puestos += Offset.Zero to rad; continue }
        var mejor: Offset? = null
        for ((c, rc) in puestos) for (g in 0 until 36) {
            val ang = g * 10.0 * PI / 180 + k * 0.7
            val d = rc + rad + hueco
            val p = Offset(c.x + (cos(ang) * d).toFloat(), c.y + (sin(ang) * d).toFloat())
            val libre = puestos.all { (o, ro) -> (p - o).getDistance() >= ro + rad + hueco * 0.9f }
            if (libre && (mejor == null || coste(p) < coste(mejor))) mejor = p
        }
        puestos += (mejor ?: Offset(0f, 2f * k)) to rad
    }
    return puestos
}

@Composable
internal fun TarjetaGeneros(r: Recap) {
    val top = r.topGeneros.take(5)
    val total = r.topGeneros.sumOf { it.second }
    val (uno, msUno) = top.first()
    val radios = remember(r) { top.map { sqrt(it.second.toFloat() / total.coerceAtLeast(1)) } }
    val sitio = remember(r) { empaquetar(radios) }
    val t = rememberInfiniteTransition(label = "flotar")
    val fase by t.bucle(0f, (2 * PI).toFloat(), 4200, "fase", LinearEasing)
    val entradas = remember(r) { top.map { Animatable(0f) } }
    LaunchedEffect(r) {
        entradas.forEachIndexed { k, a -> launch { delay(ms(RETRASO_ENTRADA + 200 + 90 * k).toLong()); a.animateTo(1f, resorte(0.62f, Spring.StiffnessLow)) } }
    }
    val densidad = LocalDensity.current
    Column(Modifier.fillMaxSize()) {
        Aparece(0) { Antetitulo("Tus géneros") }
        Spacer(Modifier.height(8.dp))
        Aparece(1) { Titular("El ${porcentaje(msUno, total)} % de tu año sonó a $uno", 32.sp) }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).padding(vertical = 12.dp)) {
            // Se escala el empaquetado para que quepa en el hueco disponible.
            val minX = sitio.minOf { it.first.x - it.second }; val maxX = sitio.maxOf { it.first.x + it.second }
            val minY = sitio.minOf { it.first.y - it.second }; val maxY = sitio.maxOf { it.first.y + it.second }
            val anchoPx = with(densidad) { maxWidth.toPx() }; val altoPx = with(densidad) { maxHeight.toPx() }
            val escala = minOf(anchoPx / (maxX - minX), altoPx / (maxY - minY)) * 0.96f
            val centro = Offset(anchoPx / 2 - (minX + maxX) / 2 * escala, altoPx / 2 - (minY + maxY) / 2 * escala)
            top.forEachIndexed { k, (g, v) ->
                val (c, rad) = sitio[k]
                val e = entradas[k].value
                val radioPx = rad * escala
                val flota = with(densidad) { 4.dp.toPx() } * sin(fase + k * 1.3f)
                val pos = Offset(centro.x + c.x * escala * e, centro.y + c.y * escala * e + flota)
                val tam = with(densidad) { (radioPx * 2).toDp() }
                val color = Tintes[k % Tintes.size]
                Box(
                    Modifier.offset { androidx.compose.ui.unit.IntOffset((pos.x - radioPx).toInt(), (pos.y - radioPx).toInt()) }
                        .size(tam).graphicsLayer { scaleX = e; scaleY = e; alpha = e.coerceIn(0f, 1f) }
                        .clip(CircleShape).background(Brush.radialGradient(listOf(color.copy(alpha = 0.95f), color.copy(alpha = 0.55f))))
                        .semantics(mergeDescendants = true) { contentDescription = "$g, ${porcentaje(v, total)} %" },
                    contentAlignment = Alignment.Center,
                ) {
                    val grande = tam > 90.dp
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(g, color = Color(0xFF1B1B1F), fontWeight = FontWeight.ExtraBold, fontSize = if (grande) 20.sp else 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 6.dp))
                        Text("${porcentaje(v, total)} %", color = Color(0xFF1B1B1F).copy(alpha = 0.8f), fontSize = if (grande) 15.sp else 11.sp, style = Tnum)
                    }
                }
            }
        }
        Text("Calculado sobre las pistas con género en la etiqueta.", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
    }
}
