package dev.arranque.musica.presentation

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.ui.zIndex
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.Repetir
import dev.arranque.musica.domain.formatearDuracionLarga
import dev.arranque.musica.domain.formatearTiempo
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class SubVista { PRINCIPAL, COLA, EQ, SINCRONIZAR }

/**
 * Reproductor a pantalla completa, con la disposición del reproductor de Mornye: portada a sangre, botones
 * anchos, volumen, selector de salida y letra en la propia pantalla. Cola y ecualizador son subpantallas.
 */
@Composable
fun PantallaReproductor(e: EstadoReproductor, rep: ReproductorViewModel, onAnadir: (Cancion) -> Unit, onOpciones: (Cancion, List<Accion>) -> Unit, onArtista: (Cancion) -> Unit = {}) {
    val c = e.actual ?: return
    val horizontal = androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    var sub by rememberSaveable { mutableStateOf(SubVista.PRINCIPAL) }
    val letraActual by rep.letra.collectAsState()
    var letraVisible by rememberSaveable { mutableStateOf(false) }
    var dialogoSalida by remember { mutableStateOf(false) }
    var dialogoVelocidad by remember { mutableStateOf(false) }
    var dialogoTemporizador by remember { mutableStateOf(false) }
    var dialogoMarcadores by remember { mutableStateOf(false) }
    var dialogoBuscarLetra by remember { mutableStateOf(false) }
    var escribirLetra by rememberSaveable { mutableStateOf(false) }
    var dialogoTransicion by remember { mutableStateOf(false) }
    val tinte by androidx.compose.animation.animateColorAsState(colorDePortada(c.uri), Animacion.CAMBIO_CANCION.spec(tween(ms(450))), label = "tinte")
    val fondo = Brush.verticalGradient(listOf(Color(tinte.red * 0.4f + 0.05f, tinte.green * 0.4f + 0.06f, tinte.blue * 0.4f + 0.07f), Paleta.Lienzo), endY = 1600f)
    val snack = remember { SnackbarHostState() }
    val ambito = rememberCoroutineScope()
    var arrastreArriba by remember { mutableFloatStateOf(0f) }
    // La barra superior se esconde sola a los 4 s; se recupera deslizando hacia abajo desde arriba.
    var barraVisible by remember { mutableStateOf(true) }
    var toques by remember { mutableIntStateOf(0) }
    LaunchedEffect(barraVisible, toques, sub) { if (barraVisible) { delay(4000); barraVisible = false } }
    var inicioArriba by remember { mutableStateOf(false) }
    val densidad = LocalDensity.current
    val zonaSuperior = with(densidad) { 150.dp.toPx() }
    val umbralBarra = with(densidad) { 24.dp.toPx() }
    val umbralCerrar = with(densidad) { 100.dp.toPx() }

    BackHandlerSub(sub != SubVista.PRINCIPAL) { sub = SubVista.PRINCIPAL }

    // Con la animación de gestos, la pantalla sigue al dedo al bajarla; al soltar se cierra o vuelve con un muelle.
    val desplazamiento = remember { androidx.compose.animation.core.Animatable(0f) }
    var cerrandoPorGesto by remember { mutableStateOf(false) }
    val subActualState by rememberUpdatedState(sub)
    val letraVisibleState by rememberUpdatedState(letraVisible)
    val altoPx = with(densidad) { androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp.toPx() }.coerceAtLeast(1f)
    val empujeMaxPx = with(densidad) { 32.dp.toPx() }
    // Empujoncito lateral del atrás predictivo hacia el lado del dedo (el vertical lo comparte con el arrastre hacia abajo).
    val apartadoX = remember { androidx.compose.animation.core.Animatable(0f) }
    // Vibra al pasar el punto en que, al soltar, el reproductor se cierra (y otra vez si se vuelve a cruzar).
    val haptica = androidx.compose.ui.platform.LocalHapticFeedback.current
    val umbralCierre = remember { Umbral() }

    // Atrás predictivo: deslizar desde un lateral baja y encoge el reproductor con el dedo (el mismo efecto que arrastrarlo
    // hacia abajo); al soltar se cierra y, si te arrepientes, vuelve con un muelle. Las subvistas usan su propio atrás.
    androidx.activity.compose.PredictiveBackHandler(
        enabled = Animacion.ATRAS_PREDICTIVO.activa && Animacion.GESTOS_REPRODUCTOR.activa && sub == SubVista.PRINCIPAL && !cerrandoPorGesto,
    ) { eventos ->
        try {
            eventos.collect { e ->
                // Un poco hacia el lado del dedo (como mucho 32 dp); al soltar se cierra hacia abajo, venga de donde venga.
                val lado = if (e.swipeEdge == androidx.activity.BackEventCompat.EDGE_RIGHT) -1f else 1f
                desplazamiento.snapTo(e.progress * altoPx * 0.2f)
                apartadoX.snapTo(lado * e.progress * empujeMaxPx)
            }
            cerrandoPorGesto = true
            ambito.launch { apartadoX.animateTo(0f, tween(ms(160), easing = FastOutSlowInEasing)) }
            desplazamiento.animateTo(altoPx, tween(ms(160), easing = FastOutSlowInEasing))
            rep.abrirReproductor(false)
        } catch (c: kotlin.coroutines.cancellation.CancellationException) {
            ambito.launch { desplazamiento.animateTo(0f, resorte(0.72f, androidx.compose.animation.core.Spring.StiffnessMediumLow)) }
            ambito.launch { apartadoX.animateTo(0f, resorte(0.72f, androidx.compose.animation.core.Spring.StiffnessMediumLow)) }
            throw c
        }
    }
    /** El menú «Más opciones» del reproductor (también el de la tele). */
    fun menuPrincipal() {
            onOpciones(
            c,
            listOfNotNull(
                Accion("Temporizador de apagado", Iconos.Reloj) { dialogoTemporizador = true },
                Accion("Añadir marcador en ${formatearTiempo(rep.posicion.value)}", Iconos.Marcador) {
                    val ms = rep.posicion.value
                    val nuevo = Marcadores.anadir(c.id, ms)
                    ambito.launch { snack.showSnackbar(if (nuevo) "Marcador en ${formatearTiempo(ms)}" else "Ya hay un marcador ahí", duration = SnackbarDuration.Short) }
                },
                Marcadores.de(c.id).size.takeIf { it > 0 }?.let { n -> Accion("Marcadores de esta canción ($n)", Iconos.Marcador) { dialogoMarcadores = true } },
                if (Ajustes.mostrarVelocidad) Accion("Velocidad de reproducción (${"%.2f".format(e.velocidad).trimEnd('0').trimEnd(',', '.')}×)", Iconos.Velocidad) { dialogoVelocidad = true } else null,
                if (Ajustes.mostrarBucle) Accion(
                    when {
                        e.puntoA < 0 -> "Bucle A-B: marcar el inicio"
                        e.puntoB < 0 -> "Bucle A-B: marcar el fin"
                        else -> "Quitar el bucle A-B (${formatearTiempo(e.puntoA)} – ${formatearTiempo(e.puntoB)})"
                    },
                    Iconos.Repetir,
                ) { rep.marcarBucle() } else null,
                if (e.indice in 0 until e.cola.lastIndex) Accion("Transición con la siguiente", Iconos.Orden) { dialogoTransicion = true } else null,
                Accion("Ecualizador", Iconos.Ecualizador) { sub = SubVista.EQ },
                Accion("Buscar o escribir letra", Iconos.Letra) { dialogoBuscarLetra = true },
                letraActual?.let { l -> Accion(if (l.sincronizada) "Ajustar la sincronización de la letra" else "Sincronizar la letra", Iconos.Sincronizar) { escribirLetra = false; sub = SubVista.SINCRONIZAR } },
            ),
        )
    }
    Surface(
        Modifier.fillMaxSize()
            .graphicsLayer {
                if (!Animacion.GESTOS_REPRODUCTOR.activa) return@graphicsLayer
                val y = desplazamiento.value
                val p = (y / altoPx).coerceIn(0f, 1f)
                translationY = y
                translationX = apartadoX.value
                val s = 1f - 0.08f * p
                scaleX = s; scaleY = s
                shape = RoundedCornerShape((48f * (p * 4f).coerceAtMost(1f)).dp)
                clip = p > 0f
            }
            .pointerInput(Unit) {
                // Deslizar hacia abajo cierra el reproductor (solo en la vista principal sin letra).
                detectVerticalDragGestures(
                    onDragStart = {
                        inicioArriba = it.y < zonaSuperior
                        arrastreArriba = 0f
                        umbralCierre.reiniciar()
                    },
                    onDragEnd = {
                        val eraArriba = inicioArriba
                        val distArriba = arrastreArriba
                        inicioArriba = false; arrastreArriba = 0f
                        if (eraArriba) {
                            if (distArriba > umbralBarra) { barraVisible = true; toques++ }
                        } else if (!cerrandoPorGesto) {
                            val gestos = Animacion.GESTOS_REPRODUCTOR.activa
                            val cerrar = if (gestos) desplazamiento.value > umbralCerrar else distArriba > umbralCerrar
                            if (cerrar) {
                                cerrandoPorGesto = true
                                if (gestos) {
                                    ambito.launch {
                                        desplazamiento.animateTo(altoPx, tween(ms(160), easing = FastOutSlowInEasing))
                                        rep.abrirReproductor(false)
                                    }
                                } else rep.abrirReproductor(false)
                            } else if (desplazamiento.value > 0f) {
                                ambito.launch {
                                    desplazamiento.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.72f, stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow))
                                }
                            }
                        }
                    },
                    onDragCancel = {
                        inicioArriba = false; arrastreArriba = 0f
                        if (!cerrandoPorGesto && desplazamiento.value > 0f) {
                            ambito.launch { desplazamiento.animateTo(0f, androidx.compose.animation.core.spring()) }
                        }
                    },
                ) { _, d ->
                    if (inicioArriba) {
                        arrastreArriba += d
                    } else if (!cerrandoPorGesto && subActualState == SubVista.PRINCIPAL && !letraVisibleState) {
                        if (Animacion.GESTOS_REPRODUCTOR.activa) {
                            val y = (desplazamiento.value + d).coerceAtLeast(0f)
                            ambito.launch { desplazamiento.snapTo(y) }
                            umbralCierre.actualizar(haptica, y > umbralCerrar)
                        } else {
                            arrastreArriba += d
                            umbralCierre.actualizar(haptica, arrastreArriba > umbralCerrar)
                        }
                    }
                }
            },
        color = Paleta.Lienzo,
    ) {
        Box(Modifier.fillMaxSize().background(Paleta.Lienzo)) {
            FondoDesenfocado(c.uri, fondo)
            AnimatedContent(
                targetState = sub,
                transitionSpec = {
                    val ti = tween<androidx.compose.ui.unit.IntOffset>(ms(200), easing = FastOutSlowInEasing)
                    if (targetState != SubVista.PRINCIPAL)
                        (slideInHorizontally(ti) { it / 4 } + fadeIn(tween(ms(180)))) togetherWith (slideOutHorizontally(ti) { -it / 8 } + fadeOut(tween(ms(100))))
                    else
                        (slideInHorizontally(ti) { -it / 8 } + fadeIn(tween(ms(180)))) togetherWith (slideOutHorizontally(ti) { it / 4 } + fadeOut(tween(ms(100))))
                },
                label = "subvista",
            ) { subActual ->
            when (subActual) {
                // Ignis Tube TV con el estilo Escena: el reproductor de las apps de música de la tele.
                SubVista.PRINCIPAL -> if (dev.arranque.musica.tele.Tele.activa && esEscena) dev.arranque.musica.tele.ReproductorTeleEscena(
                    c, e, rep, letraVisible, alCola = { sub = SubVista.COLA }, alArtista = { onArtista(c) },
                    alMenu = { menuPrincipal() }, alLetra = { letraVisible = !letraVisible },
                ) { LetraEnPantalla(c, e, rep, { dialogoBuscarLetra = true }, { escribirLetra = true; sub = SubVista.SINCRONIZAR }) }
                // Estilo Escena en el móvil (en vertical): el reproductor de las apps de música, con tarjetas al bajar.
                else if (esEscena && !horizontal) dev.arranque.musica.escena.ReproductorEscena(
                    c, e, rep, alCerrar = { rep.abrirReproductor(false) }, alCola = { sub = SubVista.COLA }, alArtista = { onArtista(c) },
                    alMenu = { menuPrincipal() }, alSalida = { dialogoSalida = true }, alTemporizador = { dialogoTemporizador = true },
                    alBuscarLetra = { dialogoBuscarLetra = true },
                ) { LetraEnPantalla(c, e, rep, { dialogoBuscarLetra = true }, { escribirLetra = true; sub = SubVista.SINCRONIZAR }) }
                else Principal(
                    c, e, rep, letraVisible, barraVisible, horizontal, compartirPortada = !cerrandoPorGesto,
                    alCerrar = { rep.abrirReproductor(false) }, alCola = { sub = SubVista.COLA }, alArtista = { onArtista(c) },
                    alMenu = { menuPrincipal() },
                    alLetra = { letraVisible = !letraVisible }, alSalida = { dialogoSalida = true },
                    alBuscarLetra = { dialogoBuscarLetra = true }, alEscribirLetra = { escribirLetra = true; sub = SubVista.SINCRONIZAR },
                )
                SubVista.COLA -> Subpantalla("Cola de reproducción", { sub = SubVista.PRINCIPAL }, e, rep, horizontal) {
                    VistaCola(e, rep) { quitada, pos ->
                        ambito.launch {
                            val r = snack.showSnackbar("«${quitada.titulo}» quitada", "Deshacer", duration = SnackbarDuration.Short)
                            if (r == SnackbarResult.ActionPerformed) rep.insertarEnCola(pos, quitada)
                        }
                    }
                }
                SubVista.EQ -> Subpantalla("Ecualizador", { sub = SubVista.PRINCIPAL }, e, rep, horizontal) { VistaEcualizador(rep) }
                SubVista.SINCRONIZAR -> EditorSincronizarLetra(e, letraActual, escribirLetra, rep, alSalir = { sub = SubVista.PRINCIPAL }) { texto ->
                    rep.guardarLetra(texto); letraVisible = true; sub = SubVista.PRINCIPAL
                }
            }
            }
            AvisosInferiores(snack, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 140.dp))
        }
    }

    if (dialogoVelocidad) DialogoVelocidad(e.velocidad, rep::fijarVelocidad) { dialogoVelocidad = false }
    if (dialogoSalida) HojaSalida(e.salidaId, rep::fijarSalida) { dialogoSalida = false }
    if (dialogoMarcadores) DialogoMarcadores(c.id, rep) { dialogoMarcadores = false }
    if (dialogoTemporizador) DialogoTemporizador(
        e.temporizadorRestanteMs, e.temporizadorFinPista, e.temporizadorCanciones,
        { rep.temporizador(it); dialogoTemporizador = false }, { rep.temporizadorCanciones(it); dialogoTemporizador = false },
    ) { dialogoTemporizador = false }
    if (dialogoBuscarLetra) DialogoBuscarLetra(c, rep, alEscribir = { dialogoBuscarLetra = false; escribirLetra = true; sub = SubVista.SINCRONIZAR }) { dialogoBuscarLetra = false }
    if (dialogoTransicion) {
        val siguiente = e.cola.getOrNull(e.indice + 1)
        if (siguiente != null) HojaTransicion(c, siguiente, rep) { dialogoTransicion = false }
    }
}

