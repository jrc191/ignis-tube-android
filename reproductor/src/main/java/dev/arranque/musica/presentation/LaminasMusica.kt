package dev.arranque.musica.presentation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.arranque.musica.domain.Artistas
import dev.arranque.musica.domain.Recap
import dev.arranque.musica.domain.albumConocido
import dev.arranque.musica.domain.conMiles
import dev.arranque.musica.domain.formatearDuracionLarga
import dev.arranque.musica.domain.nombreMes
import dev.arranque.musica.domain.nombreMesCorto
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

/** El resumen de un mes (y no de un año). */
internal val Recap.esMes: Boolean get() = !rango.titulo.endsWith("en música")
/** «este año», «este mes». */
internal val Recap.tramo: String get() = if (esMes) "mes" else "año"

/** Una canción del artista entre las más escuchadas, para usar su portada si no hay foto. */
private fun Recap.portadaDe(artista: String): String? {
    val k = Artistas.clave(artista)
    return topCanciones.firstOrNull { p -> p.cancion.artistas.any { Artistas.clave(it) == k } }?.cancion?.uri
}

/** Las canciones más escuchadas, una por disco, para no repetir la misma portada. */
internal fun Recap.portadasDistintas() = topCanciones.map { it.cancion }.distinctBy { it.albumConocido?.let { a -> a to it.artista } ?: it.uri }

// ---------- Portada ----------

@Composable
internal fun LaminaPortada(r: Recap) {
    val fin = LocalDate.ofEpochDay(r.rango.hasta)
    val portadas = remember(r) { r.portadasDistintas() }
    Surcos(Offset(0.5f, 0.66f), 0.55f)
    Lamina {
        Aparece(0) { Frase("Tu", tam = 34.sp) }
        Aparece(1) { Gigante(if (r.esMes) nombreMes(fin.monthValue) else "${fin.year}", maximo = 200.sp) }
        Aparece(2) { Frase(if (r.esMes) "de ${fin.year}, en música" else "en música", tam = 34.sp) }
        if (r.incompleto && r.primerDiaHistorial >= 0) Aparece(3, Modifier.padding(top = 10.dp)) {
            Nota("Desde el ${fechaLarga(LocalDate.ofEpochDay(r.primerDiaHistorial))}, cuando empezó tu historial.", tam = 14.sp)
        }
        // Las tres más escuchadas, en abanico, sobre el centro de los surcos.
        Box(Modifier.fillMaxWidth().weight(1f).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
            val puestos = listOf(Triple(2, 88.dp, 13f), Triple(1, (-88).dp, -13f), Triple(0, 0.dp, 0f))
            for ((i, x, giro) in puestos) {
                val c = portadas.getOrNull(i) ?: continue
                val e = remember { Animatable(0f) }
                LaunchedEffect(Unit) { delay(ms(RETRASO_ENTRADA + 350 + (2 - i) * 120).toLong()); e.animateTo(1f, resorte(0.62f, Spring.StiffnessLow)) }
                PortadaLamina(
                    c.uri, c.titulo,
                    Modifier.offset(x = x * e.value, y = if (i == 0) 0.dp else 18.dp)
                        .graphicsLayer { rotationZ = giro * e.value; val s = 0.7f + 0.3f * e.value; scaleX = s; scaleY = s; alpha = e.value.coerceIn(0f, 1f) }
                        .shadow(18.dp, RoundedCornerShape(14.dp)).size(if (i == 0) 178.dp else 138.dp).clip(RoundedCornerShape(14.dp)),
                    lado = 512,
                )
            }
        }
        Aparece(6, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 6.dp)) { Nota("Toca para avanzar. Mantén pulsado para parar.", tam = 14.sp) }
    }
}

// ---------- Minutos ----------

