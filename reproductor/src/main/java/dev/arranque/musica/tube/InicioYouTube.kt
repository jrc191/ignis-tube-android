package dev.arranque.musica.tube

import android.content.Context
import android.widget.Toast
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.ArtistaEnLinea
import dev.arranque.musica.domain.ArtistaResumen
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.InicioEnLinea
import dev.arranque.musica.domain.ListaEnLinea
import dev.arranque.musica.domain.NombresMusica
import dev.arranque.musica.domain.UriEnLinea
import dev.arranque.musica.enlinea.YouTubeMusic
import dev.arranque.musica.presentation.BotonTonal
import dev.arranque.musica.presentation.CampoTexto
import dev.arranque.musica.presentation.ContenedorMusica
import dev.arranque.musica.presentation.DetalleColeccion
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Manrope
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.ReproductorViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** Radios de artistas (su canción más popular y las parecidas de YouTube Music), guardadas mientras la app está abierta. */
object RadiosEnLinea {
    private val guardadas = ConcurrentHashMap<String, List<Cancion>>()

    /** La radio del artista: su canción más popular y, detrás, las parecidas. Vacía si YouTube no lo conoce. */
    suspend fun deArtista(nombre: String): List<Cancion> {
        val clave = NombresMusica.normalizar(nombre)
        guardadas[clave]?.let { return it }
        val a = ArtistasEnLinea.obtener(nombre) ?: return emptyList()
        val semilla = a.populares.firstOrNull() ?: return emptyList()
        val id = UriEnLinea.videoId(semilla.uri) ?: return emptyList()
        val radio = (listOf(semilla) + withContext(Dispatchers.IO) { YouTubeMusic.radio(id) }).distinctBy { it.id }
        guardadas[clave] = radio
        return radio
    }
}

/** Las listas de la portada de YouTube Music, pedidas una vez por sesión. */
internal object ListasActuales {
    @Volatile var guardadas: List<ListaEnLinea>? = null

    suspend fun obtener(): List<ListaEnLinea> =
        guardadas ?: withContext(Dispatchers.IO) { YouTubeMusic.listasActuales() }.also { guardadas = it }
}

/**
 * Inicio, con YouTube Music: radios de los artistas que más escuchas (y de los que sigues), radios de artistas
 * parecidos y las listas que destaca ahora YouTube Music. Sin conexión permitida, nada.
 */
fun LazyListScope.seccionesInicioEnLinea(
    masEscuchados: List<String>,
    abrirRadio: (String) -> Unit,
    abrirLista: (ListaEnLinea) -> Unit,
) {
    item(key = "inicio-radios") { Radios(masEscuchados, abrirRadio) }
    item(key = "inicio-listas") { Listas(abrirLista) }
}

@Composable
private fun TituloInicio(texto: String) {
    Text(texto, Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 10.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope)
}

@Composable
private fun Radios(masEscuchados: List<String>, abrirRadio: (String) -> Unit) {
    if (!rememberYouTubePermitido()) return
    val seguidos by ArtistasSeguidos.lista.collectAsState()
    val semillas = remember(masEscuchados, seguidos) { InicioEnLinea.semillas(masEscuchados, seguidos.map { it.nombre }) }
    if (semillas.isEmpty()) return
    // Cada artista (foto y parecidos) llega cuando llega; las tarjetas salen al momento con su inicial.
    val artistas by produceState(emptyMap<String, ArtistaEnLinea>(), semillas) {
        val m = LinkedHashMap<String, ArtistaEnLinea>()
        for (s in semillas) {
            val a = try { ArtistasEnLinea.obtener(s) } catch (e: CancellationException) { throw e } catch (_: Exception) { null } ?: continue
            m[s] = a
            value = LinkedHashMap(m)
        }
    }
    Column {
        TituloInicio("Radios para ti")
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(semillas, key = { "r-$it" }, contentType = { "radio" }) { s -> TarjetaRadio(s, artistas[s]?.foto) { abrirRadio(s) } }
        }
        val parecidos = remember(artistas, semillas) { InicioEnLinea.parecidos(semillas, semillas.map { artistas[it]?.similares.orEmpty() }) }
        if (parecidos.isNotEmpty()) {
            TituloInicio("Radios de artistas parecidos")
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(parecidos, key = { "p-${it.id}" }, contentType = { "radio" }) { a: ArtistaResumen -> TarjetaRadio(a.nombre, a.foto) { abrirRadio(a.nombre) } }
            }
        }
    }
}

