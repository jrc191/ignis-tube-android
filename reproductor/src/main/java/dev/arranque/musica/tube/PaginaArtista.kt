package dev.arranque.musica.tube

import android.graphics.Bitmap
import android.util.LruCache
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.AlbumEnLinea
import dev.arranque.musica.domain.ArtistaEnLinea
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.CoincidenciasEnLinea
import dev.arranque.musica.domain.NombresMusica
import dev.arranque.musica.enlinea.YouTubeMusic
import dev.arranque.musica.presentation.DetalleColeccion
import dev.arranque.musica.presentation.FilaCancion
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.ImagenQueAparece
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.ReproductorViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** Lo que se sabe de un artista en YouTube Music mientras la app está abierta (también «no existe»). Los fallos no. */
object ArtistasEnLinea {
    private class Guardado(val artista: ArtistaEnLinea?)
    private val guardados = ConcurrentHashMap<String, Guardado>()

    private fun clave(nombre: String) = NombresMusica.normalizar(nombre)

    /** Lo ya pedido: `Pair(true, artista)` si está en memoria (artista null = no lo hay), `Pair(false, null)` si no. */
    fun enMemoria(nombre: String): Pair<Boolean, ArtistaEnLinea?> =
        guardados[clave(nombre)]?.let { true to it.artista } ?: (false to null)

    suspend fun obtener(nombre: String): ArtistaEnLinea? {
        guardados[clave(nombre)]?.let { return it.artista }
        val a = withContext(Dispatchers.IO) { YouTubeMusic.artista(nombre) }
        guardados[clave(nombre)] = Guardado(a)
        return a
    }
}

/** Estado de la parte de YouTube Music de la página de un artista. */
sealed interface CargaArtista {
    data object Cargando : CargaArtista
    data class Listo(val artista: ArtistaEnLinea) : CargaArtista
    /** YouTube Music no tiene un artista con ese nombre. */
    data object NoEncontrado : CargaArtista
    data object Fallo : CargaArtista
    /** «Solo con Wi-Fi» y la red es de datos móviles: no se pide. */
    data object SinRed : CargaArtista
}

private fun enMemoria(nombre: String): CargaArtista? {
    val (hay, a) = ArtistasEnLinea.enMemoria(nombre)
    return when { !hay -> null; a == null -> CargaArtista.NoEncontrado; else -> CargaArtista.Listo(a) }
}

/** Lo ya guardado sale al momento, sin pasar por «cargando»; `reintento` lo vuelve a pedir tras un fallo. */
@Composable
private fun rememberArtistaEnLinea(nombre: String, reintento: Int): CargaArtista {
    val inicial = remember(nombre) { enMemoria(nombre) ?: CargaArtista.Cargando }
    val estado by produceState(inicial, nombre, reintento) {
        enMemoria(nombre)?.let { value = it; return@produceState }
        value = CargaArtista.Cargando
        value = try {
            ArtistasEnLinea.obtener(nombre)?.let { CargaArtista.Listo(it) } ?: CargaArtista.NoEncontrado
        } catch (e: CancellationException) {
            throw e
        } catch (_: dev.arranque.musica.domain.RedNoPermitida) {
            CargaArtista.SinRed
        } catch (_: Exception) {
            CargaArtista.Fallo
        }
    }
    return estado
}

/**
 * Página de un artista: lo que hay de él en la biblioteca y, debajo, lo de YouTube Music (populares sin las que ya
 * están en local, y sus discos). «Reproducir» y «Aleatorio» usan las dos partes en una sola cola. Lo local se ve al
 * momento; lo de YouTube llega después.
 */
