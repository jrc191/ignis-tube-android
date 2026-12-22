package dev.arranque.musica.presentation

import dev.arranque.musica.domain.albumConocido
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.GrupoDuplicados
import dev.arranque.musica.domain.formatearTiempo

/**
 * Escáner de duplicados. La app solo propone: marca de antemano las copias que sobran (deja la de mejor calidad),
 * pero el usuario puede cambiar cualquier marca, escuchar cada copia y decidir si ocultarlas o borrar los archivos.
 * Siempre queda al menos una copia de cada canción sin marcar.
 */
@Composable
fun PantallaDuplicados(bib: BibliotecaViewModel, rep: ReproductorViewModel) {
    val grupos by bib.duplicados.collectAsState()
    val ocultas by bib.ocultas.collectAsState()
    val sugeridas = remember(grupos) { grupos.flatMap { g -> g.canciones.filter { it.id != g.sugerida.id }.map { it.id } }.toSet() }
    val presentes = remember(grupos) { grupos.flatMap { g -> g.canciones.map { it.id } }.toSet() }
    var manual by remember { mutableStateOf<Set<String>?>(null) }
    val marcadas = remember(manual, sugeridas, presentes) { (manual ?: sugeridas).filterTo(HashSet()) { it in presentes } }
    var confirmarBorrado by remember { mutableStateOf(false) }

    fun alternar(g: GrupoDuplicados, id: String) {
        if (id in marcadas) { manual = marcadas - id; return }
        // Marcar la última copia sin marcar dejaría la canción sin ningún archivo.
        if (g.canciones.all { it.id == id || it.id in marcadas }) { bib.aviso.value = Aviso("Deja al menos una copia sin marcar"); return }
        manual = marcadas + id
    }

    // Fundido al quedarse sin duplicados (tras ocultar o borrar las últimas copias).
    androidx.compose.animation.Crossfade(grupos.isEmpty(), animationSpec = Animacion.ESTADISTICAS.specFinita(androidx.compose.animation.core.tween(ms(220))), label = "duplicados") { vacio ->
    if (vacio) {
        EstadoVacio(
            Iconos.Check, "Sin duplicados",
            "No hay canciones repetidas en tu biblioteca." + if (ocultas > 0) " Tienes $ocultas ocultas." else "",
            if (ocultas > 0) "Restaurar $ocultas ocultas" else null, bib::restaurarOcultas,
        )
        return@Crossfade
    }

    Column(Modifier.fillMaxSize().padding(bottom = LocalRellenoInferior.current)) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Paleta.Tonal).padding(20.dp)) {
                    Text("${grupos.size}", fontSize = 38.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope)
                    Text(if (grupos.size == 1) "canción repetida" else "canciones repetidas", color = Paleta.TextoSec)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Marcadas van las copias que sobran; la que se conserva es la de mejor calidad. Puedes cambiar cualquier marca, " +
                            "escuchar cada copia con ▶ y decidir qué hacer al final.",
                        fontSize = 12.sp, color = Paleta.TextoSec,
                    )
                }
            }
            items(grupos, key = { g -> g.canciones.joinToString("|") { it.id } }) { g ->
                Column(
                    Modifier.then(if (Animacion.ESTADISTICAS.activa) Modifier.animateItem() else Modifier).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Paleta.Superficie)
                        .filoTarjeta(Paleta.Borde.copy(alpha = 0.5f), RoundedCornerShape(16.dp)).padding(vertical = 8.dp),
                ) {
                    Text(g.titulo, Modifier.padding(horizontal = 14.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Text("${g.canciones.size} copias", Modifier.padding(horizontal = 14.dp, vertical = 2.dp), fontSize = 12.sp, color = Paleta.TextoSec)
                    g.canciones.forEach { c -> FilaCopia(c, c.id == g.sugerida.id, c.id in marcadas, { alternar(g, c.id) }) { rep.reproducir(listOf(c), 0) } }
                }
            }
            if (ocultas > 0) item {
                TextButton(onClick = bib::restaurarOcultas) { Text("Restaurar $ocultas ocultas", color = Paleta.Secundario) }
            }
        }
        Row(
            Modifier.fillMaxWidth().background(Paleta.Superficie).padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = { bib.ocultarCopias(marcadas.toList()); manual = null }, enabled = marcadas.isNotEmpty(), modifier = Modifier.weight(1f).height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Paleta.Primario, contentColor = Paleta.SobrePrimario),
            ) { Text("Ocultar (${marcadas.size})", fontWeight = FontWeight.Bold) }
            BotonContorno(onClick = { confirmarBorrado = true }, enabled = marcadas.isNotEmpty(), modifier = Modifier.weight(1f).height(48.dp)) {
                Text("Borrar archivos…", color = if (marcadas.isNotEmpty()) Paleta.Error else Paleta.TextoSec)
            }
        }
    }
    }

    if (confirmarBorrado) Dialogo(
        onDismissRequest = { confirmarBorrado = false }, containerColor = Paleta.Elevada,
        title = { Text("¿Borrar ${marcadas.size} ${if (marcadas.size == 1) "archivo" else "archivos"}?") },
        text = { Text("Se eliminan del almacenamiento y no se pueden recuperar. Si no estás seguro, usa «Ocultar»: la canción sigue en el móvil y puedes restaurarla.") },
        confirmButton = { TextButton(onClick = { bib.borrarCopias(marcadas.toList()); manual = null; confirmarBorrado = false }) { Text("Borrar", color = Paleta.Error) } },
        dismissButton = { TextButton(onClick = { confirmarBorrado = false }) { Text("Cancelar") } },
    )
}

@Composable
private fun FilaCopia(c: Cancion, conservar: Boolean, marcada: Boolean, alAlternar: () -> Unit, alEscuchar: () -> Unit) {
    val descripcion = "${c.titulo}, ${c.etiquetaFormato}, ${c.album}, ${if (marcada) "marcada para quitar" else "se conserva"}"
    Row(
        Modifier.fillMaxWidth().clickable(onClick = alAlternar).semantics { contentDescription = descripcion }.padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Casilla(marcada)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Insignia(c.etiquetaFormato)
                Spacer(Modifier.width(6.dp))
                Text(formatearTiempo(c.duracionMs), fontSize = 12.sp, color = Paleta.TextoSec)
                if (conservar) { Spacer(Modifier.width(6.dp)); Text("RECOMENDADA", fontSize = 10.sp, color = Paleta.Primario, fontWeight = FontWeight.Bold) }
            }
            Text(c.artista, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
            Text("${c.albumConocido ?: "Sin álbum"} · ${nombreCarpeta(c.carpeta)}", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = Paleta.TextoSec)
        }
        IconButton(onClick = alEscuchar) { Icon(Iconos.Reproducir, "Escuchar esta copia", tint = Paleta.Secundario) }
    }
}
