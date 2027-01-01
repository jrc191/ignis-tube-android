package dev.arranque.musica.escena

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import dev.arranque.musica.presentation.Text
import androidx.compose.material3.LocalContentColor
import dev.arranque.musica.presentation.BotonFavorito
import dev.arranque.musica.presentation.esCristal
import dev.arranque.musica.presentation.esEscena
import dev.arranque.musica.presentation.esPrisma
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.compartir.HojaCompartir
import dev.arranque.musica.domain.ArtistaEnLinea
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.ModoSeguir
import dev.arranque.musica.domain.NombresMusica
import dev.arranque.musica.domain.OrigenCola
import dev.arranque.musica.domain.albumConocido
import dev.arranque.musica.presentation.Ajustes
import dev.arranque.musica.presentation.PasoLetra
import dev.arranque.musica.presentation.Colas
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Manrope
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.Portada
import dev.arranque.musica.presentation.ReproductorViewModel
import dev.arranque.musica.presentation.colorDePortada
import dev.arranque.musica.presentation.gestosQuitar
import dev.arranque.musica.presentation.rememberDeslizarQuitar
import dev.arranque.musica.tube.ArtistasEnLinea
import dev.arranque.musica.tube.ArtistasSeguidos
import dev.arranque.musica.tube.ImagenLlena
import dev.arranque.musica.tube.rememberYouTubePermitido
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Lo que el marco del reproductor le da a la primera pantalla de cada estilo. */
class PrimeraPantalla(
    val alto: Dp, val apaisado: Boolean, val tinte: Color, val videoclip: String?,
    /** La letra entera, abierta sobre el vídeo o la portada (y no en su hoja). */
    val letraEncima: Boolean,
    val alCompartir: () -> Unit,
)

/**
 * Lo que comparten los reproductores del móvil en todos los estilos: la primera pantalla de cada uno y, al bajar, las tarjetas
 * con la letra, el artista, sus conciertos, los créditos y lo que suena a continuación, con una barra arriba de lo que
 * suena. También la hoja de la letra y la de compartir en foto o en vídeo.
 */
@Composable
fun MarcoReproductor(
    c: Cancion, e: EstadoReproductor, rep: ReproductorViewModel, letraAbierta: Boolean, alLetra: (PasoLetra) -> Unit,
    alCola: () -> Unit, alArtista: () -> Unit, alBuscarLetra: () -> Unit, letra: @Composable () -> Unit,
    primera: @Composable (PrimeraPantalla) -> Unit,
) {
    val tinteBase = colorDePortada(c.uri)
    val tinte by animateColorAsState(Color(tinteBase.red * 0.45f, tinteBase.green * 0.45f, tinteBase.blue * 0.45f), tween(450), label = "tinte-reproductor")
    val permitido = rememberYouTubePermitido()
    val principal = c.artistas.firstOrNull() ?: c.artista
    // Con `key`, al cambiar de artista se empieza de cero: si no, seguían su foto y su tarjeta hasta que llegaba el nuevo (y si
    // no llegaba, para siempre).
    val artista by androidx.compose.runtime.key(principal) {
        produceState<ArtistaEnLinea?>(ArtistasEnLinea.enMemoria(principal).second, permitido) {
            if (permitido && value == null) value = try { ArtistasEnLinea.obtener(principal) } catch (x: CancellationException) { throw x } catch (_: Exception) { null }
        }
    }
    val videoclip = rememberVideoclip(c)
    var compartiendo by remember { mutableStateOf(false) }
    if (compartiendo) HojaCompartir(c, videoclip, rep.desfaseMs.value, { rep.estado.value.posicionMs }) { compartiendo = false }

    BoxWithConstraints(Modifier.fillMaxSize().then(if (esEscena) Modifier.background(Paleta.Lienzo) else Modifier)) {
        val alto = maxHeight
        val apaisado = maxWidth > maxHeight
        val altoPx = with(LocalDensity.current) { alto.toPx() }
        val lista = rememberLazyListState()
        val plegada by remember { derivedStateOf { lista.firstVisibleItemIndex > 0 || lista.firstVisibleItemScrollOffset > altoPx * 0.72f } }
        // La letra entera, en una hoja aparte o sobre el vídeo (se elige desde ella misma o en Ajustes → Letra).
        val encima = letraAbierta && Ajustes.letraSobreVideo
        BackHandler(encima) { alLetra(PasoLetra.CERRAR) }
        LaunchedEffect(encima) { if (encima) lista.animateScrollToItem(0) }
        LazyColumn(Modifier.fillMaxSize(), state = lista) {
            item(key = "principal") {
                Box(Modifier.fillMaxWidth().height(alto)) { primera(PrimeraPantalla(alto, apaisado, tinte, videoclip, encima) { compartiendo = true }) }
            }
            item(key = "tarjetas") {
                val primeras: @Composable () -> Unit = {
                    TarjetaLetra(rep, tinte, { alLetra(PasoLetra.ABRIR) }, alBuscarLetra)
                    artista?.let { TarjetaArtista(it, alArtista) }
                }
                val segundas: @Composable () -> Unit = {
                    TarjetaConciertos(principal, artista)
                    TarjetaCreditos(c)
                    TarjetaSiguientes(e, rep, alCola)
                }
                val hueco = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)).padding(horizontal = 16.dp).padding(bottom = 24.dp)
                // En horizontal, en dos columnas.
                if (apaisado) Row(hueco, horizontalArrangement = Arrangement.spacedBy(if (esPrisma) 16.dp else 14.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (esPrisma) 16.dp else 14.dp)) { primeras() }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (esPrisma) 16.dp else 14.dp)) { segundas() }
                }
                else Column(hueco, verticalArrangement = Arrangement.spacedBy(if (esPrisma) 16.dp else 14.dp)) { primeras(); segundas() }
            }
        }
        // Al bajar, una barra del color de la portada con lo que suena.
        AnimatedVisibility(plegada, enter = fadeIn(tween(160)) + slideInVertically { -it / 2 }, exit = fadeOut(tween(120)) + slideOutVertically { -it / 2 }) {
            BarraPlegada(c, e, rep, if (esPrisma) Paleta.Superficie else tinte)
        }
        if (letraAbierta && !encima) HojaLetra(c, tinte, altoPx, { alLetra(PasoLetra.CERRAR) }, letra)
    }
}

