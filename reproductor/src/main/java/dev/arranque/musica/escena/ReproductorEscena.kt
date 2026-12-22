package dev.arranque.musica.escena

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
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
import dev.arranque.musica.presentation.BotonSalidaEscena
import dev.arranque.musica.presentation.FormasLetra
import dev.arranque.musica.presentation.PasoLetra
import dev.arranque.musica.presentation.VersoMovible
import dev.arranque.musica.presentation.hayVersoEnVivo
import dev.arranque.musica.presentation.puedeHaberVersos
import dev.arranque.musica.presentation.textoBotonLetra
import dev.arranque.musica.presentation.sombraDelContenido
import dev.arranque.musica.domain.formatearTiempo
import dev.arranque.musica.presentation.Colas
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Manrope
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.Portada
import dev.arranque.musica.presentation.ReproductorViewModel
import dev.arranque.musica.presentation.colorDePortada
import dev.arranque.musica.presentation.gestosQuitar
import dev.arranque.musica.presentation.quitarDeslizando
import dev.arranque.musica.presentation.rememberDeslizarQuitar
import dev.arranque.musica.presentation.zonaSeguraCentrada
import dev.arranque.musica.tube.ArtistasEnLinea
import dev.arranque.musica.tube.ArtistasSeguidos
import dev.arranque.musica.tube.ImagenLlena
import dev.arranque.musica.tube.rememberYouTubePermitido
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Reproductor del móvil con el estilo Escena, como el de las apps de música: la primera pantalla es el videoclip de la
 * canción sin sonido (si se puede, ver [VideoFondo]) o, si no, la portada, a pantalla completa; abajo
 * la portada pequeña con el título, ⊕ para favoritas, la barra fina, los botones (aleatorio, anterior, reproducir en un
 * círculo blanco, siguiente, temporizador) y la salida de audio, compartir y la cola. Al bajar aparecen tarjetas: la
 * letra, el artista, sus conciertos, los créditos y lo que suena a continuación; y arriba se queda una barra del color de
 * la portada con lo que suena.
 */
