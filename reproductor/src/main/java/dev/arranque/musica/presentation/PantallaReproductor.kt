package dev.arranque.musica.presentation

import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.escena.BotonTemporizador
import dev.arranque.musica.escena.BotonVideoEntero
import dev.arranque.musica.escena.CabeceraCentrada
import dev.arranque.musica.escena.MarcoReproductor
import dev.arranque.musica.escena.PrimeraPantalla
import dev.arranque.musica.escena.RotuloOrigen
import dev.arranque.musica.escena.conTemporizador
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.Repetir
import dev.arranque.musica.domain.formatearDuracionLarga
import dev.arranque.musica.domain.formatearTiempo
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.unit.Velocity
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
    // Con lo que se esté viendo (portada, vídeo, versos o letra entera), en los tres estilos.
    if (Ajustes.pantallaEncendidaLetra && e.reproduciendo) PantallaEncendida()
    val horizontal = androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    var sub by rememberSaveable { mutableStateOf(SubVista.PRINCIPAL) }
    val letraActual by rep.letra.collectAsState()
    val formas = rememberSaveable(saver = FormasLetra.Guardar) { FormasLetra() }
    val letraVisible = formas.abierta
    val conVersos = puedeHaberVersos(rep) && !dev.arranque.musica.tele.Tele.activa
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
    /** El dedo baja (o sube) el reproductor para cerrarlo; si empezó arriba del todo, lo que baja es la cabecera. */
    fun bajar(d: Float) {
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
    fun soltar() {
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
    }
    // La pantalla principal es una lista (las tarjetas van debajo): lo que ella no usa al tirar hacia abajo cierra el reproductor.
    val arrastre by rememberUpdatedState(::bajar)
    val alSoltar by rememberUpdatedState(::soltar)
    val cierre = remember {
        object : NestedScrollConnection {
            private val enPrincipal get() = subActualState == SubVista.PRINCIPAL && !dev.arranque.musica.tele.Tele.activa
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!enPrincipal || source != NestedScrollSource.UserInput || available.y >= 0f || desplazamiento.value <= 0f) return Offset.Zero
                arrastre(available.y)
                return Offset(0f, available.y)
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (!enPrincipal || source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                arrastre(available.y)
                return Offset(0f, available.y)
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!enPrincipal || (desplazamiento.value <= 0f && arrastreArriba <= 0f)) return Velocity.Zero
                alSoltar()
                return available
            }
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
                if (dev.arranque.musica.tele.Tele.activa) Accion("Salida de audio", Iconos.Altavoz) { dialogoSalida = true } else null,
                Accion("Buscar o escribir letra", Iconos.Letra) { dialogoBuscarLetra = true },
                if (Ajustes.versoEnVivo && !dev.arranque.musica.tele.Tele.activa && letraActual?.sincronizada == true)
                    Accion(if (Ajustes.versosVisibles) "Ocultar los versos del reproductor" else "Mostrar los versos en el reproductor", Iconos.Letra) { Ajustes.fijarVersosVisibles(!Ajustes.versosVisibles) }
                else null,
                if (Ajustes.sitios.isNotEmpty() && !dev.arranque.musica.tele.Tele.activa) Accion("Devolver la letra a su sitio", Iconos.Letra) { Ajustes.olvidarSitios() } else null,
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
            .nestedScroll(cierre)
            .pointerInput(Unit) {
                // Dónde empieza cada gesto, aunque luego se lo quede la lista.
                awaitEachGesture {
                    val dedo = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    inicioArriba = dedo.position.y < zonaSuperior
                    arrastreArriba = 0f
                    umbralCierre.reiniciar()
                }
            }
            .pointerInput(Unit) {
                // Deslizar hacia abajo cierra el reproductor (solo en la vista principal sin letra).
                detectVerticalDragGestures(
                    onDragStart = {
                        inicioArriba = it.y < zonaSuperior
                        arrastreArriba = 0f
                        umbralCierre.reiniciar()
                    },
                    onDragEnd = { alSoltar() },
                    onDragCancel = {
                        inicioArriba = false; arrastreArriba = 0f
                        if (!cerrandoPorGesto && desplazamiento.value > 0f) {
                            ambito.launch { desplazamiento.animateTo(0f, androidx.compose.animation.core.spring()) }
                        }
                    },
                ) { _, d -> arrastre(d) }
            },
        color = Paleta.Lienzo,
    ) {
        Box(Modifier.fillMaxSize().background(Paleta.Lienzo)) {
            // En Escena, la cola y el ecualizador van sobre el gris plano; la portada difuminada es de los otros estilos.
            if (!esEscena || dev.arranque.musica.tele.Tele.activa) FondoDesenfocado(c.uri, fondo)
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
                // Ignis Tube TV: su propio reproductor, hecho para el mando, en los tres estilos.
                SubVista.PRINCIPAL -> if (dev.arranque.musica.tele.Tele.activa) dev.arranque.musica.tele.ReproductorTele(
                    c, e, rep, letraVisible, alCola = { sub = SubVista.COLA }, alArtista = { onArtista(c) },
                    alMenu = { menuPrincipal() }, alLetra = { formas.dar(PasoLetra.SIGUIENTE, false) },
                ) { LetraEnPantalla(c, e, rep, { dialogoBuscarLetra = true }, { escribirLetra = true; sub = SubVista.SINCRONIZAR }) }
                // En el móvil, la primera pantalla de cada estilo y, al bajar, las mismas tarjetas en los tres.
                else {
                    val letra: @Composable (Boolean, androidx.compose.ui.unit.Dp) -> Unit = { compacta, margen ->
                        LetraEnPantalla(c, e, rep, { dialogoBuscarLetra = true }, { escribirLetra = true; sub = SubVista.SINCRONIZAR }, compacta, margen)
                    }
                    MarcoReproductor(
                        c, e, rep, letraVisible, alLetra = { formas.dar(it, conVersos) }, alCola = { sub = SubVista.COLA }, alArtista = { onArtista(c) },
                        alBuscarLetra = { dialogoBuscarLetra = true }, letra = { letra(false, 24.dp) },
                    ) { pantalla ->
                        if (esEscena) dev.arranque.musica.escena.ReproductorEscena(
                            c, e, rep, pantalla, alCerrar = { rep.abrirReproductor(false) }, alCola = { sub = SubVista.COLA }, alArtista = { onArtista(c) },
                            alMenu = { menuPrincipal() }, alSalida = { dialogoSalida = true }, alTemporizador = { dialogoTemporizador = true },
                            alLetra = { formas.dar(it, conVersos) }, barraVisible = barraVisible, alBarra = { barraVisible = it; toques++ }, letra = letra,
                        )
                        else Principal(
                            c, e, rep, pantalla, barraVisible, horizontal, compartirPortada = !cerrandoPorGesto,
                            alCerrar = { rep.abrirReproductor(false) }, alCola = { sub = SubVista.COLA }, alArtista = { onArtista(c) },
                            alMenu = { menuPrincipal() }, alTemporizador = { dialogoTemporizador = true },
                            alLetra = { formas.dar(it, conVersos) }, alSalida = { dialogoSalida = true },
                            alBarra = { barraVisible = it; toques++ }, letra = letra,
                        )
                    }
                }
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
                    rep.guardarLetra(texto); formas.dar(PasoLetra.ABRIR, conVersos); sub = SubVista.PRINCIPAL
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
        } else Box(Modifier.fillMaxSize().then(if (esPrisma) Modifier.background(Paleta.Lienzo) else Modifier.background(respaldo)))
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
    c: Cancion, e: EstadoReproductor, rep: ReproductorViewModel, pantalla: PrimeraPantalla, barraVisible: Boolean, horizontal: Boolean, compartirPortada: Boolean,
    alCerrar: () -> Unit, alCola: () -> Unit, alArtista: () -> Unit, alMenu: () -> Unit, alTemporizador: () -> Unit, alLetra: (PasoLetra) -> Unit, alSalida: () -> Unit,
    alBarra: (Boolean) -> Unit, letra: @Composable (compacta: Boolean, margen: androidx.compose.ui.unit.Dp) -> Unit,
) {
    val letraVisible = pantalla.letraEncima
    val alCompartir = pantalla.alCompartir
    // El videoclip va debajo de la portada, que se funde cuando ya se ve; con la letra abierta se queda atenuado detrás.
    val videoclip = pantalla.videoclip
    var conVideo by remember { mutableStateOf(false) }
    val portada by androidx.compose.animation.core.animateFloatAsState(if (conVideo) 0f else 1f, tween(500), label = "portada-sobre-video")
    val velo by androidx.compose.animation.core.animateFloatAsState(if (letraVisible && !Ajustes.letraSinFondo) 0.78f else 0f, tween(ms(220)), label = "velo-video")
    // En horizontal, a un lado (como la portada) o llenando la pantalla: se cambia con el botón que va sobre el propio vídeo.
    val aFondo = horizontal && Ajustes.videoDeFondo
    // Sin fondo solo si detrás hay una imagen; sobre el fondo de la app, la letra va con los colores del tema.
    val suelta = Ajustes.letraSinFondo && (conVideo || aFondo)
    val conSuelta: @Composable (@Composable () -> Unit) -> Unit = { x -> androidx.compose.runtime.CompositionLocalProvider(LocalLetraSuelta provides suelta, content = x) }
    val video: @Composable (Modifier) -> Unit = { m ->
        Box(m) {
            // Sin videoclip, lo que llena la pantalla es la portada.
            if (aFondo) PortadaLlena(c.uri, Modifier.fillMaxSize())
            dev.arranque.musica.escena.CapaVideoclip(c, e, rep, videoclip, entero = aFondo && Ajustes.videoEntero) { conVideo = it }
            Box(Modifier.fillMaxSize().drawBehind { if (conVideo || aFondo) drawRect(Paleta.Lienzo, alpha = velo) })
        }
    }
    // El vidrio de Cristal difumina lo de este reproductor (el vídeo o la portada), no la pantalla que hay debajo.
    val fuente = rememberHazeState()
    val fuenteVidrio = if (esCristal) Modifier.hazeSource(fuente) else Modifier
    val conVidrio: @Composable (@Composable () -> Unit) -> Unit = { contenido ->
        if (esCristal) androidx.compose.runtime.CompositionLocalProvider(LocalVidrio provides fuente, content = contenido) else contenido()
    }
    if (horizontal) Box(Modifier.fillMaxSize()) {
        // Siempre en el mismo sitio del árbol: al cambiar de tamaño sigue el mismo reproductor de vídeo, sin volver a cargar.
        video(
            (if (aFondo) Modifier.fillMaxSize()
            else Modifier.fillMaxHeight().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp, vertical = 8.dp).aspectRatio(1f, matchHeightConstraintsFirst = true).clip(RoundedCornerShape(20.dp)))
                .then(fuenteVidrio),
        )
        if (aFondo) PrincipalSobreVideo(c, e, rep, videoclip != null, letraVisible, barraVisible, alBarra, conVidrio, alCerrar, alCola, alArtista, alMenu, alTemporizador, alCompartir, alLetra, alSalida) { conSuelta { LetraConHoja { letra(!ventanaAlta(), 44.dp) } } }
        // Apaisado: portada (o letra) a la izquierda y todos los controles a la derecha, sin que nada se salga de la pantalla.
        else Row(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Box(Modifier.fillMaxHeight().aspectRatio(1f).clip(RoundedCornerShape(20.dp))) {
                AnimatedContent(letraVisible, fuenteVidrio, transitionSpec = { fadeIn(tween(ms(180))) togetherWith fadeOut(tween(ms(120))) }, label = "portada-letra-h") { conLetra ->
                    if (!conLetra) PortadaLlena(c.uri, Modifier.fillMaxSize().graphicsLayer { alpha = portada }.then(if (compartirPortada && Animacion.MINI_A_COMPLETO.activa) Modifier.compartido("portada-reproductor") else Modifier))
                    else Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (suelta) 0f else 0.35f)).quitarDeslizando { alLetra(PasoLetra.CERRAR) }) { conSuelta { LetraConHoja { letra(false, 44.dp) } } }
                }
                if (!letraVisible) Box(Modifier.fillMaxSize().padding(12.dp)) { conVidrio { VersoMovible(rep, alAbrir = { alLetra(PasoLetra.ABRIR) }) } }
                if (!letraVisible) BotonSobreImagen(Iconos.Ampliar, "Poner el vídeo de fondo", Modifier.align(Alignment.TopEnd).padding(10.dp)) { Ajustes.fijarVideoDeFondo(true) }
            }
            // Cuatro filas que se reparten la altura disponible: título y accesos, progreso, botones, y volumen con extras.
            androidx.compose.runtime.CompositionLocalProvider(LocalControlesTransparentes provides Paleta.Texto.takeIf { Ajustes.controlesTransparentes }) {
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                // Los iconos, arriba; el título, debajo: entre ellos no cabía y se cortaba.
                Column(Modifier.fillMaxWidth()) {
                CabeceraCentrada(
                    Modifier.fillMaxWidth().height(48.dp),
                    izquierda = {
                        IconButton(onClick = alCerrar) { Icon(Iconos.Abajo, "Minimizar el reproductor") }
                        BotonTemporizador(e, alTemporizador)
                    },
                    derecha = {
                        IconButton(onClick = alCola) { Icon(Iconos.ColaMusica, "Cola de reproducción") }
                        IconButton(onClick = alMenu) { Icon(Iconos.Mas3, "Más opciones") }
                    },
                ) { RotuloOrigen(e, rep) }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BotonCompartir(LocalContentColor.current, alCompartir)
                Column(Modifier.weight(1f)) {
                TextoCambiante(c, Modifier.fillMaxWidth()) { cc ->
                    Text(
                        cc.titulo, Modifier.fillMaxWidth().marquesina(),
                        fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
                    )
                }
                Text(c.artista, Modifier.fillMaxWidth().clickable(onClickLabel = "Ir al artista", role = Role.Button, onClick = alArtista).marquesina(), fontSize = 14.sp, color = Paleta.TextoSec, maxLines = 1, softWrap = false, textAlign = TextAlign.Center)
                }
                val favs by rep.favoritos.collectAsState()
                BotonFavorito(c.id in favs, LocalContentColor.current) { rep.alternarFavorito(c.id) }
                }
                }
                Barra(e, rep, e.infoAudio)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    BotonAncho(Modifier.weight(1f), Iconos.Anterior, "Anterior", false, rep::anterior, 48.dp)
                    BotonAncho(Modifier.weight(1.5f), if (e.reproduciendo) Iconos.Pausa else Iconos.Reproducir, if (e.reproduciendo) "Pausa" else "Reproducir", true, rep::alternar, 48.dp)
                    BotonAncho(Modifier.weight(1f), Iconos.Siguiente, "Siguiente", false, rep::siguiente, 48.dp)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BotonCuadrado(Iconos.Letra, textoBotonLetra(rep, letraVisible), letraVisible || hayVersoEnVivo(rep)) { alLetra(PasoLetra.SIGUIENTE) }
                    ControlVolumen(Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        BotonGrupo(Iconos.Aleatorio, "Aleatorio", e.aleatorio, rep::aleatorio, RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp, topEnd = 8.dp, bottomEnd = 8.dp))
                        BotonGrupo(if (e.repetir == Repetir.UNA) Iconos.RepetirUna else Iconos.Repetir, "Repetir", e.repetir != Repetir.NO, rep::repetir, RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 28.dp, bottomEnd = 28.dp))
                    }
                    BotonSalida(e, alSalida)
                }
            }
            }
        }
    }
    if (horizontal) return
    // Cristal: el videoclip llena la pantalla y los controles flotan en un panel de vidrio. Material: en el sitio de la portada,
    // fundido hacia el fondo como ella. Con los controles transparentes, llena la pantalla en los dos y no hay panel.
    val libres = Ajustes.controlesTransparentes
    val llena = esCristal || libres
    // Prisma: la portada también va a sangre, así que el panel de cristal está siempre.
    val prisma = esPrisma && !libres
    val aSangre = llena && (conVideo || prisma)
    var altoPanel by remember { mutableIntStateOf(0) }
    // En blanco sobre el vídeo; sobre el fondo de la app o la letra (del color del tema), con el del texto.
    val sobreVideo = aSangre && (!letraVisible || suelta)
    val colorLibre = if (!libres) null else if (sobreVideo) Color.White else Paleta.Texto
    val margenPanel by androidx.compose.animation.core.animateDpAsState(if (aSangre) (if (prisma) Rejilla.xs else 10.dp) else 0.dp, tween(ms(300)), label = "margen-panel")
    // Un toque en la imagen esconde o devuelve la cabecera, como en Escena.
    val tocarImagen by rememberUpdatedState { alBarra(!barraVisible) }
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { tocarImagen() } }) {
    if (llena) video(Modifier.fillMaxSize().then(fuenteVidrio))
    if (prisma && !letraVisible) PortadaPrisma(
        c.uri, with(LocalDensity.current) { altoPanel.toDp() }, Modifier.fillMaxSize().graphicsLayer { alpha = portada }.then(fuenteVidrio),
        if (compartirPortada && Animacion.MINI_A_COMPLETO.activa) Modifier.compartido("portada-reproductor") else Modifier,
    )
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (!llena) video(Modifier.fillMaxSize().fundirAbajo())
            AnimatedContent(letraVisible, fuenteVidrio, transitionSpec = { fadeIn(tween(ms(180))) togetherWith fadeOut(tween(ms(120))) }, label = "portada-letra") { conLetra ->
            if (!conLetra && prisma) Box(Modifier.fillMaxSize())
            else if (!conLetra) {
                // Portada a sangre, difuminada hacia el fondo por abajo.
                PortadaLlena(
                    c.uri,
                    Modifier.fillMaxSize().graphicsLayer { alpha = portada }
                        .then(if (compartirPortada && Animacion.MINI_A_COMPLETO.activa) Modifier.compartido("portada-reproductor") else Modifier).fundirAbajo(),
                )
            } else {
                Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 64.dp).quitarDeslizando { alLetra(PasoLetra.CERRAR) }) { conSuelta { LetraConHoja { letra(false, 44.dp) } } }
            }
            }
            if (!letraVisible) Box(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)) { conVidrio { VersoMovible(rep, alAbrir = { alLetra(PasoLetra.ABRIR) }) } }
            // Cabecera con velo oscuro detrás: se lee bien sobre cualquier portada o letra, también las claras.
            androidx.compose.animation.AnimatedVisibility(barraVisible, enter = fadeIn(tween(ms(180))) + slideInVertically(tween(ms(220))) { -it }, exit = fadeOut(tween(ms(160))) + slideOutVertically(tween(ms(200))) { -it }) {
            if (prisma) conVidrio {
                CabeceraPrisma(e, rep, Modifier.statusBarsPadding().padding(Rejilla.xs), alCerrar, alTemporizador, alMenu)
            }
            else androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Color.White) {
            CabeceraCentrada(
                Modifier.fillMaxWidth()
                    .background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.7f), 0.65f to Color.Black.copy(alpha = 0.5f), 1f to Color.Transparent))
                    .statusBarsPadding().height(72.dp).padding(horizontal = 4.dp),
                izquierda = {
                    IconButton(onClick = alCerrar) { Icon(Iconos.Abajo, "Minimizar el reproductor") }
                    BotonTemporizador(e, alTemporizador)
                },
                derecha = {
                    IconButton(onClick = alCola) { Icon(Iconos.ColaMusica, "Cola de reproducción") }
                    IconButton(onClick = alMenu) { Icon(Iconos.Mas3, "Más opciones") }
                },
            ) { RotuloOrigen(e, rep) }
            }
            }
        }
        Box(Modifier.onSizeChanged { altoPanel = it.height }.padding(horizontal = margenPanel).padding(bottom = margenPanel)) {
            androidx.compose.animation.AnimatedVisibility(aSangre && !libres, Modifier.matchParentSize(), enter = fadeIn(tween(ms(300))), exit = fadeOut(tween(ms(200)))) {
                conVidrio { Box(Modifier.fillMaxSize().vidrio(if (prisma) Curvas.flotante else RoundedCornerShape(36.dp))) }
            }
            androidx.compose.runtime.CompositionLocalProvider(LocalControlesTransparentes provides colorLibre, LocalContentColor provides (colorLibre ?: LocalContentColor.current)) {
                Box((if (libres && sobreVideo) Modifier.sombraDelContenido() else Modifier).padding(top = margenPanel * (if (prisma) 2f else 1.6f))) {
                    if (esPrisma) ControlesPrisma(c, e, rep, letraVisible, alArtista, alCompartir, alLetra, alSalida, alCola)
                    else ControlesPrincipal(c, e, rep, letraVisible, alArtista, alCompartir, alLetra, alSalida)
                }
            }
        }
    }
    }
}

