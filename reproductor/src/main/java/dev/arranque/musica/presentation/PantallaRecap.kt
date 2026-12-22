package dev.arranque.musica.presentation

import android.content.Context
import android.graphics.Bitmap
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.arranque.musica.R
import dev.arranque.musica.domain.Artistas
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.Rango
import dev.arranque.musica.domain.Recap
import dev.arranque.musica.domain.nombreMes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import kotlin.math.hypot

/** Las láminas posibles del resumen, sus colores y cuánto duran (0 = no avanza sola). Solo salen las que tienen datos. */
internal enum class Tarjeta(val segundos: Int, val esquema: Esquema) {
    PORTADA(6, Esquemas.portada), MINUTOS(8, Esquemas.minutos), QUIZ(0, Esquemas.quiz), CANCIONES(9, Esquemas.canciones),
    ARTISTAS(9, Esquemas.artistas), DISCO(8, Esquemas.album), CARRERA(14, Esquemas.carrera), GENEROS(8, Esquemas.generos),
    EPOCA(8, Esquemas.epoca), MOMENTOS(9, Esquemas.momentos), DIAS(8, Esquemas.dias), DESCUBRIMIENTOS(8, Esquemas.descubrimientos),
    CALIDAD(8, Esquemas.calidad), PERSONALIDAD(9, Esquemas.personalidad), FINAL(0, Esquemas.portada),
}

private fun tarjetasDe(r: Recap): List<Tarjeta> = buildList {
    add(Tarjeta.PORTADA); add(Tarjeta.MINUTOS)
    // La pregunta solo tiene gracia con cuatro opciones y una ganadora clara.
    if (r.topCanciones.size >= 4 && r.topCanciones[0].veces > r.topCanciones[1].veces) add(Tarjeta.QUIZ)
    if (r.topCanciones.isNotEmpty()) add(Tarjeta.CANCIONES)
    if (r.topArtistas.isNotEmpty()) add(Tarjeta.ARTISTAS)
    if (r.topAlbumes.isNotEmpty()) add(Tarjeta.DISCO)
    // Con uno o dos meses de música no hay carrera que ver.
    if (r.topArtistas.size >= 3 && r.porMes.count { it.second > 0 } >= 3) add(Tarjeta.CARRERA)
    if (r.topGeneros.size >= 2) add(Tarjeta.GENEROS)
    if (r.anioMusical > 0) add(Tarjeta.EPOCA)
    add(Tarjeta.MOMENTOS); add(Tarjeta.DIAS)
    if (r.descubrimientos.isNotEmpty()) add(Tarjeta.DESCUBRIMIENTOS)
    if (porcentaje(r.msSinPerdida, r.totalMs) >= 5) add(Tarjeta.CALIDAD)
    add(Tarjeta.PERSONALIDAD); add(Tarjeta.FINAL)
}

/** Lo que una tarjeta puede pedir a las historias. */
internal class AccionesRecap(
    val siguiente: () -> Unit,
    val compartir: () -> Unit,
    val verDeNuevo: () -> Unit,
    val crearLista: () -> Unit,
    val elegirColor: (Int, Offset) -> Unit,
)

/** El alto para el que están pensadas las láminas: en una pantalla más baja (o en horizontal) se encogen enteras. */
private const val ALTO_LAMINA = 720f

/**
 * Las láminas con sus medidas: si no hay alto suficiente, todo mengua a la vez; en una pantalla ancha, van en una columna. Con
 * la letra del sistema muy grande se aumenta solo un poco: las cifras ya llenan la pantalla.
 */
@Composable
private fun AMedida(fondo: Color, contenido: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(fondo), contentAlignment = Alignment.Center) {
        val d = LocalDensity.current
        val f = (maxHeight.value / ALTO_LAMINA).coerceAtMost(1f)
        val ancho = minOf(maxWidth, maxHeight * 0.5f)
        CompositionLocalProvider(LocalDensity provides Density(d.density * f, d.fontScale.coerceIn(0.85f, 1.1f))) {
            Box(Modifier.width(ancho / f).fillMaxHeight()) { contenido() }
        }
    }
}

