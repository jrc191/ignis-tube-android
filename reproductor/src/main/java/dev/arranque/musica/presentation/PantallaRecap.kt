package dev.arranque.musica.presentation

import android.content.Context
import android.graphics.Bitmap
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.arranque.musica.domain.Artistas
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.Rango
import dev.arranque.musica.domain.Recap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import kotlin.math.hypot

/** Las tarjetas posibles de «Tu año en música» y cuánto duran (0 = no avanza sola). Solo se muestran las que tienen datos. */
internal enum class Tarjeta(val segundos: Int) {
    PORTADA(6), MINUTOS(8), QUIZ(0), CANCIONES(9), ARTISTAS(9), CARRERA(14), GENEROS(8), EPOCA(8),
    MOMENTOS(9), DIAS(8), DESCUBRIMIENTOS(8), CALIDAD(8), PERSONALIDAD(9), FINAL(0),
}

private fun tarjetasDe(r: Recap): List<Tarjeta> = buildList {
    add(Tarjeta.PORTADA); add(Tarjeta.MINUTOS)
    if (r.topCanciones.size >= 2) add(Tarjeta.QUIZ)
    if (r.topCanciones.isNotEmpty()) add(Tarjeta.CANCIONES)
    if (r.topArtistas.isNotEmpty()) add(Tarjeta.ARTISTAS)
    if (r.carrera.size >= 2 && r.topArtistas.size >= 2) add(Tarjeta.CARRERA)
    if (r.topGeneros.isNotEmpty()) add(Tarjeta.GENEROS)
    if (r.anioMusical > 0) add(Tarjeta.EPOCA)
    add(Tarjeta.MOMENTOS); add(Tarjeta.DIAS)
    if (r.descubrimientos.isNotEmpty()) add(Tarjeta.DESCUBRIMIENTOS)
    if (r.msSinPerdida > 0) add(Tarjeta.CALIDAD)
    add(Tarjeta.PERSONALIDAD); add(Tarjeta.FINAL)
}

// ---------- Elemento compartido (portada del quiz → top de canciones) ----------

@OptIn(ExperimentalSharedTransitionApi::class)
internal val LocalTransicionCompartida = compositionLocalOf<SharedTransitionScope?> { null }
internal val LocalVisibilidadAnimada = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** La misma pieza en dos tarjetas seguidas viaja de una posición a la otra. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.compartido(clave: String): Modifier {
    val s = LocalTransicionCompartida.current ?: return this
    val v = LocalVisibilidadAnimada.current ?: return this
    return with(s) { this@compartido.sharedElement(rememberSharedContentState(clave), v) }
}

/** Lo que una tarjeta puede pedir a las historias. */
internal class AccionesRecap(
    val siguiente: () -> Unit,
    val compartir: () -> Unit,
    val verDeNuevo: () -> Unit,
    val crearLista: () -> Unit,
    val elegirPaleta: (Int, Offset) -> Unit,
)

/** «Tu año en música» a pantalla completa, en formato historias. `r == null` mientras se calcula. */
@Composable
fun DialogoRecap(r: Recap?, rango: Rango, alCerrar: () -> Unit, alCrearLista: (String, List<Cancion>) -> Unit) {
    Dialog(onDismissRequest = alCerrar, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // Entrada: la escena crece un poco y se aclara sobre el mismo morado del banner, sin pasar por negro.
        val entrada = remember { Animatable(0f) }
        LaunchedEffect(Unit) { entrada.animateTo(1f, tween(ms(320), easing = EaseOutCubic)) }
        Box(
            Modifier.fillMaxSize().background(PaletasRecap[0].arriba)
                .graphicsLayer { alpha = entrada.value; val e = 0.94f + 0.06f * entrada.value; scaleX = e; scaleY = e },
        ) {
            when {
                r == null -> Preparando(rango)
                r.vacio -> Box(Modifier.fillMaxSize()) {
                    FondoRecap(PaletasRecap[0])
                    Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(r.rango.titulo, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(12.dp))
                        Text("Aún no hay escuchas en este tramo. Se irá llenando según escuches música.", color = TextoSecRecap, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(24.dp))
                        Button(onClick = alCerrar) { Text("Cerrar") }
                    }
                }
                else -> HistoriasRecap(r, alCerrar) { alCrearLista("Top ${LocalDate.ofEpochDay(r.rango.hasta).year}", r.topCanciones.map { it.cancion }) }
            }
        }
    }
}