@Composable
fun ReproductorEscena(
    c: Cancion,
    e: EstadoReproductor,
    rep: ReproductorViewModel,
    alCerrar: () -> Unit,
    alCola: () -> Unit,
    alArtista: () -> Unit,
    alMenu: () -> Unit,
    alSalida: () -> Unit,
    alTemporizador: () -> Unit,
    alBuscarLetra: () -> Unit,
    barraVisible: Boolean,
    alBarra: (Boolean) -> Unit,
    letra: @Composable (compacta: Boolean, margen: Dp) -> Unit,
) {
    val tinteBase = colorDePortada(c.uri)
    val tinte by animateColorAsState(Color(tinteBase.red * 0.45f, tinteBase.green * 0.45f, tinteBase.blue * 0.45f), tween(450), label = "tinte-escena")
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
    val formas = rememberSaveable(saver = FormasLetra.Guardar) { FormasLetra() }
    val letraAbierta = formas.abierta
    val conVersos = puedeHaberVersos(rep)
    var compartiendo by remember { mutableStateOf(false) }
    if (compartiendo) HojaCompartir(c, videoclip) { compartiendo = false }

    BoxWithConstraints(Modifier.fillMaxSize().background(Paleta.Lienzo)) {
        val alto = maxHeight
        val apaisado = maxWidth > maxHeight
        val altoPx = with(LocalDensity.current) { alto.toPx() }
        val lista = rememberLazyListState()
        val plegada by remember { derivedStateOf { lista.firstVisibleItemIndex > 0 || lista.firstVisibleItemScrollOffset > altoPx * 0.72f } }
        // La letra entera, en una hoja aparte o sobre el vídeo (se elige desde ella misma o en Ajustes → Letra).
        val encima = letraAbierta && Ajustes.letraSobreVideo
        BackHandler(encima) { formas.dar(PasoLetra.CERRAR, conVersos) }
        LaunchedEffect(encima) { if (encima) lista.animateScrollToItem(0) }
        var controles by rememberSaveable { mutableStateOf(true) }
        // La cabecera se esconde sola, como en los otros estilos: vuelve al tirar hacia abajo o al tocar el vídeo.
        val mostrarBarra by rememberUpdatedState(alBarra)
        val tiron = remember {
            object : NestedScrollConnection {
                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (source == NestedScrollSource.UserInput && available.y > 2f) mostrarBarra(true)
                    return Offset.Zero
                }
            }
        }
        LazyColumn(Modifier.fillMaxSize().nestedScroll(tiron), state = lista) {
            item(key = "principal") {
                Principal(c, e, rep, videoclip, alto, apaisado, alCerrar, alMenu, alArtista, alSalida, alTemporizador, alCola, { compartiendo = true }, encima, { formas.dar(it, conVersos) }, barraVisible, controles, {
                    // En horizontal, un toque esconde o devuelve también los controles.
                    if (apaisado) { controles = !controles; alBarra(controles) } else alBarra(!barraVisible)
                }, letra)
            }
            item(key = "tarjetas") {
                val primeras: @Composable () -> Unit = {
                    TarjetaLetra(rep, tinte, { formas.dar(PasoLetra.ABRIR, conVersos) }, alBuscarLetra)
                    artista?.let { TarjetaArtista(it, alArtista) }
                }
                val segundas: @Composable () -> Unit = {
                    TarjetaConciertos(principal, artista)
                    TarjetaCreditos(c)
                    TarjetaSiguientes(e, rep, alCola)
                }
                val hueco = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)).padding(horizontal = 16.dp).padding(bottom = 24.dp)
                // En horizontal, en dos columnas.
                if (apaisado) Row(hueco, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) { primeras() }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) { segundas() }
                }
                else Column(hueco, verticalArrangement = Arrangement.spacedBy(14.dp)) { primeras(); segundas() }
            }
        }
        // Al bajar, una barra del color de la portada con lo que suena.
        AnimatedVisibility(plegada, enter = fadeIn(tween(160)) + slideInVertically { -it / 2 }, exit = fadeOut(tween(120)) + slideOutVertically { -it / 2 }) {
            BarraPlegada(c, e, rep, tinte)
        }
        if (letraAbierta && !encima) HojaLetra(c, tinte, altoPx, { formas.dar(PasoLetra.CERRAR, conVersos) }) { letra(false, 24.dp) }
    }
}

/**
 * La letra a pantalla completa, sobre el color de la portada. Sube desde abajo y se quita deslizándola hacia abajo, desde
 * la cabecera o desde los propios versos cuando se está al principio.
 */
@Composable
private fun HojaLetra(c: Cancion, tinte: Color, altoPx: Float, alCerrar: () -> Unit, letra: @Composable () -> Unit) {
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
                .background(tinte).windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp).size(36.dp, 4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.4f)))
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { hoja.quitar() }) { Icon(Iconos.Abajo, "Cerrar la letra", tint = Color.White) }
                Column(Modifier.weight(1f)) {
                    Text(c.titulo, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.White)
                    Text(c.artista, fontSize = 13.sp, color = Color.White.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { Ajustes.fijarLetraSobreVideo(true) }) { Icon(Iconos.Reducir, "Poner la letra sobre el vídeo", tint = Color.White) }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) { letra() }
        }
    }
}