/**
 * La cabecera del reproductor: botones a los lados y, en el centro exacto, `centro`, aunque haya más botones en un lado que
 * en otro (con un `weight` quedaba centrado en el hueco libre, corrido hacia donde había menos). Si no cabe, se recorta.
 */
@Composable
internal fun CabeceraCentrada(
    modifier: Modifier = Modifier, izquierda: @Composable RowScope.() -> Unit, derecha: @Composable RowScope.() -> Unit, centro: @Composable () -> Unit,
) {
    Layout({
        Row(verticalAlignment = Alignment.CenterVertically, content = izquierda)
        Box(contentAlignment = Alignment.Center) { centro() }
        Row(verticalAlignment = Alignment.CenterVertically, content = derecha)
    }, modifier) { (izq, cen, der), limites ->
        val libre = limites.copy(minWidth = 0, minHeight = 0)
        val i = izq.measure(libre)
        val d = der.measure(libre)
        val ancho = limites.maxWidth
        val c = cen.measure(libre.copy(maxWidth = (ancho - 2 * maxOf(i.width, d.width)).coerceAtLeast(0)))
        val alto = maxOf(i.height, c.height, d.height).coerceIn(limites.minHeight, limites.maxHeight)
        layout(ancho, alto) {
            i.placeRelative(0, (alto - i.height) / 2)
            c.placeRelative((ancho - c.width) / 2, (alto - c.height) / 2)
            d.placeRelative(ancho - d.width, (alto - d.height) / 2)
        }
    }
}

