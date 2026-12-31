package dev.arranque.musica.tube

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import dev.arranque.musica.presentation.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.AlbumEnLinea
import dev.arranque.musica.domain.Artistas
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.DiscoEnLinea
import dev.arranque.musica.domain.Discografia
import dev.arranque.musica.domain.EnlaceEnLinea
import dev.arranque.musica.enlinea.YouTubeMusic
import dev.arranque.musica.presentation.DetalleColeccion
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.ReproductorViewModel
import dev.arranque.musica.presentation.conInferior
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private sealed interface Carga<out T> {
    data object Cargando : Carga<Nothing>
    data class Listo<T>(val valor: T) : Carga<T>
    data object Fallo : Carga<Nothing>
}

/** Carga `pedir` (y la repite con `reintento`); los fallos de red quedan en [Carga.Fallo]. */
@Composable
private fun <T> rememberCarga(clave: Any, reintento: Int, pedir: suspend () -> T?): Carga<T?> {
    val estado by produceState<Carga<T?>>(Carga.Cargando, clave, reintento) {
        value = Carga.Cargando
        value = try { Carga.Listo(pedir()) } catch (e: CancellationException) { throw e } catch (_: Exception) { Carga.Fallo }
    }
    return estado
}

@Composable
private fun Esperando() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
private fun ConFallo(texto: String, reintentar: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(texto, Modifier.weight(1f), color = Paleta.TextoSec, fontSize = 14.sp)
        Spacer(Modifier.width(8.dp))
        TextButton(reintentar) { Text("Reintentar") }
    }
}

/**
 * Un disco de YouTube Music con sus canciones, con la misma ficha que los álbumes de la biblioteca (portada, reproducir,
 * aleatorio). El enlace de abajo lleva a la página del artista.
 */
@Composable
fun PaginaDisco(id: String, titulo: String, rep: ReproductorViewModel, alMenu: (Cancion) -> Unit, abrirArtista: (String) -> Unit) {
    var reintento by remember { mutableIntStateOf(0) }
    val carga = rememberCarga<DiscoEnLinea>(id, reintento) { DiscosEnLinea.obtener(id) }
    when (carga) {
        Carga.Cargando -> Esperando()
        Carga.Fallo -> ConFallo("No se pudo cargar «$titulo» de YouTube Music. ¿Hay conexión?") { reintento++ }
        is Carga.Listo -> {
            val d = carga.valor
            // Un enlace por artista: en «Feid, Alvaro Diaz» se llega a los dos, no solo al principal.
            val enlaces = d?.artista?.takeIf { it.isNotBlank() }?.let { Artistas.separar(it) }.orEmpty()
                .map { a -> "Ver a $a" to { abrirArtista(a) } }
            if (d == null) ConFallo("YouTube Music no tiene este disco.") { reintento++ }
            else DetalleColeccion(
                tipoOrigen = if (d.canciones.size == 1) dev.arranque.musica.domain.TipoOrigen.SENCILLO else dev.arranque.musica.domain.TipoOrigen.ALBUM,
                titulo = d.album.titulo,
                subtitulo = listOf(d.artista, Discografia.detalle(d.tipo, d.album.anio, null)).filter { it.isNotBlank() }.joinToString(" · "),
                canciones = d.canciones, rep = rep, numerar = true, alMenu = alMenu,
                enlace = enlaces.firstOrNull(), masEnlaces = enlaces.drop(1),
                portada = d.album.miniatura?.let { m -> @Composable { ImagenEnLinea(m, 200.dp, RoundedCornerShape(14.dp), d.album.titulo) } },
            )
        }
    }
}

/** Todos los discos de una sección de un artista («Álbumes →»), en rejilla. */
@Composable
fun PantallaMasEnLinea(enlace: EnlaceEnLinea, abrirDisco: (AlbumEnLinea) -> Unit) {
    var reintento by remember { mutableIntStateOf(0) }
    val carga = rememberCarga<List<AlbumEnLinea>>(enlace, reintento) { withContext(Dispatchers.IO) { YouTubeMusic.mas(enlace) } }
    when (carga) {
        Carga.Cargando -> Esperando()
        Carga.Fallo -> ConFallo("No se pudo cargar de YouTube Music. ¿Hay conexión?") { reintento++ }
        is Carga.Listo -> LazyVerticalGrid(
            GridCells.Adaptive(150.dp), Modifier.fillMaxSize(),
            contentPadding = conInferior(PaddingValues(16.dp)),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(carga.valor.orEmpty(), key = { it.id }, contentType = { "disco" }) { a -> TarjetaDisco(a, 150.dp) { abrirDisco(a) } }
        }
    }
}