/** Lo escuchado en cada barra del dibujo: por días en un tramo corto, por semanas en uno largo, desde que hay historial. */
private fun barrasDeTiempo(r: Recap): Pair<List<Long>, Boolean> {
    val sobra = (r.primerDiaHistorial - r.rango.desde).coerceIn(0, (r.msPorDiaTramo.size - 1).coerceAtLeast(0).toLong()).toInt()
    val dias = r.msPorDiaTramo.drop(sobra)
    return if (dias.size <= 62) dias to true else dias.chunked(7) { it.sum() } to false
}

@Composable
internal fun LaminaMinutos(r: Recap) {
    val e = LocalEsquema.current
    val haptica = LocalHapticFeedback.current
    val (barras, porDias) = remember(r) { barrasDeTiempo(r) }
    val maximo = (barras.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val record = barras.indexOf(barras.maxOrNull() ?: 0L)
    val sube = alEntrar(300, 1100)
    val dias = r.totalMs / 86_400_000.0
    // El dibujo va de lado a lado y apoyado en el borde de abajo.
    Box(Modifier.fillMaxSize()) {
        Canvas(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.40f)
                .semantics { contentDescription = "Tu escucha ${if (porDias) "día a día" else "semana a semana"}" },
        ) {
            val n = barras.size.coerceAtLeast(1)
            val ancho = size.width / n
            val hueco = if (n > 40) ancho * 0.18f else ancho * 0.12f
            barras.forEachIndexed { i, v ->
                // Suben en ola, de izquierda a derecha.
                val f = ((sube.value * 1.6f) - 0.6f * i / n).coerceIn(0f, 1f)
                val alto = (size.height * v / maximo * f).coerceAtLeast(3.dp.toPx())
                drawRect(if (i == record) e.a else e.tinta, Offset(i * ancho + hueco / 2, size.height - alto), Size(ancho - hueco, alto))
            }
        }
    }
    Lamina {
        Aparece(0) { Frase("Has escuchado") }
        GiganteQueCuenta(r.minutos) { haptica.vibrar(HapticFeedbackType.Confirm) }
        Aparece(1) { Frase("minutos de música") }
        Spacer(Modifier.height(14.dp))
        Aparece(2) {
            val comparado = if (r.totalAnteriorMs > 0) porcentaje(r.totalMs - r.totalAnteriorMs, r.totalAnteriorMs).let {
                if (it >= 0) " Un $it % más ${r.rango.textoAnterior}." else " Un ${-it} % menos ${r.rango.textoAnterior}."
            } else ""
            val horas = r.totalMs / 3_600_000
            Nota((if (dias >= 1.5) "Son ${unDecimal(dias)} días enteros sin parar." else "Son ${formatearDuracionLarga(r.totalMs)}${if (horas >= 1) " sin parar" else ""}.") + comparado)
        }
        Spacer(Modifier.height(22.dp))
        Aparece(3) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Dato(conMiles(r.reproducciones.toLong()), if (r.reproducciones == 1) "reproducción" else "reproducciones", Modifier.weight(1.25f))
                Dato(conMiles(r.cancionesDistintas.toLong()), if (r.cancionesDistintas == 1) "canción" else "canciones", Modifier.weight(1f))
                Dato(conMiles(r.artistasDistintos.toLong()), if (r.artistasDistintos == 1) "artista" else "artistas", Modifier.weight(0.9f))
            }
        }
    }
}

internal fun unDecimal(v: Double) = String.format(java.util.Locale.ROOT, "%.1f", v).replace('.', ',').removeSuffix(",0")

// ---------- Pregunta ----------

