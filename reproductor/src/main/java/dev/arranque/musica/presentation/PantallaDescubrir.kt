package dev.arranque.musica.presentation

import dev.arranque.musica.domain.albumConocido
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.arranque.musica.domain.Decision
import dev.arranque.musica.domain.Sugerencia
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * «Descubrir»: llenar una lista con tarjetas, una canción cada vez. A la derecha (o ♥) se añade, a la izquierda (o ✕) se
 * descarta para esta lista y arriba se salta (vuelve a salir más tarde). Suena el estribillo de la canción mientras se
 * ve; lo que sonaba antes sigue al salir. Lo que se va añadiendo cambia lo que sale después (ver
 * [dev.arranque.musica.domain.Descubridor]).
 */
@Composable
fun PantallaDescubrir(listaId: Long, nombreLista: String, semillaId: String?, bib: BibliotecaViewModel, rep: ReproductorViewModel, alTerminar: () -> Unit) {
    val estado by bib.descubrir.collectAsState()
    val progreso by rep.preescucha.collectAsState()
    var pausado by remember { mutableStateOf(false) }

    LaunchedEffect(listaId, semillaId) { bib.abrirDescubrir(listaId, semillaId) }
    // Al girar el móvil la pantalla se rehace: la sesión sigue. Al salir de verdad, se calla y sigue lo de antes.
    val actividad = LocalContext.current as? android.app.Activity
    DisposableEffect(Unit) { onDispose { if (actividad?.isChangingConfigurations != true) bib.cerrarDescubrir() } }
    // Con la app en segundo plano no suena; al volver, sigue como estaba.
    val ciclo = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(ciclo) {
        val o = LifecycleEventObserver { _, ev ->
            if (ev == Lifecycle.Event.ON_STOP) bib.pausarDescubrir(true)
            else if (ev == Lifecycle.Event.ON_START) bib.pausarDescubrir(pausado)
        }
        ciclo.addObserver(o)
        onDispose { ciclo.removeObserver(o) }
    }

    val e = estado?.takeIf { it.listaId == listaId }
    val actual = e?.actual
    LaunchedEffect(actual?.cancion?.id) { pausado = false }

    val ambito = rememberCoroutineScope()
    val haptica = LocalHapticFeedback.current
    // El arrastre es de la tarjeta de arriba: al cambiar de canción, la nueva empieza quieta.
    val arrastre = remember(actual?.cancion?.id) { Animatable(Offset.Zero, Offset.VectorConverter) }
    var saliendo by remember(actual?.cancion?.id) { mutableStateOf(false) }
    var anchoPx by remember { mutableFloatStateOf(1f) }
    var altoPx by remember { mutableFloatStateOf(1f) }

    /** La tarjeta sale volando hacia su lado y luego se decide (con los botones igual que al deslizar). */
    fun lanzar(d: Decision) {
        if (saliendo || actual == null) return
        saliendo = true
        haptica.vibrar(
            when (d) {
                Decision.ANADIDA -> HapticFeedbackType.Confirm
                Decision.DESCARTADA -> HapticFeedbackType.Reject
                Decision.SALTADA -> HapticFeedbackType.SegmentTick
            },
        )
        ambito.launch {
            val destino = when (d) {
                Decision.ANADIDA -> Offset(anchoPx * 1.4f, arrastre.value.y + altoPx * 0.05f)
                Decision.DESCARTADA -> Offset(-anchoPx * 1.4f, arrastre.value.y + altoPx * 0.05f)
                Decision.SALTADA -> Offset(arrastre.value.x, -altoPx * 1.2f)
            }
            arrastre.animateTo(destino, tween(ms(220)))
            bib.decidirDescubrir(d)
        }
    }

    Column(Modifier.fillMaxSize().padding(bottom = LocalRellenoInferior.current)) {
        CabeceraDescubrir(nombreLista, e?.anadidas ?: 0)
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp)
                .onSizeChanged { anchoPx = it.width.coerceAtLeast(1).toFloat(); altoPx = it.height.coerceAtLeast(1).toFloat() },
            contentAlignment = Alignment.Center,
        ) {
            when {
                e == null || e.cargando -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Paleta.Primario)
                    Spacer(Modifier.height(12.dp))
                    Text("Buscando canciones para «$nombreLista»…", color = Paleta.TextoSec, fontSize = 14.sp, textAlign = TextAlign.Center)
                }
                actual == null -> SinMasCanciones(e.descartadas, bib::olvidarDescartes, alTerminar)
                else -> {
                    val x = arrastre.value.x
                    val y = arrastre.value.y
                    // La de detrás se acerca a medida que la de arriba se va.
                    val avance = (maxOf(abs(x) / (anchoPx * UMBRAL_X), -y / (altoPx * UMBRAL_Y))).coerceIn(0f, 1f)
                    e.detras?.let { d ->
                        key(d.cancion.id) {
                            TarjetaDescubrir(
                                d, progreso = null, pausado = false,
                                Modifier.fillMaxSize().graphicsLayer {
                                    val esc = 0.92f + 0.08f * avance
                                    scaleX = esc; scaleY = esc
                                    translationY = (1f - avance) * 18.dp.toPx()
                                    alpha = 0.6f + 0.4f * avance
                                },
                            )
                        }
                    }
                    key(actual.cancion.id) {
                        val umbral = remember { Umbral() }
                        Box(
                            Modifier.fillMaxSize()
                                .graphicsLayer {
                                    translationX = arrastre.value.x
                                    translationY = arrastre.value.y
                                    rotationZ = arrastre.value.x / anchoPx * 16f
                                }
                                .pointerInput(actual.cancion.id) {
                                    detectDragGestures(
                                        onDrag = { cambio, delta ->
                                            cambio.consume()
                                            if (saliendo) return@detectDragGestures
                                            val nuevo = arrastre.value + delta
                                            ambito.launch { arrastre.snapTo(nuevo) }
                                            umbral.actualizar(haptica, decisionDe(nuevo, anchoPx, altoPx) != null)
                                        },
                                        onDragEnd = {
                                            umbral.reiniciar()
                                            val d = decisionDe(arrastre.value, anchoPx, altoPx)
                                            if (d != null) lanzar(d)
                                            else ambito.launch { arrastre.animateTo(Offset.Zero, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow)) }
                                        },
                                        onDragCancel = { umbral.reiniciar(); ambito.launch { arrastre.animateTo(Offset.Zero, spring()) } },
                                    )
                                }
                                .pointerInput(actual.cancion.id) {
                                    detectTapGestures { pausado = !pausado; bib.pausarDescubrir(pausado) }
                                },
                        ) {
                            TarjetaDescubrir(actual, progreso, pausado, Modifier.fillMaxSize())
                            Sellos(arrastre.value, anchoPx, altoPx)
                        }
                    }
                }
            }
        }
        BotonesDescubrir(
            activos = actual != null && !saliendo, hayDeshacer = e?.hayDeshacer == true,
            alDescartar = { lanzar(Decision.DESCARTADA) }, alSaltar = { lanzar(Decision.SALTADA) }, alAnadir = { lanzar(Decision.ANADIDA) },
            alDeshacer = { bib.deshacerDescubrir() },
        )
    }
}

