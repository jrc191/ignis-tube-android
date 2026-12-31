package dev.arranque.musica.tele

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import dev.arranque.musica.presentation.Text
import dev.arranque.musica.presentation.esCristal
import dev.arranque.musica.presentation.mezclar
import dev.arranque.musica.inicio.formaTarjeta
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.ListaReproduccion
import dev.arranque.musica.domain.SeccionInicio
import dev.arranque.musica.inicio.AccionesInicio
import dev.arranque.musica.inicio.Imagen
import dev.arranque.musica.inicio.InicioPropio
import dev.arranque.musica.inicio.Tarjeta
import dev.arranque.musica.inicio.filasInicio
import dev.arranque.musica.inicio.rememberInicioDeYouTube
import dev.arranque.musica.presentation.Ajustes
import dev.arranque.musica.domain.Mix
import dev.arranque.musica.domain.ResumenEscucha
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Manrope
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.Portada
import dev.arranque.musica.presentation.ReproductorViewModel
import dev.arranque.musica.presentation.esEscena
import dev.arranque.musica.tube.IconosTube
import dev.arranque.musica.tube.ImagenEnLinea
import kotlinx.coroutines.delay

/** Dónde estaba el foco en Inicio («fila|tarjeta»): al volver de una lista o del reproductor, se vuelve ahí. */
private var ultimaTarjeta: String? = null

private class Fila(val titulo: String, val tarjetas: List<Tarjeta>)

/**
 * Inicio de Ignis Tube TV, al estilo de las apps de música de la tele: arriba, a lo grande, lo que tiene el foco (su
 * imagen de fondo fundida con el fondo, su fila, su título y de qué va); debajo, filas de tarjetas que se recorren con el
 * mando. Lo mismo que el Inicio del móvil: lo último que sonó, listas, mixes, novedades, radios, listas de YouTube Music y álbumes.
 */