@Composable
internal fun LaminaPregunta(r: Recap, respuesta: Int, alResponder: (Int) -> Unit, alSeguir: () -> Unit) {
    val e = LocalEsquema.current
    val haptica = LocalHapticFeedback.current
    val correcta = r.topCanciones.first()
    // Opciones fijas para este resumen (no cambian al volver a la lámina): la 1.ª y otras del top, mezcladas.
    val opciones = remember(r) { (listOf(correcta) + r.topCanciones.drop(1).take(3)).shuffled(java.util.Random(r.rango.desde)) }
    val iCorrecta = opciones.indexOf(correcta)
    val revelar = remember { Animatable(if (respuesta >= 0) 1f else 0f) }
    val sacudida = remember { Animatable(0f) }
    val ambito = rememberCoroutineScope()
    val densidad = LocalDensity.current
    fun responder(i: Int) {
        alResponder(i)
        ambito.launch {
            if (i == iCorrecta) haptica.vibrar(HapticFeedbackType.Confirm)
            else {
                haptica.vibrar(HapticFeedbackType.Reject)
                val d = with(densidad) { 8.dp.toPx() }
                if (Ajustes.animaciones) sacudida.animateTo(0f, keyframes { durationMillis = ms(300); d at ms(40); -d at ms(110); d * 0.6f at ms(180); -d * 0.3f at ms(240); 0f at ms(300) })
            }
            revelar.animateTo(1f, tween(ms(520), easing = EaseOutQuint))
        }
    }
    Lamina {
        Aparece(0) { Frase("¿Cuál ha sido tu canción del ${r.tramo}?", tam = 38.sp) }
        Spacer(Modifier.height(20.dp))
        // Dos por dos: se elige por la portada, como al buscar un disco.
        Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            opciones.chunked(2).forEachIndexed { fila, dos ->
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    dos.forEachIndexed { col, p ->
                        val i = fila * 2 + col
                        val esCorrecta = i == iCorrecta
                        val elegida = respuesta == i
                        Aparece(1 + i, Modifier.weight(1f), paso = 80) {
                            Column(
                                Modifier.fillMaxSize()
                                    .graphicsLayer {
                                        translationX = if (elegida && !esCorrecta) sacudida.value else 0f
                                        alpha = if (respuesta >= 0 && !esCorrecta) 1f - 0.62f * revelar.value else 1f
                                    }
                                    .clip(RoundedCornerShape(18.dp))
                                    .drawBehind {
                                        drawRect(e.tinta.copy(alpha = 0.10f))
                                        // La correcta se llena desde abajo.
                                        if (esCorrecta && respuesta >= 0) drawRect(e.a, Offset(0f, size.height * (1f - revelar.value)), Size(size.width, size.height * revelar.value))
                                    }
                                    // Ya respondida, el toque es para pasar de lámina.
                                    .then(if (respuesta < 0) Modifier.clickable(onClickLabel = "Elegir") { responder(i) } else Modifier)
                                    .semantics(mergeDescendants = true) {
                                        if (respuesta >= 0) contentDescription = "${p.cancion.titulo}, ${p.cancion.artista}. ${if (esCorrecta) "Es la correcta" else if (elegida) "Tu respuesta, no es" else ""}"
                                    },
                            ) {
                                PortadaLamina(p.cancion.uri, p.cancion.titulo, Modifier.fillMaxWidth().weight(1f), lado = 400)
                                val letra = if (esCorrecta && respuesta >= 0 && revelar.value > 0.4f) e.fondo else e.tinta
                                Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                    Text(p.cancion.titulo, color = letra, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(p.cancion.artista, color = letra.copy(alpha = 0.75f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    if (dos.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        // El sitio de la respuesta está siempre: nada se mueve al elegir.
        Box(Modifier.fillMaxWidth().height(118.dp).padding(top = 16.dp)) {
            if (respuesta >= 0) Aparece(0, paso = 0) {
                Column {
                    Text(
                        if (respuesta == iCorrecta) "¡Esa es! Ha sonado ${correcta.veces} veces." else "Era «${correcta.cancion.titulo}», con ${correcta.veces} veces.",
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = e.tinta, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = alSeguir, Modifier.fillMaxWidth().height(52.dp), colors = ButtonDefaults.buttonColors(containerColor = e.a, contentColor = e.fondo)) {
                        Text("Ver mis canciones", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
            } else Aparece(5) { Nota("Elige una portada.") }
        }
    }
}

// ---------- Canciones ----------

@Composable
internal fun LaminaCanciones(r: Recap, sonando: String?) {
    val e = LocalEsquema.current
    val uno = r.topCanciones.first()
    val zoom = remember { Animatable(1.12f) }
    LaunchedEffect(Unit) { zoom.animateTo(1f, tween(ms(2200), easing = EaseOutQuint)) }
    val resto = r.topCanciones.drop(1).take(4)
    Column(Modifier.fillMaxSize()) {
        // La portada de la n.º 1, de borde a borde, y su nombre encima del corte.
        Box(Modifier.fillMaxWidth().weight(if (resto.isEmpty()) 1f else 0.54f)) {
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(0.dp))) {
                PortadaLamina(uno.cancion.uri, uno.cancion.titulo, Modifier.fillMaxSize().graphicsLayer { scaleX = zoom.value; scaleY = zoom.value }, lado = 900)
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to e.fondo.copy(alpha = 0.62f), 0.24f to Color.Transparent, 0.42f to Color.Transparent, 0.86f to e.fondo.copy(alpha = 0.94f), 1f to e.fondo)))
            Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 24.dp)) {
                Aparece(0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Frase("Tu canción del ${r.tramo}", tam = 18.sp, color = e.a)
                        if (sonando == uno.cancion.uri) { Spacer(Modifier.width(10.dp)); MiniEcualizador(color = e.a) }
                    }
                }
                Aparece(1) { Gigante(uno.cancion.titulo, maximo = 76.sp, minimo = 36.sp) }
                Aparece(2) { Nota("${uno.cancion.artista}. Ha sonado ${uno.veces} ${if (uno.veces == 1) "vez" else "veces"}.") }
            }
        }
        if (resto.isNotEmpty()) Column(Modifier.fillMaxWidth().weight(0.46f).navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 44.dp)) {
            resto.forEachIndexed { i, p ->
                Aparece(3 + i, Modifier.weight(1f), paso = 85) {
                    Row(Modifier.fillMaxSize().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 2}", Modifier.width(38.dp), color = e.tinta, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope, style = Tnum)
                        PortadaLamina(p.cancion.uri, p.cancion.titulo, Modifier.size(52.dp).clip(RoundedCornerShape(8.dp)), lado = 128)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.cancion.titulo, color = e.tinta, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(p.cancion.artista, color = e.suave, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.width(10.dp))
                        Text("${p.veces}", color = e.tinta, fontSize = 17.sp, fontWeight = FontWeight.Bold, style = Tnum)
                        Text(if (p.veces == 1) " vez" else " veces", color = e.suave, fontSize = 13.sp)
                    }
                }
            }
            // Con pocas canciones, las filas no se estiran.
            if (resto.size < 4) Spacer(Modifier.weight((4 - resto.size).toFloat()))
        }
    }
}

// ---------- Artistas ----------

@Composable
internal fun LaminaArtistas(r: Recap) {
    val e = LocalEsquema.current
    val (uno, ms1) = r.topArtistas.first()
    val entra = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(ms(RETRASO_ENTRADA).toLong()); entra.animateTo(1f, resorte(0.8f, Spring.StiffnessVeryLow)) }
    val resto = r.topArtistas.drop(1).take(4)
    Lamina {
        Aparece(0) { Frase("Tu artista del ${r.tramo}") }
        Spacer(Modifier.height(14.dp))
        // Un arco con su foto y, al lado, el puesto: tan alto como quede.
        Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.Bottom) {
            Text(
                "1", Modifier.weight(0.34f).graphicsLayer { translationY = size.height * 0.13f + (1f - entra.value) * 80.dp.toPx(); alpha = entra.value.coerceIn(0f, 1f) }.clearAndSetSemantics { },
                color = e.a, fontSize = 230.sp, lineHeight = 230.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible,
            )
            FotoLamina(
                uno,
                Modifier.weight(0.66f).fillMaxHeight().graphicsLayer { translationY = (1f - entra.value) * 60.dp.toPx() }
                    .clip(RoundedCornerShape(topStart = 400.dp, topEnd = 400.dp, bottomStart = 20.dp, bottomEnd = 20.dp)),
                respaldo = r.portadaDe(uno), lado = 700,
            )
        }
        Spacer(Modifier.height(14.dp))
        Aparece(1) { Gigante(uno, maximo = 84.sp, minimo = 36.sp) }
        Aparece(2) { Nota("${formatearDuracionLarga(ms1)}, el ${porcentaje(ms1, r.totalMs)} % de tu tiempo.", color = e.tinta) }
        if (resto.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                resto.forEachIndexed { i, (a, t) ->
                    Aparece(3 + i, Modifier.weight(1f), paso = 90) {
                        Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "${i + 2}. $a, ${formatearDuracionLarga(t)}" }) {
                            FotoLamina(a, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)), respaldo = r.portadaDe(a))
                            Spacer(Modifier.height(6.dp))
                            Text("${i + 2}. $a", color = e.tinta, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                repeat(4 - resto.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

// ---------- Disco ----------

@Composable
internal fun LaminaDisco(r: Recap) {
    val e = LocalEsquema.current
    val (album, artista, t) = r.topAlbumes.first()
    fun portada(a: Triple<String, String, Long>) = r.portadaAlbum[a.first + "\u0000" + a.second]
    val sale = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(ms(RETRASO_ENTRADA + 450).toLong()); sale.animateTo(1f, tween(ms(1300), easing = EaseOutQuint)) }
    val vueltas = rememberInfiniteTransition(label = "disco")
    val giro by vueltas.bucle(0f, 360f, 4_000, "giro", LinearEasing)
    val resto = r.topAlbumes.drop(1).take(3)
    Lamina {
        Aparece(0) { Frase("El disco al que más has vuelto") }
        // La funda y el disco, que asoma y da vueltas.
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).padding(vertical = 18.dp).clearAndSetSemantics { }, contentAlignment = Alignment.CenterStart) {
            val lado = minOf(maxWidth * 0.72f, maxHeight)
            Canvas(Modifier.offset(x = (maxWidth - lado * 0.96f) * sale.value).size(lado * 0.96f).graphicsLayer { rotationZ = giro + sale.value * 200f }) {
                val radio = size.minDimension / 2
                drawCircle(e.tinta)
                for (k in 0 until 9) drawCircle(e.fondo.copy(alpha = 0.16f), radio * (0.94f - k * 0.058f), style = Stroke(1.dp.toPx()))
                // Un brillo, para que se vea girar.
                drawArc(e.fondo.copy(alpha = 0.14f), 20f, 26f, true); drawArc(e.fondo.copy(alpha = 0.14f), 200f, 26f, true)
                drawCircle(e.a, radio * 0.36f); drawCircle(e.fondo, radio * 0.045f)
            }
            Aparece(1) { PortadaLamina(portada(r.topAlbumes.first()), album, Modifier.shadow(16.dp, RoundedCornerShape(6.dp)).size(lado).clip(RoundedCornerShape(6.dp)), lado = 700) }
        }
        Aparece(2) { Gigante(album, maximo = 72.sp, minimo = 34.sp) }
        Aparece(3) { Nota("$artista. ${formatearDuracionLarga(t)} sonando.", color = e.tinta) }
        if (resto.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            resto.forEachIndexed { i, a ->
                Aparece(4 + i, paso = 85) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                        PortadaLamina(portada(a), a.first, Modifier.size(46.dp).clip(RoundedCornerShape(5.dp)), lado = 128)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.first, color = e.tinta, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(a.second, color = e.suave, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(formatearDuracionLarga(a.third), color = e.tinta, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, style = Tnum)
                    }
                }
            }
        }
    }
}