/**
 * Fondo del reproductor en la tele: la portada difuminada una sola vez al cambiar de canción (se reduce a 12 px y se
 * vuelve a ampliar con suavizado, en segundo plano) y luego se pinta quieta. Estirar sin más una portada diminuta
 * dejaba cuadros a la vista.
 */
@Composable
private fun FondoTele(uri: String?) {
    val ctx = LocalContext.current.applicationContext
    val fondo by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(null, uri) {
        val b = uri?.let { CachePortadas.conReintentos(ctx, it, 64) } ?: return@produceState
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val diminuta = android.graphics.Bitmap.createScaledBitmap(b, 12, 12, true)
            android.graphics.Bitmap.createScaledBitmap(diminuta, 96, 96, true)
        }
    }
    Box(Modifier.fillMaxSize().background(Paleta.Lienzo)) {
        fondo?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

/** Portada difuminada que ocupa toda la pantalla: da el efecto de cristal detrás de los controles. */
@Composable
private fun FondoDesenfocado(uri: String?, respaldo: Brush) {
    val nativo = android.os.Build.VERSION.SDK_INT >= 31
    Box(Modifier.fillMaxSize().clipToBounds()) {
        if (Ajustes.desenfoque) {
            // Ignis Tube TV: ni ondula ni se difumina en cada fotograma. Difuminar la pantalla entera es demasiado para el
            // procesador gráfico de una tele y se notaba en todo lo demás (el foco, la letra): se difumina una vez.
            if (dev.arranque.musica.tele.Tele.activa) FondoTele(uri)
            else {
                val capa = if (Animacion.FONDO_REPRODUCTOR.activa) Modifier.fondoEnMovimiento(nativo) else if (nativo) Modifier.blur(56.dp) else Modifier
                PortadaLlena(uri, Modifier.fillMaxSize().then(capa), lado = 160, fundidoMs = 350)
            }
            Box(Modifier.fillMaxSize().background(Paleta.Lienzo.copy(alpha = if (nativo) 0.58f else 0.84f)))
        } else Box(Modifier.fillMaxSize().background(respaldo))
    }
}

/**
 * Fondo en movimiento: la portada difuminada deriva despacio (se desplaza, gira y vuelve, en un ciclo de medio minuto
 * que cierra sin saltos). En Android 13+ además ondula con un sombreador AGSL antes de difuminarse, así que los colores
 * de la portada fluyen como vistos a través de una lente de agua. El estado se lee dentro de la capa: solo se vuelve a
 * dibujar, sin recomponer.
 */
@Composable
private fun Modifier.fondoEnMovimiento(nativo: Boolean): Modifier {
    val t = rememberInfiniteTransition(label = "fondo").bucle(0f, 1f, 30_000, "fondo-deriva", easing = androidx.compose.animation.core.LinearEasing)
    val ondas = remember { if (android.os.Build.VERSION.SDK_INT >= 33) OndasFondo() else null }
    return graphicsLayer {
        val a = t.value * 2f * Math.PI.toFloat()
        scaleX = 1.4f; scaleY = 1.4f
        translationX = kotlin.math.sin(a) * size.width * 0.07f
        translationY = kotlin.math.sin(2f * a + 1f) * size.height * 0.05f
        rotationZ = kotlin.math.sin(a + 0.5f) * 6f
        val radio = 56.dp.toPx()
        renderEffect = when {
            ondas != null && size.width > 0f -> ondas.efecto(size.width, size.height, t.value, radio)
            nativo -> androidx.compose.ui.graphics.BlurEffect(radio, radio, androidx.compose.ui.graphics.TileMode.Clamp)
            else -> null
        }
    }
}

/** Ondas del fondo (Android 13+): desplaza cada punto de la portada con dos senos lentos y luego la difumina. */
@androidx.annotation.RequiresApi(33)
private class OndasFondo {
    private val sombreador = android.graphics.RuntimeShader(
        """
        uniform shader contenido;
        uniform float2 tam;
        uniform float t;
        half4 main(float2 p) {
            float2 uv = p / tam;
            float fase = t * 6.2831853;
            float2 d = float2(
                sin(uv.y * 5.0 + fase) + 0.5 * sin(uv.x * 3.0 - fase),
                cos(uv.x * 4.0 + fase) + 0.5 * cos(uv.y * 6.0 + fase)
            ) * 0.035;
            return contenido.eval(p + d * tam);
        }
        """.trimIndent(),
    )

    fun efecto(ancho: Float, alto: Float, t: Float, radio: Float): androidx.compose.ui.graphics.RenderEffect {
        sombreador.setFloatUniform("tam", ancho, alto)
        sombreador.setFloatUniform("t", t)
        val ondas = android.graphics.RenderEffect.createRuntimeShaderEffect(sombreador, "contenido")
        val difuminado = android.graphics.RenderEffect.createBlurEffect(radio, radio, android.graphics.Shader.TileMode.CLAMP)
        // Primero las ondas (efecto interior) y después el desenfoque.
        return android.graphics.RenderEffect.createChainEffect(difuminado, ondas).asComposeRenderEffect()
    }
}

@Composable
private fun BackHandlerSub(activo: Boolean, alAtras: () -> Unit) = androidx.activity.compose.BackHandler(enabled = activo, onBack = alAtras)

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Principal(
    c: Cancion, e: EstadoReproductor, rep: ReproductorViewModel, letraVisible: Boolean, barraVisible: Boolean, horizontal: Boolean, compartirPortada: Boolean,
    alCerrar: () -> Unit, alCola: () -> Unit, alArtista: () -> Unit, alMenu: () -> Unit, alLetra: () -> Unit, alSalida: () -> Unit,
    alBuscarLetra: () -> Unit, alEscribirLetra: () -> Unit,
) {
    if (horizontal) {
        // Apaisado: portada (o letra) a la izquierda y todos los controles a la derecha, sin que nada se salga de la pantalla.
        Row(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Box(Modifier.fillMaxHeight().aspectRatio(1f).clip(RoundedCornerShape(20.dp))) {
                AnimatedContent(letraVisible, transitionSpec = { fadeIn(tween(ms(180))) togetherWith fadeOut(tween(ms(120))) }, label = "portada-letra-h") { conLetra ->
                    if (!conLetra) PortadaLlena(c.uri, Modifier.fillMaxSize().then(if (compartirPortada && Animacion.MINI_A_COMPLETO.activa) Modifier.compartido("portada-reproductor") else Modifier))
                    else Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f))) { LetraEnPantalla(c, e, rep, alBuscarLetra, alEscribirLetra) }
                }
            }
            // Cuatro filas que se reparten la altura disponible: título y accesos, progreso, botones, y volumen con extras.
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                // El título va centrado respecto a toda la columna (no entre los botones, que son 1 a un lado y 2 al otro).
                Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Box(Modifier.fillMaxWidth().height(48.dp)) {
                    // El título va en el centro exacto de la fila de iconos; si es largo, se desplaza solo en vez de cortarse.
                    TextoCambiante(c, Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 150.dp)) { cc ->
                        Text(
                            cc.titulo, Modifier.fillMaxWidth().basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1500, repeatDelayMillis = 1500),
                            fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
                        )
                    }
                    IconButton(onClick = alCerrar, Modifier.align(Alignment.CenterStart)) { Icon(Iconos.Abajo, "Minimizar el reproductor") }
                    Row(Modifier.align(Alignment.CenterEnd)) {
                        val favs by rep.favoritos.collectAsState()
                        val favorita = c.id in favs
                        BotonFavorito(favorita, LocalContentColor.current) { rep.alternarFavorito(c.id) }
                        IconButton(onClick = alCola) { Icon(Iconos.ColaMusica, "Cola de reproducción") }
                        IconButton(onClick = alMenu) { Icon(Iconos.Mas3, "Más opciones") }
                    }
                }
                Text(c.artista, Modifier.fillMaxWidth().padding(horizontal = 24.dp).clickable(onClickLabel = "Ir al artista", role = Role.Button, onClick = alArtista).basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1500, repeatDelayMillis = 1500), fontSize = 14.sp, color = Paleta.TextoSec, maxLines = 1, softWrap = false, textAlign = TextAlign.Center)
                }
                Barra(e, rep, e.infoAudio)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    BotonAncho(Modifier.weight(1f), Iconos.Anterior, "Anterior", false, rep::anterior, 48.dp)
                    BotonAncho(Modifier.weight(1.5f), if (e.reproduciendo) Iconos.Pausa else Iconos.Reproducir, if (e.reproduciendo) "Pausa" else "Reproducir", true, rep::alternar, 48.dp)
                    BotonAncho(Modifier.weight(1f), Iconos.Siguiente, "Siguiente", false, rep::siguiente, 48.dp)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BotonCuadrado(Iconos.Letra, "Letra", letraVisible, alLetra)
                    ControlVolumen(Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        BotonGrupo(Iconos.Aleatorio, "Aleatorio", e.aleatorio, rep::aleatorio, RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp, topEnd = 8.dp, bottomEnd = 8.dp))
                        BotonGrupo(if (e.repetir == Repetir.UNA) Iconos.RepetirUna else Iconos.Repetir, "Repetir", e.repetir != Repetir.NO, rep::repetir, RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 28.dp, bottomEnd = 28.dp))
                    }
                    BotonCuadrado(Iconos.Altavoz, "Salida de audio", false, alSalida)
                }
            }
        }
        return
    }
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AnimatedContent(letraVisible, transitionSpec = { fadeIn(tween(ms(180))) togetherWith fadeOut(tween(ms(120))) }, label = "portada-letra") { conLetra ->
            if (!conLetra) {
                // Portada a sangre, difuminada hacia el fondo por abajo.
                PortadaLlena(
                    c.uri,
                    Modifier.fillMaxSize().then(if (compartirPortada && Animacion.MINI_A_COMPLETO.activa) Modifier.compartido("portada-reproductor") else Modifier)
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(Brush.verticalGradient(0.62f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                        },
                )
            } else {
                Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 64.dp)) { LetraEnPantalla(c, e, rep, alBuscarLetra, alEscribirLetra) }
            }
            }
            // Cabecera con velo oscuro detrás: se lee bien sobre cualquier portada o letra, también las claras.
            androidx.compose.animation.AnimatedVisibility(barraVisible, enter = fadeIn(tween(ms(180))) + slideInVertically(tween(ms(220))) { -it }, exit = fadeOut(tween(ms(160))) + slideOutVertically(tween(ms(200))) { -it }) {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Color.White) {
            Row(
                Modifier.fillMaxWidth()
                    .background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.7f), 0.65f to Color.Black.copy(alpha = 0.5f), 1f to Color.Transparent))
                    .statusBarsPadding().height(72.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = alCerrar) { Icon(Iconos.Abajo, "Minimizar el reproductor") }
                Text("Ahora en pantalla", Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 20.sp, fontWeight = FontWeight.Medium, fontFamily = Manrope)
                IconButton(onClick = alCola) { Icon(Iconos.ColaMusica, "Cola de reproducción") }
                IconButton(onClick = alMenu) { Icon(Iconos.Mas3, "Más opciones") }
            }
            }
            }
        }
        ControlesPrincipal(c, e, rep, letraVisible, alArtista, alLetra, alSalida)
    }
}

