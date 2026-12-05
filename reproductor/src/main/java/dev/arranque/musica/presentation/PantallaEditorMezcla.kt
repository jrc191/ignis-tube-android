package dev.arranque.musica.presentation

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.arranque.musica.domain.AjustesAudio
import dev.arranque.musica.domain.AnalisisCancion
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.EstiloTransicion
import dev.arranque.musica.domain.OrdenMezcla
import dev.arranque.musica.domain.Transicion
import dev.arranque.musica.domain.formatearTiempo
import kotlin.math.roundToInt

private val ALTO_CANCION = 64.dp
private val ALTO_TRANSICION = 48.dp

/** Tramo de cada canción que se ve en el editor: el final de la que se va y el principio de la que entra. */
private const val VENTANA_SALIDA_MS = 90_000L
private const val VENTANA_ENTRADA_MS = 60_000L

/**
 * Editor de mezcla de una lista, como el de Spotify: el orden en que suena «Reproducir mezclada», que se cambia
 * arrastrando, y entre cada pareja su transición, que se ajusta tocándola (estilo, duración, puntos de salida y entrada
 * sobre la forma de onda, y preescucha). Todo se guarda al momento; el orden de la lista no se toca.
 */
@Composable
fun PantallaEditorMezcla(listaId: Long, canciones: List<Cancion>, rep: ReproductorViewModel) {
    val estado by rep.editorMezcla.collectAsState()
    val preparando by rep.preparandoMezcla.collectAsState()
    val mensaje by rep.mensajeMezcla.collectAsState()
    val audio by rep.audio.collectAsState()
    // Al entrar, y si la lista cambia mientras tanto, se pone al día: las nuevas entran donde mejor encajan.
    val ids = remember(canciones) { canciones.map { it.id }.toSet() }
    LaunchedEffect(listaId, ids) { rep.abrirEditorMezcla(listaId, canciones) }
    DisposableEffect(Unit) { onDispose { rep.detenerPreescucha(); rep.mensajeMezcla.value = null } }
    val e = estado?.takeIf { it.listaId == listaId }
    var editando by remember { mutableStateOf<Pair<Cancion, Cancion>?>(null) }
    var confirmarRehacer by remember { mutableStateOf(false) }
    val filaPx = with(LocalDensity.current) { (ALTO_CANCION + ALTO_TRANSICION).toPx() }
    val haptica = LocalHapticFeedback.current

    LazyColumn(Modifier.fillMaxSize(), contentPadding = conInferior(PaddingValues(bottom = 8.dp))) {
        item {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text(
                    "Así suena «Reproducir mezclada». Mantén pulsada el asa de una canción para moverla y toca una transición para ajustarla. El orden de la lista no cambia.",
                    color = Paleta.TextoSec, fontSize = 13.sp,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { rep.reproducirMezclada(listaId, canciones) }, enabled = preparando == null && canciones.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = Paleta.Primario, contentColor = Paleta.SobrePrimario),
                    ) { Icon(Iconos.Reproducir, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Reproducir", fontWeight = FontWeight.Bold) }
                    OutlinedButton(onClick = { confirmarRehacer = true }, enabled = preparando == null && canciones.size > 2) {
                        Icon(Iconos.Orden, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Reordenar sola")
                    }
                }
                preparando?.let { (hechas, total) ->
                    Text(
                        if (total == 0) "Preparando…" else "Analizando tempo y tonalidad: $hechas de $total (solo la primera vez)",
                        Modifier.padding(top = 10.dp, bottom = 4.dp), fontSize = 12.sp, color = Paleta.Secundario,
                    )
                    LinearProgressIndicator(progress = { if (total == 0) 0f else hechas / total.toFloat() }, modifier = Modifier.fillMaxWidth())
                }
                if (preparando == null) mensaje?.let { Text(it, Modifier.padding(top = 8.dp), fontSize = 12.sp, color = Paleta.Secundario) }
                if (canciones.size < 2) Text("Hacen falta al menos dos canciones en la lista para mezclar.", Modifier.padding(top = 10.dp), fontSize = 13.sp, color = Paleta.TextoSec)
            }
        }
        if (e != null) {
            itemsIndexed(e.orden, key = { _, c -> c.id }) { i, c ->
                val posicion by rememberUpdatedState(i)
                val total by rememberUpdatedState(e.orden.size)
                var acumulado by remember { mutableFloatStateOf(0f) }
                var arrastrando by remember { mutableStateOf(false) }
                val anim = Animacion.COLA
                val elevacion by animateFloatAsState(if (arrastrando && anim.activa) 1f else 0f, tween(ms(140)), label = "elevar-mezcla")
                Column(
                    Modifier.then(
                        if (anim.activa && !arrastrando) Modifier.animateItem(
                            fadeInSpec = tween(ms(180)), fadeOutSpec = tween(ms(140)),
                            placementSpec = spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = IntOffset.VisibilityThreshold),
                        ) else Modifier
                    )
                        .zIndex(if (arrastrando) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (arrastrando) acumulado else 0f
                            val s = 1f + 0.02f * elevacion; scaleX = s; scaleY = s
                            shadowElevation = 12f * elevacion; shape = RoundedCornerShape(12.dp); clip = elevacion > 0f
                        }
                        .background(if (arrastrando) Paleta.Elevada else Color.Transparent),
                ) {
                    Row(
                        Modifier.fillMaxWidth().height(ALTO_CANCION).padding(start = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${i + 1}", Modifier.width(26.dp), fontSize = 12.sp, color = Paleta.TextoSec)
                        Portada(c.uri, 44.dp, lado = 96)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val datos = e.analisis[c.id]?.let { a -> listOfNotNull(a.bpm?.let { "${it.roundToInt()} BPM" }, a.camelot?.toString()) }.orEmpty()
                            Text((listOf(c.artista) + datos).joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = Paleta.TextoSec)
                        }
                        // Asa: mantener pulsado y arrastrar para cambiar el orden de la mezcla.
                        Box(
                            Modifier.size(48.dp).semantics { contentDescription = "Mover ${c.titulo} en la mezcla: mantén pulsado y arrastra" }
                                .pointerInput(Unit) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { arrastrando = true; acumulado = 0f; haptica.vibrar(HapticFeedbackType.LongPress) },
                                        onDragEnd = { acumulado = 0f; arrastrando = false }, onDragCancel = { acumulado = 0f; arrastrando = false },
                                    ) { cambio, delta ->
                                        cambio.consume()
                                        acumulado += delta.y
                                        if (acumulado > filaPx * 0.6f && posicion < total - 1) { rep.moverEnMezcla(posicion, posicion + 1); acumulado -= filaPx; haptica.vibrar(HapticFeedbackType.SegmentTick) }
                                        else if (acumulado < -filaPx * 0.6f && posicion > 0) { rep.moverEnMezcla(posicion, posicion - 1); acumulado += filaPx; haptica.vibrar(HapticFeedbackType.SegmentTick) }
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Iconos.Arrastrar, null, tint = Paleta.TextoSec) }
                    }
                    val siguiente = e.orden.getOrNull(i + 1)
                    if (siguiente != null) {
                        FilaTransicion(e.transiciones[c.id to siguiente.id], e.analisis[c.id], e.analisis[siguiente.id], audio) { editando = c to siguiente }
                    } else Spacer(Modifier.height(ALTO_TRANSICION))
                }
            }
        }
    }

    editando?.let { (de, a) ->
        val est = e ?: return@let
        HojaEditorTransicion(de, a, est.transiciones[de.id to a.id], est.analisis[de.id], est.analisis[a.id], rep) { editando = null }
    }
    if (confirmarRehacer) AlertDialog(
        onDismissRequest = { confirmarRehacer = false }, containerColor = Paleta.Elevada,
        title = { Text("¿Reordenar la mezcla?") },
        text = { Text("Se vuelve a ordenar toda por tonalidad y tempo; el orden que hayas puesto a mano se pierde. Las transiciones que hayas ajustado se conservan.") },
        confirmButton = { TextButton(onClick = { confirmarRehacer = false; rep.abrirEditorMezcla(listaId, canciones, rehacer = true) }) { Text("Reordenar") } },
        dismissButton = { TextButton(onClick = { confirmarRehacer = false }) { Text("Cancelar") } },
    )
}