/**
 * La portada de Prisma, a sangre desde arriba hasta detrás del panel, que la dobla en su borde. De ahí abajo sigue su reflejo: así
 * detrás del cristal no hay ningún corte, y la portada se ve más entera que estirada a toda la pantalla.
 */
@Composable
private fun PortadaPrisma(uri: String?, panel: androidx.compose.ui.unit.Dp, modifier: Modifier, imagen: Modifier) = BoxWithConstraints(modifier.clipToBounds()) {
    val resto = (panel - Rejilla.xl).coerceIn(0.dp, maxHeight / 2)
    val alto = maxHeight - resto
    PortadaLlena(uri, Modifier.fillMaxWidth().height(alto).then(imagen), encajar = false)
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(resto).clipToBounds(), contentAlignment = Alignment.TopCenter) {
        PortadaLlena(uri, Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true).height(alto).graphicsLayer { scaleY = -1f }, encajar = false)
    }
}

/** La cabecera de Prisma: de cristal y con lo justo. El temporizador solo sale cuando está puesto (se pone en «Más opciones»). */
@Composable
private fun CabeceraPrisma(e: EstadoReproductor, rep: ReproductorViewModel, modifier: Modifier, alCerrar: () -> Unit, alTemporizador: () -> Unit, alMenu: () -> Unit) = CabeceraCentrada(
    modifier.fillMaxWidth().height(56.dp).vidrio(CircleShape).padding(horizontal = 4.dp),
    izquierda = { IconButton(onClick = alCerrar) { Icon(Iconos.Abajo, "Minimizar el reproductor") } },
    derecha = {
        if (e.conTemporizador) BotonTemporizador(e, alTemporizador)
        IconButton(onClick = alMenu) { Icon(Iconos.Mas3, "Más opciones") }
    },
) { RotuloOrigen(e, rep) }