/** Lo que hay que arrastrar para que cuente al soltar: un cuarto del ancho a los lados, un quinto del alto hacia arriba. */
private const val UMBRAL_X = 0.25f
private const val UMBRAL_Y = 0.2f

private fun decisionDe(o: Offset, ancho: Float, alto: Float): Decision? = when {
    o.x > ancho * UMBRAL_X -> Decision.ANADIDA
    o.x < -ancho * UMBRAL_X -> Decision.DESCARTADA
    o.y < -alto * UMBRAL_Y -> Decision.SALTADA
    else -> null
}

@Composable
private fun CabeceraDescubrir(nombreLista: String, anadidas: Int) {
    // El contador da un saltito cada vez que se añade una.
    val salto = remember { Animatable(1f) }
    LaunchedEffect(anadidas) { if (anadidas > 0) { salto.snapTo(1.25f); salto.animateTo(1f, spring(dampingRatio = 0.4f)) } }
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Desliza a la derecha para añadir", fontSize = 13.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("a «$nombreLista»", fontSize = 13.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(
            Modifier.graphicsLayer { scaleX = salto.value; scaleY = salto.value }
                .clip(RoundedCornerShape(50)).background(Paleta.ContenedorPrimario).padding(horizontal = 12.dp, vertical = 6.dp)
                .semantics { contentDescription = "$anadidas añadidas" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Iconos.Corazon, null, Modifier.size(16.dp), tint = Paleta.Primario)
            Spacer(Modifier.width(6.dp))
            Text("$anadidas", color = Paleta.Primario, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
    }
}

