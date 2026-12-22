package dev.arranque.musica.inicio

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.AccesoInicio
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.FiltroInicio
import dev.arranque.musica.domain.ResumenEscucha
import dev.arranque.musica.domain.formatearDuracionLarga
import dev.arranque.musica.presentation.BarraProgreso
import dev.arranque.musica.presentation.BotonPlay
import dev.arranque.musica.presentation.ChipFiltro
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Manrope
import dev.arranque.musica.presentation.MiniaturaLista
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.Portada
import dev.arranque.musica.presentation.PortadaLlena
import dev.arranque.musica.presentation.ReproductorViewModel
import dev.arranque.musica.presentation.SelectorSegmentado
import dev.arranque.musica.presentation.colorDePortada
import dev.arranque.musica.presentation.esCristal
import dev.arranque.musica.presentation.esEscena
import dev.arranque.musica.tube.ImagenEnLinea
import dev.arranque.musica.tube.pulsacionTarjeta

// ---------- Comunes, cada una con el aspecto de su estilo ----------

@Composable
internal fun TituloInicio(texto: String) = Text(
    texto, Modifier.padding(start = 16.dp, end = 16.dp, top = if (esCristal) 26.dp else 30.dp, bottom = 12.dp).semantics { heading() },
    fontSize = if (esEscena) 23.sp else 22.sp, fontFamily = Manrope, letterSpacing = (-0.3).sp,
    fontWeight = if (esEscena) FontWeight.ExtraBold else if (esCristal) FontWeight.Bold else FontWeight.SemiBold,
)

@Composable
internal fun FiltrosInicio(elegido: FiltroInicio, alElegir: (FiltroInicio) -> Unit) {
    if (esCristal) SelectorSegmentado(FiltroInicio.entries.map { it to it.titulo }, elegido, Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 14.dp).widthIn(max = 460.dp), alElegir)
    else Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FiltroInicio.entries.forEach { f -> ChipFiltro(f.titulo, f == elegido) { alElegir(f) } }
    }
}

internal class Atajo(val texto: String, val icono: ImageVector, val alPulsar: () -> Unit)