/** Título, barra de progreso, botones, volumen y accesos: igual en vertical y en horizontal (allí más compacto). */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ControlesPrincipal(c: Cancion, e: EstadoReproductor, rep: ReproductorViewModel, letraVisible: Boolean, alArtista: () -> Unit, alLetra: () -> Unit, alSalida: () -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp)) {
        val favs by rep.favoritos.collectAsState()
        val favorita = c.id in favs
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextoCambiante(c, Modifier.weight(1f)) { cc ->
                Column {
                    Text(cc.titulo, Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1500, repeatDelayMillis = 1500), fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, maxLines = 1, softWrap = false)
                    Text(cc.artista, Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClickLabel = "Ir al artista", role = Role.Button, onClick = alArtista), fontSize = 17.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            BotonFavorito(favorita, Paleta.TextoSec) { rep.alternarFavorito(c.id) }
        }
        Spacer(Modifier.height(4.dp))
        Barra(e, rep, e.infoAudio)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            BotonAncho(Modifier.weight(1f), Iconos.Anterior, "Anterior", false, rep::anterior)
            BotonAncho(Modifier.weight(1.5f), if (e.reproduciendo) Iconos.Pausa else Iconos.Reproducir, if (e.reproduciendo) "Pausa" else "Reproducir", true, rep::alternar)
            BotonAncho(Modifier.weight(1f), Iconos.Siguiente, "Siguiente", false, rep::siguiente)
        }
        Spacer(Modifier.height(14.dp))
        ControlVolumen()
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().padding(bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            BotonCuadrado(Iconos.Letra, "Letra", letraVisible, alLetra)
            Spacer(Modifier.weight(1f))
            // Aleatorio y repetir, unidos.
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                BotonGrupo(Iconos.Aleatorio, "Aleatorio", e.aleatorio, rep::aleatorio, RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp, topEnd = 8.dp, bottomEnd = 8.dp))
                BotonGrupo(if (e.repetir == Repetir.UNA) Iconos.RepetirUna else Iconos.Repetir, "Repetir", e.repetir != Repetir.NO, rep::repetir, RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 28.dp, bottomEnd = 28.dp))
            }
            Spacer(Modifier.weight(1f))
            BotonCuadrado(Iconos.Altavoz, "Salida de audio", false, alSalida)
        }
    }
}