/**
 * Los controles de Prisma en vertical, de más a menos: la canción, por dónde va, los botones (reproducir, el único con color) y,
 * abajo y más apagado, lo que se usa de vez en cuando.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ControlesPrisma(
    c: Cancion, e: EstadoReproductor, rep: ReproductorViewModel, letraVisible: Boolean, alArtista: () -> Unit, alCompartir: () -> Unit, alLetra: (PasoLetra) -> Unit, alSalida: () -> Unit, alCola: () -> Unit,
) {
    val favs by rep.favoritos.collectAsState()
    val apagado = LocalControlesTransparentes.current?.copy(alpha = 0.85f) ?: Paleta.TextoSec
    Column(Modifier.padding(horizontal = Rejilla.s)) {
        Row(Modifier.padding(start = Rejilla.xs), verticalAlignment = Alignment.CenterVertically) {
            TextoCambiante(c, Modifier.weight(1f)) { cc ->
                Column {
                    Text(cc.titulo, Modifier.marquesina(), fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    Text(cc.artista, Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = "Ir al artista", role = Role.Button, onClick = alArtista), fontSize = 16.sp, color = apagado, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            BotonFavorito(c.id in favs, LocalControlesTransparentes.current ?: Paleta.Texto) { rep.alternarFavorito(c.id) }
        }
        Barra(e, rep, e.infoAudio, conCaja = false)
        Row(Modifier.fillMaxWidth().padding(top = Rejilla.xs), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            BotonGrupo(Iconos.Aleatorio, "Aleatorio", e.aleatorio, rep::aleatorio, CircleShape)
            BotonAncho(Modifier.width(56.dp), Iconos.Anterior, "Anterior", false, rep::anterior, 48.dp)
            BotonAncho(Modifier.width(64.dp), if (e.reproduciendo) Iconos.Pausa else Iconos.Reproducir, if (e.reproduciendo) "Pausa" else "Reproducir", true, rep::alternar)
            BotonAncho(Modifier.width(56.dp), Iconos.Siguiente, "Siguiente", false, rep::siguiente, 48.dp)
            BotonGrupo(if (e.repetir == Repetir.UNA) Iconos.RepetirUna else Iconos.Repetir, "Repetir", e.repetir != Repetir.NO, rep::repetir, CircleShape)
        }
        Row(Modifier.fillMaxWidth().padding(top = Rejilla.xs, bottom = Rejilla.xs), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            BotonCuadrado(Iconos.Letra, textoBotonLetra(rep, letraVisible), letraVisible || hayVersoEnVivo(rep)) { alLetra(PasoLetra.SIGUIENTE) }
            BotonSalida(e, alSalida)
            BotonCompartir(apagado, alCompartir)
            IconButton(onClick = alCola) { Icon(Iconos.ColaMusica, "Cola de reproducción", tint = apagado) }
        }
    }
}

/** Difuminado hacia el fondo por abajo. */
private fun Modifier.fundirAbajo(): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(Brush.verticalGradient(0.62f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
    }

/** Botón redondo y oscuro para poner encima de una imagen: se ve sobre cualquiera. */
@Composable
internal fun BotonSobreImagen(icono: androidx.compose.ui.graphics.vector.ImageVector, descripcion: String, modifier: Modifier, alPulsar: () -> Unit) {
    Box(
        modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)).clickable(role = Role.Button, onClick = alPulsar).semantics { contentDescription = descripcion },
        contentAlignment = Alignment.Center,
    ) { Icon(icono, null, Modifier.size(24.dp), tint = Color.White) }
}

