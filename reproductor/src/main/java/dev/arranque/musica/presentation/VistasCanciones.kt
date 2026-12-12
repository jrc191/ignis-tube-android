package dev.arranque.musica.presentation

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.Cancion
import kotlinx.coroutines.launch

/** Contenido de la pestaña Canciones según la vista elegida. */
@Composable
fun ContenidoCanciones(
    vista: VistaCanciones, lista: List<Cancion>, indiceAlfabetico: Boolean, rep: ReproductorViewModel,
    seleccion: Set<String>, cambiarSeleccion: (Set<String>) -> Unit, alMenu: (Cancion) -> Unit,
) {
    // Fundido corto al cambiar de vista (lista, compacta, cuadrícula, agrupada).
    androidx.compose.animation.Crossfade(vista, animationSpec = Animacion.VISTAS_CANCIONES.specFinita(androidx.compose.animation.core.tween(ms(160))), label = "vista-canciones") { v ->
        when {
            v == VistaCanciones.CUADRICULA -> CuadriculaCanciones(lista, rep, seleccion, cambiarSeleccion, alMenu)
            v.agrupada -> CancionesAgrupadas(v, lista, rep, seleccion, cambiarSeleccion, alMenu)
            else -> ListaPlana(lista, v == VistaCanciones.COMPACTA, indiceAlfabetico, rep, seleccion, cambiarSeleccion, alMenu)
        }
    }
}

private fun alternar(seleccion: Set<String>, id: String) = if (id in seleccion) seleccion - id else seleccion + id