/** Los iconos del sistema, oscuros sobre las láminas claras. */
@Composable
private fun IconosDelSistema(oscuros: Boolean) {
    val ventana = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    SideEffect {
        WindowCompat.getInsetsController(ventana, ventana.decorView).apply { isAppearanceLightStatusBars = oscuros; isAppearanceLightNavigationBars = oscuros }
    }
}

/** «Tu año en música» (o un mes) a pantalla completa, en formato historias. `r == null` mientras se calcula. */
@Composable
fun DialogoRecap(r: Recap?, rango: Rango, alCerrar: () -> Unit, alCrearLista: (String, List<Cancion>) -> Unit) {
    Dialog(onDismissRequest = alCerrar, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // Entrada: la escena crece un poco y se aclara sobre el mismo morado del banner, sin pasar por negro.
        val entrada = remember { Animatable(0f) }
        LaunchedEffect(Unit) { entrada.animateTo(1f, tween(ms(320), easing = EaseOutCubic)) }
        Box(
            Modifier.fillMaxSize().background(Esquemas.portada.fondo)
                .graphicsLayer { alpha = entrada.value; val e = 0.94f + 0.06f * entrada.value; scaleX = e; scaleY = e },
        ) {
            when {
                r == null -> Preparando(rango)
                r.vacio -> AMedida(Esquemas.portada.fondo) {
                    Surcos(Offset(0.5f, 0.86f), 0.8f)
                    Lamina {
                        Gigante(r.rango.titulo, maximo = 60.sp)
                        Spacer(Modifier.height(12.dp))
                        Nota("Aún no hay escuchas en estos días. Se irá llenando según escuches música.")
                        Spacer(Modifier.height(20.dp))
                        Button(onClick = alCerrar, colors = ButtonDefaults.buttonColors(containerColor = Esquemas.portada.tinta, contentColor = Esquemas.portada.fondo)) { Text("Cerrar", fontWeight = FontWeight.Bold) }
                    }
                }
                else -> HistoriasRecap(r, alCerrar) { alCrearLista("Top " + LocalDate.ofEpochDay(r.rango.hasta).let { if (r.esMes) "${nombreMes(it.monthValue)} ${it.year}" else "${it.year}" }, r.topCanciones.map { it.cancion }) }
            }
        }
    }
}