/**
 * Material y Cristal en horizontal con el vídeo (o la portada) llenando la pantalla: los accesos arriba, la letra o el verso
 * en medio y los controles abajo; en Cristal, sobre un panel de vidrio, y en Material, sobre el fondo de la app fundido.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun PrincipalSobreVideo(
    c: Cancion, e: EstadoReproductor, rep: ReproductorViewModel, hayVideoclip: Boolean, letraVisible: Boolean, barraVisible: Boolean, alBarra: (Boolean) -> Unit, conVidrio: @Composable (@Composable () -> Unit) -> Unit,
    alCerrar: () -> Unit, alCola: () -> Unit, alArtista: () -> Unit, alMenu: () -> Unit, alTemporizador: () -> Unit, alCompartir: () -> Unit,
    alLetra: (PasoLetra) -> Unit, alSalida: () -> Unit, letra: @Composable () -> Unit,
) {
    val favs by rep.favoritos.collectAsState()
    // Un toque en la pantalla esconde los controles y la cabecera; otro los devuelve.
    var controles by rememberSaveable { mutableStateOf(true) }
    val tocar by rememberUpdatedState { controles = !controles; alBarra(controles) }
    val libres = Ajustes.controlesTransparentes
    // Con la letra abierta el vídeo se atenúa con el color del tema (claro en el claro): ahí va el del texto, sin sombra.
    val letraTapa = letraVisible && !Ajustes.letraSinFondo
    val colorLibre = if (!libres) null else if (letraTapa) Paleta.Texto else Color.White
    val veloArriba by androidx.compose.animation.core.animateFloatAsState(if (barraVisible) 0.55f else 0.15f, tween(ms(260)), label = "velo-cabecera")
    val presencia by androidx.compose.animation.core.animateFloatAsState(if (controles) 1f else 0f, tween(ms(260)), label = "controles")
    Box(
        Modifier.fillMaxSize().then(if (esPrisma && !libres) Modifier else Modifier.background(Brush.verticalGradient(0f to Color.Black.copy(alpha = veloArriba), 0.3f to Color.Transparent)))
            .alMoverRaton { controles = true; alBarra(true) }.pointerInput(Unit) { detectTapGestures { tocar() } },
    ) {
        if (!esCristal && !libres) Box(Modifier.fillMaxSize().graphicsLayer { alpha = presencia }.background(Brush.verticalGradient(0.35f to Color.Transparent, 0.68f to Paleta.Lienzo.copy(alpha = 0.82f), 1f to Paleta.Lienzo)))
        Column(Modifier.fillMaxSize().zonaSeguraCentrada().padding(horizontal = 12.dp).padding(bottom = 4.dp)) {
            // En Prisma la cabecera va en su cristal, con los colores del tema, y no necesita un velo.
            val enCristal = esPrisma && !libres
            androidx.compose.runtime.CompositionLocalProvider(LocalContentColor provides if (enCristal) Paleta.Texto else Color.White) {
                // Se esconde sola, como en vertical, y vuelve deslizando hacia abajo desde arriba o tocando el vídeo.
                Box(Modifier.fillMaxWidth().height(48.dp)) {
                androidx.compose.animation.AnimatedVisibility(barraVisible, enter = fadeIn(tween(ms(180))) + slideInVertically(tween(ms(220))) { -it }, exit = fadeOut(tween(ms(160))) + slideOutVertically(tween(ms(200))) { -it }) {
                conVidrio { CabeceraCentrada(
                    Modifier.fillMaxSize().then(if (enCristal) Modifier.vidrio(CircleShape) else Modifier),
                    izquierda = {
                        IconButton(onClick = alCerrar) { Icon(Iconos.Abajo, "Minimizar el reproductor") }
                        BotonTemporizador(e, alTemporizador)
                        if (hayVideoclip) BotonVideoEntero()
                    },
                    derecha = {
                        IconButton(onClick = { Ajustes.fijarVideoDeFondo(false) }) { Icon(Iconos.Reducir, "Poner el vídeo a un lado") }
                        BotonFavorito(c.id in favs, LocalContentColor.current) { rep.alternarFavorito(c.id) }
                        IconButton(onClick = alCola) { Icon(Iconos.ColaMusica, "Cola de reproducción") }
                        IconButton(onClick = alMenu) { Icon(Iconos.Mas3, "Más opciones") }
                    },
                ) { RotuloOrigen(e, rep) } }
                }
                }
            }
            AnimatedContent(letraVisible, Modifier.weight(1f).fillMaxWidth(), transitionSpec = { fadeIn(tween(ms(180))) togetherWith fadeOut(tween(ms(120))) }, label = "letra-fondo-h") { conLetra ->
                if (conLetra) Box(Modifier.fillMaxSize().padding(horizontal = 12.dp).padding(bottom = 16.dp).quitarDeslizando { alLetra(PasoLetra.CERRAR) }) { letra() }
                else Box(Modifier.fillMaxSize().padding(bottom = 8.dp)) {
                    conVidrio { VersoMovible(rep, compacto = !ventanaAlta(), anchoMaximo = if (ventanaAlta()) 720.dp else 460.dp, alAbrir = { alLetra(PasoLetra.ABRIR) }) }
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                controles, enter = fadeIn(tween(ms(220))) + androidx.compose.animation.expandVertically(tween(ms(260)), expandFrom = Alignment.Top),
                exit = fadeOut(tween(ms(160))) + androidx.compose.animation.shrinkVertically(tween(ms(260)), shrinkTowards = Alignment.Top),
            ) {
            // Los toques entre botones no esconden nada.
            Box(Modifier.pointerInput(Unit) { detectTapGestures { } }) {
                if (esCristal && !libres) conVidrio { Box(Modifier.matchParentSize().vidrio(RoundedCornerShape(28.dp))) }
                androidx.compose.runtime.CompositionLocalProvider(LocalControlesTransparentes provides colorLibre) {
                Column((if (libres && !letraTapa) Modifier.sombraDelContenido() else Modifier).padding(horizontal = 16.dp).padding(bottom = 6.dp)) {
                    Barra(e, rep, e.infoAudio, conCaja = false)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            TextoCambiante(c, Modifier.weight(1f)) { cc ->
                                Column(Modifier.padding(start = 4.dp, end = 12.dp)) {
                                    Text(cc.titulo, Modifier.marquesina(), color = colorLibre ?: Paleta.Texto, fontSize = 19.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, maxLines = 1, softWrap = false)
                                    Text(cc.artista, Modifier.clickable(onClickLabel = "Ir al artista", role = Role.Button, onClick = alArtista), fontSize = 14.sp, color = colorLibre?.copy(alpha = 0.85f) ?: Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            // Con los controles y no en la cabecera, que se esconde sola.
                            BotonCompartir(colorLibre ?: Paleta.TextoSec, alCompartir)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            BotonAncho(Modifier.width(60.dp), Iconos.Anterior, "Anterior", false, rep::anterior, 44.dp)
                            BotonAncho(Modifier.width(if (esCristal) 60.dp else 92.dp), if (e.reproduciendo) Iconos.Pausa else Iconos.Reproducir, if (e.reproduciendo) "Pausa" else "Reproducir", true, rep::alternar, 44.dp)
                            BotonAncho(Modifier.width(60.dp), Iconos.Siguiente, "Siguiente", false, rep::siguiente, 44.dp)
                        }
                        // En pantallas estrechas no hay sitio para dejar reproducir en el centro: que se vean todos los botones.
                        val estrecha = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 760
                        Row(if (estrecha) Modifier else Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                            BotonCuadrado(Iconos.Letra, textoBotonLetra(rep, letraVisible), letraVisible || hayVersoEnVivo(rep)) { alLetra(PasoLetra.SIGUIENTE) }
                            BotonGrupo(Iconos.Aleatorio, "Aleatorio", e.aleatorio, rep::aleatorio, RoundedCornerShape(16.dp))
                            BotonGrupo(if (e.repetir == Repetir.UNA) Iconos.RepetirUna else Iconos.Repetir, "Repetir", e.repetir != Repetir.NO, rep::repetir, RoundedCornerShape(16.dp))
                            BotonSalida(e, alSalida)
                        }
                    }
                }
                }
            }
            }
        }
    }
}

/**
 * Cristal en vertical: título, barra y todos los botones en una sola fila, para que se vea más vídeo. El volumen está en la
 * hoja de la salida de audio (y en los botones del móvil).
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ControlesCristal(c: Cancion, e: EstadoReproductor, rep: ReproductorViewModel, letraVisible: Boolean, alArtista: () -> Unit, alCompartir: () -> Unit, alLetra: (PasoLetra) -> Unit, alSalida: () -> Unit) {
    val favs by rep.favoritos.collectAsState()
    val colorSecundario = LocalControlesTransparentes.current?.copy(alpha = 0.85f) ?: Paleta.TextoSec
    Column(Modifier.padding(horizontal = 14.dp)) {
        Row(Modifier.padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            TextoCambiante(c, Modifier.weight(1f)) { cc ->
                Column {
                    Text(cc.titulo, Modifier.marquesina(), fontSize = 21.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, maxLines = 1, softWrap = false)
                    Text(cc.artista, Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClickLabel = "Ir al artista", role = Role.Button, onClick = alArtista), fontSize = 15.sp, color = colorSecundario, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            BotonCompartir(colorSecundario, alCompartir)
            BotonFavorito(c.id in favs, colorSecundario) { rep.alternarFavorito(c.id) }
        }
        Barra(e, rep, e.infoAudio)
        Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            @Composable fun hueco(contenido: @Composable () -> Unit) = Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { contenido() }
            hueco { BotonCuadrado(Iconos.Letra, textoBotonLetra(rep, letraVisible), letraVisible || hayVersoEnVivo(rep)) { alLetra(PasoLetra.SIGUIENTE) } }
            hueco { BotonGrupo(Iconos.Aleatorio, "Aleatorio", e.aleatorio, rep::aleatorio, CircleShape) }
            BotonAncho(Modifier.weight(1.1f), Iconos.Anterior, "Anterior", false, rep::anterior, 44.dp)
            BotonAncho(Modifier.weight(1.2f), if (e.reproduciendo) Iconos.Pausa else Iconos.Reproducir, if (e.reproduciendo) "Pausa" else "Reproducir", true, rep::alternar, 44.dp)
            BotonAncho(Modifier.weight(1.1f), Iconos.Siguiente, "Siguiente", false, rep::siguiente, 44.dp)
            hueco { BotonGrupo(if (e.repetir == Repetir.UNA) Iconos.RepetirUna else Iconos.Repetir, "Repetir", e.repetir != Repetir.NO, rep::repetir, CircleShape) }
            hueco { BotonSalida(e, alSalida) }
        }
    }
}

/** Título, barra de progreso, botones, volumen y accesos, en vertical. En Cristal, [ControlesCristal]. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ControlesPrincipal(c: Cancion, e: EstadoReproductor, rep: ReproductorViewModel, letraVisible: Boolean, alArtista: () -> Unit, alCompartir: () -> Unit, alLetra: (PasoLetra) -> Unit, alSalida: () -> Unit) {
    if (esCristal) { ControlesCristal(c, e, rep, letraVisible, alArtista, alCompartir, alLetra, alSalida); return }
    Column(Modifier.padding(horizontal = 20.dp)) {
        val favs by rep.favoritos.collectAsState()
        val colorSecundario = LocalControlesTransparentes.current?.copy(alpha = 0.85f) ?: Paleta.TextoSec
        val favorita = c.id in favs
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextoCambiante(c, Modifier.weight(1f)) { cc ->
                Column {
                    Text(cc.titulo, Modifier.marquesina(), fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, maxLines = 1, softWrap = false)
                    Text(cc.artista, Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClickLabel = "Ir al artista", role = Role.Button, onClick = alArtista), fontSize = 17.sp, color = colorSecundario, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            BotonCompartir(colorSecundario, alCompartir)
            BotonFavorito(favorita, colorSecundario) { rep.alternarFavorito(c.id) }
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
            BotonCuadrado(Iconos.Letra, textoBotonLetra(rep, letraVisible), letraVisible || hayVersoEnVivo(rep)) { alLetra(PasoLetra.SIGUIENTE) }
            Spacer(Modifier.weight(1f))
            // Aleatorio y repetir, unidos.
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                BotonGrupo(Iconos.Aleatorio, "Aleatorio", e.aleatorio, rep::aleatorio, RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp, topEnd = 8.dp, bottomEnd = 8.dp))
                BotonGrupo(if (e.repetir == Repetir.UNA) Iconos.RepetirUna else Iconos.Repetir, "Repetir", e.repetir != Repetir.NO, rep::repetir, RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 28.dp, bottomEnd = 28.dp))
            }
            Spacer(Modifier.weight(1f))
            BotonSalida(e, alSalida)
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
                (fadeOut(tween(ms(120))) + slideOutVertically(tween(ms(120))) { -it / 6 }) using
                // Sin recortar: los extremos desvanecidos del título sobresalen de su sitio.
                androidx.compose.animation.SizeTransform(clip = false)
        },
    ) { Box(Modifier.entradaDesenfocada(it.id)) { contenido(it) } }
}

/** Compartir la canción en foto o en vídeo, como en Escena. */
@Composable
private fun BotonCompartir(color: Color, alPulsar: () -> Unit) = IconButton(onClick = alPulsar) { Icon(Iconos.Compartir, "Compartir", tint = color) }