@Composable
private fun Principal(
    c: Cancion, e: EstadoReproductor, rep: ReproductorViewModel, videoclip: String?, alto: Dp, apaisado: Boolean,
    alCerrar: () -> Unit, alMenu: () -> Unit, alArtista: () -> Unit, alSalida: () -> Unit, alTemporizador: () -> Unit, alCola: () -> Unit,
    alCompartir: () -> Unit, letraEncima: Boolean, alLetra: (PasoLetra) -> Unit, barraVisible: Boolean, conControles: Boolean, alTocar: () -> Unit, letra: @Composable (compacta: Boolean, margen: Dp) -> Unit,
) {
    val favoritos by rep.favoritos.collectAsState()
    val favorita = c.id in favoritos
    val datosLetra by rep.letra.collectAsState()
    val hayVersos = datosLetra?.sincronizada == true
    val libres = Ajustes.controlesTransparentes
    // Con los versos encima, el velo de abajo sube para que se lean sobre cualquier imagen.
    val velo by animateFloatAsState(if (Ajustes.versoEnVivo && Ajustes.versosVisibles && hayVersos && !letraEncima && !libres) 1f else 0f, tween(300), label = "velo-versos")
    // Sin cabecera, arriba solo queda el velo justo para la hora y la batería.
    val controles = conControles || !apaisado
    val presencia by animateFloatAsState(if (controles && !libres) 1f else 0f, tween(260), label = "controles")
    val veloArriba by animateFloatAsState(if (barraVisible) 0.55f else if (apaisado) 0.15f else 0.3f, tween(300), label = "velo-cabecera")
    // En vertical sigue más contenido debajo: sin velo, la imagen se funde solo en el último tramo.
    val remate by animateFloatAsState(if (libres && !apaisado) 1f else 0f, tween(260), label = "remate")
    val apagado by animateFloatAsState(if (letraEncima) 0.66f else 0f, tween(260), label = "velo-letra")
    val tocar by rememberUpdatedState(alTocar)
    Box(Modifier.fillMaxWidth().height(alto).pointerInput(Unit) { detectTapGestures { tocar() } }) {
        FondoReproductor(c, e, rep, videoclip)
        Box(Modifier.fillMaxSize().drawBehind {
            if (apagado > 0f) drawRect(Color.Black, alpha = apagado)
            if (remate > 0f) drawRect(Brush.verticalGradient(0.94f to Color.Transparent, 1f to Paleta.Lienzo), alpha = remate)
        })
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = veloArriba), 0.22f to Color.Transparent, 0.52f - 0.12f * velo to Color.Transparent, 0.62f to Color.Black.copy(alpha = 0.28f * presencia + 0.27f * velo),
                    0.78f to Color.Black.copy(alpha = 0.22f * velo + (0.72f - 0.22f * velo) * presencia), 1f to Paleta.Lienzo.copy(alpha = 0.4f * velo + (1f - 0.4f * velo) * presencia),
                ),
            ),
        )
        Column(Modifier.fillMaxSize().zonaSeguraCentrada().padding(horizontal = 20.dp)) {
            // El sitio se guarda aunque no se vea: lo demás no se mueve.
            Box(Modifier.fillMaxWidth().height(if (apaisado) 52.dp else 60.dp)) {
            androidx.compose.animation.AnimatedVisibility(barraVisible, enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { -it }, exit = fadeOut(tween(160)) + slideOutVertically(tween(200)) { -it }) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = alCerrar) { Icon(Iconos.Abajo, "Minimizar el reproductor", Modifier.size(30.dp), tint = Color.White) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    val origen = OrigenCola.de(e.cola, e.indice, Colas.estado.actual.nombre, rep.origenElegido)
                    // En horizontal con la letra, el título sube aquí y su fila deja el sitio a los versos.
                    val conTitulo = apaisado && letraEncima
                    Text(if (conTitulo) c.artista else origen.tipo.rotulo, fontSize = 12.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (conTitulo) c.titulo else origen.nombre, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
                IconButton(onClick = alMenu) { Icon(Iconos.Mas3, "Más opciones", tint = Color.White) }
            }
            }
            }
            AnimatedContent(letraEncima, Modifier.weight(1f).fillMaxWidth(), transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(140)) }, label = "letra-encima") { conLetra ->
                if (conLetra) Box(Modifier.fillMaxSize().padding(bottom = if (apaisado) 4.dp else 12.dp).quitarDeslizando { alLetra(PasoLetra.CERRAR) }) {
                    Box(Modifier.fillMaxSize().padding(end = 44.dp)) { letra(apaisado, 0.dp) }
                    if (controles) IconButton(onClick = { Ajustes.fijarLetraSobreVideo(false) }, Modifier.align(Alignment.TopEnd).offset(x = 8.dp)) {
                        Icon(Iconos.Ampliar, "Abrir la letra en una hoja", tint = Color.White)
                    }
                }
                else VersoMovible(rep, Modifier.padding(bottom = if (apaisado) 10.dp else 22.dp), compacto = apaisado, anchoMaximo = if (apaisado) 460.dp else Dp.Unspecified, alAbrir = { alLetra(PasoLetra.ABRIR) })
            }
            androidx.compose.animation.AnimatedVisibility(
                controles, enter = fadeIn(tween(220)) + expandVertically(tween(260), expandFrom = Alignment.Top), exit = fadeOut(tween(160)) + shrinkVertically(tween(260), shrinkTowards = Alignment.Top),
            ) {
            // Los toques entre botones no esconden nada.
            Column((if (apaisado) Modifier.pointerInput(Unit) { detectTapGestures { } } else Modifier).then(if (libres) Modifier.sombraDelContenido() else Modifier)) {
            if (!(apaisado && letraEncima)) Row(verticalAlignment = Alignment.CenterVertically) {
                Portada(c.uri, 52.dp, lado = 200, esquina = 4.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        c.titulo, Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1500, repeatDelayMillis = 1500),
                        fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope, maxLines = 1, color = Color.White, letterSpacing = (-0.5).sp,
                    )
                    Text(
                        c.artista, Modifier.clickable(onClickLabel = "Ir al artista", role = Role.Button, onClick = alArtista),
                        fontSize = 17.sp, color = Color.White.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                BotonFavoritaEscena(favorita) { rep.alternarFavorito(c.id) }
            }
            Spacer(Modifier.height(if (apaisado) 8.dp else 18.dp))
            BarraFina(e, rep)
            Spacer(Modifier.height(if (apaisado) 2.dp else 10.dp))
            // En horizontal todo cabe en una fila: la salida a la izquierda, los controles en el centro y lo demás a la derecha.
            if (apaisado) Box(Modifier.fillMaxWidth().padding(bottom = 4.dp), contentAlignment = Alignment.Center) {
                BotonSalidaEscena(e.salidaId, Modifier.align(Alignment.CenterStart).offset(x = (-12).dp).widthIn(max = 200.dp), alSalida)
                Transporte(e, rep, alTemporizador, Modifier.width(330.dp), 60.dp, libre = libres)
                Row(Modifier.align(Alignment.CenterEnd)) { BotonEstado(Iconos.Letra, textoBotonLetra(rep, letraEncima), letraEncima || hayVersoEnVivo(rep)) { alLetra(PasoLetra.SIGUIENTE) }; CompartirYCola(alCompartir, alCola) }
            }
            else {
                Transporte(e, rep, alTemporizador, Modifier.fillMaxWidth(), 72.dp, libre = libres)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { BotonSalidaEscena(e.salidaId, Modifier.offset(x = (-12).dp), alSalida) }
                    BotonEstado(Iconos.Letra, textoBotonLetra(rep, letraEncima), letraEncima || hayVersoEnVivo(rep)) { alLetra(PasoLetra.SIGUIENTE) }
                    CompartirYCola(alCompartir, alCola)
                }
            }
            }
            }
        }
    }
}

