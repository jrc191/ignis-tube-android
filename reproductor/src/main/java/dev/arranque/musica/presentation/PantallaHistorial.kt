package dev.arranque.musica.presentation

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import dev.arranque.musica.presentation.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.HistorialPorDias

/**
 * Historial de escucha por días: «Hoy», «Ayer», «Esta semana», «Este mes» y «Antes», de lo último a lo primero, con la
 * hora en que sonó cada canción. Tocar una la pone a sonar con el resto de su bloque detrás.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PantallaHistorial(bib: BibliotecaViewModel, rep: ReproductorViewModel, alMenu: (Cancion) -> Unit) {
    val grupos by bib.historialAgrupado.collectAsState()
    val actual by rep.actualId.collectAsState()
    if (grupos.isEmpty()) {
        EstadoVacio(Iconos.Historial, "Aún no hay historial", "Aquí verás lo que escuchas, día a día. Los datos no salen de tus aparatos.")
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = conInferior(PaddingValues(bottom = 8.dp))) {
        grupos.forEach { g ->
            val canciones = g.entradas.map { it.cancion }
            stickyHeader(key = "h|${g.titulo}") {
                Row(
                    Modifier.fillMaxWidth().background(Paleta.Lienzo.copy(alpha = 0.94f)).padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(g.titulo, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope)
                        Text(if (canciones.size == 1) "1 escucha" else "${canciones.size} escuchas", fontSize = 12.sp, color = Paleta.TextoSec)
                    }
                    IconButton(onClick = { rep.reproducir(canciones.distinctBy { it.id }, 0) }) {
                        Icon(Iconos.Reproducir, "Reproducir lo de «${g.titulo}»", tint = Paleta.Primario)
                    }
                }
            }
            itemsIndexed(g.entradas, key = { i, e -> "${g.titulo}|$i|${e.cancion.id}" }, contentType = { _, _ -> "cancion" }) { i, e ->
                val cuando = remember(e) { HistorialPorDias.cuando(e) }
                val sonando = dev.arranque.musica.tube.CopiasLocales.suena(e.cancion, actual)
                Row(
                    Modifier.fillMaxWidth().height(64.dp)
                        .combinedClickable(onClick = { rep.reproducir(canciones, i) }, onLongClick = { alMenu(e.cancion) })
                        .padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Portada(e.cancion.uri, 48.dp, lado = 96)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(e.cancion.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, color = if (sonando) Paleta.Primario else Paleta.Texto)
                        Text(
                            e.cancion.artista + (if (e.veces > 1) " · ${e.veces} veces" else ""),
                            maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, color = Paleta.TextoSec,
                        )
                    }
                    Text(cuando, fontSize = 12.sp, color = Paleta.TextoSec, modifier = Modifier.padding(horizontal = 6.dp))
                    IconButton(onClick = { alMenu(e.cancion) }) { Icon(Iconos.Mas3, "Opciones de ${e.cancion.titulo}", tint = Paleta.TextoSec) }
                }
            }
        }
    }
}
