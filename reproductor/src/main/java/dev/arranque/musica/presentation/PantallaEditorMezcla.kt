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

/**
 * Editor de mezcla de una lista, como el de Spotify: el orden en que suena «Reproducir mezclada», que se cambia
 * arrastrando, y entre cada pareja su transición, que se ajusta tocándola (estilo, duración, puntos de salida y entrada
 * sobre la forma de onda, y preescucha). Todo se guarda al momento; el orden de la lista no se toca.
 */
@Composable
fun PantallaEditorMezcla(clave: String, canciones: List<Cancion>, rep: ReproductorViewModel, alEditarTransicion: (Cancion, Cancion) -> Unit) {
    val estado by rep.editorMezcla.collectAsState()
    val preparando by rep.preparandoMezcla.collectAsState()
    val mensaje by rep.mensajeMezcla.collectAsState()
    val audio by rep.audio.collectAsState()
    // Al entrar, y si la lista cambia mientras tanto, se pone al día: las nuevas entran donde mejor encajan.
    val ids = remember(canciones) { canciones.map { it.id }.toSet() }
    LaunchedEffect(clave, ids) { rep.abrirEditorMezcla(clave, canciones) }
    DisposableEffect(Unit) { onDispose { rep.detenerPreescucha(); rep.mensajeMezcla.value = null } }
    val e = estado?.takeIf { it.clave == clave }
    // Mientras se mira la mezcla, se van preparando las ondas de sus transiciones (al salir se deja de hacer).
    val ordenIds = e?.orden?.map { it.id }
    LaunchedEffect(ordenIds) { e?.orden?.let { precalcularOndas(it, rep) } }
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
                        onClick = { rep.reproducirMezclada(clave, canciones) }, enabled = preparando == null && canciones.isNotEmpty(),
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
                    LinearProgressIndicator(progress = { if (total == 0) 0f else hechas / total.toFloat() }, modifier = Modifier.fillMaxWidth(), color = Paleta.Primario, trackColor = Paleta.Borde)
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
                        FilaTransicion(e.transiciones[c.id to siguiente.id], e.analisis[c.id], e.analisis[siguiente.id], audio) { alEditarTransicion(c, siguiente) }
                    } else Spacer(Modifier.height(ALTO_TRANSICION))
                }
            }
        }
    }

    if (confirmarRehacer) AlertDialog(
        onDismissRequest = { confirmarRehacer = false }, containerColor = Paleta.Elevada,
        title = { Text("¿Reordenar la mezcla?") },
        text = { Text("Se vuelve a ordenar toda por tonalidad y tempo; el orden que hayas puesto a mano se pierde. Las transiciones que hayas ajustado se conservan.") },
        confirmButton = { TextButton(onClick = { confirmarRehacer = false; rep.abrirEditorMezcla(clave, canciones, rehacer = true) }) { Text("Reordenar") } },
        dismissButton = { TextButton(onClick = { confirmarRehacer = false }) { Text("Cancelar") } },
    )
}

/**
 * Entre dos canciones, como en Spotify: un chip con cómo se pasa de una a otra («Automática ›», «Cambio de graves ›»...)
 * que abre el editor de la transición, y si encajan (la raya va del verde al rojo).
 */
@Composable
private fun FilaTransicion(t: Transicion?, de: AnalisisCancion?, a: AnalisisCancion?, audio: AjustesAudio, alPulsar: () -> Unit) {
    val coste = if (de != null && a != null) OrdenMezcla.coste(de, a) else null
    val color = when {
        coste == null -> Paleta.TextoSec
        coste <= 1.5 -> Paleta.Primario
        coste <= 3.0 -> Paleta.Secundario
        else -> Paleta.Error
    }
    Row(Modifier.fillMaxWidth().height(ALTO_TRANSICION).padding(start = 30.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(3.dp).fillMaxHeight().padding(vertical = 6.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Spacer(Modifier.width(12.dp))
        Row(
            Modifier.clip(RoundedCornerShape(12.dp)).background(Paleta.Elevada).clickable(onClick = alPulsar).padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(if (t == null) Iconos.Aleatorio else Iconos.Orden, null, Modifier.size(16.dp), tint = if (t == null) Paleta.Primario else Paleta.Texto)
            Spacer(Modifier.width(8.dp))
            val auto = remember(de, a, audio.igualarTempo) { dev.arranque.musica.domain.TransicionAutomatica.elegir(de, a, 0L, audio.igualarTempo)?.transicion?.estilo }
            Text(descripcionTransicion(t, audio, auto), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("  ›", fontSize = 14.sp, color = Paleta.TextoSec)
        }
        Spacer(Modifier.width(10.dp))
        compatibilidad(de, a)?.let {
            Text(it.substringBefore(":").replace("\n", " "), Modifier.weight(1f), fontSize = 11.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** `auto`: el estilo que elige la automática para esta pareja (null sin análisis: la de Ajustes). */
private fun descripcionTransicion(t: Transicion?, audio: AjustesAudio, auto: EstiloTransicion?): String = when {
    t == null -> if (auto != null) "Auto · ${auto.etiqueta}" else "Automática"
    else -> buildString {
        append(t.estilo.etiqueta)
        if (t.estilo != EstiloTransicion.CORTE) append(" · ${"%.1f".format(t.solapeMs / 1000.0).removeSuffix(",0").removeSuffix(".0")} s")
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