/**
 * Una tarjeta: la portada difuminada de fondo (como en el reproductor) y la nítida encima, con el título, el artista y
 * por qué sale. `progreso`: por dónde va el trozo que suena (null en la de detrás).
 */
@Composable
private fun TarjetaDescubrir(s: Sugerencia, progreso: Float?, pausado: Boolean, modifier: Modifier) {
    val c = s.cancion
    val nativo = android.os.Build.VERSION.SDK_INT >= 31
    Box(modifier.shadow(if (esPrisma) 0.dp else 14.dp, RoundedCornerShape(28.dp)).clip(RoundedCornerShape(28.dp)).background(Paleta.Elevada)) {
        // Sin el difuminado del sistema (Android 11 o menos), una portada diminuta estirada hace de desenfoque.
        PortadaLlena(c.uri, Modifier.fillMaxSize().then(if (nativo) Modifier.blur(48.dp) else Modifier), lado = if (nativo) 160 else 20, fundidoMs = 250)
        Box(
            if (esPrisma) Modifier.fillMaxSize().background(Paleta.Lienzo.copy(alpha = 0.7f))
            else Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to Paleta.Lienzo.copy(alpha = 0.30f), 0.55f to Paleta.Lienzo.copy(alpha = 0.50f), 1f to Paleta.Lienzo.copy(alpha = 0.92f)),
            ),
        )
        BoxWithConstraints(Modifier.fillMaxSize().padding(20.dp)) {
            val lado: Dp = minOf(maxWidth * 0.86f, maxHeight * 0.56f)
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.weight(0.4f))
                Box {
                    Portada(c.uri, lado, Modifier.shadow(if (esPrisma) 0.dp else 18.dp, RoundedCornerShape(18.dp)), lado = 600, esquina = 18.dp)
                    if (progreso != null && pausado) {
                        Box(Modifier.size(lado).clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
                            Icon(Iconos.Reproducir, "Seguir escuchando", Modifier.size(56.dp), tint = Color.White)
                        }
                    }
                }
                Spacer(Modifier.weight(0.6f))
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Iconos.Descubrir, null, Modifier.size(14.dp), tint = Paleta.Secundario)
                        Spacer(Modifier.width(6.dp))
                        Text(s.motivo.texto, fontSize = 12.sp, color = Paleta.Texto, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(c.titulo, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Paleta.Texto, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 28.sp)
                    Text(c.artista, fontSize = 16.sp, color = Paleta.Texto.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val detalle = listOfNotNull(c.albumConocido, c.anio.takeIf { it > 0 }?.toString(), c.genero.takeIf { it.isNotBlank() }).joinToString(" · ")
                    if (detalle.isNotEmpty()) Text(detalle, fontSize = 13.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (progreso != null) {
                        Spacer(Modifier.height(12.dp))
                        BarraProgreso(
                            progress = { progreso }, modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
                            color = Paleta.Primario, trackColor = Color.White.copy(alpha = 0.18f), drawStopIndicator = {},
                        )
                    }
                }
            }
        }
    }
}

