package dev.arranque.musica.tele.ui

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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.ArtistaEnLinea
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.CoincidenciasEnLinea
import dev.arranque.musica.domain.agruparPorArtista
import dev.arranque.musica.domain.tieneArtista
import dev.arranque.musica.enlinea.YouTubeMusic
import dev.arranque.musica.tele.red.EstadoMovil
import dev.arranque.musica.tele.red.Movil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class Vista(val titulo: String) { CANCIONES("Canciones"), ALBUMES("Álbumes"), ARTISTAS("Artistas"), LISTAS("Listas") }

/** Biblioteca del móvil emparejado; sin móvil, la pantalla para emparejar. */
@Composable
fun PantallaBiblioteca(nav: Navegacion) {
    val emparejado by Movil.emparejado.collectAsState()
    val estado by Movil.estado.collectAsState()
    if (emparejado == null || estado == EstadoMovil.SinPermiso) {
        PantallaConectar(volverAEmparejar = estado == EstadoMovil.SinPermiso)
        return
    }
    val canciones by Movil.canciones.collectAsState()
    val listas by Movil.listas.collectAsState()
    var vista by rememberSaveable { mutableStateOf(Vista.CANCIONES) }

    Column(Modifier.fillMaxSize().padding(start = 40.dp, end = 40.dp, top = 32.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Biblioteca de ${emparejado?.nombre ?: "tu móvil"}", color = ColoresTele.Texto, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text(textoEstado(estado, canciones.size), color = ColoresTele.TextoSec, fontSize = 16.sp)
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Vista.entries.forEach { v -> BotonTele(v.titulo, principal = v == vista) { vista = v } }
        }
        Spacer(Modifier.height(18.dp))
        if (canciones.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (estado is EstadoMovil.Conectando) CircularProgressIndicator(color = ColoresTele.Primario)
                else Text("No hay canciones. Abre Ignis Tube en el móvil y activa «Compartir con la tele».", color = ColoresTele.TextoSec, fontSize = 18.sp)
            }
            return@Column
        }
        when (vista) {
            Vista.CANCIONES -> {
                val ordenadas = remember(canciones) { canciones.sortedBy { it.titulo.lowercase() } }
                ListaCanciones(ordenadas, nav, cabecera = {
                    item(key = "botones") { BotonesReproducir(ordenadas, nav) }
                })
            }
            Vista.ALBUMES -> {
                val albumes = remember(canciones) {
                    canciones.filter { it.album.isNotBlank() }.groupBy { it.album }.entries.sortedBy { it.key.lowercase() }
                }
                Rejilla(albumes, { it.key }) { (nombre, cs) ->
                    Tarjeta(nombre, cs.first().artista, { PortadaTele(cs.first(), 180.dp, RoundedCornerShape(14.dp), lado = 360) }) { nav.abrir(Detalle.Album(nombre)) }
                }
            }
            Vista.ARTISTAS -> {
                val artistas = remember(canciones) { agruparPorArtista(canciones) }
                Rejilla(artistas, { it.clave }) { g ->
                    Tarjeta(g.nombre, "${g.canciones.size} canciones", { PortadaTele(g.canciones.first(), 180.dp, CircleShape, lado = 360) }) {
                        nav.abrir(Detalle.Artista(g.nombre))
                    }
                }
            }
            Vista.LISTAS -> if (listas.isEmpty()) Text("No hay listas en el móvil.", color = ColoresTele.TextoSec, fontSize = 18.sp)
            else Rejilla(listas, { it.id }) { l ->
                val portada = canciones.firstOrNull { it.id == l.portadaCancionId }
                Tarjeta(l.nombre, "${l.canciones} canciones", { PortadaTele(portada, 180.dp, RoundedCornerShape(14.dp), lado = 360) }) {
                    nav.abrir(Detalle.Lista(l.id, l.nombre))
                }
            }
        }
    }
}

private fun textoEstado(e: EstadoMovil, n: Int): String = when (e) {
    is EstadoMovil.Conectado -> "$n canciones · conectado"
    EstadoMovil.Conectando -> if (n > 0) "$n canciones · conectando…" else "Conectando con el móvil…"
    is EstadoMovil.SinRespuesta -> if (n > 0) "$n canciones · ${e.mensaje}" else e.mensaje
    EstadoMovil.SinPermiso, EstadoMovil.SinEmparejar -> ""
}