// ---------- La carrera de los artistas ----------

@Composable
internal fun LaminaCarrera(r: Recap) {
    val e = LocalEsquema.current
    // Desde el primer mes con música: los de antes estarían vacíos.
    val meses = remember(r) { r.carrera.dropWhile { m -> m.acumulado.all { it.second <= 0 } } }
    val finales = meses.last().acumulado.map { it.first }
    val paso = remember(r) { Animatable(0f) }
    var terminada by remember { mutableStateOf(false) }
    LaunchedEffect(r) {
        delay(ms(RETRASO_ENTRADA + 500).toLong()) // en el primer mes, para ubicar los nombres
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
    val mes = meses[if (frac > 0.5f) j else i].mes
    // Quién más puestos subió entre el primer mes y el final.
    val resumen = remember(r) {
        val inicio = meses.first().acumulado.sortedWith(compareByDescending<Pair<String, Long>> { it.second }.thenBy { finales.indexOf(it.first) }).map { it.first }
        val subida = finales.map { n -> n to (inicio.indexOf(n) - finales.indexOf(n)) }.maxByOrNull { it.second }
        if (subida != null && subida.second > 0) "${subida.first} ha subido ${subida.second} ${if (subida.second == 1) "puesto" else "puestos"}."
        else "${finales.first()} ha ido primero de principio a fin."
    }
    Lamina {
        Frase("La carrera de tus artistas")
        Gigante(nombreMes(mes.monthValue), Modifier.semantics { contentDescription = "Carrera de artistas mes a mes. Al final gana ${finales.first()}." }, maximo = 84.sp, medida = "septiembre", color = e.a)
        Spacer(Modifier.height(16.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val alto = maxHeight / 5
            valores.forEachIndexed { k, (nombre, v) ->
                val puesto = orden.indexOf(nombre)
                val y by animateDpAsState(alto * puesto, resorte(0.82f, Spring.StiffnessMediumLow), label = "carril")
                val color = e.tonos[k % e.tonos.size]
                // Quien sube va por encima, para que los nombres nunca se monten.
                Column(Modifier.fillMaxWidth().height(alto).offset(y = y).zIndex(if (alto * puesto < y) 2f else 1f), verticalArrangement = Arrangement.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(nombre, Modifier.weight(1f), color = e.tinta, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${conMiles(v / 60_000)} min", color = e.suave, fontSize = 14.sp, maxLines = 1, style = Tnum)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth((v.toFloat() / maximo).coerceIn(0.13f, 1f)).height((alto - 40.dp).coerceIn(24.dp, 52.dp)).clip(CircleShape).background(color), horizontalArrangement = Arrangement.End) {
                        FotoLamina(nombre, Modifier.fillMaxHeight().aspectRatio(1f).padding(3.dp).clip(CircleShape), respaldo = r.portadaDe(nombre))
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.height(44.dp)) { Aparece(0, visible = terminada, paso = 0) { Nota(resumen, color = e.tinta) } }
    }
}

// ---------- Géneros ----------

@Composable
internal fun LaminaGeneros(r: Recap) {
    val e = LocalEsquema.current
    val top = r.topGeneros.take(5)
    val total = r.topGeneros.sumOf { it.second }
    val entra = alEntrar(150, 1100)
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = 72.dp, bottom = 18.dp)) {
            Aparece(0) { Frase("A qué suena tu ${r.tramo}", tam = 32.sp) }
        }
        // Franjas de lado a lado: la altura es su parte, con un mínimo para que se lea el nombre.
        top.forEachIndexed { k, (g, v) ->
            val pct = porcentaje(v, total)
            val color = e.tonos[k % e.tonos.size]
            val f = ((entra.value * 1.5f) - 0.5f * k / top.size).coerceIn(0f, 1f)
            Box(
                Modifier.fillMaxWidth().weight(0.55f + v.toFloat() / top.first().second).graphicsLayer { translationX = -(1f - f) * size.width }.background(color)
                    .then(if (k == top.lastIndex) Modifier.navigationBarsPadding().padding(bottom = 30.dp) else Modifier)
                    .semantics(mergeDescendants = true) { contentDescription = "$g, $pct %" },
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Gigante(g, Modifier.weight(1f), maximo = if (k == 0) 60.sp else 38.sp, minimo = 20.sp, color = e.fondo)
                    Spacer(Modifier.width(12.dp))
                    Text("$pct %", color = e.fondo, fontSize = if (k == 0) 30.sp else 22.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, style = Tnum)
                }
            }
        }
    }
}