/** «AÑADIR», «DESCARTAR» y «SALTAR» se marcan sobre la tarjeta según hacia dónde se arrastra. */
@Composable
private fun BoxScope.Sellos(o: Offset, ancho: Float, alto: Float) {
    val derecha = (o.x / (ancho * UMBRAL_X)).coerceIn(0f, 1f)
    val izquierda = (-o.x / (ancho * UMBRAL_X)).coerceIn(0f, 1f)
    val arriba = if (abs(o.x) < ancho * UMBRAL_X) (-o.y / (alto * UMBRAL_Y)).coerceIn(0f, 1f) else 0f
    if (derecha > 0f) Sello("AÑADIR", Paleta.Primario, derecha, -14f, Modifier.align(Alignment.TopStart).padding(28.dp))
    if (izquierda > 0f) Sello("DESCARTAR", Paleta.Error, izquierda, 14f, Modifier.align(Alignment.TopEnd).padding(28.dp))
    if (arriba > 0f) Sello("SALTAR", Paleta.Secundario, arriba, 0f, Modifier.align(Alignment.BottomCenter).padding(bottom = 120.dp))
}

@Composable
private fun Sello(texto: String, color: Color, fuerza: Float, giro: Float, modifier: Modifier) {
    Text(
        texto,
        modifier.graphicsLayer { alpha = fuerza; rotationZ = giro; val e = 0.9f + 0.1f * fuerza; scaleX = e; scaleY = e }
            .border(3.dp, color, RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 4.dp),
        color = color, fontSize = 26.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp,
    )
}

@Composable
private fun BotonesDescubrir(
    activos: Boolean, hayDeshacer: Boolean, alDescartar: () -> Unit, alSaltar: () -> Unit, alAnadir: () -> Unit, alDeshacer: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
    ) {
        BotonRedondo(Iconos.Deshacer, "Deshacer", 48.dp, Paleta.TextoSec, hayDeshacer, alDeshacer)
        BotonRedondo(Iconos.Cerrar, "Descartar", 64.dp, Paleta.Error, activos, alDescartar)
        BotonRedondo(Iconos.Arriba, "Saltar", 48.dp, Paleta.Secundario, activos, alSaltar)
        BotonRedondo(Iconos.Corazon, "Añadir a la lista", 64.dp, Paleta.Primario, activos, alAnadir)
    }
}

@Composable
private fun BotonRedondo(icono: ImageVector, descripcion: String, tamano: Dp, color: Color, activo: Boolean, alPulsar: () -> Unit) {
    val opacidad by animateFloatAsState(if (activo) 1f else 0.35f, label = "boton")
    Surface(
        onClick = alPulsar, enabled = activo, shape = CircleShape, color = Paleta.Superficie,
        border = androidx.compose.foundation.BorderStroke(1.5.dp, color.copy(alpha = 0.5f * opacidad)),
        modifier = Modifier.size(tamano).graphicsLayer { alpha = opacidad },
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icono, descripcion, Modifier.size(tamano * 0.45f), tint = color) }
    }
}

@Composable
private fun SinMasCanciones(descartadas: Int, alOlvidar: () -> Unit, alTerminar: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Iconos.Check, null, Modifier.size(48.dp), tint = Paleta.Primario)
        Spacer(Modifier.height(12.dp))
        Text("No quedan canciones", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Spacer(Modifier.height(6.dp))
        Text(
            "Ya has visto todas las de tu biblioteca que no están en la lista.", color = Paleta.TextoSec, fontSize = 14.sp, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        if (descartadas > 0) BotonContorno(onClick = alOlvidar) { Text("Volver a ver las descartadas ($descartadas)") }
        Spacer(Modifier.height(8.dp))
        Button(onClick = alTerminar, colors = ButtonDefaults.buttonColors(containerColor = Paleta.Primario, contentColor = Paleta.SobrePrimario)) {
            Text("Terminar", fontWeight = FontWeight.Bold)
        }
    }
}