/** Entre dos canciones: cómo se pasa de una a otra y si encajan (la raya a la izquierda va del verde al rojo). */
@Composable
private fun FilaTransicion(t: Transicion?, de: AnalisisCancion?, a: AnalisisCancion?, audio: AjustesAudio, alPulsar: () -> Unit) {
    val coste = if (de != null && a != null) OrdenMezcla.coste(de, a) else null
    val color = when {
        coste == null -> Paleta.TextoSec
        coste <= 1.5 -> Paleta.Primario
        coste <= 3.0 -> Paleta.Secundario
        else -> Paleta.Error
    }
    Row(
        Modifier.fillMaxWidth().height(ALTO_TRANSICION).padding(start = 30.dp, end = 12.dp).clip(RoundedCornerShape(10.dp))
            .clickable(onClick = alPulsar).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(3.dp).fillMaxHeight().padding(vertical = 6.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(descripcionTransicion(t, audio), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            compatibilidad(de, a)?.let { Text(it.replace("\n", " · "), fontSize = 11.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        Icon(Iconos.Editar, "Ajustar la transición", Modifier.size(18.dp), tint = Paleta.TextoSec)
    }
}

private fun descripcionTransicion(t: Transicion?, audio: AjustesAudio): String = when {
    t == null -> "Automática · " + if (audio.fundidoSeg > 0) "fundido de ${audio.fundidoSeg} s" else "sin fundido"
    else -> buildString {
        append(t.estilo.etiqueta)
        if (t.estilo != EstiloTransicion.CORTE) append(" · ${t.segundos} s")
        if (t.conPuntos) append(" · puntos elegidos")
    }
}

/** «8A → 9A: tonalidades compatibles» y «128 → 126 BPM (2 % de diferencia)»; null si falta algo por analizar. */
private fun compatibilidad(de: AnalisisCancion?, a: AnalisisCancion?): String? {
    val partes = buildList {
        val cd = de?.camelot; val ca = a?.camelot
        if (cd != null && ca != null) add("$cd → $ca: " + when (cd.distancia(ca)) {
            0 -> "misma tonalidad"; 1 -> "tonalidades compatibles"; 2 -> "algo de choque"; else -> "tonalidades que chocan"
        })
        val bd = de?.bpm; val ba = a?.bpm
        if (bd != null && ba != null) add("${bd.roundToInt()} → ${ba.roundToInt()} BPM (${OrdenMezcla.diferenciaTempo(bd, ba).roundToInt()} % de diferencia)")
    }
    return partes.joinToString("\n").ifEmpty { null }
}

/**
 * Ajustes de una transición: estilo, duración y, sobre la forma de onda, dónde empieza a irse una canción y desde dónde
 * entra la otra. «Escuchar» toca solo ese paso con lo elegido, antes de guardarlo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HojaEditorTransicion(
    de: Cancion, a: Cancion, guardada: Transicion?, datosDe: AnalisisCancion?, datosA: AnalisisCancion?,
    rep: ReproductorViewModel, alCerrar: () -> Unit,
) {
    val audio by rep.audio.collectAsState()
    val preescucha by rep.preescucha.collectAsState()
    var estilo by remember { mutableStateOf(guardada?.estilo) }
    var segundos by remember { mutableIntStateOf((guardada?.segundos ?: audio.fundidoSeg.takeIf { it > 0 } ?: 8).coerceIn(Transicion.MIN_SEG, Transicion.MAX_SEG)) }
    var salida by remember { mutableStateOf(guardada?.salidaMs) }
    var entrada by remember { mutableStateOf(guardada?.entradaMs) }
    val propuesta = estilo?.let { Transicion(it, segundos, salida, entrada) }
    DisposableEffect(Unit) { onDispose { rep.detenerPreescucha() } }
    // Lo que suena en la preescucha deja de valer si se cambia algo: se para.
    LaunchedEffect(propuesta) { rep.detenerPreescucha() }

    ModalBottomSheet(onDismissRequest = alCerrar, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Paleta.Superficie) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text("Transición", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text("${de.titulo}  →  ${a.titulo}", fontSize = 13.sp, color = Paleta.TextoSec, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                compatibilidad(datosDe, datosA) ?: "Aún sin analizar: no se sabe si encajan",
                Modifier.padding(top = 6.dp, bottom = 10.dp), fontSize = 12.sp, color = Paleta.Secundario,
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChipFiltro("Automática", estilo == null) { estilo = null }
                EstiloTransicion.entries.forEach { st -> ChipFiltro(st.etiqueta, estilo == st) { estilo = st } }
            }
            val t = propuesta
            if (t == null) {
                Text(
                    (if (audio.fundidoSeg > 0) "La de Ajustes: fundido de ${audio.fundidoSeg} s al final de la canción." else "La de Ajustes: sin fundido.") +
                        " Elige un estilo para ajustar la duración y los puntos de salida y entrada.",
                    Modifier.padding(vertical = 12.dp), fontSize = 13.sp, color = Paleta.TextoSec,
                )
            } else {
                Text(t.estilo.descripcion, Modifier.padding(top = 10.dp), fontSize = 12.sp, color = Paleta.TextoSec)
                if (t.estilo != EstiloTransicion.CORTE) {
                    Text("Duración: $segundos s", Modifier.padding(top = 12.dp), fontSize = 14.sp)
                    Slider(
                        segundos.toFloat(), { segundos = it.roundToInt() },
                        valueRange = Transicion.MIN_SEG.toFloat()..Transicion.MAX_SEG.toFloat(),
                        steps = Transicion.MAX_SEG - Transicion.MIN_SEG - 1,
                    )
                }
                val n = t.solapeMs
                // Salida: el final de la que se va. El punto más tardío deja que la mezcla acabe con la canción.
                val durDe = de.duracionMs.coerceAtLeast(1000L)
                val desdeDe = (durDe - VENTANA_SALIDA_MS).coerceAtLeast(0L)
                val ultimoDe = (durDe - n).coerceAtLeast(desdeDe)
                PanelOnda(
                    titulo = "Sale: ${de.titulo}", rotulo = if (t.estilo == EstiloTransicion.CORTE) "Se corta en" else "Empieza a irse en",
                    cancion = de, desdeMs = desdeDe, ventanaMs = durDe - desdeDe, puntoMs = (salida ?: ultimoDe).coerceIn(desdeDe, ultimoDe),
                    solapeMs = n, automatico = salida == null, rango = desdeDe..ultimoDe, rep = rep,
                    alMover = { salida = it }, alRestablecer = { salida = null },
                )
                // Entrada: el principio de la que entra.
                val durA = a.duracionMs.coerceAtLeast(1000L)
                val ventanaA = minOf(VENTANA_ENTRADA_MS, durA)
                val ultimoA = minOf(ventanaA, durA - n - 1000L).coerceAtLeast(0L)
                PanelOnda(
                    titulo = "Entra: ${a.titulo}", rotulo = "Entra desde",
                    cancion = a, desdeMs = 0L, ventanaMs = ventanaA, puntoMs = (entrada ?: 0L).coerceIn(0L, ultimoA),
                    solapeMs = n, automatico = entrada == null, rango = 0L..ultimoA, rep = rep,
                    alMover = { entrada = it }, alRestablecer = { entrada = null },
                )
                val sonando = preescucha != null
                OutlinedButton(onClick = { if (sonando) rep.detenerPreescucha() else rep.preescuchar(de, a, t) }, Modifier.padding(top = 8.dp)) {
                    Icon(if (sonando) Iconos.Pausa else Iconos.Reproducir, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                    Text(if (sonando) "Detener" else "Escuchar la transición")
                }
                if (sonando) LinearProgressIndicator(progress = { preescucha ?: 0f }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                Text(
                    "Suenan unos segundos antes, la mezcla y unos segundos después. La música se pausa mientras tanto.",
                    Modifier.padding(top = 6.dp), fontSize = 11.sp, color = Paleta.TextoSec,
                )
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = alCerrar) { Text("Cancelar") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { rep.guardarTransicionMezcla(de.id, a.id, propuesta); alCerrar() }) { Text("Guardar") }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/**
 * Tramo de una canción con su forma de onda y una marca que se mueve tocando o arrastrando. La zona resaltada es lo que
 * dura la mezcla a partir de la marca.
 */
@Composable
private fun PanelOnda(
    titulo: String, rotulo: String, cancion: Cancion, desdeMs: Long, ventanaMs: Long, puntoMs: Long, solapeMs: Long,
    automatico: Boolean, rango: LongRange, rep: ReproductorViewModel, alMover: (Long) -> Unit, alRestablecer: () -> Unit,
) {
    val barras = 120
    // (terminado, onda): sin onda al terminar es que el formato no se puede leer fuera del reproductor.
    val onda by produceState<Pair<Boolean, FloatArray?>>(false to null, cancion.id, desdeMs, ventanaMs) {
        value = true to rep.formaDeOnda(cancion, desdeMs, ventanaMs.coerceAtLeast(1000L), barras)
    }
    val mover by rememberUpdatedState(alMover)
    val colorOnda = Paleta.TextoSec
    val colorSombra = Paleta.ContenedorPrimario
    val colorMarca = Paleta.Primario
    Column(Modifier.padding(top = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(titulo, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("$rotulo ${formatearTiempo(puntoMs)}" + if (automatico) " (automático)" else "", fontSize = 12.sp, color = Paleta.TextoSec)
            }
            if (!automatico) TextButton(onClick = alRestablecer) { Text("Automático") }
        }
        Spacer(Modifier.height(6.dp))
        Canvas(
            Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(10.dp)).background(Paleta.Elevada)
                .pointerInput(desdeMs, ventanaMs, rango) {
                    detectTapGestures { p -> mover(tiempoEn(p.x, size.width.toFloat(), desdeMs, ventanaMs, rango)) }
                }
                .pointerInput(desdeMs, ventanaMs, rango) {
                    detectHorizontalDragGestures { cambio, _ ->
                        cambio.consume()
                        mover(tiempoEn(cambio.position.x, size.width.toFloat(), desdeMs, ventanaMs, rango))
                    }
                },
        ) {
            val w = size.width
            val h = size.height
            fun x(ms: Long) = ((ms - desdeMs).toFloat() / ventanaMs.coerceAtLeast(1L)) * w
            if (solapeMs > 0) {
                val inicio = x(puntoMs)
                drawRect(colorSombra, topLeft = Offset(inicio, 0f), size = Size((x(puntoMs + solapeMs) - inicio).coerceAtMost(w - inicio), h))
            }
            val o = onda.second
            if (o != null && o.isNotEmpty()) {
                val bw = w / o.size
                o.forEachIndexed { i, v ->
                    val bh = (v * h * 0.85f).coerceAtLeast(2f)
                    drawRoundRect(colorOnda, topLeft = Offset(i * bw + bw * 0.15f, (h - bh) / 2f), size = Size(bw * 0.7f, bh), cornerRadius = CornerRadius(bw * 0.35f))
                }
            } else drawLine(colorOnda, Offset(0f, h / 2f), Offset(w, h / 2f), strokeWidth = 2f)
            val xm = x(puntoMs)
            drawLine(colorMarca, Offset(xm, 0f), Offset(xm, h), strokeWidth = 3.dp.toPx())
            drawCircle(colorMarca, radius = 6.dp.toPx(), center = Offset(xm, 6.dp.toPx()))
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
            Text(formatearTiempo(desdeMs), fontSize = 11.sp, color = Paleta.TextoSec)
            Spacer(Modifier.weight(1f))
            Text(formatearTiempo(desdeMs + ventanaMs), fontSize = 11.sp, color = Paleta.TextoSec)
        }
        when {
            !onda.first -> Text("Leyendo la forma de onda…", fontSize = 11.sp, color = Paleta.TextoSec)
            onda.second == null -> Text("Sin forma de onda: este formato solo se lee al reproducirlo. El punto se puede elegir igual.", fontSize = 11.sp, color = Paleta.TextoSec)
        }
    }
}

/** Posición del dedo (en px) a tiempo de la canción, dentro de lo permitido. */
private fun tiempoEn(x: Float, ancho: Float, desdeMs: Long, ventanaMs: Long, rango: LongRange): Long =
    (desdeMs + (x / ancho.coerceAtLeast(1f)).coerceIn(0f, 1f) * ventanaMs).toLong().coerceIn(rango.first, rango.last)