@Composable
private fun <T> Rejilla(elementos: List<T>, clave: (T) -> Any, celda: @Composable (T) -> Unit) {
    LazyVerticalGrid(
        GridCells.Adaptive(200.dp), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp, top = 6.dp, start = 6.dp, end = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        items(elementos, key = clave) { celda(it) }
    }
}

@Composable
fun Tarjeta(titulo: String, subtitulo: String, imagen: @Composable () -> Unit, alPulsar: () -> Unit) {
    Column(Modifier.enfocable(RoundedCornerShape(16.dp), alPulsar = alPulsar).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        imagen()
        Spacer(Modifier.height(10.dp))
        Text(titulo, color = ColoresTele.Texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitulo, color = ColoresTele.TextoSec, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun BotonesReproducir(canciones: List<Cancion>, nav: Navegacion) {
    Row(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        BotonTele("Reproducir", IconosTele.Reproducir, principal = true) { nav.reproducir(canciones, 0) }
        BotonTele("Aleatorio", IconosTele.Aleatorio) { nav.reproducir(canciones.shuffled(), 0) }
    }
}

/** Lista de canciones: pulsar una reproduce la lista desde ella. `cabecera` va arriba, en la misma lista. */
@Composable
fun ListaCanciones(canciones: List<Cancion>, nav: Navegacion, cola: List<Cancion> = canciones, desde: Int = 0, cabecera: LazyListScope.() -> Unit = {}, pie: LazyListScope.() -> Unit = {}) {
    val estado by nav.motor.estado.collectAsState()
    val actual = estado.actual?.id
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp, top = 4.dp, start = 4.dp, end = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        cabecera()
        filas(canciones, actual) { i -> nav.reproducir(cola, desde + i) }
        pie()
    }
}

fun LazyListScope.filas(canciones: List<Cancion>, actual: String?, prefijo: String = "", alPulsar: (Int) -> Unit) {
    itemsIndexed(canciones, key = { _, c -> prefijo + c.id }) { i, c -> FilaCancionTele(c, c.id == actual) { alPulsar(i) } }
}

@Composable
fun FilaCancionTele(c: Cancion, sonando: Boolean, alPulsar: () -> Unit) {
    Row(Modifier.fillMaxWidth().enfocable(alPulsar = alPulsar).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        PortadaTele(c, 56.dp, RoundedCornerShape(8.dp), lado = 160)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(c.titulo, color = if (sonando) ColoresTele.Primario else ColoresTele.Texto, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOf(c.artista, c.album).filter { it.isNotBlank() }.joinToString(" · "), color = ColoresTele.TextoSec, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (c.duracionMs > 0) Text(duracion(c.duracionMs), color = ColoresTele.TextoSec, fontSize = 15.sp)
    }
}

fun duracion(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

@Composable
private fun CabeceraDetalle(titulo: String, subtitulo: String, imagen: @Composable () -> Unit, canciones: List<Cancion>, nav: Navegacion) {
    Row(Modifier.padding(bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        imagen()
        Spacer(Modifier.width(28.dp))
        Column {
            Text(titulo, color = ColoresTele.Texto, fontSize = 32.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitulo.isNotBlank()) Text(subtitulo, color = ColoresTele.TextoSec, fontSize = 17.sp)
            Spacer(Modifier.height(16.dp))
            if (canciones.isNotEmpty()) BotonesReproducir(canciones, nav)
        }
    }
}

/** Álbum, artista o lista. El artista junta lo del móvil y lo de YouTube Music (sin repetir lo que ya está). */
@Composable
fun PantallaDetalle(d: Detalle, nav: Navegacion) {
    val todas by Movil.canciones.collectAsState()
    Box(Modifier.fillMaxSize().padding(start = 40.dp, end = 40.dp, top = 32.dp)) {
        when (d) {
            is Detalle.Album -> {
                val cs = remember(todas, d.nombre) { todas.filter { it.album == d.nombre }.sortedWith(compareBy({ it.pista }, { it.titulo.lowercase() })) }
                ListaCanciones(cs, nav, cabecera = {
                    item(key = "cab") { CabeceraDetalle(d.nombre, cs.firstOrNull()?.artista.orEmpty(), { PortadaTele(cs.firstOrNull(), 220.dp, RoundedCornerShape(16.dp)) }, cs, nav) }
                })
            }
            is Detalle.Lista -> {
                val cs by produceState(emptyList<Cancion>(), d.id, todas) {
                    value = try { Movil.cancionesDeLista(d.id) } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
                }
                ListaCanciones(cs, nav, cabecera = {
                    item(key = "cab") { CabeceraDetalle(d.nombre, "${cs.size} canciones", { PortadaTele(cs.firstOrNull(), 220.dp, RoundedCornerShape(16.dp)) }, cs, nav) }
                })
            }
            is Detalle.Artista -> DetalleArtista(d.nombre, todas, nav)
        }
    }
}

private sealed interface CargaYouTube {
    data object Cargando : CargaYouTube
    data class Listo(val artista: ArtistaEnLinea?) : CargaYouTube
    data object Fallo : CargaYouTube
}

@Composable
private fun DetalleArtista(nombre: String, todas: List<Cancion>, nav: Navegacion) {
    val locales = remember(todas, nombre) { todas.filter { it.tieneArtista(nombre) }.sortedWith(compareBy({ it.album.lowercase() }, { it.pista })) }
    var reintento by remember { mutableIntStateOf(0) }
    val carga by produceState<CargaYouTube>(CargaYouTube.Cargando, nombre, reintento) {
        value = CargaYouTube.Cargando
        value = try {
            CargaYouTube.Listo(withContext(Dispatchers.IO) { YouTubeMusic.artista(nombre) })
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            CargaYouTube.Fallo
        }
    }
    val artista = (carga as? CargaYouTube.Listo)?.artista
    val populares = remember(locales, artista) { artista?.let { CoincidenciasEnLinea.sinDuplicados(locales, it.populares) }.orEmpty() }
    val cola = remember(locales, populares) { locales + populares }
    val estado by nav.motor.estado.collectAsState()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp, top = 4.dp, start = 4.dp, end = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item(key = "cab") {
            val foto = artista?.foto
            CabeceraDetalle(
                nombre, if (locales.isNotEmpty()) "${locales.size} canciones en tu móvil" else "En YouTube Music",
                { if (locales.isEmpty() && foto != null) ImagenTele(foto, 220.dp, CircleShape) else PortadaTele(locales.firstOrNull(), 220.dp, CircleShape) },
                cola, nav,
            )
        }
        if (locales.isNotEmpty()) {
            item(key = "rot-movil") { Rotulo("EN TU MÓVIL") }
            filas(locales, estado.actual?.id, "m-") { i -> nav.reproducir(cola, i) }
        }
        when (val c = carga) {
            CargaYouTube.Cargando -> item(key = "yt-cargando") {
                Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator(color = ColoresTele.Primario) }
            }
            CargaYouTube.Fallo -> item(key = "yt-fallo") {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("No se pudo cargar de YouTube Music.", color = ColoresTele.TextoSec, fontSize = 16.sp)
                    Spacer(Modifier.width(16.dp))
                    BotonTele("Reintentar") { reintento++ }
                }
            }
            is CargaYouTube.Listo -> {
                if (populares.isNotEmpty()) {
                    item(key = "rot-yt") { Rotulo("POPULARES EN YOUTUBE MUSIC") }
                    filas(populares, estado.actual?.id, "y-") { i -> nav.reproducir(cola, locales.size + i) }
                }
                c.artista?.secciones?.forEachIndexed { n, s ->
                    item(key = "sec-$n") {
                        Column {
                            Rotulo(s.titulo.uppercase())
                            Row(Modifier.padding(start = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                s.albumes.take(6).forEach { a ->
                                    Box(Modifier.width(200.dp)) {
                                        // Sin página de álbum todavía: se busca en Explorar.
                                        Tarjeta(a.titulo, a.anio?.toString().orEmpty(), { ImagenTele(a.miniatura, 180.dp, RoundedCornerShape(14.dp), lado = 360) }) {
                                            BusquedaTele.consulta.value = "${a.titulo} $nombre"
                                            nav.irA(Seccion.EXPLORAR)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Rotulo(texto: String) {
    Text(texto, Modifier.padding(start = 14.dp, top = 18.dp, bottom = 8.dp), color = ColoresTele.TextoSec, fontSize = 14.sp, fontWeight = FontWeight.Bold)
}