/** Los atajos: botones redondos con su nombre en Cristal, píldoras en los demás (la primera, resaltada, en Material). */
@Composable
internal fun AtajosInicio(atajos: List<Atajo>) {
    if (esCristal) Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 20.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        atajos.forEach { a ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = a.alPulsar).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(54.dp).clip(CircleShape).background(Paleta.Superficie), contentAlignment = Alignment.Center) { Icon(a.icono, null, Modifier.size(24.dp), tint = Paleta.Primario) }
                Text(a.texto, Modifier.padding(top = 6.dp), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Paleta.TextoSec)
            }
        }
    }
    else Row(Modifier.fillMaxWidth().padding(top = if (esEscena) 14.dp else 16.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        atajos.forEachIndexed { i, a ->
            val resaltado = i == 0 && !esEscena
            val fondo = if (resaltado) Paleta.Primario else if (esEscena) Color.White.copy(alpha = 0.1f) else Paleta.Tonal
            val tinta = if (resaltado) Paleta.SobrePrimario else Paleta.Texto
            Row(
                Modifier.height(if (esEscena) 36.dp else 48.dp).clip(RoundedCornerShape(if (esEscena) 18.dp else 16.dp)).background(fondo)
                    .clickable(role = Role.Button, onClick = a.alPulsar).padding(horizontal = if (esEscena) 14.dp else 18.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(a.icono, null, Modifier.size(if (esEscena) 17.dp else 20.dp), tint = tinta)
                Text(a.texto, fontSize = if (esEscena) 13.sp else 14.sp, fontWeight = FontWeight.SemiBold, color = tinta, maxLines = 1)
            }
        }
    }
}

/** Los accesos rápidos, de dos en dos (de cuatro en cuatro en horizontal). */
@Composable
internal fun RejillaAccesos(accesos: List<AccesoInicio>, a: AccionesInicio) = BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = if (esEscena) 0.dp else 18.dp)) {
    val columnas = if (maxWidth > 600.dp) 4 else 2
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        accesos.chunked(columnas).forEach { par ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                par.forEach { AccesoRapido(it, Modifier.weight(1f), a) }
                repeat(columnas - par.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun AccesoRapido(x: AccesoInicio, modifier: Modifier, a: AccionesInicio) {
    val cristal = esCristal
    val alto = if (esEscena) 56.dp else if (cristal) 60.dp else 64.dp
    val margen = if (cristal) 8.dp else 0.dp
    val lado = alto - margen * 2
    val esquina = if (cristal) 8.dp else 0.dp
    val titulo = when (x) { is AccesoInicio.DeMix -> x.mix.titulo; is AccesoInicio.DeLista -> x.lista.nombre; is AccesoInicio.DeAlbum -> x.nombre; is AccesoInicio.DeArtista -> x.nombre }
    Row(
        modifier.height(alto).clip(RoundedCornerShape(if (esEscena) 5.dp else if (cristal) 14.dp else 20.dp))
            .background(if (esEscena) Color.White.copy(alpha = 0.1f) else Paleta.Superficie)
            .clickable(role = Role.Button) {
                when (x) { is AccesoInicio.DeMix -> a.abrirMix(x.mix); is AccesoInicio.DeLista -> a.abrirLista(x.lista); is AccesoInicio.DeAlbum -> a.abrirAlbum(x.nombre); is AccesoInicio.DeArtista -> a.abrirArtista(x.nombre) }
            }.padding(margen),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (x) {
            is AccesoInicio.DeMix -> if (x.mix.clave == "auto:favoritas") Box(
                Modifier.size(lado).clip(RoundedCornerShape(esquina)).background(Brush.linearGradient(listOf(Paleta.Primario, Paleta.Primario.copy(alpha = 0.45f)))), contentAlignment = Alignment.Center,
            ) { Icon(Iconos.Corazon, null, Modifier.size(22.dp), tint = Paleta.SobrePrimario) } else Portada(x.mix.portadaUri, lado, lado = 160, esquina = esquina)
            is AccesoInicio.DeLista -> MiniaturaLista(x.lista, lado, esquina)
            is AccesoInicio.DeAlbum -> Portada(x.uri, lado, lado = 160, esquina = esquina)
            is AccesoInicio.DeArtista -> Box(Modifier.size(lado), contentAlignment = Alignment.Center) { Portada(x.uri, if (cristal) lado else lado - 14.dp, lado = 160, esquina = lado / 2) }
        }
        Text(
            titulo, Modifier.weight(1f).padding(horizontal = 10.dp), fontSize = 13.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            fontWeight = if (esEscena) FontWeight.Bold else FontWeight.SemiBold,
        )
    }
}

/** Una fila de tarjetas que se desliza de lado. */
@Composable
internal fun FilaTarjetas(tarjetas: List<Tarjeta>) = LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(if (esEscena) 16.dp else 12.dp)) {
    items(tarjetas, key = { it.clave }, contentType = { "tarjeta" }) { TarjetaInicio(it) }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun formaTarjeta(redonda: Boolean): Shape = when {
    esEscena -> if (redonda) CircleShape else RoundedCornerShape(4.dp)
    esCristal -> if (redonda) CircleShape else RoundedCornerShape(12.dp)
    // Material expresivo: los artistas, en una galleta en vez de un círculo.
    else -> if (redonda) MaterialShapes.Cookie9Sided.toShape() else RoundedCornerShape(20.dp)
}

@Composable
private fun TarjetaInicio(t: Tarjeta) {
    val lado = if (esCristal) 156.dp else 148.dp
    val centrada = t.redonda && !esCristal
    Column(Modifier.width(lado).pulsacionTarjeta(t.titulo, t.alMantener, t.alPulsar), horizontalAlignment = if (centrada) Alignment.CenterHorizontally else Alignment.Start) {
        ImagenDe(t, lado, formaTarjeta(t.redonda))
        Spacer(Modifier.height(8.dp))
        val alinear = if (centrada) TextAlign.Center else TextAlign.Start
        Text(t.titulo, fontSize = 14.sp, fontWeight = if (esEscena) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = alinear)
        Text(t.subtitulo, fontSize = 12.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = alinear)
    }
}

@Composable
private fun ImagenDe(t: Tarjeta, lado: Dp, forma: Shape) {
    val i = t.imagen
    Box(Modifier.size(lado).clip(forma).background(Paleta.Elevada), contentAlignment = Alignment.Center) {
        when {
            i is Imagen.DeCancion -> Portada(i.uri, lado, lado = 320, esquina = 0.dp)
            i is Imagen.DeUrl && i.url != null -> ImagenEnLinea(i.url, lado, RectangleShape, null)
            // Mientras llega la foto del artista, su inicial.
            t.redonda -> Text(t.titulo.take(1).uppercase(), fontSize = 52.sp, fontWeight = FontWeight.Bold, color = Paleta.Secundario)
            else -> Icon(t.icono ?: Iconos.ColaMusica, null, tint = Paleta.TextoSec)
        }
    }
}

/** Cuánto se ha escuchado y a quién más; lleva a las estadísticas. */
@Composable
internal fun CifrasInicio(r: ResumenEscucha, alPulsar: () -> Unit) {
    val forma = RoundedCornerShape(if (esEscena) 8.dp else if (esCristal) 18.dp else 28.dp)
    Row(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(forma).background(if (esEscena) Color.White.copy(alpha = 0.08f) else if (esCristal) Paleta.Superficie else Paleta.Tonal)
            .clickable(role = Role.Button, onClickLabel = "Ver estadísticas", onClick = alPulsar).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(formatearDuracionLarga(r.totalMs), fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope, letterSpacing = (-0.5).sp)
            Text("${r.reproducciones} reproducciones", fontSize = 13.sp, color = Paleta.TextoSec)
            r.topArtistas.firstOrNull()?.let { (nombre, ms) ->
                Text("Sobre todo, $nombre · ${formatearDuracionLarga(ms)}", Modifier.padding(top = 6.dp), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Icon(Iconos.Chevron, null, tint = Paleta.TextoSec)
    }
}

/** Barra de «Seguir escuchando»: la única parte de Inicio que lee la posición, que cambia cuatro veces por segundo. */
@Composable
internal fun ProgresoActual(rep: ReproductorViewModel) {
    val e by rep.estado.collectAsState()
    if (e.duracionMs <= 0) return
    BarraProgreso(
        progress = { (e.posicionMs.toFloat() / e.duracionMs).coerceIn(0f, 1f) },
        Modifier.fillMaxWidth().padding(top = 10.dp).height(4.dp).clip(RoundedCornerShape(2.dp)), color = Paleta.Primario, trackColor = Paleta.Texto.copy(alpha = 0.16f),
    )
}

// ---------- Escena ----------

/** La última canción, con su portada entera y el color que sale de ella. Solo si no hay nada en el reproductor. */
@Composable
internal fun SeguirEscena(c: Cancion, alPulsar: () -> Unit) = Column {
    TituloInicio("Seguir escuchando")
    val base = colorDePortada(c.uri).let { Color(it.red * 0.5f, it.green * 0.5f, it.blue * 0.5f) }
    Row(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(112.dp).clip(RoundedCornerShape(8.dp)).background(Paleta.Elevada)
            .background(Brush.horizontalGradient(listOf(base, Paleta.Elevada))).clickable(role = Role.Button, onClick = alPulsar),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Portada(c.uri, 112.dp, lado = 320, esquina = 0.dp)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(c.titulo, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope, maxLines = 2, overflow = TextOverflow.Ellipsis, color = Color.White)
            Text(c.artista, fontSize = 13.sp, color = Color.White.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.padding(end = 14.dp).size(42.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) { Icon(Iconos.Reproducir, null, tint = Color.Black) }
    }
}

// ---------- Cristal ----------

/** Lo destacado: tarjetas altas con la portada y, debajo, un pie del color de la portada. La primera, lo que suena. */
@Composable
internal fun DestacadoCristal(seguir: Cancion?, sonando: Boolean, mixes: List<Tarjeta>, progreso: (@Composable () -> Unit)?, alSeguir: () -> Unit, alReproducir: () -> Unit) =
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (seguir != null) item(key = "seguir") {
            TarjetaAlta("Seguir escuchando", seguir.titulo, seguir.artista, seguir.uri, null, alSeguir, progreso) { BotonPlay(sonando, 44, alReproducir) }
        }
        items(mixes, key = { it.clave }, contentType = { "alta" }) { t ->
            TarjetaAlta(t.etiqueta, t.titulo, t.subtitulo, (t.imagen as? Imagen.DeCancion)?.uri, t.alMantener, t.alPulsar)
        }
    }

@Composable
private fun TarjetaAlta(
    etiqueta: String, titulo: String, subtitulo: String, uri: String?, alMantener: (() -> Unit)?, alPulsar: () -> Unit,
    progreso: (@Composable () -> Unit)? = null, boton: (@Composable () -> Unit)? = null,
) {
    // En horizontal no caben a lo alto: la portada va al lado del texto.
    val apaisado = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val base = colorDePortada(uri)
    val texto: @Composable (Modifier) -> Unit = { m ->
        Row(m.background(base.copy(alpha = 0.32f)).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(titulo, fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, maxLines = if (progreso == null || apaisado) 2 else 1, lineHeight = 21.sp, overflow = TextOverflow.Ellipsis)
                Text(subtitulo, fontSize = 13.sp, color = Paleta.Texto.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                progreso?.invoke()
            }
            if (boton != null) { Spacer(Modifier.width(12.dp)); boton() }
        }
    }
    val forma = Modifier.pulsacionTarjeta(titulo, alMantener, alPulsar).clip(RoundedCornerShape(20.dp)).background(Paleta.Superficie)
    Column(Modifier.width(if (apaisado) 330.dp else 244.dp)) {
        Text(etiqueta, Modifier.padding(start = 2.dp, bottom = 8.dp), fontSize = 13.sp, color = Paleta.TextoSec, fontWeight = FontWeight.Medium)
        if (apaisado) Row(forma.height(144.dp)) { Portada(uri, 144.dp, lado = 400, esquina = 0.dp); texto(Modifier.weight(1f).fillMaxHeight()) }
        else Column(forma) { Portada(uri, 244.dp, lado = 600, esquina = 0.dp); texto(Modifier.fillMaxWidth().height(92.dp)) }
    }
}

// ---------- Material ----------

/** Lo que suena (o lo último), en grande, sobre el color de acento. */
@Composable
internal fun SeguirMaterial(c: Cancion, sonando: Boolean, progreso: (@Composable () -> Unit)?, alPulsar: () -> Unit, alReproducir: () -> Unit) = Row(
    Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(Paleta.ContenedorPrimario).clickable(role = Role.Button, onClick = alPulsar).padding(14.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Portada(c.uri, 104.dp, lado = 320, esquina = 22.dp)
    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
        Text("Seguir escuchando", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Paleta.Secundario, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(c.titulo, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(c.artista, fontSize = 13.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
        progreso?.invoke()
    }
    // Sonando, el botón pasa de redondo a cuadrado con esquinas, como los de Material expresivo.
    Box(
        Modifier.size(60.dp).clip(RoundedCornerShape(if (sonando) 18.dp else 30.dp)).background(Paleta.Primario).clickable(role = Role.Button, onClick = alReproducir), contentAlignment = Alignment.Center,
    ) { Icon(if (sonando) Iconos.Pausa else Iconos.Reproducir, if (sonando) "Pausa" else "Reproducir", Modifier.size(28.dp), tint = Paleta.SobrePrimario) }
}

/** Los mixes en el carrusel de Material: las tarjetas de los lados se estrechan y el texto sale cuando cabe. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CarruselMaterial(tarjetas: List<Tarjeta>) {
    val estado = rememberCarouselState { tarjetas.size }
    HorizontalMultiBrowseCarousel(
        estado, preferredItemWidth = 210.dp, modifier = Modifier.fillMaxWidth().height(210.dp), itemSpacing = 8.dp, contentPadding = PaddingValues(horizontal = 16.dp),
    ) { i ->
        val t = tarjetas.getOrNull(i) ?: return@HorizontalMultiBrowseCarousel
        Box(Modifier.fillMaxSize().maskClip(RoundedCornerShape(28.dp)).background(Paleta.Elevada).clickable(role = Role.Button, onClickLabel = t.titulo, onClick = t.alPulsar)) {
            PortadaLlena((t.imagen as? Imagen.DeCancion)?.uri, Modifier.fillMaxSize(), lado = 480)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.75f))))
            Column(
                Modifier.align(Alignment.BottomStart).width(210.dp).padding(16.dp)
                    .graphicsLayer { val d = carouselItemDrawInfo; alpha = if (d.maxSize > 0f) ((d.size / d.maxSize - 0.7f) / 0.3f).coerceIn(0f, 1f) else 1f },
            ) {
                Text(t.titulo, fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(t.subtitulo, fontSize = 12.sp, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Lo reciente en columnas de tres canciones, para tener muchas a mano. */
@Composable
internal fun ColumnasMaterial(tarjetas: List<Tarjeta>) {
    val filas = minOf(3, tarjetas.size)
    LazyHorizontalGrid(
        GridCells.Fixed(filas), Modifier.fillMaxWidth().heightIn(max = 66.dp * filas).height(66.dp * filas),
        contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(tarjetas, key = { it.clave }, contentType = { "reciente" }) { t ->
            Row(
                Modifier.width(290.dp).clip(RoundedCornerShape(18.dp)).combinedClickable(role = Role.Button, onLongClick = t.alMantener, onClick = t.alPulsar).padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ImagenDe(t, 56.dp, RoundedCornerShape(16.dp))
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(t.titulo, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(t.subtitulo, fontSize = 13.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
