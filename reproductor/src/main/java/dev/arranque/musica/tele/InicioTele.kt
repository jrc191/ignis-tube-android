package dev.arranque.musica.tele

import dev.arranque.musica.domain.albumConocido
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.ArtistaEnLinea
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.InicioEnLinea
import dev.arranque.musica.domain.ListaEnLinea
import dev.arranque.musica.domain.Mix
import dev.arranque.musica.domain.ResumenEscucha
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Manrope
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.Portada
import dev.arranque.musica.presentation.ReproductorViewModel
import dev.arranque.musica.presentation.esEscena
import dev.arranque.musica.tube.ArtistasEnLinea
import dev.arranque.musica.tube.ArtistasSeguidos
import dev.arranque.musica.tube.IconosTube
import dev.arranque.musica.tube.ImagenEnLinea
import dev.arranque.musica.tube.ListasActuales
import dev.arranque.musica.tube.rememberYouTubePermitido
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** La imagen de una tarjeta: la portada de una canción (uri) o una imagen de YouTube Music (url). */
internal sealed interface Imagen {
    data class DeCancion(val uri: String?) : Imagen
    data class DeUrl(val url: String?) : Imagen
}

/** Una tarjeta de Inicio. `etiqueta` es la de su fila («Mixes para ti»): sale encima del título grande al enfocarla. */
internal class Tarjeta(
    val clave: String,
    val titulo: String,
    val subtitulo: String,
    val imagen: Imagen,
    val etiqueta: String,
    val redonda: Boolean = false,
    val icono: ImageVector? = null,
    val alPulsar: () -> Unit,
)

private class Fila(val titulo: String, val tarjetas: List<Tarjeta>)

/**
 * Inicio de Ignis Tube TV, al estilo de las apps de música de la tele: arriba, a lo grande, lo que tiene el foco (su
 * imagen de fondo fundida con el fondo, su fila, su título y de qué va); debajo, filas de tarjetas que se recorren con el
 * mando. Lo mismo que el Inicio del móvil: lo último que sonó, mixes, radios, listas de YouTube Music y álbumes.
 */