/** De dónde sale lo que suena («Reproduciendo desde…»), para la cabecera del reproductor. */
@Composable
internal fun RotuloOrigen(e: EstadoReproductor, rep: ReproductorViewModel, modifier: Modifier = Modifier) {
    val origen = OrigenCola.de(e.cola, e.indice, Colas.estado.actual.nombre, rep.origenElegido)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(origen.tipo.rotulo, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(origen.nombre, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

/** Si el temporizador de apagado está puesto, de cualquiera de las tres formas. */
internal val EstadoReproductor.conTemporizador: Boolean get() = temporizadorRestanteMs > 0 || temporizadorFinPista || temporizadorCanciones > 0

/** El temporizador de apagado, en la cabecera: del color de acento cuando está puesto. */
@Composable
internal fun BotonTemporizador(e: EstadoReproductor, alPulsar: () -> Unit) {
    val puesto = e.conTemporizador
    IconButton(onClick = alPulsar) {
        Icon(Iconos.Reloj, if (puesto) "Temporizador de apagado, activado" else "Temporizador de apagado", tint = if (puesto) Paleta.Primario else LocalContentColor.current)
    }
}

/** En horizontal, con el vídeo de fondo: verlo entero o recortado para llenar la pantalla. */
@Composable
internal fun BotonVideoEntero() {
    val entero = Ajustes.videoEntero
    IconButton(onClick = { Ajustes.fijarVideoEntero(!entero) }) {
        Icon(Iconos.VideoEntero, if (entero) "Llenar la pantalla con el vídeo" else "Ver el vídeo entero", tint = if (entero) Paleta.Primario else LocalContentColor.current)
    }
}

/**
 * La letra a pantalla completa, en una hoja aparte. Sube desde abajo y se quita deslizándola hacia abajo, desde
 * la cabecera o desde los propios versos cuando se está al principio.
 */
@Composable
private fun HojaLetra(c: Cancion, tinteEscena: Color, altoPx: Float, alCerrar: () -> Unit, letra: @Composable () -> Unit) {
    // En Escena, del color de la portada; en los otros, de la superficie del tema, que puede ser claro.
    val fondo = if (esEscena) tinteEscena else Paleta.Superficie
    val hoja = rememberDeslizarQuitar(inicial = altoPx, alQuitar = alCerrar)
    LaunchedEffect(Unit) { hoja.colocar() }
    BackHandler { hoja.quitar() }
    Box(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = 0.6f * (1f - hoja.y / size.height).coerceIn(0f, 1f)) }) {
        Column(
            Modifier.fillMaxSize().gestosQuitar(hoja)
                .graphicsLayer {
                    translationY = hoja.y
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                    clip = hoja.y > 0f
                }
                .background(fondo).windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp).size(36.dp, 4.dp).clip(CircleShape).background(Paleta.Texto.copy(alpha = 0.4f)))
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { hoja.quitar() }) { Icon(Iconos.Abajo, "Cerrar la letra", tint = Paleta.Texto) }
                Column(Modifier.weight(1f)) {
                    Text(c.titulo, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Paleta.Texto)
                    Text(c.artista, fontSize = 13.sp, color = Paleta.Texto.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { Ajustes.fijarLetraSobreVideo(true) }) { Icon(Iconos.Reducir, "Poner la letra sobre el vídeo", tint = Paleta.Texto) }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) { letra() }
        }
    }
}

/** La barra que se queda arriba al bajar: el color de la portada, título, ⊕, reproducir y una línea de progreso. */
@Composable
private fun BarraPlegada(c: Cancion, e: EstadoReproductor, rep: ReproductorViewModel, tinte: Color) {
    val tinta = if (esPrisma) Paleta.Texto else Color.White
    val favoritos by rep.favoritos.collectAsState()
    val posicion by rep.posicion.collectAsState()
    Column(Modifier.fillMaxWidth().background(tinte).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).height(64.dp).padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(c.titulo, fontSize = 17.sp, color = tinta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(c.artista, fontSize = 14.sp, color = (if (esPrisma) Paleta.TextoSec else tinta.copy(alpha = 0.72f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (esEscena) BotonFavoritaEscena(c.id in favoritos) { rep.alternarFavorito(c.id) }
            else BotonFavorito(c.id in favoritos, tinta) { rep.alternarFavorito(c.id) }
            IconButton(onClick = rep::alternar) {
                Icon(if (e.reproduciendo) Iconos.Pausa else Iconos.Reproducir, if (e.reproduciendo) "Pausa" else "Reproducir", Modifier.size(30.dp), tint = tinta)
            }
        }
        val f = (posicion.toFloat() / e.duracionMs.coerceAtLeast(1)).coerceIn(0f, 1f)
        Box(Modifier.fillMaxWidth().height(2.dp).background(tinta.copy(alpha = 0.25f))) {
            Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(if (esPrisma) Paleta.Primario else tinta))
        }
    }
}

/**
 * Tarjeta de las de debajo del reproductor, con su título: gris en Escena, de la superficie del tema en Material y
 * translúcida sobre la portada difuminada en Cristal. Con `fondo`, de ese color y con el título en blanco.
 */
@Composable
private fun Tarjeta(titulo: String?, fondo: Color? = null, alPulsar: (() -> Unit)? = null, accion: (@Composable () -> Unit)? = null, contenido: @Composable () -> Unit) {
    val forma = RoundedCornerShape(if (esEscena) 12.dp else if (esPrisma) 24.dp else if (esCristal) 22.dp else 24.dp)
    val propio = if (esEscena) Paleta.Neutro else if (esPrisma) Paleta.Superficie else Paleta.Superficie.copy(alpha = if (esCristal) 0.6f else 0.92f)
    Column(
        Modifier.fillMaxWidth().clip(forma).background(fondo ?: propio)
            .then(if (alPulsar != null) Modifier.clickable(onClick = alPulsar) else Modifier),
    ) {
        if (titulo != null) Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 16.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(titulo, Modifier.weight(1f), fontSize = 19.sp, fontWeight = if (esEscena) FontWeight.ExtraBold else FontWeight.Bold, fontFamily = Manrope, color = if (fondo != null) Color.White else Paleta.Texto)
            accion?.invoke()
        }
        contenido()
    }
}