@Composable
fun InicioTele(
    todas: List<Cancion>,
    mixes: List<Mix>,
    listas: List<ListaReproduccion>,
    resumen: ResumenEscucha,
    rep: ReproductorViewModel,
    acciones: AccionesInicio,
    alConectar: () -> Unit,
    alExplorar: () -> Unit,
    alHistorial: () -> Unit,
    alEstadisticas: () -> Unit,
    alEcualizador: () -> Unit,
) {
    val emparejado by Tele.emparejado.collectAsState()
    val estadoMovil by Tele.estado.collectAsState()
    val alAlcance = Tele.movilAlAlcance(estadoMovil)
    val yt = rememberInicioDeYouTube(remember(resumen) { resumen.topArtistas.map { it.first } })
    val ocultas = Ajustes.inicioOcultas

    val filas = remember(todas, mixes, listas, resumen, yt, emparejado, alAlcance, ocultas) {
        val filaListas = listas.filter { it.canciones > 0 }.takeIf { it.isNotEmpty() && SeccionInicio.ACCESOS !in ocultas }?.let { ls ->
            listOf(Fila("Tus listas", ls.map { l -> Tarjeta("mia-${l.id}", l.nombre, "${l.canciones} canciones", Imagen.DeCancion(l.portadaUri), "Tus listas", icono = Iconos.ColaMusica) { acciones.abrirLista(l) } }))
        }.orEmpty()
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
            for (f in filasInicio(InicioPropio(todas, mixes, listas, resumen, recientes), yt, acciones, rep, { it !in ocultas })) {
                add(Fila(if (f.seccion == SeccionInicio.ALBUMES && emparejado != null) "Álbumes de tu móvil" else f.titulo, f.tarjetas))
                // Los accesos rápidos del móvil son aquí las listas propias, detrás de lo reciente.
                if (f.seccion == SeccionInicio.RECIENTES) addAll(filaListas)
            }
            if (none { it in filaListas }) addAll(filaListas)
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
    // Volviendo de otra pantalla, a la tarjeta en la que se estaba.
    val estadoFilas = rememberLazyListState()
    val volverA = remember(filas.isNotEmpty()) {
        ultimaTarjeta?.takeIf { u -> filas.any { f -> f.tarjetas.any { "${f.titulo}|${it.clave}" == u } } } ?: filas.firstOrNull()?.let { "${it.titulo}|${it.tarjetas.firstOrNull()?.clave}" }
    }
    LaunchedEffect(filas.isNotEmpty()) {
        if (filas.isEmpty()) return@LaunchedEffect
        val fila = filas.indexOfFirst { volverA?.startsWith("${it.titulo}|") == true }
        if (fila > 0) { estadoFilas.scrollToItem(fila); withFrameNanos { } }
        runCatching { primera.requestFocus() }
    }

    Box(Modifier.fillMaxSize().background(Paleta.Lienzo)) {
        val material = !esEscena && !esCristal
        // Material lo lleva en su propia tarjeta; en los otros dos, la imagen va detrás de todo.
        if (!material) FondoDestacado(fondo, Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize()) {
            if (material) Box(Modifier.padding(start = 28.dp, end = 32.dp, top = 76.dp, bottom = 18.dp).fillMaxWidth().height(150.dp).clip(RoundedCornerShape(32.dp)).background(Paleta.ContenedorPrimario)) {
                Crossfade(fondo, Modifier.align(Alignment.CenterEnd), label = "fondo-inicio-tele") { img -> Box(Modifier.size(300.dp, 150.dp).clipToBounds()) { ImagenFondo(img, 300.dp) } }
                Box(Modifier.align(Alignment.CenterEnd).size(301.dp, 150.dp).background(Brush.horizontalGradient(listOf(Paleta.ContenedorPrimario, Color.Transparent))))
                destacada?.let { Destacado(it, Modifier.align(Alignment.CenterStart).padding(start = 28.dp, end = 220.dp), 34) }
            }
            else Box(Modifier.fillMaxWidth().height(if (esEscena) 250.dp else 236.dp).padding(start = 32.dp, end = 32.dp, bottom = 20.dp), contentAlignment = Alignment.BottomStart) {
                destacada?.let { Destacado(it, Modifier, if (esEscena) 54 else 44) }
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f), state = estadoFilas, contentPadding = PaddingValues(bottom = 40.dp)) {
                filas.forEachIndexed { n, f ->
                    item(key = "fila-${f.titulo}") {
                        Column {
                            Text(
                                f.titulo, Modifier.padding(start = if (esCristal) 28.dp else 33.dp, top = if (n == 0) 0.dp else 18.dp, bottom = 10.dp),
                                fontSize = if (esEscena) 22.sp else 20.sp, fontWeight = if (esEscena) FontWeight.ExtraBold else FontWeight.Bold, fontFamily = Manrope,
                            )
                            val desde = f.tarjetas.indexOfFirst { "${f.titulo}|${it.clave}" == volverA }.coerceAtLeast(0)
                            LazyRow(state = rememberLazyListState(desde), contentPadding = PaddingValues(horizontal = 28.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                items(f.tarjetas, key = { it.clave }, contentType = { "tarjeta" }) { t ->
                                    val req = if ("${f.titulo}|${t.clave}" == volverA) Modifier.focusRequester(primera) else Modifier
                                    TarjetaTele(t, req) { enfocada = t; ultimaTarjeta = "${f.titulo}|${t.clave}" }
                                }
                            }
                        }
                    }
                }
            }
        }
        // Arriba a la derecha, los atajos del Inicio del móvil: se llega subiendo desde la primera fila.
        Row(Modifier.align(Alignment.TopEnd).padding(top = 22.dp, end = 32.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val reposo = if (material) Paleta.Tonal else Paleta.Lienzo.copy(alpha = 0.55f)
            if (todas.isNotEmpty()) PildoraTele("Aleatorio", icono = Iconos.Aleatorio, reposo = reposo) { rep.reproducir(mezclar(todas), 0) }
            PildoraTele("Historial", icono = Iconos.Historial, reposo = reposo, alPulsar = alHistorial)
            PildoraTele("Estadísticas", icono = Iconos.Estadisticas, reposo = reposo, alPulsar = alEstadisticas)
            PildoraTele("Ecualizador", icono = Iconos.Ecualizador, reposo = reposo, alPulsar = alEcualizador)
        }
    }
}

/** Lo enfocado, a lo grande: su fila, su título y de qué va. */
@Composable
private fun Destacado(d: Tarjeta, modifier: Modifier, tamano: Int) = Column(modifier) {
    Text(d.etiqueta, fontSize = if (esEscena) 17.sp else 15.sp, color = if (esEscena) Paleta.Texto else if (esCristal) Paleta.TextoSec else Paleta.Secundario, fontWeight = if (esEscena) FontWeight.Bold else FontWeight.SemiBold)
    Spacer(Modifier.height(4.dp))
    Text(
        d.titulo, fontSize = tamano.sp, lineHeight = (tamano * 1.08f).sp, fontWeight = if (esEscena) FontWeight.ExtraBold else FontWeight.Bold, fontFamily = Manrope,
        maxLines = 1, overflow = TextOverflow.Ellipsis, letterSpacing = (-1).sp,
    )
    Spacer(Modifier.height(4.dp))
    Text(d.subtitulo, fontSize = 17.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** La imagen de lo enfocado: en Escena, a la derecha; en Cristal, a todo el ancho. Fundida con el fondo hacia el texto y las filas. */
@Composable
private fun FondoDestacado(img: Imagen?, modifier: Modifier) = BoxWithConstraints(modifier) {
    val alto = maxHeight * if (esCristal) 0.82f else 0.9f
    val ancho = if (esCristal) maxWidth else alto * 1.4f
    Box(Modifier.align(Alignment.TopEnd).size(ancho, alto)) {
        Crossfade(img, label = "fondo-inicio-tele") { Box(Modifier.size(ancho, alto).clipToBounds()) { ImagenFondo(it, ancho) } }
        Box(
            Modifier.fillMaxSize().background(
                if (esCristal) Brush.horizontalGradient(0f to Paleta.Lienzo, 0.65f to Paleta.Lienzo.copy(alpha = 0.15f))
                else Brush.horizontalGradient(0f to Paleta.Lienzo, 0.55f to Paleta.Lienzo.copy(alpha = 0.25f), 1f to Color.Transparent),
            ),
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Paleta.Lienzo.copy(alpha = 0.35f), 0.25f to Color.Transparent, 0.62f to Paleta.Lienzo.copy(alpha = 0.75f), 0.9f to Paleta.Lienzo)))
    }
}

/**
 * Una tarjeta de la tele. El foco, el de su estilo: en Escena y Material, un aro separado (blanco o del acento) con su misma
 * forma; en Cristal, la tarjeta se levanta sin aro, como en Apple TV. Mantener pulsado abre el menú, si lo tiene.
 */
@Composable
internal fun TarjetaTele(t: Tarjeta, extra: Modifier, alEnfocar: () -> Unit) {
    var foco by remember { mutableStateOf(false) }
    val cristal = esCristal
    val escala by animateFloatAsState(if (foco) (if (cristal) 1.13f else 1.06f) else 1f, spring(dampingRatio = 0.72f, stiffness = 600f), label = "escala-tarjeta-tele")
    val forma = formaTarjeta(t.redonda)
    Column(Modifier.width(150.dp).padding(top = if (cristal) 12.dp else 6.dp), horizontalAlignment = if (t.redonda && !cristal) Alignment.CenterHorizontally else Alignment.Start) {
        Box(
            Modifier.graphicsLayer {
                scaleX = escala; scaleY = escala
                if (cristal && foco) { shadowElevation = 24.dp.toPx(); shape = forma }
            }.then(extra)
                .onFocusChanged { foco = it.isFocused; if (it.isFocused) alEnfocar() }
                .then(if (foco && !cristal) Modifier.border(3.dp, if (esEscena) Color.White else Paleta.Primario, forma).padding(6.dp) else Modifier.padding(if (cristal) 0.dp else 5.dp))
                // Cristal: solo un filo de luz; sobre negro, una portada oscura levantada no se distinguía desde el sofá.
                .then(if (foco && cristal) Modifier.drawWithContent { drawContent(); drawOutline(forma.createOutline(size, layoutDirection, this), Color.White.copy(alpha = 0.75f), style = Stroke(2.dp.toPx())) } else Modifier)
                .clip(forma).combinedClickable(interactionSource = null, indication = null, onLongClick = t.alMantener, onClick = t.alPulsar),
        ) {
            ImagenTarjeta(t, if (cristal) 150.dp else 140.dp)
            t.icono?.let { ic ->
                Box(Modifier.align(if (t.redonda) Alignment.BottomCenter else Alignment.BottomStart).padding(8.dp).clip(CircleShape).background(Paleta.Lienzo.copy(alpha = 0.75f)).padding(5.dp)) {
                    Icon(ic, null, Modifier.size(16.dp), tint = Paleta.Primario)
                }
            }
        }
        Spacer(Modifier.height(if (cristal) 14.dp else 8.dp))
        val margen = if (cristal || t.redonda) Modifier else Modifier.padding(start = 5.dp) // a plomo con la imagen
        Text(t.titulo, margen, fontSize = 14.sp, fontWeight = if (foco) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (foco) Paleta.Texto else Paleta.Texto.copy(alpha = 0.8f))
        Text(t.subtitulo, margen, fontSize = 12.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ImagenTarjeta(t: Tarjeta, lado: Dp) {
    when (val i = t.imagen) {
        is Imagen.DeCancion -> Portada(i.uri, lado, lado = 300, esquina = 0.dp)
        is Imagen.DeUrl -> if (i.url != null) ImagenEnLinea(i.url, lado, RectangleShape, null)
        else Box(Modifier.size(lado).background(Brush.linearGradient(listOf(Paleta.Primario.copy(alpha = 0.55f), Paleta.Elevada))), contentAlignment = Alignment.Center) {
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