@Composable
fun InicioTele(
    todas: List<Cancion>,
    mixes: List<Mix>,
    resumen: ResumenEscucha,
    rep: ReproductorViewModel,
    abrirMix: (Mix) -> Unit,
    abrirAlbum: (String) -> Unit,
    abrirRadio: (String) -> Unit,
    abrirLista: (ListaEnLinea) -> Unit,
    alConectar: () -> Unit,
    alExplorar: () -> Unit,
) {
    val emparejado by Tele.emparejado.collectAsState()
    val estadoMovil by Tele.estado.collectAsState()
    val alAlcance = Tele.movilAlAlcance(estadoMovil)
    val permitido = rememberYouTubePermitido()
    val seguidos by ArtistasSeguidos.lista.collectAsState()
    val semillas = remember(resumen, seguidos) { InicioEnLinea.semillas(resumen.topArtistas.map { it.first }, seguidos.map { it.nombre }) }
    val artistas by produceState(emptyMap<String, ArtistaEnLinea>(), semillas, permitido) {
        if (!permitido) return@produceState
        val m = LinkedHashMap<String, ArtistaEnLinea>()
        for (s in semillas) {
            val a = try { ArtistasEnLinea.obtener(s) } catch (e: CancellationException) { throw e } catch (_: Exception) { null } ?: continue
            m[s] = a
            value = LinkedHashMap(m)
        }
    }
    val listas by produceState(ListasActuales.guardadas.orEmpty(), permitido) {
        if (permitido) value = try { ListasActuales.obtener() } catch (e: CancellationException) { throw e } catch (_: Exception) { value }
    }

    val filas = remember(todas, mixes, resumen, artistas, listas, emparejado, semillas, alAlcance) {
        buildList {
            // Sin la música del móvil a mano (sin emparejar, o emparejado pero sin conexión): conectar o explorar.
            if (todas.isEmpty()) add(
                Fila(
                    "Empieza aquí",
                    listOf(
                        if (emparejado == null) Tarjeta("conectar", "Conecta con tu móvil", "Su música, listas y mezclas en la tele", Imagen.DeUrl(null), "Empieza aquí", icono = Iconos.Biblioteca, alPulsar = alConectar)
                        else Tarjeta("conectar", "Tu móvil no está conectado", "Abre Ignis Tube en el móvil y comparte con la tele", Imagen.DeUrl(null), "Empieza aquí", icono = Iconos.Biblioteca, alPulsar = alConectar),
                        Tarjeta("explorar", "Explora YouTube Music", "Busca cualquier canción o artista", Imagen.DeUrl(null), "Empieza aquí", icono = IconosTube.Explorar, alPulsar = alExplorar),
                    ),
                ),
            )
            // Lo escuchado del móvil solo con él conectado: sin él no tendría portada ni sonaría.
            val recientes = resumen.recientes.distinctBy { it.id }
                .filter { alAlcance || it.carpeta != dev.arranque.musica.data.FuenteRemota.CARPETA }.take(15)
            if (recientes.isNotEmpty()) add(Fila("Escuchado recientemente", recientes.mapIndexed { i, c ->
                Tarjeta("rec-${c.id}", c.titulo, c.artista, Imagen.DeCancion(c.uri), "Escuchado recientemente") { rep.reproducir(recientes, i) }
            }))
            if (mixes.isNotEmpty()) add(Fila("Mixes para ti", mixes.map { m ->
                Tarjeta("mix-${m.clave}", m.titulo, m.subtitulo, Imagen.DeCancion(m.portadaUri), "Mixes para ti", icono = Iconos.Aleatorio) { abrirMix(m) }
            }))
            if (permitido && semillas.isNotEmpty()) add(Fila("Radios para ti", semillas.map { s ->
                Tarjeta("radio-$s", "Radio de $s", "Con $s y parecidos", Imagen.DeUrl(artistas[s]?.foto), "Radios para ti", redonda = true, icono = IconosTube.Radio) { abrirRadio(s) }
            }))
            val parecidos = InicioEnLinea.parecidos(semillas, semillas.map { artistas[it]?.similares.orEmpty() })
            if (permitido && parecidos.isNotEmpty()) add(Fila("Radios de artistas parecidos", parecidos.map { a ->
                Tarjeta("par-${a.id}", "Radio de ${a.nombre}", "Para descubrir", Imagen.DeUrl(a.foto), "Radios de artistas parecidos", redonda = true, icono = IconosTube.Radio) { abrirRadio(a.nombre) }
            }))
            if (permitido && listas.isNotEmpty()) add(Fila("Listas actuales", listas.take(20).map { l ->
                Tarjeta("lista-${l.id}", l.titulo, l.autor.ifBlank { "YouTube Music" }, Imagen.DeUrl(l.miniatura), "Listas actuales") { abrirLista(l) }
            }))
            val albumes = todas.filter { it.albumConocido != null }.groupBy { it.album }.entries.sortedByDescending { e -> e.value.maxOf { it.anadida } }.take(20)
            if (albumes.isNotEmpty()) add(Fila(if (emparejado != null) "Álbumes de tu móvil" else "Tus álbumes", albumes.map { (nombre, cs) ->
                Tarjeta("alb-$nombre", nombre, cs.first().artista, Imagen.DeCancion(cs.first().uri), "Tus álbumes") { abrirAlbum(nombre) }
            }))
        }
    }
    var enfocada by remember { mutableStateOf<Tarjeta?>(null) }
    val destacada = enfocada ?: filas.firstOrNull()?.tarjetas?.firstOrNull()
    // El fondo grande sigue al foco con un poco de retraso: al recorrer una fila manteniendo el mando pulsado no se
    // carga ni se funde la imagen de cada tarjeta por la que se pasa (era lo que más tironeaba en Inicio).
    var fondo by remember { mutableStateOf(destacada?.imagen) }
    LaunchedEffect(destacada?.imagen) {
        if (fondo != null) delay(350)
        fondo = destacada?.imagen
    }
    val primera = remember { FocusRequester() }
    // Al entrar, el foco va a la primera tarjeta (no a la barra lateral), como en las apps de la tele.
    LaunchedEffect(filas.isNotEmpty()) { if (filas.isNotEmpty()) runCatching { primera.requestFocus() } }

    Box(Modifier.fillMaxSize().background(Paleta.Lienzo)) {
        // Fondo: la imagen de lo enfocado a la derecha, fundida con el fondo hacia la izquierda y hacia abajo.
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val lado = maxHeight * 0.9f
            Crossfade(fondo, Modifier.align(Alignment.TopEnd), label = "fondo-inicio-tele") { img ->
                Box(Modifier.size(lado * 1.4f, lado).clipToBounds()) { ImagenFondo(img, lado * 1.4f) }
            }
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0.25f to Paleta.Lienzo, 0.7f to Paleta.Lienzo.copy(alpha = 0.35f), 1f to Color.Transparent)))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 0.62f to Paleta.Lienzo)))
        }
        Column(Modifier.fillMaxSize()) {
            // Lo enfocado, a lo grande.
            Column(Modifier.fillMaxWidth().height(if (esEscena) 250.dp else 210.dp).padding(start = 32.dp, top = if (esEscena) 64.dp else 40.dp, end = 32.dp)) {
                destacada?.let { d ->
                    // Escena: el título aún más grande y grueso, apretado, como en las apps de música de la tele.
                    val escena = esEscena
                    Text(d.etiqueta, fontSize = if (escena) 17.sp else 15.sp, color = if (escena) Paleta.Texto else Paleta.TextoSec, fontWeight = if (escena) FontWeight.Bold else FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        d.titulo, fontSize = if (escena) 54.sp else 42.sp, fontWeight = if (escena) FontWeight.ExtraBold else FontWeight.Bold, fontFamily = Manrope,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, lineHeight = if (escena) 58.sp else 46.sp,
                        letterSpacing = if (escena) (-1).sp else androidx.compose.ui.unit.TextUnit.Unspecified,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(d.subtitulo, fontSize = if (escena) 17.sp else 16.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = 40.dp)) {
                filas.forEachIndexed { n, f ->
                    item(key = "fila-${f.titulo}") {
                        Column {
                            Text(
                                f.titulo, Modifier.padding(start = 32.dp, top = if (n == 0) 0.dp else 18.dp, bottom = 10.dp),
                                fontSize = if (esEscena) 22.sp else 20.sp, fontWeight = if (esEscena) FontWeight.ExtraBold else FontWeight.Bold, fontFamily = Manrope,
                            )
                            LazyRow(contentPadding = PaddingValues(horizontal = 28.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                items(f.tarjetas, key = { it.clave }, contentType = { "tarjeta" }) { t ->
                                    val req = if (n == 0 && t === f.tarjetas.first()) Modifier.focusRequester(primera) else Modifier
                                    TarjetaTele(t, req) { enfocada = t }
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
internal fun TarjetaTele(t: Tarjeta, extra: Modifier, alEnfocar: () -> Unit) {
    var foco by remember { mutableStateOf(false) }
    val escena = esEscena
    val escala by animateFloatAsState(if (foco) (if (escena) 1.05f else 1.08f) else 1f, label = "escala-tarjeta-tele")
    val forma: Shape = if (t.redonda) CircleShape else RoundedCornerShape(if (escena) 6.dp else 10.dp)
    // Escena: el foco es un aro blanco, como en las apps de música de la tele (el verde se reserva para lo que suena).
    val aro = if (escena) Color.White else Paleta.Primario
    Column(Modifier.width(150.dp).padding(top = 6.dp)) {
        // El foco: la tarjeta crece y lleva un aro del color de acento con su misma forma (también en las redondas, donde
        // el borde cuadrado de la indicación quedaba recortado y casi no se veía).
        Box(
            Modifier.graphicsLayer { scaleX = escala; scaleY = escala }.then(extra)
                .onFocusChanged { foco = it.isFocused; if (it.isFocused) alEnfocar() }
                .then(if (foco) Modifier.border(3.dp, aro, forma).padding(5.dp) else Modifier.padding(5.dp))
                .clip(forma).clickable(interactionSource = null, indication = null, onClick = t.alPulsar),
        ) {
            ImagenTarjeta(t, 140.dp, if (t.redonda) forma else RoundedCornerShape(if (escena) 4.dp else 10.dp))
            t.icono?.let { ic ->
                Box(Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(50)).background(Paleta.Lienzo.copy(alpha = 0.75f)).padding(5.dp)) {
                    Icon(ic, null, Modifier.size(16.dp), tint = Paleta.Primario)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(t.titulo, fontSize = 14.sp, fontWeight = if (foco) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (foco) Paleta.Texto else Paleta.Texto.copy(alpha = 0.85f))
        Text(t.subtitulo, fontSize = 12.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ImagenTarjeta(t: Tarjeta, lado: Dp, forma: Shape) {
    when (val i = t.imagen) {
        is Imagen.DeCancion -> Portada(i.uri, lado, lado = 300, esquina = if (t.redonda) lado / 2 else if (esEscena) 4.dp else 10.dp)
        is Imagen.DeUrl -> if (i.url != null) ImagenEnLinea(i.url, lado, forma, null)
        else Box(Modifier.size(lado).clip(forma).background(Brush.linearGradient(listOf(Paleta.Primario.copy(alpha = 0.55f), Paleta.Elevada))), contentAlignment = Alignment.Center) {
            Icon(t.icono ?: Iconos.Nota, null, Modifier.size(lado / 3), tint = Paleta.Texto)
        }
    }
}

@Composable
private fun ImagenFondo(img: Imagen?, ancho: Dp) {
    Box(Modifier.fillMaxHeight().width(ancho)) {
        when (img) {
            is Imagen.DeCancion -> Portada(img.uri, ancho, Modifier.align(Alignment.Center), lado = 640, esquina = 0.dp)
            is Imagen.DeUrl -> img.url?.let { ImagenEnLinea(it, ancho, RoundedCornerShape(0.dp), null) }
            null -> Unit
        }
    }
}
