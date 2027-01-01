package dev.arranque.musica.escena

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import dev.arranque.musica.presentation.Text
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import dev.arranque.musica.domain.Repetir
import dev.arranque.musica.presentation.alMoverRaton
import dev.arranque.musica.presentation.BotonSobreImagen
import dev.arranque.musica.presentation.Marcadores
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.OrigenCola
import dev.arranque.musica.presentation.Ajustes
import dev.arranque.musica.presentation.BotonSalidaEscena
import dev.arranque.musica.presentation.PasoLetra
import dev.arranque.musica.presentation.VersoMovible
import dev.arranque.musica.presentation.ventanaAlta
import dev.arranque.musica.presentation.LocalLetraSuelta
import dev.arranque.musica.presentation.BotonLetraSinFondo
import dev.arranque.musica.presentation.hayVersoEnVivo
import dev.arranque.musica.presentation.textoBotonLetra
import dev.arranque.musica.presentation.sombraDelContenido
import dev.arranque.musica.domain.formatearTiempo
import dev.arranque.musica.presentation.Colas
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Manrope
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.Portada
import dev.arranque.musica.presentation.ReproductorViewModel
import dev.arranque.musica.presentation.quitarDeslizando
import dev.arranque.musica.presentation.zonaSeguraCentrada
import dev.arranque.musica.presentation.marquesina

/**
 * Primera pantalla del reproductor del móvil con el estilo Escena, como la de las apps de música: el videoclip de la canción
 * sin sonido (si se puede, ver [VideoFondo]) o, si no, la portada, a pantalla completa (en horizontal, también a un lado);
 * abajo la portada pequeña con el título, ⊕ para favoritas, la barra fina, los botones (aleatorio, anterior, reproducir en un
 * círculo blanco, siguiente, repetir) y la salida de audio, la letra, el temporizador, compartir y la cola. Las tarjetas de
 * debajo son del [MarcoReproductor].
 */
@Composable
fun ReproductorEscena(
    c: Cancion, e: EstadoReproductor, rep: ReproductorViewModel, pantalla: PrimeraPantalla,
    alCerrar: () -> Unit, alCola: () -> Unit, alArtista: () -> Unit, alMenu: () -> Unit, alSalida: () -> Unit, alTemporizador: () -> Unit,
    alLetra: (PasoLetra) -> Unit, barraVisible: Boolean, alBarra: (Boolean) -> Unit,
    letra: @Composable (compacta: Boolean, margen: Dp) -> Unit,
) {
    val apaisado = pantalla.apaisado
    val aUnLado = apaisado && !Ajustes.videoDeFondo
    var controles by rememberSaveable { mutableStateOf(true) }
    Box(Modifier.fillMaxSize().alMoverRaton { controles = true; alBarra(true) }) { Principal(
        c, e, rep, pantalla, aUnLado, alCerrar, alMenu, alArtista, alSalida, alTemporizador, alCola, alLetra, barraVisible || aUnLado, controles || aUnLado,
        // En horizontal y con el vídeo de fondo, un toque esconde o devuelve también los controles.
        { if (apaisado && !aUnLado) { controles = !controles; alBarra(controles) } else alBarra(!barraVisible) }, letra,
    ) }
}