@Composable
fun PaginaArtista(
    nombre: String,
    locales: List<Cancion>,
    rep: ReproductorViewModel,
    alMenu: (Cancion) -> Unit,
    explorar: (String) -> Unit,
) {
    var reintento by remember { mutableIntStateOf(0) }
    // «Solo con Wi-Fi» con datos móviles: solo lo de la biblioteca.
    val permitido = rememberYouTubePermitido()
    val carga = if (permitido) rememberArtistaEnLinea(nombre, reintento) else CargaArtista.SinRed
    val artista = (carga as? CargaArtista.Listo)?.artista
    val populares = remember(locales, artista) { artista?.let { CoincidenciasEnLinea.sinDuplicados(locales, it.populares) }.orEmpty() }
    val cola = remember(locales, populares) { locales + populares }
    val actual by rep.actualId.collectAsState()
    val albumes = locales.map { it.album }.filter { it.isNotBlank() }.distinct().size
    val subtitulo = when {
        locales.isEmpty() && artista != null -> "En YouTube Music"
        locales.isEmpty() -> ""
        albumes == 1 -> "1 álbum en tu biblioteca"
        else -> "$albumes álbumes en tu biblioteca"
    }
    // Sin canciones locales, la foto sale de YouTube Music.
    val foto = artista?.foto
    DetalleColeccion(
        titulo = nombre, subtitulo = subtitulo, canciones = locales, rep = rep, numerar = false, alMenu = alMenu, enlace = null,
        esArtista = true,
        portada = if (locales.isEmpty() && foto != null) ({ ImagenEnLinea(foto, 200.dp, CircleShape, "Foto de $nombre") }) else null,
        cola = cola, rotuloPistas = "EN TU BIBLIOTECA",
        mas = {
            when (carga) {
                CargaArtista.Cargando -> item(key = "yt-artista-cargando") {
                    Column {
                        Rotulo("POPULARES EN YOUTUBE MUSIC")
                        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.Center) {
                            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                        }
                    }
                }
                CargaArtista.Fallo -> item(key = "yt-artista-fallo") {
                    Column {
                        Rotulo("POPULARES EN YOUTUBE MUSIC")
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("No se pudo cargar de YouTube Music. ¿Hay conexión?", Modifier.weight(1f), color = Paleta.TextoSec, fontSize = 14.sp)
                            Spacer(Modifier.width(8.dp))
                            TextButton({ reintento++ }) { Text("Reintentar") }
                        }
                    }
                }
                CargaArtista.SinRed -> item(key = "yt-artista-sin-red") {
                    Text(
                        "Sin Wi-Fi: lo de YouTube Music se verá al conectarte a una red Wi-Fi.",
                        Modifier.padding(16.dp), color = Paleta.TextoSec, fontSize = 13.sp,
                    )
                }
                CargaArtista.NoEncontrado -> item(key = "yt-artista-buscar") { EnlaceBuscar(nombre) { explorar(nombre) } }
                is CargaArtista.Listo -> seccionesEnLinea(carga.artista, populares, cola, locales.size, actual, rep, alMenu) { a ->
                    explorar("${a.titulo} ${carga.artista.nombre}")
                }
            }
        },
    )
}

private fun LazyListScope.seccionesEnLinea(
    artista: ArtistaEnLinea,
    populares: List<Cancion>,
    cola: List<Cancion>,
    desde: Int,
    actual: String?,
    rep: ReproductorViewModel,
    alMenu: (Cancion) -> Unit,
    alAlbum: (AlbumEnLinea) -> Unit,
) {
    if (populares.isNotEmpty()) {
        item(key = "cab-yt-populares") { Rotulo("POPULARES EN YOUTUBE MUSIC") }
        // Al pulsar una suena la cola completa (locales y de YouTube) desde ella.
        itemsIndexed(populares, key = { _, c -> "yt-pop-" + c.id }) { i, c ->
            FilaCancion(c, c.id == actual, { rep.reproducir(cola, desde + i) }, { alMenu(c) })
        }
    }
    artista.secciones.forEachIndexed { n, s ->
        item(key = "yt-albumes-$n") {
            Column {
                Rotulo(s.titulo.uppercase())
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(s.albumes, key = { it.id }) { a -> TarjetaAlbum(a) { alAlbum(a) } }
                }
            }
        }
    }
}

@Composable
private fun Rotulo(texto: String) {
    Text(texto, Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp), color = Paleta.TextoSec, fontSize = 12.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun TarjetaAlbum(a: AlbumEnLinea, alPulsar: () -> Unit) {
    Column(Modifier.width(140.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = alPulsar).padding(bottom = 6.dp)) {
        val m = a.miniatura
        if (m != null) ImagenEnLinea(m, 140.dp, RoundedCornerShape(12.dp), null)
        else Box(Modifier.size(140.dp).clip(RoundedCornerShape(12.dp)).background(Paleta.Elevada), contentAlignment = Alignment.Center) {
            Icon(Iconos.Disco, null, tint = Paleta.TextoSec)
        }
        Spacer(Modifier.height(6.dp))
        Text(a.titulo, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        a.anio?.let { Text(it.toString(), color = Paleta.TextoSec, fontSize = 12.sp) }
    }
}

@Composable
private fun EnlaceBuscar(nombre: String, alPulsar: () -> Unit) {
    Row(
        Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paleta.Superficie).clickable(onClick = alPulsar).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(IconosTube.Explorar, null, tint = Paleta.Secundario)
        Spacer(Modifier.width(12.dp))
        Text("Buscar «$nombre» en YouTube Music", Modifier.weight(1f))
        Icon(Iconos.Siguiente, null, tint = Paleta.TextoSec)
    }
}

/** Imágenes de YouTube Music ya descargadas (portadas de discos, fotos de artistas), por URL y tamaño. */
private val imagenes = LruCache<String, Bitmap>(48)

/** Imagen https cuadrada de `tamano`, descargada la primera vez y guardada en memoria. */
@Composable
fun ImagenEnLinea(url: String, tamano: Dp, forma: Shape, descripcion: String?) {
    val lado = 400
    val clave = "$lado|$url"
    val inicial = remember(clave) { imagenes.get(clave) }
    val bmp by produceState(inicial, clave) {
        if (value == null) value = withContext(Dispatchers.IO) { MiniaturasEnLinea.cargarUrl(url, lado) }?.also { imagenes.put(clave, it) }
    }
    Box(Modifier.size(tamano).clip(forma).background(Paleta.Elevada), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) ImagenQueAparece(b, b === inicial, descripcion, Modifier.fillMaxSize())
    }
}
