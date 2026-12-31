package dev.arranque.musica.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import dev.arranque.musica.presentation.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.ContenidoCarpeta
import dev.arranque.musica.domain.ExploradorCarpetas
import dev.arranque.musica.domain.RutaCarpeta
import dev.arranque.musica.domain.Subcarpeta
import dev.arranque.musica.domain.formatearDuracionLarga

/** La ruta de cada canción, calculada una vez por biblioteca (sacarla del URI en cada pantalla sería repetir trabajo). */
@Composable
private fun rutasDe(todas: List<Cancion>): (Cancion) -> RutaCarpeta {
    val mapa = remember(todas) { todas.associate { it.id to ExploradorCarpetas.ruta(it) } }
    return { c -> mapa[c.id] ?: ExploradorCarpetas.ruta(c) }
}

/** Biblioteca → Carpetas: si solo hay una carpeta elegida se entra directamente en ella; si hay varias, se elige primero. */
@Composable
internal fun PestanaCarpetas(todas: List<Cancion>, rep: ReproductorViewModel, alAbrir: (RutaCarpeta) -> Unit, alMenu: (Cancion) -> Unit) {
    val rutas = rutasDe(todas)
    val raices = remember(todas) { ExploradorCarpetas.raices(todas) }
    val contenido = remember(todas, raices) {
        if (raices.size == 1) ExploradorCarpetas.contenido(todas, raices[0].ruta, rutas) else ContenidoCarpeta(raices, emptyList())
    }
    if (todas.isEmpty()) { EstadoVacio(Iconos.Carpeta, "Sin carpetas", "Elige en Ajustes la carpeta donde tienes tu música."); return }
    val actual by rep.actualId.collectAsState()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = conInferior(PaddingValues(bottom = 8.dp))) {
        item {
            val texto = if (raices.size == 1) raices[0].ruta.nombre else "${raices.size} carpetas elegidas"
            Text(texto, Modifier.padding(horizontal = 20.dp, vertical = 4.dp), color = Paleta.TextoSec, fontSize = 14.sp)
        }
        contenidoCarpeta(contenido, actual, rep, alAbrir, alMenu)
    }
}

/** Una carpeta abierta: «Reproducir» y «Aleatorio» incluyen lo que hay en sus subcarpetas. */
@Composable
internal fun DetalleCarpeta(ruta: RutaCarpeta, todas: List<Cancion>, rep: ReproductorViewModel, alAbrir: (RutaCarpeta) -> Unit, alMenu: (Cancion) -> Unit) {
    val rutas = rutasDe(todas)
    val contenido = remember(todas, ruta) { ExploradorCarpetas.contenido(todas, ruta, rutas) }
    val todasDentro = remember(contenido) { contenido.canciones + contenido.subcarpetas.flatMap { it.canciones } }
    val actual by rep.actualId.collectAsState()
    if (todasDentro.isEmpty()) { EstadoVacio(Iconos.Carpeta, "Carpeta vacía", "Ya no hay canciones en esta carpeta."); return }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = conInferior(PaddingValues(bottom = 8.dp))) {
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(ruta.camino, color = Paleta.TextoSec, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                val partes = buildList {
                    if (contenido.subcarpetas.isNotEmpty()) add(if (contenido.subcarpetas.size == 1) "1 carpeta" else "${contenido.subcarpetas.size} carpetas")
                    add("${todasDentro.size} canciones")
                    add(formatearDuracionLarga(todasDentro.sumOf { it.duracionMs }))
                }
                Text(partes.joinToString(" · "), color = Paleta.TextoSec, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { rep.reproducir(todasDentro, 0) }, colors = ButtonDefaults.buttonColors(containerColor = Paleta.Primario, contentColor = Paleta.SobrePrimario)) {
                        Icon(Iconos.Reproducir, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Reproducir", fontWeight = FontWeight.Bold)
                    }
                    BotonTonal(onClick = { rep.reproducir(mezclar(todasDentro), 0) }) {
                        Icon(Iconos.Aleatorio, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Aleatorio")
                    }
                }
            }
        }
        contenidoCarpeta(contenido, actual, rep, alAbrir, alMenu)
    }
}

/** Primero las subcarpetas y después las canciones sueltas de la carpeta, como en un explorador de archivos. */
private fun LazyListScope.contenidoCarpeta(
    contenido: ContenidoCarpeta, actual: String?, rep: ReproductorViewModel, alAbrir: (RutaCarpeta) -> Unit, alMenu: (Cancion) -> Unit,
) {
    if (contenido.subcarpetas.isNotEmpty()) {
        item(key = "titulo-carpetas") { Encabezado("CARPETAS  ${contenido.subcarpetas.size}") }
        items(contenido.subcarpetas, key = { "c|" + it.ruta.partes.joinToString("/") + "|" + it.ruta.raiz }, contentType = { "carpeta" }) { s ->
            FilaCarpeta(s, { alAbrir(s.ruta) }) { rep.reproducir(s.canciones, 0) }
        }
    }
    if (contenido.canciones.isNotEmpty()) {
        item(key = "titulo-canciones") { Encabezado("CANCIONES  ${contenido.canciones.size}") }
        itemsIndexed(contenido.canciones, key = { _, c -> "s|" + c.id }, contentType = { _, _ -> "cancion" }) { i, c ->
            FilaCancion(c, c.id == actual, { rep.reproducir(contenido.canciones, i) }, { alMenu(c) })
        }
    }
}

@Composable
private fun Encabezado(texto: String) =
    Text(texto, Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp), color = Paleta.TextoSec, fontSize = 12.sp, fontWeight = FontWeight.Bold)

@Composable
private fun FilaCarpeta(s: Subcarpeta, alAbrir: () -> Unit, alReproducir: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(64.dp).clickable(onClick = alAbrir).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(Paleta.Superficie), contentAlignment = Alignment.Center) {
            Icon(Iconos.Carpeta, null, tint = Paleta.Primario, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(s.ruta.nombre, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            Text(if (s.canciones.size == 1) "1 canción" else "${s.canciones.size} canciones", maxLines = 1, fontSize = 12.sp, color = Paleta.TextoSec)
        }
        IconButton(onClick = alReproducir) { Icon(Iconos.Reproducir, "Reproducir ${s.ruta.nombre}", tint = Paleta.TextoSec) }
    }
}