@Composable
private fun Transporte(e: EstadoReproductor, rep: ReproductorViewModel, alTemporizador: () -> Unit, modifier: Modifier, play: Dp, libre: Boolean = false) =
    Row(modifier, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        BotonEstado(Iconos.Aleatorio, "Aleatorio", e.aleatorio, alPulsar = rep::aleatorio)
        IconButton(onClick = rep::anterior, Modifier.size(56.dp)) { Icon(Iconos.Anterior, "Anterior", Modifier.size(38.dp), tint = Color.White) }
        Box(
            Modifier.size(play).clip(CircleShape).background(if (libre) Color.Transparent else Color.White)
                .clickable(onClickLabel = if (e.reproduciendo) "Pausa" else "Reproducir", onClick = rep::alternar),
            contentAlignment = Alignment.Center,
        ) { Icon(if (e.reproduciendo) Iconos.Pausa else Iconos.Reproducir, null, Modifier.size(if (libre) play * 0.8f else play / 2), tint = if (libre) Color.White else Color.Black) }
        IconButton(onClick = rep::siguiente, Modifier.size(56.dp)) { Icon(Iconos.Siguiente, "Siguiente", Modifier.size(38.dp), tint = Color.White) }
        BotonEstado(Iconos.Reloj, "Temporizador de apagado", e.temporizadorRestanteMs > 0 || e.temporizadorFinPista || e.temporizadorCanciones > 0, alPulsar = alTemporizador)
    }

