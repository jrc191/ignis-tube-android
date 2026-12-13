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
import androidx.compose.runtime.remember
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
    save = { s -> if (s.versos.isEmpty()) "" else s.tiempos.joinToString(",") { (it ?: -1L).toString() } + "\n" + s.versos.joinToString("\n") },
    restore = { t ->
        if (t.isEmpty()) return@Saver SincronizacionLetra(emptyList(), emptyList())
        val tiempos = t.substringBefore('\n').split(',').map { v -> v.toLongOrNull()?.takeIf { it >= 0 } }
        val versos = t.substringAfter('\n').split('\n')
        if (tiempos.size == versos.size) SincronizacionLetra(versos, tiempos) else null
    },
)

/**
 * Escribir y sincronizar la letra, en una sola pantalla. Primero se pega o escribe el texto y se separa solo en versos
 * (sin líneas vacías ni encabezados como «[Coro]»); después, como en los editores de LRC, suena la canción y se pulsa
 * «Marcar» justo cuando empieza cada verso. Tocar un verso lo elige (y, si ya tenía tiempo, vuelve un poco antes).
 */
@Composable
internal fun EditorSincronizarLetra(
    e: EstadoReproductor, letra: Letra?, empezarEscribiendo: Boolean, rep: ReproductorViewModel,
    alSalir: () -> Unit, alGuardar: (String) -> Unit,
) {
    val id = e.actual?.id
    val inicial = rememberSaveable(id, saver = SaverSincronizacion) { letra?.let { SincronizacionLetra.desde(it) } ?: SincronizacionLetra(emptyList(), emptyList()) }
    var s by rememberSaveable(id, stateSaver = SaverSincronizacion) { mutableStateOf(inicial) }
    var cursor by rememberSaveable(id) { mutableIntStateOf(inicial.siguiente.coerceAtLeast(0)) }
    var escribiendo by rememberSaveable(id) { mutableStateOf(empezarEscribiendo || inicial.versos.isEmpty()) }
    val textoInicial = remember(inicial) { inicial.versos.joinToString("\n") }
    var texto by rememberSaveable(id) { mutableStateOf(textoInicial) }
    var confirmarSalida by rememberSaveable { mutableStateOf(false) }
    val cambios = s != inicial || texto != textoInicial
    BackHandlerEditor(cambios) { confirmarSalida = true }
    // Al guardar: con algún tiempo marcado, como LRC; sin ninguno, la letra tal cual (sin sincronizar).
    fun guardar() = alGuardar(if (s.marcados > 0) s.lrc() else s.versos.joinToString("\n"))
    fun aplicarTexto() {
        val nueva = SincronizacionLetra.desdeTexto(texto)
        // Los versos que no han cambiado conservan su tiempo.
        s = if (nueva.marcados > 0) nueva
            else nueva.copy(tiempos = nueva.versos.mapIndexed { i, v -> if (s.versos.getOrNull(i) == v) s.tiempos[i] else null })
        cursor = s.siguiente.coerceAtLeast(0)
        escribiendo = false
    }

    if (escribiendo || s.versos.isEmpty()) EscribirLetra(texto, { texto = it }, { if (cambios) confirmarSalida = true else alSalir() }, ::aplicarTexto) {
        s = SincronizacionLetra.desdeTexto(texto); guardar()
    } else MarcarVersos(e, s, { s = it }, cursor, { cursor = it }, rep, { if (cambios) confirmarSalida = true else alSalir() }, { texto = s.versos.joinToString("\n"); escribiendo = true }, ::guardar)

    if (confirmarSalida) Dialogo(
        onDismissRequest = { confirmarSalida = false }, containerColor = Flotantes.Fondo, shape = Flotantes.FormaMenu,
        title = { Text("¿Salir sin guardar?") },
        text = { Text("Se perderá la letra que has escrito o los tiempos que has marcado.", color = Paleta.TextoSec) },
        confirmButton = {
            TextButton(onClick = {
                confirmarSalida = false
                if (escribiendo) s = SincronizacionLetra.desdeTexto(texto)
                if (s.versos.isNotEmpty()) guardar() else alSalir()
            }) { Text("Guardar", color = Paleta.Primario, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = { confirmarSalida = false; alSalir() }) { Text("Descartar", color = Paleta.Error) } },
    )
}

/** Primer paso: pegar o escribir la letra. Debajo se ve cuántos versos se han detectado. */
@Composable
private fun EscribirLetra(texto: String, alCambiar: (String) -> Unit, alAtras: () -> Unit, alSincronizar: () -> Unit, alGuardarSinSincronizar: () -> Unit) {
    val portapapeles = androidx.compose.ui.platform.LocalClipboardManager.current
    val versos = remember(texto) { SincronizacionLetra.desdeTexto(texto).versos.size }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = alAtras) { Icon(Iconos.Atras, "Volver al reproductor") }
            Text("Escribir letra", Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Medium)
            TextButton(onClick = alGuardarSinSincronizar, enabled = versos > 0) {
                Text("Guardar", color = if (versos > 0) Paleta.Primario else Paleta.TextoSec, fontWeight = FontWeight.Bold)
            }
        }
        Text(
            "Pega la letra tal cual: se separa sola en versos, sin líneas vacías ni encabezados como [Coro]. Si ya trae tiempos [mm:ss.xx], se conservan.",
            fontSize = 12.sp, color = Paleta.TextoSec,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BotonTonal(onClick = { portapapeles.getText()?.text?.takeIf { it.isNotBlank() }?.let { alCambiar(it.take(100_000)) } }) {
                Icon(Iconos.Letra, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Pegar")
            }
            BotonContorno(onClick = { alCambiar("") }, enabled = texto.isNotEmpty()) {
                Icon(Iconos.Borrar, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Vaciar")
            }
        }
        Spacer(Modifier.height(10.dp))
        CampoTexto(
            texto, { alCambiar(it.take(100_000)) }, Modifier.fillMaxWidth().weight(1f),
            placeholder = { Text("Escribe o pega aquí la letra, un verso por línea…") },
        )
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(22.dp))
                .background(if (versos > 0) Paleta.Secundario.copy(alpha = 0.9f) else Paleta.Tonal)
                .clickable(enabled = versos > 0, onClick = alSincronizar),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (versos > 0) "Sincronizar $versos ${if (versos == 1) "verso" else "versos"}" else "Pega o escribe la letra",
                color = if (versos > 0) Paleta.Lienzo else Paleta.TextoSec, fontWeight = FontWeight.Bold, fontSize = 16.sp,
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** Segundo paso: marcar cada verso mientras suena la canción. */
@Composable
private fun MarcarVersos(
    e: EstadoReproductor, s: SincronizacionLetra, alCambiar: (SincronizacionLetra) -> Unit, cursor: Int, alCursor: (Int) -> Unit,
    rep: ReproductorViewModel, alAtras: () -> Unit, alEditarTexto: () -> Unit, alGuardar: () -> Unit,
) {
    val posicion by rep.posicion.collectAsState()
    val haptica = LocalHapticFeedback.current
    val lista = rememberLazyListState()
    // El verso que toca queda a la vista, con uno o dos por encima para no perder el hilo.
    LaunchedEffect(cursor) { lista.animateScrollToItem((cursor - 2).coerceAtLeast(0)) }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = alAtras) { Icon(Iconos.Atras, "Volver al reproductor") }
            Text("Sincronizar letra", Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Medium)
            IconButton(onClick = alEditarTexto) { Icon(Iconos.Editar, "Editar el texto de la letra", tint = Paleta.TextoSec) }
            TextButton(onClick = alGuardar) { Text("Guardar", color = Paleta.Primario, fontWeight = FontWeight.Bold) }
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
                    alCursor(i)
                    if (t != null) rep.buscar((t - 1500).coerceAtLeast(0))
                }, alQuitar = { alCambiar(s.quitar(i)) })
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
                alCambiar(s.quitar(anterior)); alCursor(anterior)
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
                    alCambiar(s.marcar(cursor, posicion))
                    alCursor(cursor + 1)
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
