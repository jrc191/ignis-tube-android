package dev.arranque.musica.presentation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.Letra
import dev.arranque.musica.domain.SincronizacionLetra
import dev.arranque.musica.domain.formatearTiempo

/** Guarda el avance al girar la pantalla: versos y tiempos en un texto (-1 = sin marcar). */
private val SaverSincronizacion = Saver<SincronizacionLetra, String>(
    save = { s -> s.tiempos.joinToString(",") { (it ?: -1L).toString() } + "\n" + s.versos.joinToString("\n") },
    restore = { t ->
        val tiempos = t.substringBefore('\n').split(',').map { v -> v.toLongOrNull()?.takeIf { it >= 0 } }
        val versos = t.substringAfter('\n').split('\n')
        if (tiempos.size == versos.size) SincronizacionLetra(versos, tiempos) else null
    },
)

/**
 * Sincronizar la letra a mano, como en los editores de LRC: suena la canción y se pulsa «Marcar» justo cuando empieza
 * cada verso. Tocar un verso lo elige (y, si ya tenía tiempo, vuelve un poco antes para comprobarlo).
 */
@Composable
internal fun EditorSincronizarLetra(e: EstadoReproductor, letra: Letra, rep: ReproductorViewModel, alSalir: () -> Unit, alGuardar: (String) -> Unit) {
    val inicial = rememberSaveable(e.actual?.id, saver = SaverSincronizacion) { SincronizacionLetra.desde(letra) }
    var s by rememberSaveable(e.actual?.id, stateSaver = SaverSincronizacion) { mutableStateOf(inicial) }
    var cursor by rememberSaveable(e.actual?.id) { mutableIntStateOf(inicial.siguiente) }
    var confirmarSalida by rememberSaveable { mutableStateOf(false) }
    val posicion by rep.posicion.collectAsState()
    val haptica = LocalHapticFeedback.current
    val lista = rememberLazyListState()
    val cambios = s != inicial
    // El verso que toca queda a la vista, con uno o dos por encima para no perder el hilo.
    LaunchedEffect(cursor) { lista.animateScrollToItem((cursor - 2).coerceAtLeast(0)) }
    BackHandlerEditor(cambios) { confirmarSalida = true }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (cambios) confirmarSalida = true else alSalir() }) { Icon(Iconos.Atras, "Volver al reproductor") }
            Text("Sincronizar letra", Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Medium)
            TextButton(onClick = { alGuardar(s.lrc()) }, enabled = s.marcados > 0) {
                Text("Guardar", color = if (s.marcados > 0) Paleta.Primario else Paleta.TextoSec, fontWeight = FontWeight.Bold)
            }
        }
        Text(
            "Pulsa «Marcar» justo cuando empiece cada verso. Toca un verso para elegirlo. Los que dejes sin marcar se reparten solos al guardar.",
            fontSize = 12.sp, color = Paleta.TextoSec,
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${s.marcados} de ${s.versos.size} versos", Modifier.weight(1f), fontSize = 12.sp, color = Paleta.Secundario, fontWeight = FontWeight.SemiBold)
            Text("${formatearTiempo(posicion)} / ${formatearTiempo(e.actual?.duracionMs ?: 0)}", fontSize = 12.sp, color = Paleta.TextoSec, fontFamily = FontFamily.Monospace)
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = lista, contentPadding = PaddingValues(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            itemsIndexed(s.versos, key = { i, _ -> i }) { i, verso ->
                val t = s.tiempos[i]
                FilaVerso(i == cursor, t, verso, alElegir = {
                    cursor = i
                    if (t != null) rep.buscar((t - 1500).coerceAtLeast(0))
                }, alQuitar = { s = s.quitar(i) })
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BotonAncho(Modifier.weight(1f), Iconos.Repetir2, "Atrás 5 segundos", false, { rep.buscar((posicion - 5000).coerceAtLeast(0)) })
            BotonAncho(Modifier.weight(1f), if (e.reproduciendo) Iconos.Pausa else Iconos.Reproducir, if (e.reproduciendo) "Pausa" else "Reproducir", false, rep::alternar)
            BotonAncho(Modifier.weight(1f), Iconos.Deshacer, "Deshacer el último", false, {
                // Vuelve al verso anterior, le quita el tiempo y retrocede para marcarlo otra vez.
                val anterior = (cursor - 1).coerceAtLeast(0)
                val t = s.tiempos[anterior]
                s = s.quitar(anterior); cursor = anterior
                rep.buscar(((t ?: posicion) - 3000).coerceAtLeast(0))
            })
        }
        Spacer(Modifier.height(10.dp))
        val listo = cursor >= s.versos.size
        Box(
            Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(22.dp))
                .background(if (listo) Paleta.Tonal else Paleta.Secundario.copy(alpha = 0.9f))
                .clickable(enabled = !listo) {
                    haptica.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    s = s.marcar(cursor, posicion)
                    cursor += 1
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (listo) "Todos marcados · pulsa Guardar" else "Marcar «${s.versos[cursor].take(28)}${if (s.versos[cursor].length > 28) "…" else ""}»",
                color = if (listo) Paleta.TextoSec else Paleta.Lienzo, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
    }

    if (confirmarSalida) AlertDialog(
        onDismissRequest = { confirmarSalida = false }, containerColor = Flotantes.Fondo, shape = Flotantes.FormaMenu,
        title = { Text("¿Salir sin guardar?") },
        text = { Text("Se perderán los tiempos que has marcado.", color = Paleta.TextoSec) },
        confirmButton = { TextButton(onClick = { confirmarSalida = false; alGuardar(s.lrc()) }) { Text("Guardar", color = Paleta.Primario, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = { confirmarSalida = false; alSalir() }) { Text("Descartar", color = Paleta.Error) } },
    )
}

@Composable
private fun BackHandlerEditor(activo: Boolean, alAtras: () -> Unit) = androidx.activity.compose.BackHandler(enabled = activo, onBack = alAtras)

@Composable
private fun FilaVerso(elegido: Boolean, tiempo: Long?, verso: String, alElegir: () -> Unit, alQuitar: () -> Unit) {
    val fondo by animateColorAsState(if (elegido) Paleta.Primario.copy(alpha = 0.16f) else Paleta.Superficie.copy(alpha = 0.6f), tween(ms(180)), label = "fondo-verso")
    val forma = RoundedCornerShape(if (esCristal) 18.dp else 12.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(forma).background(fondo)
            .then(if (elegido) Modifier.border(1.dp, Paleta.Primario.copy(alpha = 0.7f), forma) else Modifier)
            .clickable(onClick = alElegir).padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            tiempo?.let { SincronizacionLetra.marca(it) } ?: "--:--.--",
            Modifier.width(72.dp), fontFamily = FontFamily.Monospace, fontSize = 12.sp,
            color = if (tiempo != null) Paleta.Secundario else Paleta.TextoSec.copy(alpha = 0.6f),
        )
        Text(verso, Modifier.weight(1f), fontSize = 15.sp, color = if (elegido) Paleta.Texto else Paleta.Texto.copy(alpha = 0.85f), fontWeight = if (elegido) FontWeight.SemiBold else FontWeight.Normal)
        if (tiempo != null) IconButton(onClick = alQuitar, Modifier.size(40.dp)) { Icon(Iconos.Cerrar, "Quitar el tiempo", Modifier.size(18.dp), tint = Paleta.TextoSec) }
        else Spacer(Modifier.width(8.dp))
    }
}
