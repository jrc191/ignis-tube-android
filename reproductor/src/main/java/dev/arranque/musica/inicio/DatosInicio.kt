package dev.arranque.musica.inicio

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import dev.arranque.musica.domain.AlbumEnLinea
import dev.arranque.musica.domain.Animo
import dev.arranque.musica.domain.ArtistaEnLinea
import dev.arranque.musica.domain.ArtistaResumen
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.InicioEnLinea
import dev.arranque.musica.domain.ListaEnLinea
import dev.arranque.musica.domain.ListaReproduccion
import dev.arranque.musica.domain.Mix
import dev.arranque.musica.domain.ResumenEscucha
import dev.arranque.musica.domain.SeccionInicio
import dev.arranque.musica.domain.albumConocido
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.ReproductorViewModel
import dev.arranque.musica.tube.ArtistasEnLinea
import dev.arranque.musica.tube.ArtistasSeguidos
import dev.arranque.musica.tube.IconosTube
import dev.arranque.musica.tube.ListasActuales
import dev.arranque.musica.tube.rememberNovedades
import dev.arranque.musica.tube.rememberYouTubePermitido
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** La imagen de una tarjeta: la portada de una canción (uri) o una imagen de YouTube Music (url). */
internal sealed interface Imagen {
    data class DeCancion(val uri: String?) : Imagen
    data class DeUrl(val url: String?) : Imagen
}

/** Una tarjeta de Inicio. `etiqueta` es la de su fila («Mixes para ti»): en la tele sale encima del título al enfocarla. */
internal class Tarjeta(
    val clave: String,
    val titulo: String,
    val subtitulo: String,
    val imagen: Imagen,
    val etiqueta: String,
    val redonda: Boolean = false,
    val icono: ImageVector? = null,
    /** Al mantener pulsado: el menú de la canción. */
    val alMantener: (() -> Unit)? = null,
    val alPulsar: () -> Unit,
)

/** Una fila de tarjetas de Inicio. Qué lleva cada una es igual en el móvil, la tele y los tres estilos; cómo se ve, no. */
internal data class FilaInicio(val seccion: SeccionInicio, val titulo: String, val tarjetas: List<Tarjeta>)

/** Lo de YouTube Music que sale en Inicio; vacío sin red permitida. */
@Immutable
internal data class InicioDeYouTube(
    val permitido: Boolean = false,
    val semillas: List<String> = emptyList(),
    val artistas: Map<String, ArtistaEnLinea> = emptyMap(),
    val parecidos: List<ArtistaResumen> = emptyList(),
    val listas: List<ListaEnLinea> = emptyList(),
    val novedades: List<Pair<String, AlbumEnLinea>> = emptyList(),
)

/** Lo que tiene el usuario: su biblioteca, lo que escucha y sus listas. */
@Immutable
internal class InicioPropio(
    val todas: List<Cancion>, val mixes: List<Mix>, val listas: List<ListaReproduccion>, val resumen: ResumenEscucha,
    val recientes: List<Cancion> = resumen.recientes,
)

/** A dónde lleva cada cosa de Inicio. */
class AccionesInicio(
    val abrirMix: (Mix) -> Unit,
    val abrirAlbum: (String) -> Unit,
    val abrirArtista: (String) -> Unit,
    val abrirLista: (ListaReproduccion) -> Unit,
    val abrirRadio: (String) -> Unit,
    val abrirListaEnLinea: (ListaEnLinea) -> Unit,
    val abrirDisco: (AlbumEnLinea) -> Unit,
    val menuCancion: (Cancion) -> Unit = {},
)