/** La letra: los versos de alrededor del momento actual sobre el color de la portada; se abre a pantalla completa. */
@Composable
private fun TarjetaLetra(rep: ReproductorViewModel, tinte: Color, alAbrir: () -> Unit, alBuscar: () -> Unit) {
    val letra by rep.letra.collectAsState()
    val posicion by rep.posicion.collectAsState()
    val l = letra
    // En Prisma no toma el color de la portada: es una tarjeta más.
    val fondo = tinte.takeUnless { esPrisma }
    val tinta = if (esPrisma) Paleta.Texto else Color.White
    if (l == null) {
        Tarjeta("Letra", fondo, alBuscar) {
            Text("Esta canción aún no tiene letra. Toca para buscarla o escribirla.", Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp), fontSize = 15.sp, color = if (esPrisma) Paleta.TextoSec else Color.White.copy(alpha = 0.8f))
        }
        return
    }
    val actual = if (l.sincronizada) l.lineas.indexOfLast { it.ms <= posicion }.coerceAtLeast(0) else 0
    val desde = (actual - 1).coerceAtLeast(0)
    Tarjeta("Letra", fondo, alAbrir) {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp)) {
            l.lineas.drop(desde).take(6).forEachIndexed { i, linea ->
                val sonando = l.sincronizada && desde + i == actual
                Text(
                    linea.texto.ifBlank { "♪" }, fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 26.sp,
                    color = if (sonando || !l.sincronizada) tinta else if (esPrisma) Paleta.TextoSec else Color.White.copy(alpha = 0.45f),
                )
            }
        }
    }
}

/** El artista: su foto o banner, el nombre, los oyentes y seguir. Toda la tarjeta lleva a su página. */
@Composable
private fun TarjetaArtista(a: ArtistaEnLinea, alAbrir: () -> Unit) {
    val seguidos by ArtistasSeguidos.lista.collectAsState()
    val siguiendo = seguidos.any { it.id == a.id || NombresMusica.mismoArtista(it.nombre, a.nombre) }
    Tarjeta(null, alPulsar = alAbrir) {
        Box(Modifier.fillMaxWidth().height(220.dp)) {
            val foto = a.banner ?: a.foto
            if (foto != null) ImagenLlena(foto, esBanner = a.banner != null)
            Box(Modifier.fillMaxSize().then(if (esPrisma) Modifier.background(Color.Black.copy(alpha = 0.4f)) else Modifier.background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.5f), 0.4f to Color.Transparent))))
            Text("Información sobre el/la artista", Modifier.padding(18.dp), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
        }
        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(a.nombre, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope, color = Paleta.Texto)
                a.oyentes?.let { Text(it, fontSize = 14.sp, color = Paleta.TextoSec) }
            }
            BotonSeguir(siguiendo) { ArtistasSeguidos.fijar(a, if (siguiendo) null else ModoSeguir.SEGUIDOR) }
        }
    }
}

@Composable
private fun BotonSeguir(siguiendo: Boolean, alPulsar: () -> Unit) {
    Text(
        if (siguiendo) "Siguiendo" else "Seguir",
        Modifier.clip(RoundedCornerShape(50)).border(1.dp, Paleta.Texto.copy(alpha = if (siguiendo) 0.5f else 1f), RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = alPulsar).padding(horizontal = 18.dp, vertical = 8.dp),
        fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Paleta.Texto,
    )
}