@Composable
private fun TarjetaRadio(artista: String, foto: String?, alPulsar: () -> Unit) {
    Column(Modifier.width(148.dp).pulsacionTarjeta("Radio de $artista", alPulsar)) {
        Box {
            if (foto != null) ImagenEnLinea(foto, 148.dp, RoundedCornerShape(18.dp), null)
            else Box(Modifier.size(148.dp).clip(RoundedCornerShape(18.dp)).background(Paleta.Elevada), contentAlignment = Alignment.Center) {
                Text(artista.take(1).uppercase(), fontSize = 52.sp, fontWeight = FontWeight.Bold, color = Paleta.Secundario)
            }
            Box(Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(50)).background(Paleta.Lienzo.copy(alpha = 0.75f)).padding(horizontal = 8.dp, vertical = 4.dp)) {
                Icon(IconosTube.Radio, null, Modifier.size(16.dp), tint = Paleta.Primario)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("Radio de $artista", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, fontFamily = Manrope)
        Text("Con $artista y parecidos", fontSize = 12.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Listas(abrirLista: (ListaEnLinea) -> Unit) {
    if (!rememberYouTubePermitido()) return
    val listas by produceState(ListasActuales.guardadas.orEmpty()) {
        value = try { ListasActuales.obtener() } catch (e: CancellationException) { throw e } catch (_: Exception) { value }
    }
    if (listas.isEmpty()) return
    Column {
        TituloInicio("Listas actuales")
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(listas.take(20), key = { "l-${it.id}" }, contentType = { "lista-yt" }) { l ->
                Column(Modifier.width(148.dp).pulsacionTarjeta(l.titulo) { abrirLista(l) }) {
                    val m = l.miniatura
                    if (m != null) ImagenEnLinea(m, 148.dp, RoundedCornerShape(18.dp), null)
                    else Box(Modifier.size(148.dp).clip(RoundedCornerShape(18.dp)).background(Paleta.Elevada), contentAlignment = Alignment.Center) {
                        Icon(Iconos.ColaMusica, null, tint = Paleta.TextoSec)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(l.titulo, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, fontFamily = Manrope)
                    if (l.autor.isNotBlank()) Text(l.autor, fontSize = 12.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// ---------- Páginas de una radio y de una lista de YouTube Music ----------

/** Carga `pedir`; null mientras carga. Un fallo deja `fallo` a true. */
@Composable
private fun rememberCanciones(clave: Any, reintento: Int, pedir: suspend () -> List<Cancion>): Pair<List<Cancion>?, Boolean> {
    val estado by produceState<Pair<List<Cancion>?, Boolean>>(null to false, clave, reintento) {
        value = null to false
        value = try { pedir() to false } catch (e: CancellationException) { throw e } catch (_: Exception) { null to true }
    }
    return estado
}

@Composable
private fun CargandoOFallo(fallo: Boolean, reintentar: () -> Unit) {
    if (!fallo) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    else Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("No se pudo cargar de YouTube Music. ¿Hay conexión?", Modifier.weight(1f), color = Paleta.TextoSec, fontSize = 14.sp)
        TextButton(reintentar) { Text("Reintentar") }
    }
}

/** La radio de un artista, con la ficha de siempre (reproducir, aleatorio) y «Guardar como lista». */
@Composable
fun PaginaRadio(artista: String, rep: ReproductorViewModel, alMenu: (Cancion) -> Unit, abrirArtista: (String) -> Unit) {
    var reintento by remember { mutableIntStateOf(0) }
    val (canciones, fallo) = rememberCanciones(artista, reintento) { RadiosEnLinea.deArtista(artista) }
    if (canciones == null) { CargandoOFallo(fallo) { reintento++ }; return }
    val foto = ArtistasEnLinea.enMemoria(artista).second?.foto
    DetalleColeccion(
        tipoOrigen = dev.arranque.musica.domain.TipoOrigen.RADIO, titulo = "Radio de $artista", subtitulo = "Con $artista y artistas parecidos", canciones = canciones, rep = rep, numerar = false,
        alMenu = alMenu, enlace = "Ver a $artista" to { abrirArtista(artista) },
        portada = foto?.let { f -> @Composable { ImagenEnLinea(f, 200.dp, CircleShape, artista) } },
        debajo = { Spacer(Modifier.height(10.dp)); BotonGuardarComoLista("Radio de $artista", canciones) },
    )
}

/** Una lista de YouTube Music, con «Guardar como lista». */
@Composable
fun PaginaListaEnLinea(id: String, titulo: String, rep: ReproductorViewModel, alMenu: (Cancion) -> Unit) {
    var reintento by remember { mutableIntStateOf(0) }
    val (canciones, fallo) = rememberCanciones(id, reintento) { withContext(Dispatchers.IO) { YouTubeMusic.cancionesDeLista(id) } }
    if (canciones == null) { CargandoOFallo(fallo) { reintento++ }; return }
    DetalleColeccion(
        tipoOrigen = dev.arranque.musica.domain.TipoOrigen.LISTA, titulo = titulo, subtitulo = "Lista de YouTube Music", canciones = canciones, rep = rep, numerar = false, alMenu = alMenu, enlace = null,
        debajo = { Spacer(Modifier.height(10.dp)); BotonGuardarComoLista(titulo, canciones) },
    )
}

// ---------- Guardar como lista ----------

/**
 * Guarda una colección (mix, radio, lista de YouTube) como una lista normal, con el nombre que se elija: luego se le
 * pueden ir añadiendo canciones como a cualquier otra.
 */
@Composable
fun BotonGuardarComoLista(nombreBase: String, canciones: List<Cancion>) {
    val ctx = LocalContext.current
    val ambito = rememberCoroutineScope()
    var nombre by remember { mutableStateOf<String?>(null) }
    BotonTonal(
        onClick = {
            ambito.launch {
                val existentes = ContenedorMusica.obtener(ctx).listas.listas.first().map { it.nombre }
                nombre = InicioEnLinea.nombreLibre(nombreBase, existentes)
            }
        },
        enabled = canciones.isNotEmpty(),
    ) {
        Icon(Iconos.ListaMas, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Guardar como lista")
    }
    val n = nombre
    if (n != null) {
        var texto by remember(n) { mutableStateOf(n) }
        dev.arranque.musica.presentation.Dialogo(
            onDismissRequest = { nombre = null },
            title = { Text("Guardar como lista") },
            text = {
                Column {
                    Text("Se crea una lista con estas ${canciones.size} canciones. Luego puedes añadirle más.", color = Paleta.TextoSec, fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    CampoTexto(texto, { texto = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Nombre") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    nombre = null
                    ambito.launch { guardarComoLista(ctx, texto, canciones) }
                }, enabled = texto.isNotBlank()) { Text("Guardar") }
            },
            dismissButton = { TextButton({ nombre = null }) { Text("Cancelar") } },
        )
    }
}

/** Crea la lista `nombre` con `canciones` (las de YouTube se guardan antes para poder ir en listas). */
suspend fun guardarComoLista(ctx: Context, nombre: String, canciones: List<Cancion>): Long? {
    val c = ContenedorMusica.obtener(ctx)
    guardarEnLinea(ctx, canciones)
    val id = c.gestionarListas.crear(nombre) ?: return null
    for (cancion in canciones.distinctBy { it.id }) c.listas.anadir(id, cancion.id)
    Toast.makeText(ctx, "Guardada como «${nombre.trim()}»", Toast.LENGTH_SHORT).show()
    return id
}

/** Las canciones de YouTube, guardadas en la base para poder ponerlas en listas (no salen en la biblioteca). */
suspend fun guardarEnLinea(ctx: Context, canciones: List<Cancion>) {
    val enLinea = canciones.filter { UriEnLinea.videoId(it.uri) != null }
    if (enLinea.isEmpty()) return
    (ContenedorMusica.obtener(ctx).biblioteca as? dev.arranque.musica.data.RepositorioSqlite)?.guardarEnLinea(enLinea)
}