/** Pide lo de YouTube Music según `masEscuchados` y los artistas seguidos. Lo ya pedido sale desde el primer fotograma. */
@Composable
internal fun rememberInicioDeYouTube(masEscuchados: List<String>): InicioDeYouTube {
    val permitido = rememberYouTubePermitido()
    val seguidos by ArtistasSeguidos.lista.collectAsState()
    val semillas = remember(masEscuchados, seguidos) { InicioEnLinea.semillas(masEscuchados, seguidos.map { it.nombre }) }
    val artistas by produceState(remember { enMemoria(semillas) }, semillas, permitido) {
        if (!permitido) return@produceState
        value = enMemoria(semillas)
        // Todos a la vez: de uno en uno, las últimas fotos tardaban varios segundos en salir.
        coroutineScope {
            for (s in semillas) if (s !in value) launch {
                val a = try { ArtistasEnLinea.obtener(s) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
                if (a != null) value = value + (s to a)
            }
        }
    }
    val listas by produceState(ListasActuales.guardadas.orEmpty(), permitido) {
        if (permitido) value = try { ListasActuales.obtener() } catch (e: CancellationException) { throw e } catch (_: Exception) { value }
    }
    if (!permitido) return InicioDeYouTube()
    val novedades = rememberNovedades(seguidos)
    val parecidos = remember(artistas, semillas) { InicioEnLinea.parecidos(semillas, semillas.map { artistas[it]?.similares.orEmpty() }) }
    return InicioDeYouTube(true, semillas, artistas, parecidos, listas, novedades)
}

private fun enMemoria(semillas: List<String>): Map<String, ArtistaEnLinea> =
    semillas.mapNotNull { s -> ArtistasEnLinea.enMemoria(s).second?.let { s to it } }.toMap()

/**
 * Las filas de tarjetas, en el orden de [SeccionInicio] y sin las vacías. `visible` dice cuáles se quieren; `enAccesos`, los
 * mixes que ya salen en los accesos rápidos.
 */
internal fun filasInicio(
    p: InicioPropio, yt: InicioDeYouTube, a: AccionesInicio, rep: ReproductorViewModel, visible: (SeccionInicio) -> Boolean, enAccesos: Set<String> = emptySet(),
): List<FilaInicio> {
    fun tarjetas(s: SeccionInicio): List<Tarjeta> = when (s) {
        SeccionInicio.RECIENTES -> p.recientes.let { rec ->
            rec.mapIndexed { i, c -> Tarjeta("rec-${c.id}", c.titulo, c.artista, Imagen.DeCancion(c.uri), s.titulo, alMantener = { a.menuCancion(c) }) { rep.reproducir(rec, i) } }
        }
        SeccionInicio.MIXES, SeccionInicio.ANIMOS -> p.mixes.filter { it.clave !in enAccesos && it.clave.startsWith(Animo.PREFIJO) == (s == SeccionInicio.ANIMOS) }.map { m ->
            Tarjeta("mix-${m.clave}", m.titulo, m.subtitulo, Imagen.DeCancion(m.portadaUri), s.titulo, icono = Iconos.Aleatorio) { a.abrirMix(m) }
        }
        SeccionInicio.NOVEDADES -> yt.novedades.map { (quienes, d) ->
            Tarjeta("nov-${d.id}", d.titulo, listOfNotNull(quienes, d.anio?.toString()).joinToString(" · "), Imagen.DeUrl(d.miniatura), s.titulo) { a.abrirDisco(d) }
        }
        SeccionInicio.RADIOS -> yt.semillas.map { n ->
            Tarjeta("radio-$n", n, "Radio con parecidos", Imagen.DeUrl(yt.artistas[n]?.foto), s.titulo, redonda = true, icono = IconosTube.Radio) { a.abrirRadio(n) }
        }
        SeccionInicio.PARECIDOS -> yt.parecidos.map { r ->
            Tarjeta("par-${r.id}", r.nombre, "Radio para descubrir", Imagen.DeUrl(r.foto), s.titulo, redonda = true, icono = IconosTube.Radio) { a.abrirRadio(r.nombre) }
        }
        SeccionInicio.LISTAS -> yt.listas.take(20).map { l ->
            Tarjeta("lista-${l.id}", l.titulo, l.autor.ifBlank { "YouTube Music" }, Imagen.DeUrl(l.miniatura), s.titulo) { a.abrirListaEnLinea(l) }
        }
        SeccionInicio.ALBUMES -> p.todas.filter { it.albumConocido != null }.groupBy { it.album }.entries.sortedByDescending { e -> e.value.maxOf { it.anadida } }.take(20).map { (nombre, cs) ->
            Tarjeta("alb-$nombre", nombre, cs.first().artista, Imagen.DeCancion(cs.first().uri), s.titulo) { a.abrirAlbum(nombre) }
        }
        SeccionInicio.ACCESOS, SeccionInicio.SEGUIR, SeccionInicio.CIFRAS -> emptyList()
    }
    return SeccionInicio.entries.filter(visible).map { FilaInicio(it, it.titulo, tarjetas(it)) }.filter { it.tarjetas.isNotEmpty() }
}