/**
 * Conciertos: YouTube Music no da las fechas, así que la tarjeta lleva a buscarlos en Songkick (fechas y entradas) en
 * el navegador.
 */
@Composable
private fun TarjetaConciertos(nombre: String, a: ArtistaEnLinea?) {
    val ctx = LocalContext.current
    val abrir = {
        runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.songkick.com/search?query=${Uri.encode(nombre)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        Unit
    }
    Tarjeta("Conciertos", alPulsar = abrir) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 18.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)).background(Paleta.Tonal)) {
                a?.foto?.let { ImagenLlena(it, esBanner = false) }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("De gira", fontSize = 13.sp, color = Paleta.TextoSec)
                Text(nombre, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Paleta.Texto, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Fechas y entradas en Songkick", fontSize = 13.sp, color = Paleta.TextoSec)
            }
            Text(
                "Buscar entradas",
                Modifier.clip(RoundedCornerShape(50)).border(1.dp, Paleta.Texto, RoundedCornerShape(50)).clickable(onClick = abrir).padding(horizontal = 14.dp, vertical = 8.dp),
                fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Paleta.Texto,
            )
        }
    }
}

/** Créditos: cada artista (con seguir) y el álbum. */
@Composable
private fun TarjetaCreditos(c: Cancion) {
    val seguidos by ArtistasSeguidos.lista.collectAsState()
    val ambito = rememberCoroutineScope()
    val artistas = c.artistas.ifEmpty { listOf(c.artista) }.filter { it.isNotBlank() }
    Tarjeta("Créditos") {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 12.dp)) {
            artistas.forEachIndexed { i, nombre ->
                val siguiendo = seguidos.any { NombresMusica.mismoArtista(it.nombre, nombre) }
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(nombre, fontSize = 17.sp, color = Paleta.Texto, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (i == 0) "Artista principal" else "Artista", fontSize = 14.sp, color = Paleta.TextoSec)
                    }
                    BotonSeguir(siguiendo) {
                        ambito.launch {
                            val a = try { ArtistasEnLinea.obtener(nombre) } catch (x: CancellationException) { throw x } catch (_: Exception) { null } ?: return@launch
                            ArtistasSeguidos.fijar(a, if (siguiendo) null else ModoSeguir.SEGUIDOR)
                        }
                    }
                }
            }
            c.albumConocido?.let { album -> Column(Modifier.padding(vertical = 8.dp)) {
                Text(album, fontSize = 17.sp, color = Paleta.Texto, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Álbum", fontSize = 14.sp, color = Paleta.TextoSec)
            } }
        }
    }
}

/** Lo que suena después (hasta cinco); tocar una salta a ella. */
@Composable
private fun TarjetaSiguientes(e: EstadoReproductor, rep: ReproductorViewModel, alCola: () -> Unit) {
    val siguientes = e.cola.withIndex().drop(e.indice + 1).take(5)
    if (siguientes.isEmpty()) return
    Tarjeta("A continuación", accion = { Text("Ver la cola", Modifier.clickable(onClick = alCola).padding(6.dp), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Paleta.Primario) }) {
        Column(Modifier.padding(bottom = 10.dp)) {
            siguientes.forEach { (i, s) ->
                Row(
                    Modifier.fillMaxWidth().clickable { rep.saltarA(i) }.padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Portada(s.uri, 44.dp, lado = 160, esquina = 4.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.titulo, fontSize = 15.sp, color = Paleta.Texto, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(s.artista, fontSize = 13.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** ⊕ para añadir a favoritas; ya en favoritas, un círculo verde con la marca. */
@Composable
internal fun BotonFavoritaEscena(favorita: Boolean, alPulsar: () -> Unit) {
    IconButton(onClick = alPulsar) {
        Box(
            Modifier.size(30.dp).clip(CircleShape)
                .then(if (favorita) Modifier.background(Paleta.Primario) else Modifier.border(2.dp, Color.White, CircleShape)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (favorita) Iconos.Check else Iconos.Mas, if (favorita) "Quitar de favoritas" else "Añadir a favoritas",
                Modifier.size(20.dp), tint = if (favorita) Color.Black else Color.White,
            )
        }
    }
}