/** Título y artista que se funden (con un leve desplazamiento) al cambiar de canción. */
@Composable
private fun TextoCambiante(c: Cancion, modifier: Modifier, contenido: @Composable (Cancion) -> Unit) {
    if (!Animacion.CAMBIO_CANCION.activa) { Box(modifier.entradaDesenfocada(c.id)) { contenido(c) }; return }
    AnimatedContent(
        c, modifier, contentKey = { it.id }, label = "titulo-cancion",
        transitionSpec = {
            (fadeIn(tween(ms(220), delayMillis = ms(60))) + slideInVertically(tween(ms(220))) { it / 5 }) togetherWith
                (fadeOut(tween(ms(120))) + slideOutVertically(tween(ms(120))) { -it / 6 })
        },
    ) { Box(Modifier.entradaDesenfocada(it.id)) { contenido(it) } }
}

/** Corazón de favorita: color animado y un rebote elástico breve al marcarla. */
@Composable
private fun BotonFavorito(favorita: Boolean, colorApagado: Color, alPulsar: () -> Unit) {
    val a = Animacion.CONTROLES
    val tinte by androidx.compose.animation.animateColorAsState(if (favorita) Paleta.Primario else colorApagado, a.spec(tween(ms(200))), label = "corazon")
    val escala = remember { androidx.compose.animation.core.Animatable(1f) }
    val previo = remember { booleanArrayOf(favorita) }
    LaunchedEffect(favorita) {
        if (favorita && !previo[0] && a.activa) {
            escala.animateTo(1.25f, tween(ms(110)))
            escala.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.4f, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium))
        }
        previo[0] = favorita
    }
    IconButton(onClick = alPulsar) {
        Icon(
            if (favorita) Iconos.Corazon else Iconos.CorazonVacio, if (favorita) "Quitar de favoritas" else "Añadir a favoritas",
            Modifier.graphicsLayer { scaleX = escala.value; scaleY = escala.value }, tint = tinte,
        )
    }
}

@Composable
internal fun BotonAncho(modifier: Modifier, icono: androidx.compose.ui.graphics.vector.ImageVector, descripcion: String, principal: Boolean, alPulsar: () -> Unit, alto: androidx.compose.ui.unit.Dp = 56.dp) {
    val a = Animacion.CONTROLES
    val interaccion = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    // El principal (reproducir/pausa) redondea algo más las esquinas cuando está en pausa.
    val esquina by androidx.compose.animation.core.animateDpAsState(if (principal && icono == Iconos.Reproducir) 28.dp else 22.dp, a.spec(tween(ms(220))), label = "esquina")
    Box(
        modifier.height(alto).encogerAlPulsar(interaccion, a).clip(RoundedCornerShape(esquina)).background(if (principal) Paleta.Secundario.copy(alpha = 0.9f) else Paleta.Tonal)
            .clickable(interaccion, androidx.compose.foundation.LocalIndication.current, onClick = alPulsar).semantics { contentDescription = descripcion },
        contentAlignment = Alignment.Center,
    ) {
        if (principal && (icono == Iconos.Pausa || icono == Iconos.Reproducir)) IconoPlayPausa(icono == Iconos.Pausa, Paleta.Lienzo, Modifier.size(28.dp))
        else Icon(icono, null, Modifier.size(28.dp), tint = if (principal) Paleta.Lienzo else Paleta.Secundario)
    }
}

@Composable
private fun BotonCuadrado(icono: androidx.compose.ui.graphics.vector.ImageVector, descripcion: String, activo: Boolean, alPulsar: () -> Unit) =
    BotonEstado(icono, descripcion, activo, alPulsar, RoundedCornerShape(16.dp), anunciarEstado = false)

@Composable
private fun BotonGrupo(icono: androidx.compose.ui.graphics.vector.ImageVector, descripcion: String, activo: Boolean, alPulsar: () -> Unit, forma: androidx.compose.ui.graphics.Shape) =
    BotonEstado(icono, descripcion, activo, alPulsar, forma, anunciarEstado = true)

/** Botón de estado (letra, aleatorio, repetir…): fondo y tinte se funden; el icono cambia con un fundido (repetir ↔ repetir una). */
@Composable
private fun BotonEstado(
    icono: androidx.compose.ui.graphics.vector.ImageVector, descripcion: String, activo: Boolean, alPulsar: () -> Unit,
    forma: androidx.compose.ui.graphics.Shape, anunciarEstado: Boolean,
) {
    val a = Animacion.CONTROLES
    val fondo by androidx.compose.animation.animateColorAsState(if (activo) Paleta.Activo else Paleta.Neutro, a.spec(tween(ms(200))), label = "fondo-boton")
    val tinte by androidx.compose.animation.animateColorAsState(if (activo) Paleta.Secundario else Paleta.TextoSec, a.spec(tween(ms(200))), label = "tinte-boton")
    Box(
        Modifier.size(width = 56.dp, height = 48.dp).clip(forma).background(fondo)
            .clickable(onClick = alPulsar).semantics { contentDescription = descripcion + if (anunciarEstado && activo) ", activado" else "" },
        contentAlignment = Alignment.Center,
    ) {
        if (a.activa) AnimatedContent(icono, label = "icono-estado", transitionSpec = { fadeIn(tween(ms(160))) togetherWith fadeOut(tween(ms(100))) }) { ic ->
            Icon(ic, null, Modifier.size(22.dp), tint = tinte)
        } else Icon(icono, null, Modifier.size(22.dp), tint = tinte)
    }
}