/** Por dónde suena: el icono del aparato y, si no es el altavoz del móvil, marcado. */
@Composable
private fun BotonSalida(e: EstadoReproductor, alPulsar: () -> Unit) {
    val s = rememberSalidaActual(e.salidaId)
    rememberOtroAparato()?.let { BotonCuadrado(dev.arranque.musica.tube.iconoAparato(it.aparato), "Sonando en ${it.nombre}", true, alPulsar); return }
    val externa = s?.externa == true
    BotonCuadrado(if (s != null) iconoSalida(s.tipo) else Iconos.Altavoz, if (externa) "Salida de audio: ${s!!.nombre}" else "Salida de audio", externa, alPulsar)
}

/** Apaisada pero con altura de sobra (un PC o una tableta): la letra no tiene por qué ir pequeña ni de verso en verso, como en un móvil tumbado. */
@Composable
internal fun ventanaAlta(): Boolean = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp >= 600

/** La letra sobre el vídeo o la portada, con el botón que la pasa a su hoja. */
@Composable
private fun LetraConHoja(letra: @Composable () -> Unit) = Box(Modifier.fillMaxSize()) {
    letra()
    val suelta = LocalLetraSuelta.current
    val tinta = if (suelta) Color.White else Paleta.Texto
    Column(Modifier.align(Alignment.TopEnd).then(if (suelta) Modifier.sombraDelContenido() else Modifier)) {
        IconButton(onClick = { Ajustes.fijarLetraSobreVideo(false) }) { Icon(Iconos.Ampliar, "Abrir la letra en una hoja", tint = tinta) }
        BotonLetraSinFondo(tinta)
    }
}

/** Con la letra abierta sobre la imagen: ponerle o quitarle el fondo. */
@Composable
internal fun BotonLetraSinFondo(tinta: Color) {
    val sin = Ajustes.letraSinFondo
    IconButton(onClick = { Ajustes.fijarLetraSinFondo(!sin) }) { Icon(Iconos.Desenfoque, if (sin) "Oscurecer lo de detrás de la letra" else "Letra sin fondo", tint = if (sin) tinta.copy(alpha = 0.6f) else tinta) }
}

