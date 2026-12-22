package dev.arranque.musica.tele

import dev.arranque.musica.domain.albumConocido
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.ListaReproduccion
import dev.arranque.musica.domain.Mix
import dev.arranque.musica.inicio.Imagen
import dev.arranque.musica.inicio.Tarjeta
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Manrope
import dev.arranque.musica.presentation.Paleta

/** Los filtros de la biblioteca de la tele, en el orden de las apps de música de la tele. */
private val FILTROS = listOf("Todo", "Listas", "Artistas", "Álbumes")

/**
 * «Tu biblioteca» de Ignis Tube TV en el estilo Escena: el título a lo grande y unas píldoras para filtrar (Todo, Listas,
 * Artistas, Álbumes). «Todo» enseña una fila de tarjetas por cada tipo; cada filtro, una rejilla. Las tarjetas son las de
 * Inicio (aro blanco con el foco, redondas las de artistas). Las listas incluyen los mixes automáticos y, al final,
 * crear una nueva.
 */
@Composable
internal fun BibliotecaTele(
    todas: List<Cancion>,
    listas: List<ListaReproduccion>,
    automaticas: List<Mix>,
    alMix: (Mix) -> Unit,
    alAlbum: (String) -> Unit,
    alArtista: (String) -> Unit,
    alLista: (ListaReproduccion) -> Unit,
    alCrearLista: () -> Unit,
) {
    var filtro by rememberSaveable { mutableIntStateOf(0) }
    val tarjetasListas = remember(listas, automaticas) {
        buildList {
            listas.forEach { l ->
                add(Tarjeta("lista-${l.id}", l.nombre, "Lista · ${l.canciones} canciones", Imagen.DeCancion(l.portadaUri), "Listas", icono = Iconos.ColaMusica) { alLista(l) })
            }
            automaticas.forEach { m ->
                add(Tarjeta("mix-${m.clave}", m.titulo, m.subtitulo, Imagen.DeCancion(m.portadaUri), "Listas", icono = Iconos.Aleatorio) { alMix(m) })
            }
            add(Tarjeta("nueva-lista", "Crear lista", "Agrupa canciones para cada momento", Imagen.DeUrl(null), "Listas", icono = Iconos.ListaMas, alPulsar = alCrearLista))
        }
    }
    val tarjetasArtistas = remember(todas) {
        todas.flatMap { c -> c.artistas.map { it to c } }.groupBy({ it.first }, { it.second })
            .entries.sortedByDescending { it.value.size }
            .map { (a, cs) -> Tarjeta("art-$a", a, "Artista · ${cs.size} canciones", Imagen.DeCancion(cs.first().uri), "Artistas", redonda = true) { alArtista(a) } }
    }
    val tarjetasAlbumes = remember(todas) {
        todas.filter { it.albumConocido != null }.groupBy { it.album }.entries.sortedByDescending { e -> e.value.maxOf { it.anadida } }
            .map { (n, cs) -> Tarjeta("alb-$n", n, cs.first().artista, Imagen.DeCancion(cs.first().uri), "Álbumes") { alAlbum(n) } }
    }
    val primerFiltro = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        androidx.compose.runtime.withFrameNanos { }
        androidx.compose.runtime.withFrameNanos { }
        runCatching { primerFiltro.requestFocus() }
    }

    Column(Modifier.fillMaxSize().background(Paleta.Lienzo)) {
        Text(
            "Tu biblioteca", Modifier.padding(start = 32.dp, top = 40.dp),
            fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope, letterSpacing = (-1).sp,
        )
        Row(Modifier.padding(start = 32.dp, top = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FILTROS.forEachIndexed { i, t ->
                PildoraTele(t, filtro == i, if (i == 0) Modifier.focusRequester(primerFiltro) else Modifier) { filtro = i }
            }
        }
        val vacio = todas.isEmpty() && listas.isEmpty() && automaticas.isEmpty()
        when {
            vacio -> Text(
                "Aún no hay nada aquí. Conecta tu móvil para ver su música, o guarda en listas lo que escuches de YouTube Music.",
                Modifier.padding(32.dp).width(560.dp), fontSize = 17.sp, color = Paleta.TextoSec,
            )
            filtro == 0 -> LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = 40.dp)) {
                listOf("Listas" to tarjetasListas, "Artistas" to tarjetasArtistas.take(30), "Álbumes" to tarjetasAlbumes.take(30))
                    .filter { it.second.isNotEmpty() }
                    .forEach { (titulo, tarjetas) ->
                        item(key = "fila-$titulo") {
                            Column {
                                Text(titulo, Modifier.padding(start = 32.dp, top = 18.dp, bottom = 10.dp), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope)
                                LazyRow(contentPadding = PaddingValues(horizontal = 28.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    items(tarjetas, key = { it.clave }, contentType = { "tarjeta" }) { t -> TarjetaTele(t, Modifier) {} }
                                }
                            }
                        }
                    }
            }
            else -> {
                val tarjetas = when (filtro) { 1 -> tarjetasListas; 2 -> tarjetasArtistas; else -> tarjetasAlbumes }
                LazyVerticalGrid(
                    GridCells.Adaptive(166.dp), Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 12.dp, bottom = 40.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(tarjetas, key = { it.clave }, contentType = { "tarjeta" }) { t ->
                        Box(contentAlignment = Alignment.TopCenter) { TarjetaTele(t, Modifier) {} }
                    }
                }
            }
        }
    }
}

/** Una píldora de filtro para el mando: gris; la elegida, blanca con el texto negro; con el foco, crece y lleva un aro. */
@Composable
internal fun PildoraTele(texto: String, elegida: Boolean, extra: Modifier = Modifier, alPulsar: () -> Unit) {
    var foco by remember { mutableStateOf(false) }
    val escala by animateFloatAsState(if (foco) 1.08f else 1f, label = "pildora-tele")
    val forma = RoundedCornerShape(50)
    Box(
        Modifier.graphicsLayer { scaleX = escala; scaleY = escala }.then(extra)
            .onFocusChanged { foco = it.isFocused }
            .then(if (foco) Modifier.border(2.dp, Color.White, forma).padding(3.dp) else Modifier.padding(3.dp))
            .clip(forma).background(if (elegida) Color.White else Paleta.Tonal)
            .clickable(interactionSource = null, indication = null, onClick = alPulsar)
            .padding(horizontal = 18.dp, vertical = 9.dp),
    ) {
        Text(texto, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (elegida) Color.Black else Paleta.Texto)
    }
}