/** Volumen del sistema (flujo de música) con altavoces a los lados. */
@Composable
private fun ControlVolumen(modifier: Modifier = Modifier.fillMaxWidth()) {
    val ctx = LocalContext.current
    val audio = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var vol by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()) }
    // Si se cambia con los botones del móvil, el deslizador lo sigue.
    LaunchedEffect(Unit) { while (true) { vol = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat(); delay(500) } }
    Row(modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Iconos.VolBajo, null, Modifier.size(22.dp), tint = Paleta.TextoSec)
        Deslizador(
            vol, { vol = it; audio.setStreamVolume(AudioManager.STREAM_MUSIC, it.roundToInt(), 0) }, Modifier.weight(1f).semantics { contentDescription = "Volumen" },
            valueRange = 0f..max.toFloat(), colors = SliderDefaults.colors(thumbColor = Paleta.Secundario, activeTrackColor = Paleta.Secundario, inactiveTrackColor = Paleta.Borde),
        )
        Icon(Iconos.VolAlto, null, Modifier.size(22.dp), tint = Paleta.TextoSec)
    }
}

@Composable
private fun Barra(e: EstadoReproductor, rep: ReproductorViewModel, centro: String?) {
    var arrastre by remember { mutableStateOf<Float?>(null) }
    // La posición se recoge aquí y no arriba: así solo se redibuja esta barra cuatro veces por segundo.
    val posicionMs by rep.posicion.collectAsState()
    val dur = e.duracionMs.coerceAtLeast(1)
    Column(Modifier.padding(top = 8.dp)) {
        Deslizador(
            value = arrastre ?: (posicionMs.toFloat() / dur).coerceIn(0f, 1f),
            onValueChange = { arrastre = it },
            onValueChangeFinished = { arrastre?.let { rep.buscar((it * dur).toLong()) }; arrastre = null },
            modifier = Modifier.semantics { contentDescription = "Posición de la canción" },
            colors = SliderDefaults.colors(thumbColor = Paleta.Secundario, activeTrackColor = Paleta.Secundario, inactiveTrackColor = Paleta.Borde),
        )
        // Marcas de los marcadores bajo la barra (el carril del deslizador deja unos 10 dp a cada lado).
        val marcas = e.actual?.id?.let { Marcadores.de(it) }.orEmpty()
        if (marcas.isNotEmpty()) androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(6.dp).padding(horizontal = 10.dp)) {
            for (m in marcas) {
                val x = size.width * (m.toFloat() / dur).coerceIn(0f, 1f)
                drawCircle(Paleta.Primario, 2.5.dp.toPx(), androidx.compose.ui.geometry.Offset(x, size.height / 2))
            }
        }
        val pos = arrastre?.let { (it * dur).toLong() } ?: posicionMs
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(formatearTiempo(pos), fontSize = 13.sp, color = Paleta.TextoSec)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                if (centro != null) Text(
                    centro, Modifier.clip(RoundedCornerShape(50)).background(Color(0x33000000)).padding(horizontal = 14.dp, vertical = 6.dp),
                    fontSize = 12.sp, color = Paleta.Texto, maxLines = 1,
                )
            }
            Text(formatearTiempo(e.duracionMs), fontSize = 13.sp, color = Paleta.TextoSec)
        }
    }
}

@Composable
private fun Subpantalla(titulo: String, alAtras: () -> Unit, e: EstadoReproductor, rep: ReproductorViewModel, horizontal: Boolean, contenido: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = alAtras) { Icon(Iconos.Atras, "Volver al reproductor") }
            Text(titulo, Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Medium)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { contenido() }
        if (!horizontal) Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BotonAncho(Modifier.weight(1f), Iconos.Anterior, "Anterior", false, rep::anterior)
            BotonAncho(Modifier.weight(1.5f), if (e.reproduciendo) Iconos.Pausa else Iconos.Reproducir, if (e.reproduciendo) "Pausa" else "Reproducir", true, rep::alternar)
            BotonAncho(Modifier.weight(1f), Iconos.Siguiente, "Siguiente", false, rep::siguiente)
        }
    }
}