/** Corazón de favorita: color animado y un rebote elástico breve al marcarla. */
@Composable
internal fun BotonFavorito(favorita: Boolean, colorApagado: Color, alPulsar: () -> Unit) {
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
    val libre = LocalControlesTransparentes.current
    val a = Animacion.CONTROLES
    val interaccion = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    // Cristal: los símbolos grandes y sueltos, como en iOS. Escena: igual, con el de reproducir en un círculo blanco.
    // Prisma: igual, con el de reproducir relleno del acento, el único que lo está.
    if (esCristal || esEscena) {
        val redondo = principal && (esEscena || esPrisma) && libre == null
        Box(modifier.height(alto + 8.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(alto + 8.dp).encogerAlPulsar(interaccion, a).clip(CircleShape).background(if (!redondo) Color.Transparent else if (esPrisma) Paleta.Primario else Color.White)
                    .clickable(interaccion, androidx.compose.foundation.LocalIndication.current, onClick = alPulsar).semantics { contentDescription = descripcion },
                contentAlignment = Alignment.Center,
            ) {
                val tinte = if (libre != null) libre else if (redondo) (if (esPrisma) Paleta.SobrePrimario else Color.Black) else Paleta.Texto
                val lado = if (esPrisma) (if (principal) 32.dp else 28.dp) else if (redondo) 32.dp else if (principal) (if (alto < 48.dp) 44.dp else 52.dp) else if (alto < 48.dp) 34.dp else 40.dp
                if (principal && (icono == Iconos.Pausa || icono == Iconos.Reproducir)) IconoPlayPausa(icono == Iconos.Pausa, tinte, Modifier.size(lado))
                else Icon(icono, null, Modifier.size(lado), tint = tinte)
            }
        }
        return
    }
    // El principal (reproducir/pausa) redondea algo más las esquinas cuando está en pausa.
    val esquina by androidx.compose.animation.core.animateDpAsState(if (principal && icono == Iconos.Reproducir) 28.dp else 22.dp, a.spec(tween(ms(220))), label = "esquina")
    Box(
        modifier.height(alto).encogerAlPulsar(interaccion, a).clip(RoundedCornerShape(esquina)).background(if (libre != null) Color.Transparent else if (principal) Paleta.Secundario.copy(alpha = 0.9f) else Paleta.Tonal)
            .clickable(interaccion, androidx.compose.foundation.LocalIndication.current, onClick = alPulsar).semantics { contentDescription = descripcion },
        contentAlignment = Alignment.Center,
    ) {
        if (principal && (icono == Iconos.Pausa || icono == Iconos.Reproducir)) IconoPlayPausa(icono == Iconos.Pausa, if (libre != null) libre else Paleta.Lienzo, Modifier.size(if (libre != null) 38.dp else 28.dp))
        else Icon(icono, null, Modifier.size(28.dp), tint = if (libre != null) libre else if (principal) Paleta.Lienzo else Paleta.Secundario)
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
    val libre = LocalControlesTransparentes.current
    val a = Animacion.CONTROLES
    val fondo by androidx.compose.animation.animateColorAsState(if (activo) Paleta.Activo else Paleta.Neutro, a.spec(tween(ms(200))), label = "fondo-boton")
    val tinte by androidx.compose.animation.animateColorAsState(if (activo) (if (esPrisma) Paleta.Primario else Paleta.Secundario) else if (libre != null) libre else if (esPrisma) Paleta.TextoSec else if (esCristal || esEscena) Paleta.Texto.copy(alpha = 0.8f) else Paleta.TextoSec, a.spec(tween(ms(200))), label = "tinte-boton")
    // Cristal y Escena: sin caja. Activo, en Cristal lleva un círculo tenue detrás y en Escena, un punto debajo.
    val suelto = esCristal || esEscena
    Box(
        Modifier.size(width = if (suelto) 48.dp else 56.dp, height = 48.dp).clip(if (suelto) CircleShape else forma)
            .background(if (libre != null) Color.Transparent else if (!suelto) fondo else if (esCristal && activo) Paleta.Texto.copy(alpha = 0.14f) else Color.Transparent)
            .drawBehind { if ((esEscena || libre != null) && activo) drawCircle(Paleta.Primario, 2.dp.toPx(), androidx.compose.ui.geometry.Offset(size.width / 2, size.height - 5.dp.toPx())) }
            .clickable(onClick = alPulsar).semantics { contentDescription = descripcion + if (anunciarEstado && activo) ", activado" else "" },
        contentAlignment = Alignment.Center,
    ) {
        if (a.activa) AnimatedContent(icono, label = "icono-estado", transitionSpec = { fadeIn(tween(ms(160))) togetherWith fadeOut(tween(ms(100))) }) { ic ->
            Icon(ic, null, Modifier.size(if (esPrisma) 24.dp else 22.dp), tint = tinte)
        } else Icon(icono, null, Modifier.size(if (esPrisma) 24.dp else 22.dp), tint = tinte)
    }
}

/** Barra de progreso y volumen: del acento en Material; blancas en Cristal y Escena, donde el acento marca solo lo activo. En Prisma, el avance lleva el acento. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun coloresTransporte(): androidx.compose.material3.SliderColors {
    val libre = LocalControlesTransparentes.current
    val color = if (libre != null) libre else if (esPrisma) Paleta.Primario else if (esCristal || esEscena) Paleta.Texto else Paleta.Secundario
    return SliderDefaults.colors(thumbColor = color, activeTrackColor = color, inactiveTrackColor = if (libre != null) libre.copy(alpha = 0.35f) else Paleta.Borde)
}

/** Volumen del sistema (flujo de música) con altavoces a los lados. */
@Composable
internal fun ControlVolumen(modifier: Modifier = Modifier.fillMaxWidth()) {
    val ctx = LocalContext.current
    val audio = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var vol by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()) }
    // Si se cambia con los botones del móvil, el deslizador lo sigue.
    LaunchedEffect(Unit) { while (true) { vol = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat(); delay(500) } }
    // En una ventana estrecha del PC no queda sitio para arrastrarlo: allí se cambia desde la salida de audio o con Ctrl y las flechas.
    BoxWithConstraints(modifier) { if (maxWidth >= 120.dp) Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Iconos.VolBajo, null, Modifier.size(22.dp), tint = LocalControlesTransparentes.current ?: Paleta.TextoSec)
        Deslizador(
            vol, { vol = it; audio.setStreamVolume(AudioManager.STREAM_MUSIC, it.roundToInt(), 0) }, Modifier.weight(1f).semantics { contentDescription = "Volumen" },
            valueRange = 0f..max.toFloat(), colors = coloresTransporte(),
        )
        Icon(Iconos.VolAlto, null, Modifier.size(22.dp), tint = LocalControlesTransparentes.current ?: Paleta.TextoSec)
    } }
}

@Composable
private fun Barra(e: EstadoReproductor, rep: ReproductorViewModel, centro: String?, conCaja: Boolean = true) {
    val colorTiempo = LocalControlesTransparentes.current ?: Paleta.TextoSec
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
            colors = coloresTransporte(),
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
            Text(formatearTiempo(pos), fontSize = 13.sp, color = colorTiempo)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                if (centro != null) Text(
                    centro, if (!conCaja) Modifier else Modifier.clip(RoundedCornerShape(50)).background(if (LocalControlesTransparentes.current != null) Color.Transparent else Color(0x33000000)).padding(horizontal = 14.dp, vertical = 6.dp),
                    fontSize = 12.sp, color = LocalControlesTransparentes.current ?: Paleta.Texto, maxLines = 1,
                )
            }
            Text(formatearTiempo(e.duracionMs), fontSize = 13.sp, color = colorTiempo)
        }
    }
}

@Composable
private fun Subpantalla(titulo: String, alAtras: () -> Unit, e: EstadoReproductor, rep: ReproductorViewModel, horizontal: Boolean, contenido: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
            // Cristal y Escena: el título centrado entre la flecha y un hueco igual al otro lado.
            val centrado = esCristal || esEscena
            if (esCristal) BotonRedondo(Iconos.Atras, "Volver al reproductor", 40.dp, alAtras)
            else IconButton(onClick = alAtras) { Icon(if (esEscena) Iconos.Abajo else Iconos.Atras, "Volver al reproductor") }
            Text(
                titulo, Modifier.weight(1f), fontSize = if (centrado) 17.sp else 20.sp, fontFamily = Manrope,
                fontWeight = if (esEscena) FontWeight.ExtraBold else if (esCristal) FontWeight.SemiBold else FontWeight.Medium, textAlign = if (centrado) TextAlign.Center else TextAlign.Start,
            )
            if (centrado) Spacer(Modifier.width(if (esCristal) 40.dp else 48.dp))
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { contenido() }
        if (!horizontal) Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BotonAncho(Modifier.weight(1f), Iconos.Anterior, "Anterior", false, rep::anterior)
            BotonAncho(Modifier.weight(1.5f), if (e.reproduciendo) Iconos.Pausa else Iconos.Reproducir, if (e.reproduciendo) "Pausa" else "Reproducir", true, rep::alternar)
            BotonAncho(Modifier.weight(1f), Iconos.Siguiente, "Siguiente", false, rep::siguiente)
        }
    }
}