@Composable
private fun ListaPlana(
    lista: List<Cancion>, compacta: Boolean, indice: Boolean, rep: ReproductorViewModel,
    seleccion: Set<String>, cambiarSeleccion: (Set<String>) -> Unit, alMenu: (Cancion) -> Unit,
) {
    // Solo cambia al pasar de canción: leer la posición aquí redibujaría toda la lista cuatro veces por segundo.
    val actual by rep.actualId.collectAsState()
    val estadoLista = rememberLazyListState()
    val ambito = rememberCoroutineScope()
    val enSel = seleccion.isNotEmpty()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), estadoLista, contentPadding = conInferior(PaddingValues(bottom = 8.dp))) {
            itemsIndexed(lista, key = { _, c -> c.id }, contentType = { _, _ -> "cancion" }) { i, c ->
                Column {
                    FilaCancion(
                        c, sonando = c.id == actual,
                        alPulsar = { if (enSel) cambiarSeleccion(alternar(seleccion, c.id)) else rep.reproducir(lista, i) },
                        alMenu = if (enSel) null else { { alMenu(c) } },
                        alMantener = { cambiarSeleccion(alternar(seleccion, c.id)) },
                        seleccionado = if (enSel) c.id in seleccion else null,
                        compacta = compacta,
                    )
                    if (!compacta) HorizontalDivider(color = Paleta.Borde.copy(alpha = 0.35f), modifier = Modifier.padding(start = 72.dp))
                }
            }
        }
        if (indice && lista.size > 25) IndiceAlfabetico(
            { letra ->
                val i = lista.indexOfFirst { letraIndice(it.titulo) >= letra && (letra != '#' || letraIndice(it.titulo) == '#') }
                if (i >= 0) ambito.launch { estadoLista.scrollToItem(i) }
            },
            // La lista pasa por debajo de la barra inferior (translúcida), pero el índice no: si no, W-Z quedan tapadas.
            Modifier.align(Alignment.CenterEnd).padding(bottom = LocalRellenoInferior.current),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CuadriculaCanciones(
    lista: List<Cancion>, rep: ReproductorViewModel,
    seleccion: Set<String>, cambiarSeleccion: (Set<String>) -> Unit, alMenu: (Cancion) -> Unit,
) {
    val actual by rep.actualId.collectAsState()
    val enSel = seleccion.isNotEmpty()
    LazyVerticalGrid(
        GridCells.Adaptive(110.dp), Modifier.fillMaxSize(), contentPadding = conInferior(PaddingValues(horizontal = 12.dp, vertical = 8.dp)),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(lista, key = { _, c -> c.id }, contentType = { _, _ -> "cancion" }) { i, c ->
            val sonando = c.id == actual
            Column(
                Modifier.clip(RoundedCornerShape(12.dp)).background(if (c.id in seleccion) Paleta.Superficie else Color.Transparent)
                    .combinedClickable(
                        onClick = { if (enSel) cambiarSeleccion(alternar(seleccion, c.id)) else rep.reproducir(lista, i) },
                        onLongClick = { cambiarSeleccion(alternar(seleccion, c.id)) },
                    ),
            ) {
                BoxWithConstraints { Portada(c.uri, maxWidth, lado = 300, esquina = 12.dp) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(top = 6.dp, start = 2.dp)) {
                        Text(c.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (sonando) Paleta.Primario else Paleta.Texto)
                        Text(c.artista, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp, color = Paleta.TextoSec)
                    }
                    if (!enSel) IconButton(onClick = { alMenu(c) }, Modifier.size(32.dp)) { Icon(Iconos.Mas3, "Opciones de ${c.titulo}", Modifier.size(18.dp), tint = Paleta.TextoSec) }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CancionesAgrupadas(
    vista: VistaCanciones, lista: List<Cancion>, rep: ReproductorViewModel,
    seleccion: Set<String>, cambiarSeleccion: (Set<String>) -> Unit, alMenu: (Cancion) -> Unit,
) {
    val actual by rep.actualId.collectAsState()
    val grupos = remember(lista, vista) { agruparVista(lista, vista) }
    var cerrados by remember(vista) { mutableStateOf(emptySet<String>()) }
    val enSel = seleccion.isNotEmpty()
    val plegar = Animacion.VISTAS_CANCIONES.activa
    LazyColumn(Modifier.fillMaxSize(), contentPadding = conInferior(PaddingValues(bottom = 8.dp))) {
        grupos.forEach { g ->
            val abierto = g.clave !in cerrados
            stickyHeader(key = "h|${g.clave}", contentType = "cabecera") {
                CabeceraGrupo(g, abierto, { cerrados = if (abierto) cerrados + g.clave else cerrados - g.clave }, { rep.reproducir(g.canciones, 0) }, Modifier.background(Paleta.Lienzo))
            }
            if (abierto) itemsIndexed(g.canciones, key = { _, c -> "${g.clave}|${c.id}" }, contentType = { _, _ -> "cancion" }) { i, c ->
                // Al plegar/desplegar, las filas se funden y las de abajo se recolocan (no se anima al hacer scroll).
                Box(if (plegar) Modifier.animateItem(fadeInSpec = androidx.compose.animation.core.tween(ms(160)), fadeOutSpec = androidx.compose.animation.core.tween(ms(120))) else Modifier) {
                FilaCancion(
                    c, sonando = c.id == actual,
                    alPulsar = { if (enSel) cambiarSeleccion(alternar(seleccion, c.id)) else rep.reproducir(g.canciones, i) },
                    alMenu = if (enSel) null else { { alMenu(c) } },
                    alMantener = { cambiarSeleccion(alternar(seleccion, c.id)) },
                    seleccionado = if (enSel) c.id in seleccion else null,
                    numero = if (vista == VistaCanciones.ALBUM) (if (c.pista > 0) c.pista else i + 1) else null,
                )
                }
            }
        }
    }
}

/** Chip «Vista: …» con el menú para elegir cómo se ven las canciones; la elección se guarda y vale para toda la app. */
@Composable
fun SelectorVista(vista: VistaCanciones) {
    var menu by remember { mutableStateOf(false) }
    Box {
        ChipFiltro("Vista: ${vista.etiqueta} ▾", true, Iconos.Cuadricula) { menu = true }
        androidx.compose.material3.DropdownMenu(menu, { menu = false }, shape = Flotantes.FormaMenu, containerColor = Flotantes.Fondo) {
            VistaCanciones.entries.forEach { v ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(v.etiqueta, color = if (v == vista) Paleta.Primario else Paleta.Texto) },
                    onClick = { Ajustes.fijarVistaCanciones(v); menu = false },
                )
            }
        }
    }
}

/** Una canción en cuadrícula: portada, título y artista, con su menú. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CeldaCancion(modifier: Modifier, c: Cancion, sonando: Boolean, alPulsar: () -> Unit, alMenu: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).combinedClickable(onClick = alPulsar, onLongClick = alMenu)) {
        BoxWithConstraints { Portada(c.uri, maxWidth, lado = 300, esquina = 12.dp) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(top = 6.dp, start = 2.dp)) {
                Text(c.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (sonando) Paleta.Primario else Paleta.Texto)
                Text(c.artista, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp, color = Paleta.TextoSec)
            }
            IconButton(onClick = alMenu, Modifier.size(32.dp)) { Icon(Iconos.Mas3, "Opciones de ${c.titulo}", Modifier.size(18.dp), tint = Paleta.TextoSec) }
        }
    }
}

/** Encabezado de un grupo: con portada y artista en «Por álbum»; plegable; con botón para reproducirlo entero. */
@Composable
fun CabeceraGrupo(g: GrupoVista, abierto: Boolean, alAlternar: () -> Unit, alReproducir: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clickable(onClick = alAlternar).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // El indicador gira de ▸ (plegado) a ▾ (abierto).
        val giro by androidx.compose.animation.core.animateFloatAsState(if (abierto) 90f else 0f, Animacion.VISTAS_CANCIONES.spec(androidx.compose.animation.core.tween(ms(180))), label = "plegado")
        Text("▸", Modifier.width(18.dp).graphicsLayer { rotationZ = giro }, color = Paleta.Secundario, fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (g.portadaUri != null) { Portada(g.portadaUri, 52.dp, lado = 120, esquina = 8.dp); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            Text(g.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Paleta.Secundario)
            if (g.subtitulo != null) Text(g.subtitulo, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = Paleta.TextoSec)
        }
        Text("${g.canciones.size}", fontSize = 12.sp, color = Paleta.TextoSec)
        IconButton(onClick = alReproducir) { Icon(Iconos.Reproducir, "Reproducir ${g.titulo}", tint = Paleta.TextoSec) }
    }
}