/** Mientras se calcula: los mismos surcos de la portada. */
@Composable
private fun Preparando(rango: Rango) {
    AMedida(Esquemas.portada.fondo) {
        Surcos(Offset(0.5f, 0.74f), 0.86f)
        Lamina(Modifier.semantics { contentDescription = "Preparando tu resumen" }) { Frase("Preparando ${rango.titulo.replaceFirst("Tu ", "tu ")}…", tam = 34.sp) }
    }
}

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
            elegirColor = { i, centro ->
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

    val esquema = if (actual == Tarjeta.FINAL) Esquemas.finales[paletaFinal].second else actual.esquema
    val fondo by animateColorAsState(esquema.fondo, tween(ms(260)), label = "fondo")
    val tinta by animateColorAsState(esquema.tinta, tween(ms(260)), label = "tinta")
    IconosDelSistema(esquema.claro)
    CompositionLocalProvider(LocalEsquema provides esquema) {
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
                Box(
                    Modifier.fillMaxSize().drawBehind {
                        // En la final, el color nuevo se abre en círculo desde donde se ha pulsado.
                        if (actual == Tarjeta.FINAL && revelado.value < 1f) {
                            drawRect(Esquemas.finales[paletaPrevia].second.fondo)
                            drawCircle(esquema.fondo, hypot(size.width, size.height) * revelado.value, centroRevelado)
                        } else drawRect(fondo)
                    },
                )
                AMedida(Color.Transparent) {
                    AnimatedContent(
                        targetState = indice to reinicio, label = "tarjeta-recap",
                        // En dos tiempos: lo que sale se va en 100 ms subiendo un poco; lo nuevo entra desde el ms 110.
                        transitionSpec = {
                            fadeIn(tween(ms(220), delayMillis = ms(RETRASO_ENTRADA))) togetherWith
                                (fadeOut(tween(ms(100))) + slideOutVertically(tween(ms(100))) { -desplazamientoSalida })
                        },
                    ) { (i, _) ->
                        // Cada una con sus colores, también la que se está yendo.
                        CompositionLocalProvider(LocalEsquema provides if (tarjetas[i] == Tarjeta.FINAL) Esquemas.finales[paletaFinal].second else tarjetas[i].esquema) {
                            Box(Modifier.fillMaxSize()) { ContenidoTarjeta(tarjetas[i], r, respuestaQuiz, { respuestaQuiz = it }, acciones, preview, compartiendo, paletaFinal) }
                        }
                    }
                    // Donde el dibujo llega hasta abajo, la firma no se pone encima.
                    if (actual != Tarjeta.MINUTOS && actual != Tarjeta.GENEROS) Text(
                        stringResource(R.string.app_name),
                        Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp),
                        color = tinta.copy(alpha = 0.7f), fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope,
                    )
                }
            }

            // Controles: progreso por tarjeta, sonido, compartir y cerrar.
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp).graphicsLayer { alpha = alfaControles }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    tarjetas.indices.forEach { k ->
                        val lleno = when { k < indice -> 1f; k > indice -> 0f; actual.segundos == 0 -> 1f; else -> progreso.value }
                        Box(Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(tinta.copy(alpha = 0.3f))) {
                            Box(Modifier.fillMaxWidth(lleno).fillMaxHeight().background(tinta))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.weight(1f).height(48.dp).semantics { liveRegion = LiveRegionMode.Polite; contentDescription = "${indice + 1} de ${tarjetas.size}" })
                    IconButton(onClick = preview::alternar) {
                        Icon(if (preview.activo) Iconos.SonidoOn else Iconos.SonidoOff, if (preview.activo) "Silenciar fragmentos" else "Activar sonido de fragmentos", tint = tinta)
                    }
                    IconButton(onClick = ::compartir, enabled = !compartiendo) { Icon(Iconos.Compartir, "Compartir esta tarjeta como imagen", tint = tinta) }
                    IconButton(onClick = alCerrar) { Icon(Iconos.Cerrar, "Cerrar resumen", tint = tinta) }
                }
            }
            if (lector) {
                Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = ::anterior, enabled = indice > 0) { Text("Anterior", color = tinta) }
                    TextButton(onClick = ::siguiente, enabled = indice < tarjetas.lastIndex) { Text("Siguiente", color = tinta) }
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
        Tarjeta.PORTADA -> LaminaPortada(r)
        Tarjeta.MINUTOS -> LaminaMinutos(r)
        Tarjeta.QUIZ -> LaminaPregunta(r, respuesta, alResponder, acciones.siguiente)
        Tarjeta.CANCIONES -> LaminaCanciones(r, preview.sonando)
        Tarjeta.ARTISTAS -> LaminaArtistas(r)
        Tarjeta.DISCO -> LaminaDisco(r)
        Tarjeta.CARRERA -> LaminaCarrera(r)
        Tarjeta.GENEROS -> LaminaGeneros(r)
        Tarjeta.EPOCA -> LaminaEpoca(r)
        Tarjeta.MOMENTOS -> LaminaMomentos(r)
        Tarjeta.DIAS -> LaminaDias(r)
        Tarjeta.DESCUBRIMIENTOS -> LaminaDescubrimientos(r)
        Tarjeta.CALIDAD -> LaminaCalidad(r)
        Tarjeta.PERSONALIDAD -> LaminaPersonalidad(r)
        Tarjeta.FINAL -> LaminaFinal(r, acciones, compartiendo, paletaFinal)
    }
}