/**
 * Letra dentro de la pantalla principal; sin letra, ofrece buscarla o escribirla. `compacta`: para huecos bajos (el móvil
 * en horizontal), más pequeña y sin el ajuste del desfase, que también está en Ajustes → Letra.
 */
@Composable
private fun LetraEnPantalla(
    c: Cancion, e: EstadoReproductor, rep: ReproductorViewModel, alBuscar: () -> Unit, alEscribir: () -> Unit, compacta: Boolean = false, margen: androidx.compose.ui.unit.Dp = 24.dp,
) {
    val letra by rep.letra.collectAsState()
    val desfaseManual by rep.desfaseMs.collectAsState()
    val desfase = desfaseManual + Ajustes.letraDesfaseMs
    if (Ajustes.pantallaEncendidaLetra) PantallaEncendida()
    val l = letra
    if (l == null) {
        val buscando by rep.buscandoLetra.collectAsState()
        val sinLetra by rep.sinLetraAuto.collectAsState()
        // En la tele el hueco de la letra es bajo: sin el icono grande caben los dos botones.
        val enTele = dev.arranque.musica.tele.Tele.activa
        Column(Modifier.fillMaxSize().padding(if (enTele || compacta) 4.dp else 24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = if (enTele && esEscena) Alignment.Start else Alignment.CenterHorizontally) {
            if (!enTele && !compacta) {
                Icon(Iconos.Letra, null, Modifier.size(56.dp), tint = Paleta.TextoSec)
                Spacer(Modifier.height(10.dp))
            }
            if (buscando) {
                Text("Buscando la letra…", color = Paleta.TextoSec, fontSize = 16.sp)
                Spacer(Modifier.height(12.dp))
                BarraProgreso(Modifier.width(160.dp), color = Paleta.Primario, trackColor = Paleta.Borde)
            } else {
                Text(if (sinLetra == c.id) "No se encontró la letra automáticamente" else "Esta canción aún no tiene letra", color = Paleta.TextoSec, fontSize = 16.sp, textAlign = TextAlign.Center)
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
    val enTele = dev.arranque.musica.tele.Tele.activa
    // Dónde se ha dejado: a qué altura va el verso que suena y, con sitio a los lados, en qué parte del ancho.
    val clave = claveSitio("letra")
    val sitio = Ajustes.sitios[clave].takeIf { !enTele }
    val altura = sitio?.y?.takeIf { l.sincronizada }
    LaunchedEffect(actual, altura) {
        if (l.sincronizada && actual >= 0) estadoLista.animateScrollToItem((if (compacta || altura != null) actual else actual - 1).coerceAtLeast(0))
    }
    val alineacion = Ajustes.letraAlineacion.texto(TextAlign.Start)
    // Sin fondo va en blanco sea cual sea el tema, con lo que no suena menos apagado: sobre un vídeo claro se perdía.
    val suelta = LocalLetraSuelta.current
    val tinta = if (suelta) Color.White else Paleta.Texto
    val tintaApagada = if (suelta) Color.White.copy(alpha = 0.68f) else if (esPrisma) Paleta.TextoSec else if (esEscena) Color.White.copy(alpha = 0.45f) else Paleta.TextoSec.copy(alpha = 0.55f)
    val pivote = when (alineacion) { TextAlign.Center -> 0.5f; TextAlign.End -> 1f; else -> 0f }
    var arrastre by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
    val ambitoLetra = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        val altoZona = constraints.maxHeight.toFloat()
        val anchoZona = constraints.maxWidth.toFloat()
        // En horizontal la letra no ocupa todo el ancho: se puede poner a un lado y lo demás queda para el vídeo.
        val parte = if (!enTele && maxWidth > 560.dp) 0.62f else 1f
        val libre = anchoZona * (1f - parte)
        val lado = if (parte < 1f) sitio?.x ?: Ajustes.letraAlineacion.horizontal else 0f
        val ancla = altura?.let { with(LocalDensity.current) { (it * altoZona).toDp() to ((1f - it) * altoZona * 0.8f).toDp() } }
        val mover = if (enTele) Modifier else Modifier.moverPulsando(
            alEmpezar = { arrastre = androidx.compose.ui.geometry.Offset.Zero },
            alMover = { d -> arrastre = (arrastre ?: androidx.compose.ui.geometry.Offset.Zero) + androidx.compose.ui.geometry.Offset(if (libre > 0f) d.x else 0f, if (l.sincronizada) d.y else 0f) },
            alSoltar = {
                val d = arrastre
                if (d != null && d != androidx.compose.ui.geometry.Offset.Zero) {
                    val info = estadoLista.layoutInfo
                    val ahora = info.visibleItemsInfo.firstOrNull { it.index == actual.coerceAtLeast(0) }?.let { (it.offset - info.viewportStartOffset).toFloat() } ?: ((altura ?: 0f) * altoZona)
                    Ajustes.fijarSitio(
                        clave,
                        androidx.compose.ui.geometry.Offset(
                            if (libre > 0f) (lado + d.x / libre).coerceIn(0f, 1f) else sitio?.x ?: Ajustes.letraAlineacion.horizontal,
                            ((ahora + d.y) / altoZona).coerceIn(0f, 0.75f),
                        ),
                    )
                    // La lista se coloca ya en su sitio nuevo, sin el recorrido animado.
                    ambitoLetra.launch { try { androidx.compose.runtime.withFrameNanos { }; estadoLista.scrollToItem(actual.coerceAtLeast(0)) } finally { arrastre = null } }
                } else arrastre = null
            },
        )
        LazyColumn(
            Modifier.fillMaxHeight().fillMaxWidth(parte)
                .graphicsLayer { translationX = lado * libre + (arrastre?.x ?: 0f).coerceIn(-lado * libre, (1f - lado) * libre); translationY = arrastre?.y ?: 0f }
                .then(mover).agarrada(arrastre != null).fundirBordes(if (compacta) 8.dp else 14.dp, 28.dp).entradaDesenfocada(l),
            state = estadoLista,
            contentPadding = PaddingValues(start = margen, end = margen, top = ancla?.first ?: if (compacta) 10.dp else 16.dp, bottom = ancla?.second ?: 20.dp),
        ) {
            itemsIndexed(l.lineas) { i, linea ->
                val sonando = l.sincronizada && i == actual
                // El verso que suena se ilumina y crece un poco (pivote a la izquierda); los demás se atenúan.
                val anim = Animacion.LETRA
                val colorVerso by androidx.compose.animation.animateColorAsState(
                    if (!l.sincronizada || sonando) tinta else tintaApagada, anim.spec(tween(ms(260))), label = "verso",
                )
                val escalaVerso by androidx.compose.animation.core.animateFloatAsState(if (!l.sincronizada || sonando || !anim.activa) 1f else 0.95f, anim.spec(tween(ms(260))), label = "verso-escala")
                // Palabra a palabra (si el LRC trae tiempos por palabra): en el verso que suena, lo ya cantado va en el
                // color del texto y lo que falta, atenuado. La posición solo se lee aquí, en ese verso.
                val porPalabras = sonando && linea.palabras.isNotEmpty() && Ajustes.letraPorPalabras
                val textoVerso = if (porPalabras) {
                    val sonadas by remember(linea, desfase) { derivedStateOf { l.palabrasSonadas(linea, posicion.value + desfase) } }
                    versoPorPalabras(linea, sonadas, tinta, tintaApagada)
                } else androidx.compose.ui.text.AnnotatedString(linea.texto.ifEmpty { "• • •" })
                Text(
                    textoVerso,
                    Modifier.fillMaxWidth().clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, if (suelta) null else androidx.compose.foundation.LocalIndication.current, enabled = l.sincronizada) { rep.buscar((linea.ms - desfase).coerceAtLeast(0)) }.padding(vertical = if (compacta) 5.dp else 10.dp)
                        .graphicsLayer { scaleX = escalaVerso; scaleY = escalaVerso; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(pivote, 0.5f) },
                    color = colorVerso, textAlign = alineacion, style = if (suelta) sombraLetra else androidx.compose.material3.LocalTextStyle.current,
                    fontSize = ((if (compacta) 22 else 28) * Ajustes.letraTamano).sp, lineHeight = ((if (compacta) 28 else 36) * Ajustes.letraTamano).sp, fontWeight = FontWeight.Bold, fontFamily = Manrope,
                )
            }
        }
        if (!enTele) PistaMover(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp))
        }
        // En la tele, el desfase se ajusta en Ajustes, Letra: aquí le quitaba sitio a los versos.
        if (enTele || compacta) Unit
        else if (l.sincronizada) Row(Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp, bottom = 24.dp).clip(RoundedCornerShape(50)).background(Color(0x33000000)), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { rep.ajustarDesfase(-500) }) { Text("−0,5 s", color = Paleta.Texto) }
            Text("Desfase: ${"%.1f".format(desfase / 1000f)} s", color = Paleta.Secundario, fontSize = 13.sp)
            TextButton(onClick = { rep.ajustarDesfase(500) }) { Text("+0,5 s", color = Paleta.Texto) }
        } else Text("Letra sin sincronizar", Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp, bottom = 24.dp), fontSize = 12.sp, color = Paleta.TextoSec)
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
    Hoja(onDismissRequest = alCerrar, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        TituloHoja("Transición con la siguiente", "${de.titulo}  →  ${a.titulo}")
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        Column(Modifier.padding(horizontal = 24.dp)) {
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
        GrupoEleccion {
            FilaEleccion("Automática", if (audio.fundidoSeg > 0) "La de Ajustes: fundido de ${audio.fundidoSeg} s" else "La de Ajustes: sin fundido", estilo == null) { estilo = null }
            val presets = dev.arranque.musica.domain.EstiloTransicion.entries.filter { it.esPreset }
            presets.forEach { st -> FilaEleccion(st.etiqueta, st.descripcion, estilo == st, ultima = st == presets.last()) { estilo = st } }
        }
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
}

/** Lista de marcadores de la canción: tocar uno salta a ese punto; la papelera lo quita. */
@Composable
private fun DialogoMarcadores(cancionId: String, rep: ReproductorViewModel, alCerrar: () -> Unit) {
    val lista = Marcadores.de(cancionId)
    LaunchedEffect(lista.isEmpty()) { if (lista.isEmpty()) alCerrar() }
    Ventana("Marcadores", alCerrar, botones = { TextButton(onClick = alCerrar) { Text("Cerrar") } }) {
            Column {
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
    }
}

@Composable
private fun DialogoTemporizador(restanteMs: Long, finPista: Boolean, canciones: Int, alElegir: (Int) -> Unit, alCanciones: (Int) -> Unit, alCerrar: () -> Unit) {
    val activo = restanteMs > 0 || finPista || canciones > 0
    val estado = when {
        restanteMs > 0 -> "Quedan ${formatearTiempo(restanteMs)}"
        canciones > 1 -> "Quedan $canciones canciones"
        canciones == 1 || finPista -> "Se para al acabar esta canción"
        else -> null
    }
    Ventana("Temporizador de apagado", alCerrar, estado, botones = { TextButton(onClick = alCerrar) { Text("Cerrar") } }) {
        GrupoEleccion(margen = false) {
            FilaEleccion("Desactivado", null, !activo, lados = false) { alElegir(0) }
            listOf(15 to "15 minutos", 30 to "30 minutos", 45 to "45 minutos", 60 to "1 hora", 90 to "1,5 horas")
                .forEach { (m, t) -> FilaEleccion(t, null, false, lados = false) { alElegir(m) } }
            FilaEleccion("Fin de la pista actual", null, finPista && canciones <= 1, lados = false) { alElegir(-1) }
            // Por canciones: cuenta la que suena; al llegar a la última, para al acabarla.
            val porCanciones = listOf(2, 3, 5, 10)
            porCanciones.forEach { n -> FilaEleccion("Al acabar $n canciones", null, canciones == n, ultima = n == porCanciones.last(), lados = false) { alCanciones(n) } }
        }
    }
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
    val cerrar = { rep.descartarMensajeLetra(); alCerrar() }
    Ventana("Buscar letra", cerrar, "«${c.titulo}» · ${c.artista}", botones = { TextButton(onClick = cerrar) { Text("Cerrar") } }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
    }
}

/**
 * Las colas guardadas, en fila: tocar otra la pone a sonar donde se quedó; tocar la activa abre su menú (renombrar,
 * borrar). «Nueva» empieza otra cola con la canción que suena, sin cortarla. «Recuperar anterior» vuelve a la que había
 * antes de poner otra cosa o de limpiarla.
 */
@Composable
private fun SelectorColas(e: EstadoReproductor, rep: ReproductorViewModel) {
    val v = Colas.estado
    var menu by remember { mutableStateOf(false) }
    var renombrando by remember { mutableStateOf(false) }
    val anterior by rep.colaAnterior.collectAsState()
    FilaDeslizante(Modifier.aSangre().padding(vertical = 4.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        anterior?.let { a -> item(key = "anterior") { ChipFiltro("Recuperar anterior · ${a.canciones.size}", false, Iconos.Deshacer) { rep.recuperarCola() } } }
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
                val duracion = formatearDuracionLarga(e.cola.sumOf { it.duracionMs })
                // En Prisma no cabe junto a los botones: en dos líneas enteras, y no partido por donde caiga.
                Text("${e.cola.size} canciones${if (esPrisma) "\n" else " · "}$duracion ", fontSize = 12.sp, color = Paleta.TextoSec)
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
        // Prisma: la lista se desvanece bajo los botones y sobre los controles, en vez de cortarse.
        LazyColumn(
            Modifier.fillMaxSize().then(if (esPrisma) Modifier.fundirBordes(Rejilla.s, Rejilla.s) else Modifier), state = estadoLista,
            contentPadding = PaddingValues(vertical = if (esPrisma) Rejilla.xs else 0.dp),
        ) {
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
                        .background(if (arrastrando) Paleta.Elevada else if (actual && !esEscena && !esPrisma) Paleta.Superficie else Color.Transparent)
                        // En la tele la fila no es un solo botón: con el mando, lo que hay dentro (quitar, subir, bajar) no
                        // se alcanzaba, porque el foco solo salta a lo que está al lado, no a lo que está dentro.
                        .then(if (!tele) Modifier.clickable { rep.saltarA(i) } else Modifier).padding(start = if (esPrisma) 0.dp else 8.dp),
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
                    Portada(c.uri, if (esPrisma) 48.dp else 44.dp, lado = if (esPrisma) 160 else 96)
                    Spacer(Modifier.width(if (esPrisma) Rejilla.s else 12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (actual) Paleta.Primario else Paleta.Texto, fontWeight = if (actual) FontWeight.SemiBold else FontWeight.Normal)
                        // Tempo y tonalidad, si ya se analizaron: «Artista · 128 BPM · 8A».
                        val datos = analisis[c.id]?.let { a -> listOfNotNull(a.bpm?.let { "${it.roundToInt()} BPM" }, a.camelot?.toString()) }.orEmpty()
                        Text((listOf(c.artista) + datos).joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = Paleta.TextoSec)
                    }
                    if (esPrisma) Spacer(Modifier.width(Rejilla.xs))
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
    Ventana(
        "Velocidad de reproducción", alCerrar,
        botones = { TextButton(onClick = { alCambiar(1f) }) { Text("Restablecer") }; TextButton(onClick = alCerrar) { Text("Listo") } },
    ) {
            Column {
                Text("${"%.2f".format(velocidad).trimEnd('0').trimEnd(',', '.')}×", Modifier.fillMaxWidth(), fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, color = Paleta.Texto, textAlign = if (esEscena) TextAlign.Center else TextAlign.Start)
                Deslizador(
                    velocidad, alCambiar, valueRange = 0.5f..2f,
                    colors = SliderDefaults.colors(thumbColor = Paleta.Primario, activeTrackColor = Paleta.Primario, inactiveTrackColor = Paleta.Borde),
                )
                FilaDeslizante(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(0.75f, 1f, 1.25f, 1.5f, 2f).size) { i ->
                        val v = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)[i]
                        ChipFiltro("${v}×".replace(".0×", "×"), kotlin.math.abs(velocidad - v) < 0.01f) { alCambiar(v) }
                    }
                }
            }
    }
}