/** Mientras se calcula: el fondo morado ya vivo y un texto que respira. */
@Composable
private fun Preparando(rango: Rango) {
    val t = rememberInfiniteTransition(label = "preparando")
    val pulso by t.bucle(0.55f, 1f, 900, "pulso", modo = RepeatMode.Reverse, reposo = 1f)
    val puntos by t.bucle(0f, 3.99f, 1200, "puntos", LinearEasing, reposo = 3f)
    Box(Modifier.fillMaxSize()) {
        FondoRecap(PaletasRecap[0])
        val anio = LocalDate.ofEpochDay(rango.hasta).year
        Text(
            "Preparando tu $anio" + ".".repeat(puntos.toInt()),
            Modifier.align(Alignment.Center).graphicsLayer { alpha = pulso }.semantics { contentDescription = "Preparando tu resumen" },
            color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope,
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun HistoriasRecap(r: Recap, alCerrar: () -> Unit, alCrearLista: () -> Unit) {
    val ctx = LocalContext.current
    val densidad = LocalDensity.current
    val tarjetas = remember(r) { tarjetasDe(r) }
    var indice by rememberSaveable { mutableIntStateOf(0) }
    indice = indice.coerceIn(0, tarjetas.lastIndex)
    var pausado by remember { mutableStateOf(false) }
    var respuestaQuiz by rememberSaveable { mutableIntStateOf(-1) }
    // Con TalkBack no hay avance automático: se pasa de tarjeta con los botones o las acciones de accesibilidad.
    val lector = remember { (ctx.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager)?.isTouchExplorationEnabled == true }
    val progreso = remember { Animatable(0f) }
    val ultimoIndice = remember { intArrayOf(-1) }
    val actual = tarjetas[indice]
    val parado = pausado || lector || actual.segundos == 0 || (actual == Tarjeta.QUIZ && respuestaQuiz < 0)
    var reinicio by remember { mutableIntStateOf(0) }

    fun siguiente() { if (indice < tarjetas.lastIndex) indice++ }
    fun anterior() { if (indice > 0) indice-- }

    LaunchedEffect(indice, parado, reinicio) {
        if (ultimoIndice[0] != indice) { ultimoIndice[0] = indice; progreso.snapTo(0f) }
        if (parado) return@LaunchedEffect
        val total = actual.segundos * 1000
        progreso.animateTo(1f, tween(((1f - progreso.value) * total).toInt().coerceAtLeast(1), easing = LinearEasing))
        siguiente()
    }

    // Fragmentos de audio: arrancan silenciados si ya está sonando la música del reproductor principal.
    val preview = remember {
        val sonandoYa = try { ContenedorMusica.obtener(ctx).reproductor.estado.value.reproduciendo } catch (_: Exception) { false }
        PreviewRecap(ctx, activoAlEmpezar = !sonandoYa)
    }
    var enPrimerPlano by remember { mutableStateOf(true) }
    val ciclo = LocalLifecycleOwner.current
    DisposableEffect(ciclo) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_STOP) enPrimerPlano = false
            if (e == Lifecycle.Event.ON_START) enPrimerPlano = true
        }
        ciclo.lifecycle.addObserver(obs)
        onDispose { ciclo.lifecycle.removeObserver(obs); preview.cerrar() }
    }
    val uriPreview: String? = when {
        !enPrimerPlano -> null
        actual == Tarjeta.QUIZ && respuestaQuiz >= 0 -> r.topCanciones.firstOrNull()?.cancion?.uri
        actual == Tarjeta.CANCIONES -> r.topCanciones.firstOrNull()?.cancion?.uri
        actual == Tarjeta.ARTISTAS -> r.topArtistas.firstOrNull()?.first?.let { a ->
            val k = Artistas.clave(a)
            r.topCanciones.firstOrNull { p -> p.cancion.artistas.any { Artistas.clave(it) == k } }?.cancion?.uri
        }
        else -> null
    }
    LaunchedEffect(uriPreview) { preview.pedir(uriPreview) }
    LaunchedEffect(pausado) { preview.pausar(pausado) }

    // Compartir: se captura el fondo y la tarjeta (sin controles). En la final se esconden también sus botones.
    val capa = rememberGraphicsLayer()
    val ambito = rememberCoroutineScope()
    var compartiendo by remember { mutableStateOf(false) }
    fun compartir() {
        if (compartiendo) return
        compartiendo = true
        ambito.launch {
            try {
                withFrameNanos { }; withFrameNanos { }
                val bmp = capa.toImageBitmap().asAndroidBitmap()
                val f = withContext(Dispatchers.IO) {
                    val dir = File(ctx.applicationContext.cacheDir, "compartir").apply { mkdirs() }
                    File(dir, "recap.png").also { out -> out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
                }
                compartirImagen(ctx, f)
            } catch (_: Exception) {
            } finally { compartiendo = false }
        }
    }

    // Paleta de la tarjeta final, con revelado circular desde el punto de color pulsado.
    var paletaFinal by rememberSaveable { mutableIntStateOf(0) }
    var paletaPrevia by remember { mutableIntStateOf(paletaFinal) }
    val revelado = remember { Animatable(1f) }
    var centroRevelado by remember { mutableStateOf(Offset.Zero) }
    val acciones = remember(r) {
        AccionesRecap(
            siguiente = ::siguiente, compartir = ::compartir,
            verDeNuevo = { respuestaQuiz = -1; indice = 0; reinicio++ },
            crearLista = alCrearLista,
            elegirPaleta = { i, centro ->
                if (i != paletaFinal) {
                    paletaPrevia = paletaFinal; paletaFinal = i; centroRevelado = centro
                    ambito.launch { revelado.snapTo(0f); revelado.animateTo(1f, tween(ms(650), easing = EaseOutCubic)); paletaPrevia = paletaFinal }
                }
            },
        )
    }

    // Al mantener pulsado: la escena se encoge un pelo y los controles desaparecen (se «sujeta» la historia).
    val escala by animateFloatAsState(if (pausado) 0.985f else 1f, tween(ms(160)), label = "escala-pausa")
    val alfaControles by animateFloatAsState(if (pausado) 0f else 1f, tween(ms(120)), label = "controles-pausa")
    val desplazamientoSalida = with(densidad) { 20.dp.roundToPx() }

    CompositionLocalProvider(LocalPausaRecap provides { p: Boolean -> pausado = p }) {
        Box(
            Modifier.fillMaxSize()
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction("Tarjeta siguiente") { siguiente(); true },
                        CustomAccessibilityAction("Tarjeta anterior") { anterior(); true },
                    )
                }
                .pointerInput(tarjetas) {
                    detectTapGestures(
                        onPress = { pausado = true; tryAwaitRelease(); pausado = false },
                        onTap = { p -> if (p.x < size.width / 3f) anterior() else siguiente() },
                    )
                },
        ) {
            // Lo que se comparte como imagen: el fondo y la tarjeta, sin los controles.
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { scaleX = escala; scaleY = escala }
                    .drawWithContent { capa.record { this@drawWithContent.drawContent() }; drawLayer(capa) },
            ) {
                if (actual == Tarjeta.FINAL) {
                    FondoRecap(PaletasFinal[paletaPrevia].second)
                    val aparicion = remember { Animatable(0f) }
                    LaunchedEffect(Unit) { aparicion.animateTo(1f, tween(ms(420))) }
                    FondoRecap(
                        PaletasFinal[paletaFinal].second, animarColores = false,
                        modifier = Modifier.graphicsLayer { alpha = aparicion.value }.drawWithContent {
                            if (revelado.value >= 1f) { drawContent(); return@drawWithContent }
                            val radio = hypot(size.width, size.height) * revelado.value
                            clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(centroRevelado, radio)) }) { this@drawWithContent.drawContent() }
                        },
                    )
                } else {
                    FondoRecap(PaletasRecap[indice % PaletasRecap.size])
                }
                SharedTransitionLayout {
                    AnimatedContent(
                        targetState = indice to reinicio, label = "tarjeta-recap",
                        // En dos tiempos: lo que sale se va en 100 ms subiendo un poco; lo nuevo entra desde el ms 110.
                        transitionSpec = {
                            fadeIn(tween(ms(220), delayMillis = ms(RETRASO_ENTRADA))) togetherWith
                                (fadeOut(tween(ms(100))) + slideOutVertically(tween(ms(100))) { -desplazamientoSalida })
                        },
                    ) { (i, _) ->
                        CompositionLocalProvider(LocalTransicionCompartida provides this@SharedTransitionLayout, LocalVisibilidadAnimada provides this@AnimatedContent) {
                            Box(Modifier.fillMaxSize().systemBarsPadding().padding(start = 24.dp, end = 24.dp, top = 68.dp, bottom = 44.dp)) {
                                ContenidoTarjeta(tarjetas[i], r, respuestaQuiz, { respuestaQuiz = it }, acciones, preview, compartiendo, paletaFinal)
                            }
                        }
                    }
                }
                Text(
                    "Ignis Música · ${r.rango.titulo}",
                    Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 14.dp).graphicsLayer { alpha = alfaControles },
                    color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp,
                )
            }

            // Controles: progreso por tarjeta, sonido, compartir y cerrar.
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp).graphicsLayer { alpha = alfaControles }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    tarjetas.indices.forEach { k ->
                        val lleno = when { k < indice -> 1f; k > indice -> 0f; actual.segundos == 0 -> 1f; else -> progreso.value }
                        Box(Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.3f))) {
                            Box(Modifier.fillMaxWidth(lleno).fillMaxHeight().background(Color.White))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${indice + 1} de ${tarjetas.size}", Modifier.weight(1f).padding(start = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        color = TextoSecRecap, fontSize = 13.sp, style = Tnum,
                    )
                    IconButton(onClick = preview::alternar) {
                        Icon(if (preview.activo) Iconos.SonidoOn else Iconos.SonidoOff, if (preview.activo) "Silenciar fragmentos" else "Activar sonido de fragmentos", tint = Color.White)
                    }
                    IconButton(onClick = ::compartir, enabled = !compartiendo) { Icon(Iconos.Compartir, "Compartir esta tarjeta como imagen", tint = Color.White) }
                    IconButton(onClick = alCerrar) { Icon(Iconos.Cerrar, "Cerrar resumen", tint = Color.White) }
                }
            }
            if (lector) {
                Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = ::anterior, enabled = indice > 0) { Text("Anterior", color = Color.White) }
                    TextButton(onClick = ::siguiente, enabled = indice < tarjetas.lastIndex) { Text("Siguiente", color = Color.White) }
                }
            }
        }
    }
}

