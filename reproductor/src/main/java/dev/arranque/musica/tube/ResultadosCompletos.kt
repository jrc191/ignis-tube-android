package dev.arranque.musica.tube

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import dev.arranque.musica.presentation.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.presentation.FilaDeslizante
import dev.arranque.musica.domain.AlbumEnLinea
import dev.arranque.musica.domain.ArtistaResumen
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.ElementoEnLinea
import dev.arranque.musica.domain.ResultadosEnLinea
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Manrope
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.Portada
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Explorar con una búsqueda: primero lo que más coincide (el resultado principal de YouTube Music: un artista, un disco o
 * una canción), luego filas de artistas y de discos, y el rótulo de las canciones, que van debajo.
 */
fun LazyListScope.resultadosCompletos(
    r: ResultadosEnLinea,
    reproducir: (List<Cancion>, Int) -> Unit,
    abrirArtista: (String) -> Unit,
    abrirDisco: (AlbumEnLinea) -> Unit,
) {
    r.principal?.let { p ->
        item(key = "yt-principal") {
            Column {
                Rotulo("RESULTADO PRINCIPAL")
                ResultadoPrincipal(p, r.canciones, reproducir, abrirArtista, abrirDisco)
            }
        }
    }
    if (r.artistas.isNotEmpty()) item(key = "yt-artistas") {
        Column {
            Rotulo("ARTISTAS")
            FilaDeslizante(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(r.artistas, key = { it.id }, contentType = { "artista" }) { a -> CeldaArtista(a, 96.dp) { abrirArtista(a.nombre) } }
            }
        }
    }
    if (r.albumes.isNotEmpty()) item(key = "yt-albumes") {
        Column {
            Rotulo("ÁLBUMES Y SENCILLOS")
            FilaDeslizante(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(r.albumes, key = { it.id }, contentType = { "disco" }) { a ->
                    Column {
                        TarjetaDisco(a, 140.dp) { abrirDisco(a) }
                        if (a.artista.isNotBlank()) Text(a.artista, Modifier.width(140.dp), color = Paleta.TextoSec, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
    if (r.canciones.isNotEmpty() && (r.principal != null || r.artistas.isNotEmpty() || r.albumes.isNotEmpty())) item(key = "yt-cab-canciones") {
        Rotulo("CANCIONES")
    }
}

@Composable
private fun Rotulo(texto: String) {
    Text(texto, Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp), color = Paleta.TextoSec, fontSize = 12.sp, fontWeight = FontWeight.Bold)
}

/** Tarjeta grande del resultado principal. Pulsarla abre el artista o el disco, o pone la canción; el botón reproduce. */
@Composable
private fun ResultadoPrincipal(
    p: ElementoEnLinea,
    canciones: List<Cancion>,
    reproducir: (List<Cancion>, Int) -> Unit,
    abrirArtista: (String) -> Unit,
    abrirDisco: (AlbumEnLinea) -> Unit,
) {
    val ambito = rememberCoroutineScope()
    val (titulo, subtitulo) = when (p) {
        is ElementoEnLinea.DeArtista -> p.artista.nombre to "Artista"
        is ElementoEnLinea.DeDisco -> p.disco.titulo to listOf("Disco", p.disco.artista, p.disco.anio?.toString().orEmpty()).filter { it.isNotBlank() }.joinToString(" · ")
        is ElementoEnLinea.DeCancion -> p.cancion.titulo to listOf("Canción", p.cancion.artista).filter { it.isNotBlank() }.joinToString(" · ")
    }
    val alAbrir: () -> Unit = when (p) {
        is ElementoEnLinea.DeArtista -> ({ abrirArtista(p.artista.nombre) })
        is ElementoEnLinea.DeDisco -> ({ abrirDisco(p.disco) })
        is ElementoEnLinea.DeCancion -> ({ reproducir(listOf(p.cancion) + canciones, 0) })
    }
    Row(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Paleta.Superficie).clickable(onClick = alAbrir).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (p) {
            is ElementoEnLinea.DeArtista -> p.artista.foto?.let { ImagenEnLinea(it, 96.dp, CircleShape, titulo) } ?: Inicial(titulo, 96.dp)
            is ElementoEnLinea.DeDisco -> p.disco.miniatura?.let { ImagenEnLinea(it, 96.dp, RoundedCornerShape(12.dp), titulo) } ?: Inicial(titulo, 96.dp)
            is ElementoEnLinea.DeCancion -> Portada(p.cancion.uri, 96.dp, esquina = 12.dp, lado = 300)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(titulo, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(subtitulo, color = Paleta.TextoSec, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        // Reproducir: la canción, el disco entero o, de un artista, abrir su página (desde ahí se reproduce todo).
        val alReproducir: () -> Unit = when (p) {
            is ElementoEnLinea.DeCancion -> alAbrir
            is ElementoEnLinea.DeArtista -> alAbrir
            is ElementoEnLinea.DeDisco -> ({
                ambito.launch {
                    val d = try { DiscosEnLinea.obtener(p.disco.id) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
                    d?.canciones?.takeIf { it.isNotEmpty() }?.let { reproducir(it, 0) }
                }
                Unit
            })
        }
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(Paleta.Primario).clickable(onClick = alReproducir),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (p is ElementoEnLinea.DeArtista) Iconos.Siguiente else Iconos.Reproducir, if (p is ElementoEnLinea.DeArtista) "Abrir artista" else "Reproducir", tint = Paleta.SobrePrimario)
        }
    }
}

@Composable
private fun CeldaArtista(a: ArtistaResumen, lado: Dp, alPulsar: () -> Unit) {
    Column(Modifier.width(lado + 8.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = alPulsar).padding(bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        a.foto?.let { ImagenEnLinea(it, lado, CircleShape, a.nombre) } ?: Inicial(a.nombre, lado)
        Spacer(Modifier.height(6.dp))
        Text(a.nombre, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Inicial(nombre: String, lado: Dp) {
    Box(Modifier.size(lado).clip(CircleShape).background(Paleta.Elevada), contentAlignment = Alignment.Center) {
        Text(nombre.take(1).uppercase(), fontSize = (lado.value * 0.35f).sp, fontWeight = FontWeight.Bold, color = Paleta.Secundario)
    }
}