@Composable
private fun CompartirYCola(alCompartir: () -> Unit, alCola: () -> Unit) {
    IconButton(onClick = alCompartir) { Icon(Iconos.Compartir, "Compartir", tint = Color.White) }
    IconButton(onClick = alCola) { Icon(Iconos.ColaMusica, "Cola de reproducción", tint = Color.White) }
}

/** ⊕ para añadir a favoritas; ya en favoritas, un círculo verde con la marca. */
@Composable
private fun BotonFavoritaEscena(favorita: Boolean, alPulsar: () -> Unit) {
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

/** Aleatorio o temporizador: en verde con un punto debajo cuando está puesto. */
@Composable
private fun BotonEstado(icono: ImageVector, descripcion: String, activo: Boolean, alPulsar: () -> Unit) {
    IconButton(onClick = alPulsar) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icono, descripcion, Modifier.size(28.dp), tint = if (activo) Paleta.Primario else Color.White)
            if (activo) Box(Modifier.align(Alignment.BottomCenter).padding(top = 34.dp).size(4.dp).clip(CircleShape).background(Paleta.Primario))
        }
    }
}

/** Barra de progreso fina con el punto blanco; se toca o se arrastra para ir a otro momento. */
@Composable
private fun BarraFina(e: EstadoReproductor, rep: ReproductorViewModel) {
    val posicion by rep.posicion.collectAsState()
    val dur = e.duracionMs.coerceAtLeast(1)
    var arrastre by remember { mutableStateOf<Float?>(null) }
    val fraccion = arrastre ?: (posicion.toFloat() / dur).coerceIn(0f, 1f)
    Column {
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(24.dp)
                .pointerInput(dur) { detectTapGestures { o -> rep.buscar(((o.x / size.width).coerceIn(0f, 1f) * dur).toLong()) } }
                .pointerInput(dur) {
                    detectHorizontalDragGestures(
                        onDragStart = { o -> arrastre = (o.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = { arrastre?.let { rep.buscar((it * dur).toLong()) }; arrastre = null },
                        onDragCancel = { arrastre = null },
                    ) { cambio, _ -> arrastre = (cambio.position.x / size.width).coerceIn(0f, 1f) }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            val ancho = maxWidth
            val grueso = if (arrastre != null) 6.dp else 4.dp
            Box(Modifier.fillMaxWidth().height(grueso).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.3f)))
            Box(Modifier.width(ancho * fraccion).height(grueso).clip(RoundedCornerShape(50)).background(Color.White))
            Box(Modifier.padding(start = (ancho * fraccion - 6.dp).coerceAtLeast(0.dp)).size(12.dp).clip(CircleShape).background(Color.White))
        }
        val pos = arrastre?.let { (it * dur).toLong() } ?: posicion
        Row(Modifier.fillMaxWidth()) {
            Text(formatearTiempo(pos), fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
            Spacer(Modifier.weight(1f))
            Text(formatearTiempo(e.duracionMs), fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
        }
    }
}

/** La barra que se queda arriba al bajar: el color de la portada, título, ⊕, reproducir y una línea de progreso. */
@Composable
private fun BarraPlegada(c: Cancion, e: EstadoReproductor, rep: ReproductorViewModel, tinte: Color) {
    val favoritos by rep.favoritos.collectAsState()
    val posicion by rep.posicion.collectAsState()
    Column(Modifier.fillMaxWidth().background(tinte).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).height(64.dp).padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(c.titulo, fontSize = 17.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(c.artista, fontSize = 14.sp, color = Color.White.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            BotonFavoritaEscena(c.id in favoritos) { rep.alternarFavorito(c.id) }
            IconButton(onClick = rep::alternar) {
                Icon(if (e.reproduciendo) Iconos.Pausa else Iconos.Reproducir, if (e.reproduciendo) "Pausa" else "Reproducir", Modifier.size(30.dp), tint = Color.White)
            }
        }
        val f = (posicion.toFloat() / e.duracionMs.coerceAtLeast(1)).coerceIn(0f, 1f)
        Box(Modifier.fillMaxWidth().height(2.dp).background(Color.White.copy(alpha = 0.25f))) {
            Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(Color.White))
        }
    }
}

/** Tarjeta gris de las de debajo del reproductor, con su título. */
@Composable
private fun Tarjeta(titulo: String?, fondo: Color = Paleta.Neutro, alPulsar: (() -> Unit)? = null, accion: (@Composable () -> Unit)? = null, contenido: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(fondo)
            .then(if (alPulsar != null) Modifier.clickable(onClick = alPulsar) else Modifier),
    ) {
        if (titulo != null) Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 16.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(titulo, Modifier.weight(1f), fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope, color = Color.White)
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
    if (l == null) {
        Tarjeta("Letra", tinte, alBuscar) {
            Text("Esta canción aún no tiene letra. Toca para buscarla o escribirla.", Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp), fontSize = 15.sp, color = Color.White.copy(alpha = 0.8f))
        }
        return
    }
    val actual = if (l.sincronizada) l.lineas.indexOfLast { it.ms <= posicion }.coerceAtLeast(0) else 0
    val desde = (actual - 1).coerceAtLeast(0)
    Tarjeta("Letra", tinte, alAbrir) {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp)) {
            l.lineas.drop(desde).take(6).forEachIndexed { i, linea ->
                val sonando = l.sincronizada && desde + i == actual
                Text(
                    linea.texto.ifBlank { "♪" }, fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 26.sp,
                    color = if (sonando || !l.sincronizada) Color.White else Color.White.copy(alpha = 0.45f),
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
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.5f), 0.4f to Color.Transparent)))
            Text("Información sobre el/la artista", Modifier.padding(18.dp), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
        }
        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(a.nombre, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope, color = Color.White)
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
        Modifier.clip(RoundedCornerShape(50)).border(1.dp, Color.White.copy(alpha = if (siguiendo) 0.5f else 1f), RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = alPulsar).padding(horizontal = 18.dp, vertical = 8.dp),
        fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White,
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
                Text(nombre, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Fechas y entradas en Songkick", fontSize = 13.sp, color = Paleta.TextoSec)
            }
            Text(
                "Buscar entradas",
                Modifier.clip(RoundedCornerShape(50)).border(1.dp, Color.White, RoundedCornerShape(50)).clickable(onClick = abrir).padding(horizontal = 14.dp, vertical = 8.dp),
                fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White,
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
                        Text(nombre, fontSize = 17.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                Text(album, fontSize = 17.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                        Text(s.titulo, fontSize = 15.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(s.artista, fontSize = 13.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