@Composable
private fun ContenidoTarjeta(
    t: Tarjeta, r: Recap, respuesta: Int, alResponder: (Int) -> Unit, acciones: AccionesRecap, preview: PreviewRecap,
    compartiendo: Boolean, paletaFinal: Int,
) {
    when (t) {
        Tarjeta.PORTADA -> TarjetaPortada(r)
        Tarjeta.MINUTOS -> TarjetaMinutos(r)
        Tarjeta.QUIZ -> TarjetaQuiz(r, respuesta, alResponder, acciones.siguiente)
        Tarjeta.CANCIONES -> TarjetaCanciones(r, preview.sonando)
        Tarjeta.ARTISTAS -> TarjetaArtistas(r)
        Tarjeta.CARRERA -> TarjetaCarrera(r)
        Tarjeta.GENEROS -> TarjetaGeneros(r)
        Tarjeta.EPOCA -> TarjetaEpoca(r)
        Tarjeta.MOMENTOS -> TarjetaMomentos(r)
        Tarjeta.DIAS -> TarjetaDias(r)
        Tarjeta.DESCUBRIMIENTOS -> TarjetaDescubrimientos(r)
        Tarjeta.CALIDAD -> TarjetaCalidad(r)
        Tarjeta.PERSONALIDAD -> TarjetaPersonalidad(r)
        Tarjeta.FINAL -> TarjetaFinal(r, acciones, compartiendo, paletaFinal)
    }
}