/** Letra dentro de la pantalla principal; sin letra, ofrece buscarla o escribirla. */
@Composable
private fun LetraEnPantalla(c: Cancion, e: EstadoReproductor, rep: ReproductorViewModel, alBuscar: () -> Unit, alEscribir: () -> Unit) {
    val letra by rep.letra.collectAsState()
    val desfaseManual by rep.desfaseMs.collectAsState()
    val desfase = desfaseManual + Ajustes.letraDesfaseMs
    val vista = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(Ajustes.pantallaEncendidaLetra) {
        vista.keepScreenOn = Ajustes.pantallaEncendidaLetra
        onDispose { vista.keepScreenOn = false }
    }
    val l = letra
    if (l == null) {
        val buscando by rep.buscandoLetra.collectAsState()
        val sinLetra by rep.sinLetraAuto.collectAsState()
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Iconos.Letra, null, Modifier.size(56.dp), tint = Paleta.TextoSec)
            Spacer(Modifier.height(10.dp))
            if (buscando) {
                Text("Buscando la letra…", color = Paleta.TextoSec, fontSize = 16.sp)
                Spacer(Modifier.height(12.dp))
                BarraProgreso(Modifier.width(160.dp), color = Paleta.Primario, trackColor = Paleta.Borde)
            } else {
                Text(if (sinLetra == c.id) "No se encontró la letra automáticamente" else "Este archivo no contiene letras", color = Paleta.TextoSec, fontSize = 16.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                BotonTonal(onClick = { rep.buscarLetraEnLinea() }, colors = ButtonDefaults.filledTonalButtonColors(containerColor = Paleta.Tonal, contentColor = Paleta.Secundario)) {
                    Icon(Iconos.Refrescar, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(if (sinLetra == c.id) "Buscar de nuevo" else "Buscar en línea")
                }
                TextButton(onClick = alBuscar) { Text("Buscar o escribir a mano", color = Paleta.Secundario) }
            }
        }
        return
    }
    // El verso que suena se deriva de la posición: la letra solo se recompone al cambiar de verso, no cuatro veces por segundo.
    val posicion = rep.posicion.collectAsState()
    val actual by remember(l, desfase) { derivedStateOf { l.indiceEn(posicion.value + desfase) } }
    val estadoLista = rememberLazyListState()
    LaunchedEffect(actual) { if (l.sincronizada && actual >= 0) estadoLista.animateScrollToItem((actual - 1).coerceAtLeast(0)) }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth().entradaDesenfocada(l), state = estadoLista, contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp)) {
            itemsIndexed(l.lineas) { i, linea ->
                val sonando = l.sincronizada && i == actual
                // El verso que suena se ilumina y crece un poco (pivote a la izquierda); los demás se atenúan.
                val anim = Animacion.LETRA
                val colorVerso by androidx.compose.animation.animateColorAsState(
                    when { !l.sincronizada -> Paleta.Texto; sonando -> Paleta.Texto; else -> Paleta.TextoSec.copy(alpha = 0.55f) }, anim.spec(tween(ms(260))), label = "verso",
                )
                val escalaVerso by androidx.compose.animation.core.animateFloatAsState(if (!l.sincronizada || sonando || !anim.activa) 1f else 0.95f, anim.spec(tween(ms(260))), label = "verso-escala")
                // Palabra a palabra (si el LRC trae tiempos por palabra): en el verso que suena, lo ya cantado va en el
                // color del texto y lo que falta, atenuado. La posición solo se lee aquí, en ese verso.
                val porPalabras = sonando && linea.palabras.isNotEmpty() && Ajustes.letraPorPalabras
                val textoVerso = if (porPalabras) {
                    val sonadas by remember(linea, desfase) { derivedStateOf { l.palabrasSonadas(linea, posicion.value + desfase) } }
                    val apagado = Paleta.TextoSec.copy(alpha = 0.55f)
                    androidx.compose.ui.text.buildAnnotatedString {
                        linea.palabras.forEachIndexed { k, p ->
                            pushStyle(androidx.compose.ui.text.SpanStyle(color = if (k < sonadas) Paleta.Texto else apagado))
                            append(p.texto)
                            pop()
                        }
                    }
                } else androidx.compose.ui.text.AnnotatedString(linea.texto.ifEmpty { "• • •" })
                Text(
                    textoVerso,
                    Modifier.fillMaxWidth().clickable(enabled = l.sincronizada) { rep.buscar((linea.ms - desfase).coerceAtLeast(0)) }.padding(vertical = 10.dp)
                        .graphicsLayer { scaleX = escalaVerso; scaleY = escalaVerso; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) },
                    color = colorVerso,
                    fontSize = (28 * Ajustes.letraTamano).sp, lineHeight = (36 * Ajustes.letraTamano).sp, fontWeight = FontWeight.Bold, fontFamily = Manrope,
                )
            }
        }
        if (l.sincronizada) Row(Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp, bottom = 24.dp).clip(RoundedCornerShape(50)).background(Color(0x33000000)), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { rep.ajustarDesfase(-500) }) { Text("−0,5 s", color = Paleta.Texto) }
            Text("Desfase: ${"%.1f".format(desfase / 1000f)} s", color = Paleta.Secundario, fontSize = 13.sp)
            TextButton(onClick = { rep.ajustarDesfase(500) }) { Text("+0,5 s", color = Paleta.Texto) }
        } else Text("Letra sin sincronizar", Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp, bottom = 24.dp), fontSize = 12.sp, color = Paleta.TextoSec)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HojaSalida(seleccion: Int?, alElegir: (Int?) -> Unit, alCerrar: () -> Unit) {
    val ctx = LocalContext.current
    val audio = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val tipos = mapOf(
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER to "Altavoz del móvil", AudioDeviceInfo.TYPE_WIRED_HEADPHONES to "Auriculares con cable",
        AudioDeviceInfo.TYPE_WIRED_HEADSET to "Auriculares con cable", AudioDeviceInfo.TYPE_USB_DEVICE to "Dispositivo USB",
        AudioDeviceInfo.TYPE_USB_HEADSET to "Auriculares USB", AudioDeviceInfo.TYPE_BLUETOOTH_A2DP to "Bluetooth",
        AudioDeviceInfo.TYPE_HDMI to "HDMI", AudioDeviceInfo.TYPE_LINE_ANALOG to "Salida de línea", AudioDeviceInfo.TYPE_HEARING_AID to "Audífono",
    )
    val dispositivos = remember { audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { it.type in tipos } }
    Hoja(onDismissRequest = alCerrar, containerColor = Flotantes.Fondo) {
        Text("Salida de audio", Modifier.padding(horizontal = 24.dp, vertical = 8.dp), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        @Composable
        fun fila(titulo: String, detalle: String?, marcada: Boolean, alPulsar: () -> Unit) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 3.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (marcada) Paleta.ContenedorPrimario else Paleta.Elevada)
                    .clickable(onClick = alPulsar).padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Iconos.Altavoz, null, tint = Paleta.Secundario)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(titulo, fontSize = 16.sp)
                    if (detalle != null) Text(detalle, fontSize = 12.sp, color = Paleta.TextoSec)
                }
                if (marcada) Icon(Iconos.Check, "Elegida", tint = Paleta.Primario)
            }
        }
        fila("Automático", "Este dispositivo y Bluetooth, como decida Android", seleccion == null) { alElegir(null); alCerrar() }
        dispositivos.forEach { d ->
            val nombre = d.productName?.toString()?.takeIf { it.isNotBlank() && d.type != AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            fila(tipos.getValue(d.type), nombre, seleccion == d.id) { alElegir(d.id); alCerrar() }
        }
        fila("Más opciones del sistema", "Bluetooth, Cast y otros altavoces", false) {
            alCerrar()
            try { ctx.startActivity(Intent("android.settings.panel.action.VOLUME").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            catch (_: Exception) { try { ctx.startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {} }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * Editor de la transición entre la canción que suena y la siguiente: automática (la de Ajustes), fundido, cambio de
 * graves o corte, con su duración. Se guarda para esa pareja de canciones y vale cada vez que suenen seguidas.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HojaTransicion(de: Cancion, a: Cancion, rep: ReproductorViewModel, alCerrar: () -> Unit) {
    val guardada by rep.transicionEditada.collectAsState()
    val analisis by rep.analisisCola.collectAsState()
    val audio by rep.audio.collectAsState()
    LaunchedEffect(de.id, a.id) { rep.cargarTransicion(de.id, a.id); rep.cargarAnalisisCola() }
    // null = automática (la de Ajustes).
    var estilo by remember(guardada) { mutableStateOf(guardada?.estilo) }
    var segundos by remember(guardada) {
        mutableFloatStateOf((guardada?.segundos ?: audio.fundidoSeg.takeIf { it > 0 } ?: 8).coerceIn(dev.arranque.musica.domain.Transicion.MIN_SEG, dev.arranque.musica.domain.Transicion.MAX_SEG).toFloat())
    }
    Hoja(onDismissRequest = alCerrar, containerColor = Flotantes.Fondo) {
        Column(Modifier.padding(horizontal = 24.dp)) {
            Text("Transición con la siguiente", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text("${de.titulo}  →  ${a.titulo}", fontSize = 13.sp, color = Paleta.TextoSec, maxLines = 2, overflow = TextOverflow.Ellipsis)
            // Si ya se analizaron, se dice si encajan: tonalidad en la rueda Camelot y diferencia de tempo.
            val ad = analisis[de.id]; val aa = analisis[a.id]
            val partes = buildList {
                val cd = ad?.camelot; val ca = aa?.camelot
                if (cd != null && ca != null) add("$cd → $ca: " + when (cd.distancia(ca)) {
                    0 -> "misma tonalidad"; 1 -> "tonalidades compatibles"; 2 -> "algo de choque"; else -> "tonalidades que chocan"
                })
                val bd = ad?.bpm; val ba = aa?.bpm
                if (bd != null && ba != null) add("${bd.roundToInt()} → ${ba.roundToInt()} BPM (${dev.arranque.musica.domain.OrdenMezcla.diferenciaTempo(bd, ba).roundToInt()} % de diferencia)")
            }
            Text(
                partes.joinToString("\n").ifEmpty { "Aún sin analizar: con «Mezclar» en la cola verás si encajan" },
                Modifier.padding(top = 8.dp, bottom = 8.dp), fontSize = 12.sp, color = Paleta.Secundario,
            )
        }
        @Composable
        fun fila(titulo: String, detalle: String, marcada: Boolean, alPulsar: () -> Unit) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 3.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (marcada) Paleta.ContenedorPrimario else Paleta.Elevada)
                    .clickable(onClick = alPulsar).padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(titulo, fontSize = 16.sp)
                    Text(detalle, fontSize = 12.sp, color = Paleta.TextoSec)
                }
                if (marcada) Icon(Iconos.Check, "Elegida", tint = Paleta.Primario)
            }
        }
        fila("Automática", if (audio.fundidoSeg > 0) "La de Ajustes: fundido de ${audio.fundidoSeg} s" else "La de Ajustes: sin fundido", estilo == null) { estilo = null }
        dev.arranque.musica.domain.EstiloTransicion.entries.filter { it.esPreset }.forEach { st -> fila(st.etiqueta, st.descripcion, estilo == st) { estilo = st } }
        if (estilo != null && estilo != dev.arranque.musica.domain.EstiloTransicion.CORTE) {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                Text("Duración: ${segundos.roundToInt()} s", fontSize = 14.sp)
                Deslizador(
                    segundos, { segundos = it },
                    valueRange = dev.arranque.musica.domain.Transicion.MIN_SEG.toFloat()..dev.arranque.musica.domain.Transicion.MAX_SEG.toFloat(),
                    steps = dev.arranque.musica.domain.Transicion.MAX_SEG - dev.arranque.musica.domain.Transicion.MIN_SEG - 1,
                    colors = SliderDefaults.colors(thumbColor = Paleta.Primario, activeTrackColor = Paleta.Primario, inactiveTrackColor = Paleta.Borde),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = alCerrar) { Text("Cancelar") }
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                // Lo ajustado en el editor de mezcla se conserva: los puntos siempre; la duración exacta y las curvas, si no se
                // cambian aquí la duración o el estilo.
                val g = guardada
                rep.guardarTransicion(de.id, a.id, estilo?.let { st ->
                    dev.arranque.musica.domain.Transicion(
                        st, segundos.roundToInt(), g?.salidaMs, g?.entradaMs,
                        duracionMs = g?.duracionMs?.takeIf { segundos.roundToInt() == g.segundos },
                        curvas = g?.curvas?.takeIf { st == g.estilo },
                    )
                })
                alCerrar()
            }) { Text("Guardar") }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** Lista de marcadores de la canción: tocar uno salta a ese punto; la papelera lo quita. */
@Composable
private fun DialogoMarcadores(cancionId: String, rep: ReproductorViewModel, alCerrar: () -> Unit) {
    val lista = Marcadores.de(cancionId)
    LaunchedEffect(lista.isEmpty()) { if (lista.isEmpty()) alCerrar() }
    Dialogo(
        onDismissRequest = alCerrar, containerColor = Paleta.Elevada,
        title = { Text("Marcadores") },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                lista.forEachIndexed { i, ms ->
                    Row(
                        Modifier.fillMaxWidth().clickable(onClickLabel = "Ir al marcador") { rep.buscar(ms); alCerrar() }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Iconos.Marcador, null, Modifier.size(20.dp), tint = Paleta.Primario)
                        Spacer(Modifier.width(12.dp))
                        Text("Marcador ${i + 1}", Modifier.weight(1f), fontSize = 16.sp)
                        Text(formatearTiempo(ms), fontSize = 15.sp, color = Paleta.TextoSec)
                        IconButton(onClick = { Marcadores.quitar(cancionId, ms) }) { Icon(Iconos.Borrar, "Quitar el marcador ${i + 1}", tint = Paleta.TextoSec) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = alCerrar) { Text("Cerrar") } },
    )
}

@Composable
private fun DialogoTemporizador(restanteMs: Long, finPista: Boolean, canciones: Int, alElegir: (Int) -> Unit, alCanciones: (Int) -> Unit, alCerrar: () -> Unit) {
    val activo = restanteMs > 0 || finPista || canciones > 0
    val estado = when {
        restanteMs > 0 -> " · ${formatearTiempo(restanteMs)} restante"
        canciones > 1 -> " · quedan $canciones canciones"
        canciones == 1 -> " · al acabar esta canción"
        else -> ""
    }
    Dialogo(
        onDismissRequest = alCerrar, containerColor = Paleta.Elevada,
        title = { Text("Temporizador$estado") },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                @Composable
                fun opcion(texto: String, valor: Int, marcada: Boolean = false, porCanciones: Boolean = false) {
                    Row(Modifier.fillMaxWidth().clickable { if (porCanciones) alCanciones(valor) else alElegir(valor) }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(texto, Modifier.weight(1f), fontSize = 16.sp, color = if (marcada) Paleta.Primario else Paleta.Texto)
                        if (marcada) Icon(Iconos.Check, "Activo", tint = Paleta.Primario)
                    }
                }
                opcion("Desactivado", 0, !activo)
                listOf(15 to "15 minutos", 30 to "30 minutos", 45 to "45 minutos", 60 to "1 hora", 90 to "1,5 horas").forEach { (m, t) -> opcion(t, m) }
                opcion("Fin de la pista actual", -1, finPista && canciones <= 1)
                // Por canciones: cuenta la que suena; al llegar a la última, para al acabarla.
                listOf(2, 3, 5, 10).forEach { n -> opcion("Al acabar $n canciones", n, porCanciones = true, marcada = canciones == n) }
            }
        },
        confirmButton = { TextButton(onClick = alCerrar) { Text("Cerrar") } },
    )
}

@Composable
private fun DialogoBuscarLetra(c: Cancion, rep: ReproductorViewModel, alEscribir: () -> Unit, alCerrar: () -> Unit) {
    val ctx = LocalContext.current
    val buscando by rep.buscandoLetra.collectAsState()
    val mensaje by rep.mensajeLetra.collectAsState()
    val letra by rep.letra.collectAsState()
    // Si la búsqueda automática encontró la letra, se cierra sola.
    LaunchedEffect(letra) { if (letra != null && mensaje == null && !buscando) { rep.descartarMensajeLetra() } }
    fun abrir(url: String) { try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {} }
    val consulta = Uri.encode("${c.artista} ${c.titulo}")
    Dialogo(
        onDismissRequest = { rep.descartarMensajeLetra(); alCerrar() }, containerColor = Paleta.Elevada, title = { Text("Buscar letra") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("«${c.titulo}» · ${c.artista}", color = Paleta.TextoSec, fontSize = 13.sp)
                Button(
                    onClick = { rep.buscarLetraEnLinea() }, enabled = !buscando, modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Paleta.Primario, contentColor = Paleta.SobrePrimario),
                ) { Text(if (buscando) "Buscando…" else "Buscar automáticamente", fontWeight = FontWeight.Bold) }
                if (buscando) BarraProgreso(Modifier.fillMaxWidth(), color = Paleta.Primario, trackColor = Paleta.Borde)
                mensaje?.let { Text(it, color = Paleta.Error, fontSize = 13.sp) }
                Text("Se prueba lrclib.net (título, artista, álbum y duración), NetEase Cloud Music y lyrics.ovh (artista y título), y se usa la primera sincronizada: al pulsar el botón o, con la búsqueda automática activada, la primera vez que suena la canción.", fontSize = 11.sp, color = Paleta.TextoSec)
                HorizontalDivider(color = Paleta.Borde)
                Text("Genius no permite descargar letras sin licencia: se abre en el navegador para que la leas o copies.", fontSize = 11.sp, color = Paleta.TextoSec)
                BotonContorno(onClick = { abrir("https://genius.com/search?q=$consulta") }, Modifier.fillMaxWidth()) { Text("Abrir en Genius") }
                BotonContorno(onClick = { abrir("https://www.google.com/search?q=" + Uri.encode("letra ${c.artista} ${c.titulo}")) }, Modifier.fillMaxWidth()) { Text("Buscar la letra en la web") }
                TextButton(onClick = alEscribir, Modifier.fillMaxWidth()) { Text("Escribir o pegar la letra y sincronizarla", color = Paleta.Secundario) }
            }
        },
        confirmButton = { TextButton(onClick = { rep.descartarMensajeLetra(); alCerrar() }) { Text("Cerrar") } },
    )
}