@Composable
private fun Principal(
    c: Cancion, e: EstadoReproductor, rep: ReproductorViewModel, pantalla: PrimeraPantalla, aUnLado: Boolean,
    alCerrar: () -> Unit, alMenu: () -> Unit, alArtista: () -> Unit, alSalida: () -> Unit, alTemporizador: () -> Unit, alCola: () -> Unit,
    alLetra: (PasoLetra) -> Unit, barraVisible: Boolean, conControles: Boolean, alTocar: () -> Unit, letra: @Composable (compacta: Boolean, margen: Dp) -> Unit,
) {
    val apaisado = pantalla.apaisado
    val letraEncima = pantalla.letraEncima
    // Con el vídeo llenando la pantalla en horizontal todo cabe en una fila; con él a un lado, los botones van como en vertical.
    val enFila = apaisado && !aUnLado
    val favoritos by rep.favoritos.collectAsState()
    val favorita = c.id in favoritos
    val datosLetra by rep.letra.collectAsState()
    val hayVersos = datosLetra?.sincronizada == true
    val libres = Ajustes.controlesTransparentes
    // Con los versos encima, el velo de abajo sube para que se lean sobre cualquier imagen.
    val velo by animateFloatAsState(if (Ajustes.versoEnVivo && Ajustes.versosVisibles && hayVersos && !letraEncima && !libres && !Ajustes.letraSinFondo) 1f else 0f, tween(300), label = "velo-versos")
    // Sin cabecera, arriba solo queda el velo justo para la hora y la batería.
    val controles = conControles || !apaisado
    val presencia by animateFloatAsState(if (controles && !libres) 1f else 0f, tween(260), label = "controles")
    val veloArriba by animateFloatAsState(if (barraVisible) 0.55f else if (apaisado) 0.15f else 0.3f, tween(300), label = "velo-cabecera")
    // En vertical sigue más contenido debajo: sin velo, la imagen se funde solo en el último tramo.
    val remate by animateFloatAsState(if (libres && !apaisado) 1f else 0f, tween(260), label = "remate")
    val apagado by animateFloatAsState(if (letraEncima && !Ajustes.letraSinFondo) 0.66f else 0f, tween(260), label = "velo-letra")
    val tocar by rememberUpdatedState(alTocar)
    val versos: @Composable (Modifier) -> Unit = { m ->
        AnimatedContent(letraEncima, m, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(140)) }, label = "letra-encima") { conLetra ->
            if (conLetra) Box(Modifier.fillMaxSize().padding(bottom = if (apaisado) 4.dp else 12.dp).quitarDeslizando { alLetra(PasoLetra.CERRAR) }) {
                Box(Modifier.fillMaxSize().padding(end = 44.dp)) { CompositionLocalProvider(LocalLetraSuelta provides Ajustes.letraSinFondo) { letra(apaisado && !ventanaAlta(), 0.dp) } }
                if (controles) Column(Modifier.align(Alignment.TopEnd).offset(x = 8.dp)) {
                    IconButton(onClick = { Ajustes.fijarLetraSobreVideo(false) }) { Icon(Iconos.Ampliar, "Abrir la letra en una hoja", tint = Color.White) }
                    BotonLetraSinFondo(Color.White)
                }
            }
            else VersoMovible(rep, Modifier.padding(bottom = if (aUnLado) 0.dp else if (apaisado) 10.dp else 22.dp), compacto = enFila && !ventanaAlta(), anchoMaximo = if (enFila) (if (ventanaAlta()) 720.dp else 460.dp) else Dp.Unspecified, alAbrir = { alLetra(PasoLetra.ABRIR) })
        }
    }
    val zona = WindowInsets.safeDrawing.asPaddingValues()
    val cuadro = pantalla.alto - zona.calculateTopPadding() - zona.calculateBottomPadding() - 16.dp
    Box(Modifier.fillMaxSize().then(if (aUnLado) Modifier.background(Brush.verticalGradient(listOf(pantalla.tinte, Paleta.Lienzo))) else Modifier).pointerInput(Unit) { detectTapGestures { tocar() } }) {
        // Siempre en el mismo sitio del árbol: al pasar de un lado a la pantalla entera sigue el mismo vídeo, sin volver a cargar.
        Box(if (aUnLado) Modifier.zonaSeguraCentrada().padding(horizontal = 16.dp, vertical = 8.dp).size(cuadro).clip(RoundedCornerShape(8.dp)) else Modifier.fillMaxSize()) {
            FondoReproductor(c, e, rep, pantalla.videoclip, entero = enFila && Ajustes.videoEntero)
            if (aUnLado) {
                if (apagado > 0f) Box(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = apagado) })
                versos(Modifier.fillMaxSize().padding(12.dp))
                if (!letraEncima) BotonSobreImagen(Iconos.Ampliar, "Poner el vídeo de fondo", Modifier.align(Alignment.TopEnd).padding(10.dp)) { Ajustes.fijarVideoDeFondo(true) }
            }
        }
        if (!aUnLado) Box(Modifier.fillMaxSize().drawBehind {
            if (apagado > 0f) drawRect(Color.Black, alpha = apagado)
            if (remate > 0f) drawRect(Brush.verticalGradient(0.94f to Color.Transparent, 1f to Paleta.Lienzo), alpha = remate)
        })
        if (!aUnLado) Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = veloArriba), 0.22f to Color.Transparent, 0.52f - 0.12f * velo to Color.Transparent, 0.62f to Color.Black.copy(alpha = 0.28f * presencia + 0.27f * velo),
                    0.78f to Color.Black.copy(alpha = 0.22f * velo + (0.72f - 0.22f * velo) * presencia), 1f to Paleta.Lienzo.copy(alpha = 0.4f * velo + (1f - 0.4f * velo) * presencia),
                ),
            ),
        )
        Column(Modifier.fillMaxSize().zonaSeguraCentrada().padding(start = if (aUnLado) cuadro + 36.dp else 20.dp, end = if (aUnLado) 16.dp else 20.dp)) {
            // El sitio se guarda aunque no se vea: lo demás no se mueve.
            Box(Modifier.fillMaxWidth().height(if (apaisado) 52.dp else 60.dp)) {
            androidx.compose.animation.AnimatedVisibility(barraVisible, enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { -it }, exit = fadeOut(tween(160)) + slideOutVertically(tween(200)) { -it }) {
            CabeceraCentrada(
                Modifier.fillMaxSize(),
                izquierda = {
                    IconButton(onClick = alCerrar) { Icon(Iconos.Abajo, "Minimizar el reproductor", Modifier.size(30.dp), tint = Color.White) }
                    // En una sola fila los botones de abajo no caben todos: el temporizador va aquí.
                    if (enFila) CompositionLocalProvider(LocalContentColor provides Color.White) {
                        BotonTemporizador(e, alTemporizador)
                        if (pantalla.videoclip != null) BotonVideoEntero()
                    }
                },
                derecha = {
                    if (enFila) IconButton(onClick = { Ajustes.fijarVideoDeFondo(false) }) { Icon(Iconos.Reducir, "Poner el vídeo a un lado", tint = Color.White) }
                    IconButton(onClick = alMenu) { Icon(Iconos.Mas3, "Más opciones", tint = Color.White) }
                },
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val origen = OrigenCola.de(e.cola, e.indice, Colas.estado.actual.nombre, rep.origenElegido)
                    // En horizontal con la letra, el título sube aquí y su fila deja el sitio a los versos.
                    val conTitulo = enFila && letraEncima
                    Text(if (conTitulo) c.artista else origen.tipo.rotulo, fontSize = 12.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (conTitulo) c.titulo else origen.nombre, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
            }
            }
            }
            if (aUnLado) Spacer(Modifier.weight(1f)) else versos(Modifier.weight(1f).fillMaxWidth())
            androidx.compose.animation.AnimatedVisibility(
                controles, enter = fadeIn(tween(220)) + expandVertically(tween(260), expandFrom = Alignment.Top), exit = fadeOut(tween(160)) + shrinkVertically(tween(260), shrinkTowards = Alignment.Top),
            ) {
            // Los toques entre botones no esconden nada.
            Column((if (apaisado) Modifier.pointerInput(Unit) { detectTapGestures { } } else Modifier).then(if (libres) Modifier.sombraDelContenido() else Modifier)) {
            if (!(enFila && letraEncima)) Row(verticalAlignment = Alignment.CenterVertically) {
                Portada(c.uri, 52.dp, lado = 200, esquina = 4.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        c.titulo, Modifier.marquesina(),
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
            if (enFila) Box(Modifier.fillMaxWidth().padding(bottom = 4.dp), contentAlignment = Alignment.Center) {
                BotonSalidaEscena(e.salidaId, Modifier.align(Alignment.CenterStart).offset(x = (-12).dp).widthIn(max = 200.dp), alSalida)
                Transporte(e, rep, Modifier.width(330.dp), 60.dp, libre = libres)
                Row(Modifier.align(Alignment.CenterEnd)) { BotonEstado(Iconos.Letra, textoBotonLetra(rep, letraEncima), letraEncima || hayVersoEnVivo(rep)) { alLetra(PasoLetra.SIGUIENTE) }; CompartirYCola(pantalla.alCompartir, alCola) }
            }
            else {
                Transporte(e, rep, Modifier.fillMaxWidth(), if (apaisado) 60.dp else 72.dp, libre = libres)
                Spacer(Modifier.height(if (apaisado) 2.dp else 10.dp))
                Row(Modifier.fillMaxWidth().padding(bottom = if (apaisado) 2.dp else 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { BotonSalidaEscena(e.salidaId, Modifier.offset(x = (-12).dp), alSalida) }
                    BotonEstado(Iconos.Letra, textoBotonLetra(rep, letraEncima), letraEncima || hayVersoEnVivo(rep)) { alLetra(PasoLetra.SIGUIENTE) }
                    BotonEstado(Iconos.Reloj, "Temporizador de apagado", e.conTemporizador, alPulsar = alTemporizador)
                    CompartirYCola(pantalla.alCompartir, alCola)
                }
            }
            }
            }
        }
    }
}

@Composable
private fun Transporte(e: EstadoReproductor, rep: ReproductorViewModel, modifier: Modifier, play: Dp, libre: Boolean = false) =
    Row(modifier, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        BotonEstado(Iconos.Aleatorio, "Aleatorio", e.aleatorio, alPulsar = rep::aleatorio)
        IconButton(onClick = rep::anterior, Modifier.size(56.dp)) { Icon(Iconos.Anterior, "Anterior", Modifier.size(38.dp), tint = Color.White) }
        Box(
            Modifier.size(play).clip(CircleShape).background(if (libre) Color.Transparent else Color.White)
                .clickable(onClickLabel = if (e.reproduciendo) "Pausa" else "Reproducir", onClick = rep::alternar),
            contentAlignment = Alignment.Center,
        ) { Icon(if (e.reproduciendo) Iconos.Pausa else Iconos.Reproducir, null, Modifier.size(if (libre) play * 0.8f else play / 2), tint = if (libre) Color.White else Color.Black) }
        IconButton(onClick = rep::siguiente, Modifier.size(56.dp)) { Icon(Iconos.Siguiente, "Siguiente", Modifier.size(38.dp), tint = Color.White) }
        BotonEstado(if (e.repetir == Repetir.UNA) Iconos.RepetirUna else Iconos.Repetir, "Repetir", e.repetir != Repetir.NO, alPulsar = rep::repetir)
    }

@Composable
private fun CompartirYCola(alCompartir: () -> Unit, alCola: () -> Unit) {
    IconButton(onClick = alCompartir) { Icon(Iconos.Compartir, "Compartir", tint = Color.White) }
    IconButton(onClick = alCola) { Icon(Iconos.ColaMusica, "Cola de reproducción", tint = Color.White) }
}

/** Aleatorio, repetir, la letra o el temporizador: en verde con un punto debajo cuando está puesto. */
@Composable
private fun BotonEstado(icono: ImageVector, descripcion: String, activo: Boolean, alPulsar: () -> Unit) {
    IconButton(onClick = alPulsar) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icono, descripcion, Modifier.size(28.dp), tint = if (activo) Paleta.Primario else Color.White)
            if (activo) Box(Modifier.align(Alignment.BottomCenter).padding(top = 34.dp).size(4.dp).clip(CircleShape).background(Paleta.Primario))
        }
    }
}

/** Barra de progreso fina con el punto blanco; se toca o se arrastra para ir a otro momento. Debajo, los marcadores y el formato. */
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
        val marcas = e.actual?.id?.let { Marcadores.de(it) }.orEmpty()
        if (marcas.isNotEmpty()) Canvas(Modifier.fillMaxWidth().height(6.dp)) {
            for (m in marcas) drawCircle(Paleta.Primario, 2.5.dp.toPx(), Offset(size.width * (m.toFloat() / dur).coerceIn(0f, 1f), size.height / 2))
        }
        val pos = arrastre?.let { (it * dur).toLong() } ?: posicion
        Row(Modifier.fillMaxWidth()) {
            Text(formatearTiempo(pos), fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
            Text(e.infoAudio.orEmpty(), Modifier.weight(1f).padding(horizontal = 8.dp), fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            Text(formatearTiempo(e.duracionMs), fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
        }
    }
}