/**
 * Las colas guardadas, en fila: tocar otra la pone a sonar donde se quedó; tocar la activa abre su menú (renombrar,
 * borrar). «Nueva» empieza otra cola con la canción que suena, sin cortarla.
 */
@Composable
private fun SelectorColas(e: EstadoReproductor, rep: ReproductorViewModel) {
    val v = Colas.estado
    var menu by remember { mutableStateOf(false) }
    var renombrando by remember { mutableStateOf(false) }
    LazyRow(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(v.colas, key = { it.id }) { cola ->
            val activa = cola.id == v.activa
            val n = if (activa) e.cola.size else cola.ids.size
            Box {
                ChipFiltro("${cola.nombre} · $n", activa, if (activa) Iconos.ColaMusica else null) {
                    if (activa) menu = true else rep.cambiarACola(cola.id)
                }
                if (activa) Menu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text("Renombrar") }, leadingIcon = { Icon(Iconos.Editar, null) }, onClick = { menu = false; renombrando = true })
                    if (v.colas.size > 1) DropdownMenuItem(
                        text = { Text("Borrar esta cola", color = Paleta.Error) }, leadingIcon = { Icon(Iconos.Borrar, null, tint = Paleta.Error) },
                        onClick = { menu = false; rep.borrarCola(cola.id) },
                    )
                }
            }
        }
        if (v.caben && e.actual != null) item(key = "nueva") { ChipFiltro("Nueva", false, Iconos.ColaNueva) { rep.colaNuevaDesdeActual() } }
    }
    if (renombrando) {
        var nombre by remember { mutableStateOf(v.actual.nombre) }
        Dialogo(
            onDismissRequest = { renombrando = false }, containerColor = Flotantes.Fondo,
            title = { Text("Renombrar la cola") },
            text = { CampoTexto(nombre, { nombre = it.take(30) }, Modifier.fillMaxWidth(), singleLine = true) },
            confirmButton = { TextButton(onClick = { rep.renombrarCola(v.activa, nombre); renombrando = false }, enabled = nombre.isNotBlank()) { Text("Guardar") } },
            dismissButton = { TextButton(onClick = { renombrando = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun VistaCola(e: EstadoReproductor, rep: ReproductorViewModel, alQuitar: (Cancion, Int) -> Unit) {
    val estadoLista = rememberLazyListState()
    val filaPx = with(androidx.compose.ui.platform.LocalDensity.current) { 64.dp.toPx() }
    // Ignis Tube TV: con el mando, al abrir la cola el foco va a la canción que suena (si no, se quedaba sin foco: el
    // botón de la cola ya no está) y cada fila lleva subir y bajar, porque arrastrar no se puede.
    val tele = dev.arranque.musica.tele.Tele.activa
    val focoActual = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) {
        if (e.indice > 0) estadoLista.scrollToItem(e.indice)
        if (tele) {
            androidx.compose.runtime.withFrameNanos { }
            androidx.compose.runtime.withFrameNanos { }
            runCatching { focoActual.requestFocus() }
        }
    }
    val ordenando by rep.ordenando.collectAsState()
    val analisis by rep.analisisCola.collectAsState()
    val mensaje by rep.mensajeCola.collectAsState()
    LaunchedEffect(e.cola.size) { rep.cargarAnalisisCola() }
    Column(Modifier.fillMaxSize()) {
        SelectorColas(e, rep)
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${e.cola.size} canciones · ${formatearDuracionLarga(e.cola.sumOf { it.duracionMs })} de audio local", fontSize = 12.sp, color = Paleta.TextoSec)
            }
            // Ordena lo que queda por tonalidad y tempo para que las mezclas suenen como las de un DJ.
            BotonContorno(onClick = rep::ordenarParaMezclar, enabled = ordenando == null && e.cola.size - e.indice > 2) {
                Icon(Iconos.Orden, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Mezclar")
            }
            Spacer(Modifier.width(8.dp))
            BotonContorno(onClick = rep::limpiarCola, enabled = e.cola.size > 1) { Icon(Iconos.Limpiar, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Limpiar") }
        }
        ordenando?.let { (hechas, total) ->
            Text(
                if (total == 0) "Preparando…" else "Analizando tempo y tonalidad: $hechas de $total (solo la primera vez)",
                Modifier.padding(bottom = 4.dp), fontSize = 12.sp, color = Paleta.Secundario,
            )
            BarraProgreso(progress = { if (total == 0) 0f else hechas / total.toFloat() }, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), color = Paleta.Primario, trackColor = Paleta.Borde)
        }
        if (ordenando == null) mensaje?.let { Text(it, Modifier.padding(bottom = 8.dp), fontSize = 12.sp, color = Paleta.Secundario) }
        val colaSize by rememberUpdatedState(e.cola.size)
        val hapticaCola = androidx.compose.ui.platform.LocalHapticFeedback.current
        LazyColumn(Modifier.fillMaxSize(), state = estadoLista) {
            itemsIndexed(e.cola, key = { i, c -> "${c.id}#${e.cola.take(i).count { it.id == c.id }}" }, contentType = { _, _ -> "cancion-cola" }) { i, c ->
                val actual = i == e.indice
                val posicion by rememberUpdatedState(i)
                var acumulado by remember { mutableFloatStateOf(0f) }
                var arrastrando by remember { mutableStateOf(false) }
                val anim = Animacion.COLA
                // La fila que se arrastra se eleva un poco y sigue al dedo entre saltos de posición.
                val elevacion by androidx.compose.animation.core.animateFloatAsState(if (arrastrando && anim.activa) 1f else 0f, tween(ms(140)), label = "elevar-fila")
                Row(
                    Modifier.then(if (anim.activa && !arrastrando) Modifier.animateItem(fadeInSpec = tween(ms(180)), placementSpec = androidx.compose.animation.core.spring(stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow, visibilityThreshold = androidx.compose.ui.unit.IntOffset.VisibilityThreshold), fadeOutSpec = tween(ms(140))) else Modifier)
                        .zIndex(if (arrastrando) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (arrastrando) acumulado else 0f
                            val s = 1f + 0.02f * elevacion; scaleX = s; scaleY = s
                            shadowElevation = 12f * elevacion; shape = RoundedCornerShape(12.dp); clip = elevacion > 0f
                        }
                        .fillMaxWidth().height(64.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (arrastrando) Paleta.Elevada else if (actual) Paleta.Superficie else Color.Transparent)
                        // En la tele la fila no es un solo botón: con el mando, lo que hay dentro (quitar, subir, bajar) no
                        // se alcanzaba, porque el foco solo salta a lo que está al lado, no a lo que está dentro.
                        .then(if (!tele) Modifier.clickable { rep.saltarA(i) } else Modifier).padding(start = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        Modifier.weight(1f).fillMaxHeight().then(
                            if (tele) Modifier.then(if (actual) Modifier.focusRequester(focoActual) else Modifier)
                                .clip(RoundedCornerShape(10.dp)).clickable { rep.saltarA(i) }
                            else Modifier,
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                    Portada(c.uri, 44.dp, lado = 96)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (actual) Paleta.Primario else Paleta.Texto, fontWeight = if (actual) FontWeight.SemiBold else FontWeight.Normal)
                        // Tempo y tonalidad, si ya se analizaron: «Artista · 128 BPM · 8A».
                        val datos = analisis[c.id]?.let { a -> listOfNotNull(a.bpm?.let { "${it.roundToInt()} BPM" }, a.camelot?.toString()) }.orEmpty()
                        Text((listOf(c.artista) + datos).joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = Paleta.TextoSec)
                    }
                    Text(formatearTiempo(c.duracionMs), fontSize = 12.sp, color = Paleta.TextoSec)
                    if (tele) Spacer(Modifier.width(8.dp))
                    }
                    if (!actual) IconButton(onClick = { alQuitar(c, i); rep.quitarDeCola(i) }) { Icon(Iconos.Cerrar, "Quitar ${c.titulo} de la cola", tint = Paleta.TextoSec) }
                    else Spacer(Modifier.width(48.dp))
                    // En la tele: subir y bajar con el mando.
                    if (tele) {
                        IconButton(onClick = { if (posicion > 0) rep.moverEnCola(posicion, posicion - 1) }, enabled = i > 0) {
                            Icon(Iconos.Arriba, "Subir ${c.titulo}", tint = Paleta.TextoSec)
                        }
                        IconButton(onClick = { if (posicion < colaSize - 1) rep.moverEnCola(posicion, posicion + 1) }, enabled = i < e.cola.lastIndex) {
                            Icon(Iconos.Arriba, "Bajar ${c.titulo}", Modifier.rotate(180f), tint = Paleta.TextoSec)
                        }
                    }
                    // Asa: mantener pulsado y arrastrar para reordenar.
                    else Box(
                        Modifier.size(48.dp).semantics { contentDescription = "Reordenar ${c.titulo}: mantén pulsado y arrastra" }
                            .pointerInput(Unit) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { arrastrando = true; acumulado = 0f; hapticaCola.vibrar(HapticFeedbackType.LongPress) },
                                    onDragEnd = { acumulado = 0f; arrastrando = false }, onDragCancel = { acumulado = 0f; arrastrando = false },
                                ) { cambio, delta ->
                                    cambio.consume()
                                    acumulado += delta.y
                                    val ultimo = colaSize - 1
                                    if (acumulado > filaPx * 0.6f && posicion < ultimo) { rep.moverEnCola(posicion, posicion + 1); acumulado -= filaPx; hapticaCola.vibrar(HapticFeedbackType.SegmentTick) }
                                    else if (acumulado < -filaPx * 0.6f && posicion > 0) { rep.moverEnCola(posicion, posicion - 1); acumulado += filaPx; hapticaCola.vibrar(HapticFeedbackType.SegmentTick) }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Iconos.Arrastrar, null, tint = Paleta.TextoSec) }
                }
            }
        }
    }
}

/** Velocidad de reproducción de 0,5× a 2×; el tono no cambia. Útil para audiolibros, podcasts o para estudiar un pasaje. */
@Composable
private fun DialogoVelocidad(velocidad: Float, alCambiar: (Float) -> Unit, alCerrar: () -> Unit) {
    Dialogo(
        onDismissRequest = alCerrar, containerColor = Paleta.Elevada, title = { Text("Velocidad de reproducción") },
        text = {
            Column {
                Text("${"%.2f".format(velocidad).trimEnd('0').trimEnd(',', '.')}×", fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope)
                Deslizador(
                    velocidad, alCambiar, valueRange = 0.5f..2f,
                    colors = SliderDefaults.colors(thumbColor = Paleta.Primario, activeTrackColor = Paleta.Primario, inactiveTrackColor = Paleta.Borde),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(0.75f, 1f, 1.25f, 1.5f, 2f).size) { i ->
                        val v = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)[i]
                        ChipFiltro("${v}×".replace(".0×", "×"), kotlin.math.abs(velocidad - v) < 0.01f) { alCambiar(v) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = alCerrar) { Text("Listo") } },
        dismissButton = { TextButton(onClick = { alCambiar(1f) }) { Text("Restablecer") } },
    )
}
