@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package dev.arranque.musica.presentation

import dev.arranque.musica.domain.albumConocido
import dev.arranque.musica.domain.OrigenCola
import dev.arranque.musica.domain.TipoOrigen
import dev.chrisbanes.haze.hazeSource
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.nestedscroll.nestedScroll
import dev.chrisbanes.haze.rememberHazeState
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.rememberTransition
import kotlin.coroutines.cancellation.CancellationException
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import dev.arranque.musica.tube.resultadosEnLinea
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.ListaReproduccion
import dev.arranque.musica.domain.Mix
import dev.arranque.musica.domain.agruparPorArtista
import dev.arranque.musica.domain.formatearDuracionLarga
import dev.arranque.musica.domain.tieneArtista
import dev.arranque.musica.domain.formatearTiempo
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private sealed interface Destino {
    data class Album(val nombre: String) : Destino
    data class Artista(val nombre: String) : Destino
    /** Ignis Tube: un disco de YouTube Music y la lista completa de una sección de discos de un artista. */
    data class DiscoEnLinea(val id: String, val titulo: String) : Destino
    data class MasEnLinea(val titulo: String, val id: String, val params: String) : Destino
    /** Ignis Tube: la radio de un artista y una lista de YouTube Music (desde Inicio). */
    data class RadioEnLinea(val artista: String) : Destino
    data class ListaEnLinea(val id: String, val titulo: String) : Destino
    /** Ignis Tube: un género o momento de YouTube Music (desde Explorar). `color`: ARGB, o -1 si no tiene. */
    data class GeneroEnLinea(val id: String, val params: String, val titulo: String, val color: Long, val grupo: String) : Destino {
        fun genero() = dev.arranque.musica.domain.GeneroEnLinea(id, params.ifEmpty { null }, titulo, color.takeIf { it != -1L }, grupo.ifEmpty { null })
    }
    data class Lista(val id: Long, val nombre: String) : Destino
    data object Carpetas : Destino
    /** Una carpeta del explorador: la carpeta elegida y las subcarpetas hasta ella. */
    data class Carpeta(val ruta: dev.arranque.musica.domain.RutaCarpeta) : Destino
    data class Mix(val clave: String) : Destino
    data object Ecualizador : Destino
    data object Estadisticas : Destino
    data object Historial : Destino
    data object Ajustes : Destino
    data object AjustesApariencia : Destino
    data object AjustesLibreria : Destino
    data object AjustesLetra : Destino
    data object AjustesSonido : Destino
    data object AjustesOverlay : Destino
    data object AjustesAnimaciones : Destino
    data object AjustesTele : Destino
    /** Ignis Tube: ahorro de datos y «Solo con Wi-Fi». */
    data object AjustesYouTube : Destino
    data object Duplicados : Destino
    data class AnadirALista(val id: Long) : Destino
    /** `clave` de [dev.arranque.musica.domain.ClaveMezcla]: una lista propia o un mix automático. */
    data class EditorMezcla(val clave: String) : Destino
    /** Editor de la transición de la canción `de` a la canción `a` (ids). */
    data class EditorTransicion(val de: String, val a: String) : Destino
    /** «Descubrir» para la lista `id`; `semilla`: la canción recién añadida desde la que empezar (o null). */
    data class Descubrir(val id: Long, val semilla: String?) : Destino
}

private const val SEP = ""

private fun Destino.codigo(): String = when (this) {
    is Destino.Album -> "album$SEP$nombre"
    is Destino.Artista -> "artista$SEP$nombre"
    is Destino.DiscoEnLinea -> "disco$SEP$id$SEP$titulo"
    is Destino.MasEnLinea -> "mas$SEP$id$SEP$params$SEP$titulo"
    is Destino.RadioEnLinea -> "radio$SEP$artista"
    is Destino.ListaEnLinea -> "listayt$SEP$id$SEP$titulo"
    is Destino.GeneroEnLinea -> "genero$SEP$id$SEP$params$SEP$titulo$SEP$color$SEP$grupo"
    is Destino.Lista -> "lista$SEP$id$SEP$nombre"
    is Destino.Mix -> "mix$SEP$clave"
    Destino.Carpetas -> "carpetas"
    is Destino.Carpeta -> "carpeta$SEP${ruta.raiz}$SEP${ruta.partes.joinToString("/")}"
    Destino.Ecualizador -> "eq"
    Destino.Estadisticas -> "estadisticas"
    Destino.Historial -> "historial"
    Destino.Ajustes -> "ajustes"
    Destino.AjustesApariencia -> "apariencia"
    Destino.AjustesLibreria -> "libreria"
    Destino.AjustesLetra -> "letra"
    Destino.AjustesSonido -> "sonido"
    Destino.AjustesOverlay -> "overlay"
    Destino.AjustesAnimaciones -> "animaciones"
    Destino.AjustesTele -> "tele"
    Destino.AjustesYouTube -> "youtube"
    Destino.Duplicados -> "duplicados"
    is Destino.AnadirALista -> "anadir$SEP$id"
    is Destino.EditorMezcla -> "mezcla$SEP$clave"
    is Destino.EditorTransicion -> "transicion$SEP$de$SEP$a"
    is Destino.Descubrir -> "descubrir$SEP$id$SEP${semilla.orEmpty()}"
}

private fun decodificarDestino(t: String): Destino? {
    val p = t.split(SEP)
    return when (p[0]) {
        "album" -> Destino.Album(p.getOrElse(1) { "" })
        "artista" -> Destino.Artista(p.getOrElse(1) { "" })
        "disco" -> p.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let { Destino.DiscoEnLinea(it, p.getOrElse(2) { "" }) }
        "radio" -> p.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let { Destino.RadioEnLinea(it) }
        "listayt" -> p.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let { Destino.ListaEnLinea(it, p.getOrElse(2) { "" }) }
        "genero" -> p.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let {
            Destino.GeneroEnLinea(it, p.getOrElse(2) { "" }, p.getOrElse(3) { "" }, p.getOrNull(4)?.toLongOrNull() ?: -1L, p.getOrElse(5) { "" })
        }
        "mas" -> p.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let { Destino.MasEnLinea(p.getOrElse(3) { "" }, it, p.getOrElse(2) { "" }) }
        "lista" -> p.getOrNull(1)?.toLongOrNull()?.let { Destino.Lista(it, p.getOrElse(2) { "" }) }
        "mix" -> Destino.Mix(p.getOrElse(1) { "" })
        "carpetas" -> Destino.Carpetas
        "carpeta" -> p.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let { r ->
            Destino.Carpeta(dev.arranque.musica.domain.RutaCarpeta(r, p.getOrElse(2) { "" }.split('/').filter { it.isNotEmpty() }))
        }
        "eq" -> Destino.Ecualizador
        "estadisticas" -> Destino.Estadisticas
        "historial" -> Destino.Historial
        "ajustes" -> Destino.Ajustes
        "apariencia" -> Destino.AjustesApariencia
        "libreria" -> Destino.AjustesLibreria
        "letra" -> Destino.AjustesLetra
        "sonido" -> Destino.AjustesSonido
        "overlay" -> Destino.AjustesOverlay
        "animaciones" -> Destino.AjustesAnimaciones
        "tele" -> Destino.AjustesTele
        "youtube" -> Destino.AjustesYouTube
        "duplicados" -> Destino.Duplicados
        "anadir" -> p.getOrNull(1)?.toLongOrNull()?.let { Destino.AnadirALista(it) }
        "mezcla" -> p.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let { Destino.EditorMezcla(it) }
        "transicion" -> if (p.size >= 3) Destino.EditorTransicion(p[1], p[2]) else null
        "descubrir" -> p.getOrNull(1)?.toLongOrNull()?.let { Destino.Descubrir(it, p.getOrNull(2)?.takeIf { s -> s.isNotEmpty() }) }
        else -> null
    }
}

private val SaverDestino = androidx.compose.runtime.saveable.Saver<Destino?, String>(
    save = { it?.codigo() ?: "" },
    restore = { if (it.isEmpty()) null else decodificarDestino(it) },
)

private val SaverPila = androidx.compose.runtime.saveable.Saver<androidx.compose.runtime.snapshots.SnapshotStateList<Destino>, List<String>>(
    save = { l -> l.map { it.codigo() } },
    restore = { l -> mutableStateListOf<Destino>().apply { l.mapNotNullTo(this) { decodificarDestino(it) } } },
)

/** Qué pantalla se ve: sirve de clave para animar el cambio según de dónde viene. */
/** `profundidad` = destinos apilados: distingue avanzar (más profundo) de volver atrás entre dos pantallas de detalle. */
private data class VistaClave(val pestana: Int, val destino: Destino?, val buscar: Boolean, val profundidad: Int = 0)

/** Lo que decide qué barra superior se ve. El fundido usa esta clave (no las variables de fuera) para que fundan dos barras distintas. */
private data class BarraClave(val enSeleccion: Boolean, val destino: Destino?, val buscando: Boolean, val pestana: Int)

private val MS_RAPIDO: Int get() = ms(200)
private val suavizado = FastOutSlowInEasing

/**
 * Parte de la transición de volver atrás que recorre el gesto predictivo mientras el dedo está en pantalla:
 * en ese tramo la pantalla solo encoge y asoma la de debajo; el deslizamiento hacia la derecha va después, al soltar.
 */
private const val TRAMO_GESTO = 0.35f

/**
 * Fondo opaco de cada pantalla de la navegación: al volver atrás, la que se va tapa a la de debajo (sin mezclar textos)
 * y redondea las esquinas mientras encoge. `empuje` = desplazamiento lateral pequeño hacia el lado del dedo durante
 * el gesto de atrás (solo se aplica a la pantalla que se va).
 */
@Composable
private fun CapaPantalla(transicion: Transition<EnterExitState>, empuje: () -> Float, contenido: @Composable () -> Unit) {
    val esquina by transicion.animateDp({ tween(MS_RAPIDO, easing = suavizado) }, label = "esquinas") { if (it == EnterExitState.PostExit) 28.dp else 0.dp }
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { if (transicion.targetState == EnterExitState.PostExit) translationX = empuje() }
            .clip(RoundedCornerShape(esquina)).background(Paleta.Lienzo),
    ) { contenido() }
}

/**
 * Marca de la pestaña elegida que acompaña al dedo, como las pestañas de YouTube: entre dos pestañas se queda a medio
 * camino según lo deslizado, y al tocar una lejana recorre el trayecto junto al carrusel. La barra la dibuja detrás de
 * los iconos (sustituye al indicador de Material, que salta de golpe) y cada icono avisa de dónde está su centro.
 */
private class MarcaPestanas(n: Int) {
    val centros = mutableStateListOf<androidx.compose.ui.geometry.Offset>().apply { repeat(n) { add(androidx.compose.ui.geometry.Offset.Unspecified) } }
    var origen by mutableStateOf(androidx.compose.ui.geometry.Offset.Zero)

    /** Para el icono de la pestaña `i`: guarda su centro. */
    fun icono(i: Int) = Modifier.onGloballyPositioned { val c = it.boundsInRoot().center; if (centros[i] != c) centros[i] = c }

    /**
     * Para la barra: dibuja la píldora (`ancho` × 32 dp) en `posicion()` (2.4 = entre la 2 y la 3, más cerca de la 2).
     * Se lee en la fase de dibujo, así que seguir al dedo no recompone la barra.
     */
    fun barra(posicion: () -> Float, visible: () -> Float, ancho: androidx.compose.ui.unit.Dp, color: () -> Color) = Modifier
        .onGloballyPositioned { origen = it.positionInRoot() }
        .drawBehind {
            val a = visible()
            if (a <= 0f || centros.isEmpty()) return@drawBehind
            val p = posicion().coerceIn(0f, centros.lastIndex.toFloat())
            val i = p.toInt()
            val c0 = centros[i]
            val c1 = centros[minOf(i + 1, centros.lastIndex)]
            if (!c0.isSpecified || !c1.isSpecified) return@drawBehind
            val c = androidx.compose.ui.geometry.lerp(c0, c1, p - i) - origen
            val w = ancho.toPx()
            val h = 32.dp.toPx()
            drawRoundRect(
                color(), topLeft = androidx.compose.ui.geometry.Offset(c.x - w / 2f, c.y - h / 2f),
                size = androidx.compose.ui.geometry.Size(w, h), cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2f), alpha = a,
            )
        }
}

// Ignis Tube: Explorar (YouTube Music) en segundo lugar. Las demás se nombran por su constante, no por su número.
private const val PESTANA_EXPLORAR = 1
// Ignis Tube: sin pestaña «Canciones», que repetía Biblioteca (álbumes, artistas, listas y carpetas).
private const val PESTANA_BIBLIOTECA = 2
private const val PESTANA_AJUSTES = 3
private val titulosPestana = listOf("Inicio", "Explorar", "Biblioteca", "Ajustes")
private val iconosPestana get() = listOf(Iconos.Inicio, dev.arranque.musica.tube.IconosTube.Explorar, Iconos.Biblioteca, Iconos.Ajustes)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicaApp(bib: BibliotecaViewModel, rep: ReproductorViewModel, alSalir: () -> Unit) {
    val canciones by bib.filtradas.collectAsState()
    val todas by bib.canciones.collectAsState()
    val listas by bib.listas.collectAsState()
    // Sin la posición: así esta pantalla no se redibuja cuatro veces por segundo mientras suena la música.
    val estado by rep.estadoSinPosicion.collectAsState()
    val mostrar by rep.mostrarReproductor.collectAsState()
    val aviso by bib.aviso.collectAsState()
    val busqueda by bib.busqueda.collectAsState()
    // La que filtra (llega un momento después de dejar de escribir): así los resultados y sus recuentos van a la par.
    val busquedaAplicada by bib.busquedaAplicada.collectAsState()
    val mixes by bib.mixes.collectAsState()
    dev.arranque.musica.tube.PonerAlDiaMixes(bib.artistasDeMixes.collectAsState().value)
    val automaticas by bib.automaticas.collectAsState()
    val porReglas by bib.porReglas.collectAsState()
    /** Un mix de Inicio o una lista por reglas, que comparten ficha. */
    fun mixDe(clave: String): Mix? = mixes.firstOrNull { it.clave == clave } ?: porReglas.firstOrNull { it.lista.clave == clave }?.mix
    val resumen by bib.resumen.collectAsState()
    val favoritos by bib.favoritos.collectAsState()
    val orden by bib.orden.collectAsState()
    val filtro by bib.filtro.collectAsState()
    val vista = Ajustes.vistaCanciones
    var pestana by rememberSaveable { mutableIntStateOf(0) }
    // Guardados con rememberSaveable: al girar el móvil (o si Android recrea la app) se sigue en la misma pantalla.
    var destino by rememberSaveable(stateSaver = SaverDestino) { mutableStateOf<Destino?>(null) }
    // Pantallas por las que se ha pasado: atrás (botón o gesto) vuelve a la anterior, sea Ajustes, Estadísticas o un artista.
    val pila = rememberSaveable(saver = SaverPila) { mutableStateListOf<Destino>() }
    var buscando by rememberSaveable { mutableStateOf(false) }
    // Lo escrito en Explorar: vive aquí para que «Buscar más de…» lleve allí el nombre de un artista.
    var consultaExplorar by rememberSaveable { mutableStateOf("") }
    // Ignis Tube: también por dónde iba su lista, para volver de un artista o un disco al mismo sitio.
    val listaExplorar = rememberLazyListState()
    var seleccion by remember { mutableStateOf<Set<String>>(emptySet()) }
    var opciones by remember { mutableStateOf<Pair<Cancion, List<Accion>>?>(null) }
    var compartiendo by remember { mutableStateOf<Cancion?>(null) }
    var paraListas by remember { mutableStateOf<List<Cancion>?>(null) }
    var info by remember { mutableStateOf<Cancion?>(null) }
    var editando by remember { mutableStateOf<List<Cancion>?>(null) }
    var eligiendoVersion by remember { mutableStateOf<Cancion?>(null) }
    var dialogoNuevaLista by remember { mutableStateOf(false) }
    val snack = remember { SnackbarHostState() }
    val pregunta = remember { SnackbarHostState() }
    val ambito = rememberCoroutineScope()

    // Sincroniza con las carpetas al abrir y cada pocos minutos mientras la pantalla está a la vista.
    val ciclo = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(ciclo) { ciclo.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { if (Ajustes.escaneoAutomatico) bib.sincronizar(); delay(180_000) } } }
    // Los videoclips de lo que suena y de lo que viene se encajan con su canción por adelantado.
    val contexto = LocalContext.current
    LaunchedEffect(ciclo) { ciclo.repeatOnLifecycle(Lifecycle.State.STARTED) { dev.arranque.musica.escena.PreparaVideos.seguir(contexto.applicationContext, rep.estado) } }
    // Mientras suena y la pantalla está a la vista, la posición se actualiza varias veces por segundo.
    LaunchedEffect(ciclo, estado.reproduciendo) {
        ciclo.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (estado.reproduciendo) { rep.refrescar(); delay(250) }
            rep.refrescar()
        }
    }

    // Permiso de notificaciones (Android 13+): sin él no hay notificación ni controles en la pantalla de bloqueo.
    val ctx = LocalContext.current
    fun permitido() = android.os.Build.VERSION.SDK_INT < 33 ||
        ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
    var notifOk by remember { mutableStateOf(permitido()) }
    // Ignis Tube: canciones de YouTube saltadas o pausadas por «Solo con Wi-Fi».
    LaunchedEffect(Unit) {
        dev.arranque.musica.player.MotorMusica.obtener(ctx).avisosRed.collect { texto ->
            ambito.launch { snack.currentSnackbarData?.dismiss(); snack.showSnackbar(texto, duration = SnackbarDuration.Long) }
        }
    }
    // Una cola preparada a mano que se sustituye, o que se limpia: se puede deshacer. En la tele el mando no llega al
    // botón del aviso, así que dice dónde está.
    LaunchedEffect(Unit) {
        rep.avisosCola.collect { texto ->
            ambito.launch {
                snack.currentSnackbarData?.dismiss()
                if (dev.arranque.musica.tele.Tele.activa) snack.showSnackbar("$texto. Se recupera desde la cola", duration = SnackbarDuration.Long)
                else if (snack.showSnackbar(texto, "Deshacer", duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) rep.recuperarCola()
            }
        }
    }
    LaunchedEffect(ciclo) { ciclo.repeatOnLifecycle(Lifecycle.State.RESUMED) { notifOk = permitido() } }
    val pedirNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        notifOk = ok
        if (!ok) try {
            // Android ya no deja preguntar: se lleva al usuario a los ajustes de notificaciones de la app.
            ctx.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName))
        } catch (_: Exception) {}
    }

    fun volverDestino() { destino = pila.removeLastOrNull() }

    // Pestañas en carrusel: se pasa de una a otra deslizando. `pestana` sigue siendo la fuente de verdad (se guarda al
    // girar el móvil); al tocar la barra o volver atrás el carrusel va a ella, y al deslizar se fija cuando se asienta.
    val paginas = rememberPagerState(initialPage = pestana) { titulosPestana.size }
    // Ignis Tube TV: sin carrusel. Con el mando, izquierda y derecha mueven el foco y no cambian de pantalla; las
    // pestañas se eligen en la barra lateral.
    val tele = dev.arranque.musica.tele.Tele.activa
    // Si se elige pestaña desde una pantalla de detalle o la búsqueda, el carrusel no está a la vista: salta sin animar.
    var saltoDirecto by remember { mutableStateOf(false) }
    // Mientras el carrusel va solo a una pestaña elegida (toque o atrás), la barra no debe parpadear con las intermedias.
    var yendoAPestana by remember { mutableStateOf(false) }
    LaunchedEffect(pestana) {
        if (!tele && paginas.currentPage != pestana) {
            yendoAPestana = true
            try {
                if (saltoDirecto || !Ajustes.animaciones) paginas.scrollToPage(pestana) else paginas.animateScrollToPage(pestana)
            } finally { yendoAPestana = false }
        }
        saltoDirecto = false
    }
    LaunchedEffect(paginas) { if (!tele) snapshotFlow { paginas.settledPage }.collect { pestana = it } }
    fun elegirPestana(i: Int) { saltoDirecto = destino != null || buscando; pestana = i }
    // Ignis Tube TV: al abrir o cerrar una pantalla, o al elegir pestaña en la barra lateral, el foco va a ella (si no, se
    // quedaba en la que ya no está y el mando no respondía hasta pulsar varias veces; y la barra se quedaba desplegada).
    val focoContenido = remember { androidx.compose.ui.focus.FocusRequester() }
    val focoReproductor = remember { androidx.compose.ui.focus.FocusRequester() }
    var focoPerdidoReproductor by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var pestanaElegida by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(destino, buscando, pestanaElegida) {
        if (!tele) return@LaunchedEffect
        // Un par de fotogramas: la pantalla nueva ya está compuesta y colocada.
        androidx.compose.runtime.withFrameNanos { }
        androidx.compose.runtime.withFrameNanos { }
        runCatching { focoContenido.requestFocus() }
    }
    // Gesto de atrás: empujoncito lateral hacia el lado del dedo (como mucho 32 dp). La salida, al soltar, es siempre
    // hacia la derecha, como con el botón o la flecha: la pantalla anterior está «a la izquierda».
    val empujeAtras = remember { androidx.compose.animation.core.Animatable(0f) }
    val empujeMaxPx = with(androidx.compose.ui.platform.LocalDensity.current) { 32.dp.toPx() }
    /** Abre una pantalla recordando la actual, para que atrás vuelva a ella. */
    fun abrir(d: Destino) { destino?.let { pila.add(it) }; destino = d }

    // Atrás (botón o deslizar desde un lateral): cierra lo que hay encima, luego vuelve a Inicio y, desde Inicio, hace falta repetirlo para salir.
    var ultimoAtras by remember { mutableLongStateOf(0L) }
    BackHandler(enabled = !dev.arranque.musica.intro.Intro.visible && !dev.arranque.musica.intro.Tutorial.visible) {
        when {
            mostrar -> rep.abrirReproductor(false)
            seleccion.isNotEmpty() -> seleccion = emptySet()
            destino != null -> volverDestino()
            buscando -> { buscando = false; bib.busqueda.value = "" }
            pestana != 0 -> { pestana = 0; pila.clear() }
            else -> {
                val ahora = System.currentTimeMillis()
                if (ahora - ultimoAtras < 2500) alSalir()
                else {
                    ultimoAtras = ahora
                    ambito.launch { snack.currentSnackbarData?.dismiss(); snack.showSnackbar(if (tele) "Para salir, pulsa atrás otra vez" else "Para salir, deslice dos veces desde un lateral", duration = SnackbarDuration.Short) }
                }
            }
        }
    }

    // El mini controlador flotante solo se ofrece en la versión por APK (no si la app viene de Google Play).
    val alOverlay: (() -> Unit)? = if (!dev.arranque.musica.tele.Tele.activa && !dev.arranque.musica.tele.Tele.enPc && dev.arranque.musica.overlay.Distribucion.overlayPermitido(ctx)) ({ abrir(Destino.AjustesOverlay) }) else null
    fun irA(d: Destino) { rep.abrirReproductor(false); buscando = false; bib.busqueda.value = ""; abrir(d) }
    // Ignis Tube: la notificación de novedades de un artista (modo fan) abre su página.
    val artistaPedido by dev.arranque.musica.tube.Aperturas.artista.collectAsState()
    LaunchedEffect(artistaPedido) {
        artistaPedido?.let { irA(Destino.Artista(it)); dev.arranque.musica.tube.Aperturas.artista.value = null }
    }
    // Lo elegido en la bienvenida de la intro o al acabar el tutorial.
    val pantallaPedida by dev.arranque.musica.tube.Aperturas.pantalla.collectAsState()
    LaunchedEffect(pantallaPedida) {
        when (pantallaPedida) {
            dev.arranque.musica.tube.Aperturas.Pantalla.EXPLORAR -> elegirPestana(PESTANA_EXPLORAR)
            dev.arranque.musica.tube.Aperturas.Pantalla.CARPETAS -> destino = Destino.Carpetas
            dev.arranque.musica.tube.Aperturas.Pantalla.AJUSTES -> { elegirPestana(PESTANA_AJUSTES); destino = null; pila.clear() }
            null -> {}
        }
        dev.arranque.musica.tube.Aperturas.pantalla.value = null
    }
    // Los accesos del icono de la app (y los de Windows).
    val accesoPedido by dev.arranque.musica.tube.Aperturas.acceso.collectAsState()
    LaunchedEffect(accesoPedido) {
        val a = accesoPedido ?: return@LaunchedEffect
        dev.arranque.musica.tube.Aperturas.acceso.value = null
        // Aparte: al apagar el pedido se cancela este efecto, y los mixes pueden tardar en estar.
        ambito.launch {
            when (a) {
                dev.arranque.musica.tube.Aperturas.Acceso.SEGUIR -> rep.seguirEscuchando { bib.aviso.value = Aviso("Aún no hay nada que seguir: pon algo") }
                dev.arranque.musica.tube.Aperturas.Acceso.BUSCAR -> {
                    rep.abrirReproductor(false); buscando = false; bib.busqueda.value = ""; destino = null; pila.clear()
                    elegirPestana(PESTANA_EXPLORAR)
                    dev.arranque.musica.tube.Aperturas.enfocarBuscador.value = true
                }
                else -> {
                    val clave = if (a == dev.arranque.musica.tube.Aperturas.Acceso.MIX) "todo" else "auto:favoritas"
                    val m = kotlinx.coroutines.withTimeoutOrNull(8_000) { bib.mixes.first { l -> l.any { it.clave == clave } } }?.first { it.clave == clave }
                    if (m == null) bib.aviso.value = Aviso(if (clave == "todo") "Aún no hay música para hacerte un mix" else "Aún no tienes favoritas")
                    else rep.reproducir(m.canciones, 0, OrigenCola(TipoOrigen.MIX, m.titulo))
                }
            }
        }
    }
    /** Lleva a Explorar con `consulta` ya buscada (desde el menú de una canción de YouTube o el reproductor). */
    fun explorar(consulta: String) {
        elegirPestana(PESTANA_EXPLORAR)   // antes de cerrar lo de encima: así salta sin recorrer las pestañas
        rep.abrirReproductor(false); buscando = false; bib.busqueda.value = ""; destino = null; pila.clear()
        consultaExplorar = consulta
    }
    // Desde el reproductor, pulsar el artista lleva a su página; si la canción tiene varios, se elige cuál.
    fun irAlArtistaDe(c: Cancion) {
        val artistas = c.artistas
        // También si viene de YouTube Music: la página del artista junta lo local y lo de YouTube.
        fun ir(a: String) = irA(Destino.Artista(a))
        when (artistas.size) {
            0 -> Unit
            1 -> ir(artistas[0])
            else -> opciones = c to artistas.map { a -> Accion("Ir al artista: $a", Iconos.Persona) { ir(a) } }
        }
    }
    // En el menú de la canción: cada artista con su línea o, si son muchos, una sola que los enseña todos.
    fun accionesArtistas(c: Cancion): List<Accion> = when {
        c.artistas.size == 1 -> listOf(Accion("Ir al artista", Iconos.Persona) { irA(Destino.Artista(c.artistas[0])) })
        c.artistas.size > 3 -> listOf(Accion("Ir a uno de los ${c.artistas.size} artistas…", Iconos.Persona) { irAlArtistaDe(c) })
        else -> c.artistas.map { a -> Accion("Ir al artista: $a", Iconos.Persona) { irA(Destino.Artista(a)) } }
    }
    // Canciones de YouTube Music: no están en la biblioteca, así que sin etiquetas, listas ni álbum local.
    // En la tele no: se elige en el móvil, que tiene los archivos, y ella lo recibe.
    fun accionVersion(c: Cancion): Accion? = if (tele) null else rep.enLineaDe(c)?.let { yt -> Accion("Elegir la versión que suena…", Iconos.Carpeta) { eligiendoVersion = yt } }
    fun accionesEnLinea(c: Cancion, extra: List<Accion>): List<Accion> = buildList {
        add(Accion("Reproducir a continuación", Iconos.Siguiente) { rep.alCola(c, true) })
        add(Accion("Añadir a la cola", Iconos.ColaMusica) { rep.alCola(c, false) })
        if (Colas.estado.caben) add(Accion("Reproducir en una cola nueva", Iconos.ColaNueva) { rep.reproducirEnColaNueva(listOf(c), 0) })
        // Se guarda en la base (sin salir en la biblioteca) para que pueda ir en listas.
        add(Accion("Añadir a listas…", Iconos.ListaMas) { ambito.launch { dev.arranque.musica.tube.guardarEnLinea(ctx, listOf(c)); paraListas = listOf(c) } })
        addAll(accionesArtistas(c))
        addAll(extra)
        accionVersion(c)?.let(::add)
        add(Accion("Compartir", Iconos.Compartir) { compartiendo = c })
    }
    fun accionesDe(c: Cancion, extra: List<Accion> = emptyList()): List<Accion> = if (c.origen == dev.arranque.musica.domain.Origen.YOUTUBE) accionesEnLinea(c, extra) else buildList {
        add(Accion("Reproducir a continuación", Iconos.Siguiente) { rep.alCola(c, true) })
        add(Accion("Añadir a la cola", Iconos.ColaMusica) { rep.alCola(c, false) })
        if (Colas.estado.caben) add(Accion("Reproducir en una cola nueva", Iconos.ColaNueva) { rep.reproducirEnColaNueva(listOf(c), 0) })
        add(Accion(if (c.id in favoritos) "Quitar de favoritas" else "Añadir a favoritas", if (c.id in favoritos) Iconos.Corazon else Iconos.CorazonVacio) { bib.alternarFavorito(c.id) })
        add(Accion("Añadir a listas…", Iconos.ListaMas) { paraListas = listOf(c) })
        if (c.albumConocido != null) add(Accion("Ir al álbum", Iconos.Disco) { irA(Destino.Album(c.album)) })
        addAll(accionesArtistas(c))
        addAll(extra)
        // Suena tu archivo, pero se pidió la de YouTube Music.
        accionVersion(c)?.let(::add)
        if (!tele) add(Accion("Compartir", Iconos.Compartir) { compartiendo = c })
        add(Accion("Editar etiquetas", Iconos.Editar) { editando = listOf(c) })
        add(Accion("Información del archivo", Iconos.Info) { info = c })
    }
    fun abrirOpciones(c: Cancion, extra: List<Accion> = emptyList()) { opciones = c to accionesDe(c, extra) }

    val enSeleccion = seleccion.isNotEmpty()
    // Al deslizar entre pestañas, la barra y el título muestran la que ocupa más de media pantalla.
    val pestanaVista = if (!tele && destino == null && !buscando && !yendoAPestana) paginas.currentPage else pestana
    // La marca de la barra inferior va donde va el carrusel, también a medio camino; sin el carrusel a la vista (o con la
    // animación apagada), salta a la pestaña fija como antes. Solo se ve cuando la barra marca una pestaña.
    val marca = remember { MarcaPestanas(titulosPestana.size) }
    val posicionMarca = {
        if (Animacion.MARCA_PESTANAS.activa && destino == null && !buscando) paginas.currentPage + paginas.currentPageOffsetFraction
        else pestanaVista.toFloat()
    }
    val marcaVisible by androidx.compose.animation.core.animateFloatAsState(
        if (destino == null || pestanaVista == PESTANA_AJUSTES) 1f else 0f, Animacion.MARCA_PESTANAS.spec(tween(ms(150))), label = "marca-pestana",
    )
    val buscandoAhora = buscando && busquedaAplicada.isNotBlank()
    // En horizontal la barra de pestañas pasa a un lateral: la altura es lo que falta.
    val horizontal = androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

    // La capa de transición compartida permite que la portada viaje del mini reproductor al reproductor completo.
    androidx.compose.animation.SharedTransitionLayout(Modifier.fillMaxSize()) {
    val sonandoAhora by rep.reproduciendo.collectAsState()
    // Lo que pasa por detrás de la barra de pestañas de vidrio (estilo Cristal).
    val vidrio = rememberHazeState()
    // Barra de Cristal plegada al bajar por una lista; se vuelve a abrir al cambiar de pantalla, pestaña o búsqueda.
    val plegado = remember { PlegadoBarra() }
    LaunchedEffect(pestanaVista, destino, buscando) { plegado.plegada = false }
    CompositionLocalProvider(LocalTransicionCompartida provides this@SharedTransitionLayout, LocalReproduciendo provides sonandoAhora, LocalVidrio provides vidrio.takeUnless { tele }) {
    // Ignis Tube TV: el botón de buscar o de voz del mando, si le llega a la app, abre la búsqueda y empieza a escuchar.
    val teclaVoz = if (!tele) Modifier else Modifier.onPreviewKeyEvent { ev ->
        if (ev.nativeKeyEvent.keyCode != android.view.KeyEvent.KEYCODE_SEARCH && ev.nativeKeyEvent.keyCode != android.view.KeyEvent.KEYCODE_VOICE_ASSIST) return@onPreviewKeyEvent false
        if (ev.nativeKeyEvent.action == android.view.KeyEvent.ACTION_UP) {
            rep.abrirReproductor(false); destino = null; pila.clear(); buscando = false; bib.busqueda.value = ""
            dev.arranque.musica.tele.Dictado.pedido = true
            elegirPestana(PESTANA_EXPLORAR)
        }
        true
    }
    Surface(Modifier.fillMaxSize().then(teclaVoz), color = Paleta.Lienzo) {
        Box(Modifier.fillMaxSize()) {
          Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
            // La barra lateral conserva el indicador de Material: una marca que subiera y bajara con el dedo iría en
            // otra dirección que la pantalla, que se desliza de lado.
            // Ignis Tube TV: barra lateral de cristal que se despliega con el foco, con lo que suena y el modo.
            if (dev.arranque.musica.tele.Tele.activa) dev.arranque.musica.tele.RielTele(
                iconosPestana, titulosPestana, pestanaVista.takeIf { (destino == null || it == PESTANA_AJUSTES) && !enSeleccion }, estado.actual,
                alElegir = { i -> pestanaElegida++; elegirPestana(i); destino = null; pila.clear(); buscando = false; bib.busqueda.value = ""; seleccion = emptySet() },
                alAbrirReproductor = { rep.abrirReproductor(true) },
            )
            else if (horizontal && esCristal) RielCristal(
                iconosPestana, titulosPestana, pestanaVista.takeIf { (destino == null || it == PESTANA_AJUSTES) && !enSeleccion },
            ) { i -> elegirPestana(i); destino = null; pila.clear(); buscando = false; bib.busqueda.value = ""; seleccion = emptySet() }
            else if (horizontal && esEscena) dev.arranque.musica.escena.RielEscena(
                iconosPestana, titulosPestana, pestanaVista.takeIf { (destino == null || it == PESTANA_AJUSTES) && !enSeleccion },
            ) { i -> elegirPestana(i); destino = null; pila.clear(); buscando = false; bib.busqueda.value = ""; seleccion = emptySet() }
            else if (horizontal) NavigationRail(
                containerColor = Paleta.Superficie.copy(alpha = 0.86f), windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical),
            ) {
                Spacer(Modifier.weight(1f))
                iconosPestana.forEachIndexed { i, ic ->
                    NavigationRailItem(
                        selected = pestanaVista == i && (destino == null || i == PESTANA_AJUSTES) && !enSeleccion, onClick = { elegirPestana(i); destino = null; pila.clear(); buscando = false; bib.busqueda.value = ""; seleccion = emptySet() },
                        icon = { Icon(ic, null) }, label = { Text(titulosPestana[i], fontSize = 11.sp) },
                        colors = NavigationRailItemDefaults.colors(selectedIconColor = Paleta.Primario, selectedTextColor = Paleta.Primario, indicatorColor = Paleta.ContenedorPrimario),
                    )
                }
                Spacer(Modifier.weight(1f))
            }
            Scaffold(
                Modifier.weight(1f),
                contentWindowInsets = ScaffoldDefaults.contentWindowInsets.only(WindowInsetsSides.Vertical),
                containerColor = Paleta.Lienzo,
                snackbarHost = { AvisosInferiores(snack) },
                topBar = {
                    Crossfade(
                        targetState = BarraClave(enSeleccion, destino, buscando, pestanaVista),
                        animationSpec = if (tele) androidx.compose.animation.core.snap() else tween(ms(130)), label = "barra-superior",
                    ) { k ->
                    when {
                        k.enSeleccion -> BarraSuperior("${seleccion.size} seleccionadas", alAtras = { seleccion = emptySet() }) {
                            TextButton(onClick = { seleccion = canciones.map { it.id }.toSet() }) { Text("TODO", color = Paleta.Secundario, fontWeight = FontWeight.Bold) }
                        }
                        // Ignis Tube: la página de artista lleva su propia barra, encima de la foto.
                        k.destino is Destino.Artista || k.destino is Destino.GeneroEnLinea -> Box(Modifier)
                        // Ignis Tube TV: las pestañas van a pantalla completa; el título lo lleva cada una.
                        tele && ((k.destino == null && !k.buscando) || k.destino.esColeccion) -> Box(Modifier)
                        k.destino != null -> BarraSuperior(
                            when (val d = k.destino) {
                                is Destino.Album -> d.nombre; is Destino.Artista -> d.nombre; is Destino.DiscoEnLinea -> d.titulo; is Destino.MasEnLinea -> d.titulo; is Destino.RadioEnLinea -> "Radio"; is Destino.ListaEnLinea -> d.titulo; is Destino.Lista -> listas.firstOrNull { it.id == d.id }?.nombre ?: d.nombre; is Destino.AnadirALista -> "Añadir canciones"
                                is Destino.EditorMezcla -> "Editor de mezcla"
                                is Destino.EditorTransicion -> "Transición"
                                is Destino.Descubrir -> "Descubrir"
                                is Destino.Mix -> mixDe(d.clave)?.titulo ?: if (d.clave.startsWith(dev.arranque.musica.domain.ListaPorReglas.CLAVE)) "Lista" else "Mix"
                                is Destino.Carpeta -> d.ruta.nombre
                                Destino.Ecualizador -> "Ecualizador"; Destino.Estadisticas -> "Estadísticas de escucha"; Destino.Historial -> "Historial"
                                Destino.Ajustes -> "Ajustes"; Destino.AjustesApariencia -> "Apariencia"
                                Destino.AjustesLibreria -> if (dev.arranque.musica.tele.Tele.activa) "Tu móvil" else "Librería local"; Destino.AjustesLetra -> "Letra"; Destino.AjustesSonido -> "Sonido"; Destino.AjustesOverlay -> "Mini controlador"; Destino.AjustesAnimaciones -> "Animaciones"; Destino.AjustesTele -> if (dev.arranque.musica.tele.Tele.enPc) "Tu móvil" else "Tele y PC"; Destino.AjustesYouTube -> "YouTube Music"; Destino.Duplicados -> "Duplicados"
                                else -> if (dev.arranque.musica.tele.Tele.activa) "Tu móvil" else "Carpetas de música"
                            },
                            alAtras = { volverDestino() },
                        )
                        k.buscando -> Row(Modifier.statusBarsPadding().height(64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { buscando = false; bib.busqueda.value = "" }) { Icon(Iconos.Atras, "Cerrar búsqueda") }
                            // Al abrir la búsqueda, el cursor va al campo y sale el teclado sin tener que tocarlo.
                            val foco = remember { androidx.compose.ui.focus.FocusRequester() }
                            val teclado = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
                            LaunchedEffect(Unit) {
                                kotlinx.coroutines.delay(60)   // tras el primer fotograma, ya colocado
                                runCatching { foco.requestFocus() }
                                teclado?.show()
                            }
                            CampoTexto(
                                busqueda, { bib.busqueda.value = it }, Modifier.weight(1f).focusRequester(foco), singleLine = true,
                                placeholder = { Text("Canciones, artistas, álbumes", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                leadingIcon = { Icon(Iconos.Buscar, null, tint = Paleta.TextoSec) },
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { teclado?.hide() }),
                                // En Cristal, campo en píldora y sin borde, como la barra de búsqueda de iOS.
                                shape = if (esCristal) RoundedCornerShape(50) else RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Paleta.Superficie, unfocusedContainerColor = Paleta.Superficie,
                                    unfocusedBorderColor = if (esCristal) Color.Transparent else Paleta.Borde, focusedBorderColor = if (esCristal) Color.Transparent else Paleta.Primario,
                                ),
                                trailingIcon = { if (busqueda.isNotEmpty()) IconButton(onClick = { bib.busqueda.value = "" }) { Icon(Iconos.Cerrar, "Borrar texto") } },
                            )
                        }
                        k.pestana == PESTANA_AJUSTES || k.pestana == PESTANA_EXPLORAR -> BarraSuperior(titulosPestana[k.pestana])
                        else -> BarraSuperior(if (k.pestana == 0) dev.arranque.musica.inicio.saludo() else titulosPestana[k.pestana]) {
                            IconButton(onClick = { buscando = true }) { Icon(Iconos.Buscar, "Buscar") }
                        }
                    }
                    }
                },
                bottomBar = {
                    AnimatedContent(
                        targetState = enSeleccion,
                        transitionSpec = { (slideInVertically(tween(ms(180), easing = suavizado)) { it / 2 } + fadeIn(tween(ms(150)))) togetherWith fadeOut(tween(ms(100))) },
                        label = "barra-inferior",
                    ) { enSel -> if (enSel) {
                        val elegidas = canciones.filter { it.id in seleccion }
                        NavigationBar(containerColor = Paleta.Superficie.copy(alpha = 0.86f)) {
                            NavigationBarItem(false, { rep.reproducir(elegidas, 0); seleccion = emptySet() }, { Icon(Iconos.Reproducir, null) }, label = { Text("Reproducir", fontSize = 11.sp) })
                            NavigationBarItem(false, { elegidas.forEach { rep.alCola(it, false) }; seleccion = emptySet() }, { Icon(Iconos.ColaMusica, null) }, label = { Text("A la cola", fontSize = 11.sp) })
                            NavigationBarItem(false, { paraListas = elegidas }, { Icon(Iconos.ListaMas, null) }, label = { Text("A lista", fontSize = 11.sp) })
                            NavigationBarItem(false, { editando = elegidas }, { Icon(Iconos.Editar, null) }, label = { Text("Editar", fontSize = 11.sp) })
                        }
                    } else Box { if (!horizontal) Box(Modifier.matchParentSize().bordeDesenfocado(haciaArriba = false)); Column {
                        AnimatedVisibility(estado.error != null, enter = expandVertically(tween(ms(180))) + fadeIn(tween(ms(150))), exit = shrinkVertically(tween(ms(150))) + fadeOut(tween(ms(100)))) {
                            Column { AvisoError(estado.error ?: "", rep::saltarError); Spacer(Modifier.height(6.dp)) }
                        }
                        // Ignis Tube: en qué otro aparato suena, o en cuál se puede poner.
                        if (!dev.arranque.musica.tele.Tele.activa) dev.arranque.musica.tube.BarraAparatos(estado.actual != null)
                        // En la tele, lo que suena va en la barra lateral.
                        // En Prisma, en vertical, lo que suena y las pestañas son una sola pieza de cristal.
                        val enMuelle = esPrisma && !horizontal
                        val sonandoAbajo: @Composable () -> Unit = { AnimatedVisibility(estado.actual != null && !dev.arranque.musica.tele.Tele.activa, enter = expandVertically(tween(ms(200), easing = suavizado)) + fadeIn(tween(ms(150))), exit = shrinkVertically(tween(ms(160))) + fadeOut(tween(ms(100)))) {
                            MiniReproductorVivo(rep)
                        } }
                        if (!enMuelle) sonandoAbajo()
                        if (enMuelle) MuellePrisma {
                            sonandoAbajo()
                            PestanasPrisma(iconosPestana, titulosPestana, pestanaVista.takeIf { destino == null || it == PESTANA_AJUSTES }) { i -> elegirPestana(i); destino = null; pila.clear(); buscando = false; bib.busqueda.value = "" }
                        }
                        else if (!horizontal && esCristal) BarraPestanasCristal(
                            iconosPestana, titulosPestana, pestanaVista.takeIf { destino == null || it == PESTANA_AJUSTES }, pestanaVista, plegado.plegada,
                            alDesplegar = { plegado.plegada = false },
                            alBuscar = if (destino == null && pestanaVista != PESTANA_AJUSTES && pestanaVista != PESTANA_EXPLORAR) ({ buscando = true }) else null,
                        ) { i -> elegirPestana(i); destino = null; pila.clear(); buscando = false; bib.busqueda.value = "" }
                        else if (!horizontal && esEscena) dev.arranque.musica.escena.BarraPestanasEscena(
                            iconosPestana, titulosPestana, pestanaVista.takeIf { destino == null || it == PESTANA_AJUSTES },
                        ) { i -> elegirPestana(i); destino = null; pila.clear(); buscando = false; bib.busqueda.value = "" }
                        else if (!horizontal) NavigationBar(
                            Modifier.background(Paleta.Superficie.copy(alpha = 0.86f))
                                .then(marca.barra(posicionMarca, { marcaVisible }, 64.dp) { Paleta.ContenedorPrimario }),
                            containerColor = Color.Transparent,
                        ) {
                            iconosPestana.forEachIndexed { i, ic ->
                                NavigationBarItem(
                                    selected = pestanaVista == i && (destino == null || i == PESTANA_AJUSTES), onClick = { elegirPestana(i); destino = null; pila.clear(); buscando = false; bib.busqueda.value = "" },
                                    icon = { Icon(ic, null, marca.icono(i)) }, label = { Text(titulosPestana[i], fontSize = 11.sp) },
                                    colors = NavigationBarItemDefaults.colors(selectedIconColor = Paleta.Primario, selectedTextColor = Paleta.Primario, indicatorColor = Color.Transparent),
                                )
                            }
                        }
                    } } }
                },
            ) { m ->
                CompositionLocalProvider(LocalRellenoInferior provides m.calculateBottomPadding()) {
                Box(Modifier.fillMaxSize()) {
                val bajada = remember { BajadaLista() }.also { it.fijarVista(pestanaVista, destino, buscandoAhora) }
                // La página de artista va a pantalla completa, con la foto bajo la barra de estado.
                Column(Modifier.padding(top = if (destino is Destino.Artista || destino is Destino.GeneroEnLinea || (tele && ((destino == null && !buscando) || destino.esColeccion))) 0.dp else m.calculateTopPadding()).fillMaxSize().then(if (esCristal && !tele) Modifier.hazeSource(vidrio).nestedScroll(plegado).nestedScroll(bajada) else Modifier)) {
                    // Avisos superiores: con la animación activa aparecen y se van plegándose, sin empujar la lista de golpe.
                    val bAnim = Animacion.BANNERS
                    val bEntra = expandVertically(bAnim.specFinita(tween(ms(200)))) + fadeIn(bAnim.specFinita(tween(ms(160))))
                    val bSale = shrinkVertically(bAnim.specFinita(tween(ms(160)))) + fadeOut(bAnim.specFinita(tween(ms(120))))
                    AnimatedVisibility(bib.escaneando.collectAsState().value, enter = bEntra, exit = bSale) {
                        BarraProgreso(Modifier.fillMaxWidth().height(3.dp), color = Paleta.Primario, trackColor = Paleta.Borde)
                    }
                    // En la tele no hay pantalla de bloqueo ni panel de notificaciones: el aviso sobraba.
                    AnimatedVisibility(!tele && !notifOk && estado.actual != null, enter = bEntra, exit = bSale) { Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paleta.Superficie)
                            .border(1.dp, Paleta.Primario.copy(alpha = 0.6f), RoundedCornerShape(12.dp)).padding(start = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Activa las notificaciones para controlar la música desde la pantalla de bloqueo.", Modifier.weight(1f), fontSize = 13.sp)
                        TextButton(onClick = { pedirNotif.launch(android.Manifest.permission.POST_NOTIFICATIONS) }) { Text("Activar", color = Paleta.Secundario, fontWeight = FontWeight.Bold) }
                    } }
                    // Se recuerda el último texto para que el aviso se vea mientras se pliega al descartarlo.
                    var ultimoAviso by remember { mutableStateOf("") }
                    aviso?.let { ultimoAviso = it.texto }
                    AnimatedVisibility(aviso != null && destino != Destino.Carpetas, enter = bEntra, exit = bSale) { AvisoSync(ultimoAviso, bib::descartarAviso) }

                    // Transición «buscable»: el gesto de atrás predictivo la mueve con el dedo antes de confirmar.
                    val clave = VistaClave(0, destino, buscandoAhora, if (destino != null) pila.size + 1 else 0)
                    val estadoVista = remember { SeekableTransitionState(clave) }
                    // Ignis Tube TV: al instante. Con el mando se encadenan cambios rápidos y la transición se quedaba a medias,
                    // con dos pantallas superpuestas; además, en la tele cada animación de pantalla completa se nota lenta.
                    LaunchedEffect(clave) { if (tele) estadoVista.snapTo(clave) else estadoVista.animateTo(clave) }
                    PredictiveBackHandler(enabled = Animacion.ATRAS_PREDICTIVO.activa && destino != null && !mostrar && !enSeleccion) { eventos ->
                        val previa = pila.lastOrNull()
                        // La clave que habrá tras volverDestino(): misma pestaña y búsqueda, un nivel menos de pila.
                        val anterior = VistaClave(0, previa, buscandoAhora, if (previa != null) pila.size else 0)
                        try {
                            eventos.collect { e ->
                                // El dedo solo recorre el primer tramo (encoger y asomar la de debajo), más el empujoncito
                                // hacia su lado: desde el borde izquierdo a la derecha, desde el derecho a la izquierda.
                                val lado = if (e.swipeEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
                                estadoVista.seekTo(e.progress * TRAMO_GESTO, anterior)
                                empujeAtras.snapTo(lado * e.progress * empujeMaxPx)
                            }
                            // Al soltar: el empujón vuelve a cero mientras la transición termina saliendo por la derecha.
                            ambito.launch { empujeAtras.animateTo(0f, tween(MS_RAPIDO, easing = suavizado)) }
                            volverDestino()   // cambia la clave: el LaunchedEffect termina la transición desde donde la dejó el dedo
                        } catch (c: CancellationException) {
                            // Gesto cancelado: la pantalla vuelve a su sitio (en el ámbito de la pantalla, que sigue vivo).
                            ambito.launch { estadoVista.animateTo(estadoVista.currentState) }
                            ambito.launch { empujeAtras.animateTo(0f, tween(MS_RAPIDO, easing = suavizado)) }
                            throw c
                        }
                    }
                    rememberTransition(estadoVista, label = "pantalla").AnimatedContent(
                        modifier = if (tele) Modifier.fillMaxSize().focusRequester(focoContenido).focusGroup() else Modifier.fillMaxSize(),
                        transitionSpec = {
                            // Ignis Tube TV: sin transición (ver arriba).
                            if (tele) return@AnimatedContent (androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None).using(null)
                            val nivelNuevo = if (targetState.destino != null) 1 else 0
                            val nivelViejo = if (initialState.destino != null) 1 else 0
                            val dir = when {
                                nivelNuevo > nivelViejo -> 1                                                                         // entra una pantalla de detalle: llega desde la derecha
                                nivelNuevo < nivelViejo -> -1                                                                        // se vuelve atrás: sale hacia la derecha
                                nivelNuevo == 1 && targetState.destino != initialState.destino ->                                    // entre dos detalles: según la pila
                                    if (targetState.profundidad < initialState.profundidad) -1 else 1
                                targetState.buscar != initialState.buscar -> 0                                                       // búsqueda: solo se funde
                                targetState.pestana > initialState.pestana -> 2                                                      // pestaña a la derecha
                                else -> -2                                                                                           // pestaña a la izquierda
                            }
                            val t = tween<Float>(MS_RAPIDO, easing = suavizado)
                            val ti = tween<androidx.compose.ui.unit.IntOffset>(MS_RAPIDO, easing = suavizado)
                            // Ignis Tube: de Explorar a un género, la página crece desde la tarjeta pulsada y Explorar se aleja un poco.
                            val zoom = dir == 1 && targetState.destino is Destino.GeneroEnLinea && initialState.destino == null && Animacion.TARJETAS.activa
                            val tz = tween<Float>(ms(320), easing = suavizado)
                            if (zoom) ((scaleIn(tz, initialScale = 0.6f, transformOrigin = dev.arranque.musica.tube.OrigenZoom.origen) + fadeIn(tween(ms(160)))) togetherWith
                                (scaleOut(tz, targetScale = 0.94f) + fadeOut(tween(ms(220))))).using(SizeTransform(clip = false))
                            else when (dir) {
                                1 -> (slideInHorizontally(ti) { it / 4 } + fadeIn(t)) togetherWith (slideOutHorizontally(ti) { -it / 8 } + fadeOut(tween(MS_RAPIDO / 2)))
                                // Atrás, en dos tramos. Primero (el que recorre el dedo en el gesto) la pantalla que se va,
                                // opaca y por encima, encoge y la de debajo aparece. Después sale hacia la derecha y la de
                                // debajo se recoloca desde la izquierda. Solo se funde al final, para no mezclar textos.
                                -1 -> {
                                    val tramo = (MS_RAPIDO * TRAMO_GESTO).toInt()
                                    val resto = (MS_RAPIDO - tramo).coerceAtLeast(1)
                                    val desliz = tween<androidx.compose.ui.unit.IntOffset>(resto, delayMillis = tramo, easing = suavizado)
                                    ((slideInHorizontally(desliz) { -it / 8 } + fadeIn(tween(tramo.coerceAtLeast(1)), initialAlpha = 0.5f)) togetherWith
                                        (scaleOut(tween(tramo.coerceAtLeast(1), easing = suavizado), targetScale = 0.9f) + slideOutHorizontally(desliz) { it / 3 } +
                                            fadeOut(tween(MS_RAPIDO / 3, delayMillis = MS_RAPIDO * 2 / 3))))
                                        .apply { targetContentZIndex = -1f }
                                }
                                2 -> (slideInHorizontally(ti) { it / 8 } + fadeIn(t)) togetherWith (slideOutHorizontally(ti) { -it / 8 } + fadeOut(tween(MS_RAPIDO / 2)))
                                -2 -> (slideInHorizontally(ti) { -it / 8 } + fadeIn(t)) togetherWith (slideOutHorizontally(ti) { it / 8 } + fadeOut(tween(MS_RAPIDO / 2)))
                                else -> fadeIn(tween(ms(150))) togetherWith fadeOut(tween(ms(100)))
                            }.using(SizeTransform(clip = false))
                        },
                    ) { v -> CapaPantalla(transition, { empujeAtras.value }) {
                        when (val d = v.destino) {
                            // Ignis Tube TV: en lugar de carpetas, el móvil emparejado.
                            Destino.Carpetas -> if (dev.arranque.musica.tele.Tele.activa) dev.arranque.musica.tele.PantallaMovilTele(bib) else PantallaCarpetas(bib)
                            is Destino.Carpeta -> DetalleCarpeta(d.ruta, todas, rep, { abrir(Destino.Carpeta(it)) }) { abrirOpciones(it) }
                            Destino.Ecualizador -> Box(Modifier.padding(horizontal = 16.dp)) { VistaEcualizador(rep) }
                            Destino.Estadisticas -> EstadisticasVivas(bib, { abrir(Destino.Historial) }) { abrir(Destino.Artista(it)) }
                            Destino.Historial -> PantallaHistorial(bib, rep) { abrirOpciones(it) }
                            Destino.Ajustes -> PantallaAjustes({ abrir(Destino.AjustesApariencia) }, { abrir(Destino.AjustesLibreria) }, { abrir(Destino.AjustesLetra) }, { abrir(Destino.Estadisticas) }, { abrir(Destino.Ecualizador) }, { abrir(Destino.AjustesSonido) }, { abrir(Destino.AjustesTele) }, alOverlay) { abrir(Destino.AjustesYouTube) }
                            Destino.AjustesApariencia -> PantallaApariencia { abrir(Destino.AjustesAnimaciones) }
                            Destino.AjustesLibreria -> if (dev.arranque.musica.tele.Tele.activa) dev.arranque.musica.tele.PantallaMovilTele(bib) else PantallaAjustesLibreria(bib, { abrir(Destino.Carpetas) }, { abrir(Destino.Duplicados) })
                            Destino.Duplicados -> PantallaDuplicados(bib, rep)
                            Destino.AjustesLetra -> PantallaAjustesLetra()
                            Destino.AjustesSonido -> PantallaAjustesSonido(rep)
                            Destino.AjustesOverlay -> PantallaAjustesOverlay()
                            Destino.AjustesTele -> if (dev.arranque.musica.tele.Tele.enPc) dev.arranque.musica.tele.PantallaMovilTele(bib) else PantallaAjustesTele()
                            Destino.AjustesYouTube -> PantallaAjustesYouTube { abrir(Destino.Artista(it)) }
                            Destino.AjustesAnimaciones -> PantallaAjustesAnimaciones()
                            is Destino.Mix -> {
                                val mix = mixDe(d.clave)
                                val deReglas = porReglas.firstOrNull { it.lista.clave == d.clave }?.lista
                                var editarReglas by remember(d.clave) { mutableStateOf(false) }
                                if (editarReglas && deReglas != null) EditorReglas(deReglas, bib) { editarReglas = false }
                                if (mix == null) EstadoVacio(Iconos.Aleatorio, "Mix no disponible", "Vuelve a Inicio para ver tus mixes.")
                                else {
                                    // Los mixes automáticos también tienen su mezcla guardada y su editor, como las listas.
                                    val clave = dev.arranque.musica.domain.ClaveMezcla.mix(mix.clave)
                                    DetalleColeccion(
                                        titulo = mix.titulo, subtitulo = mix.subtitulo, canciones = mix.canciones, rep = rep, numerar = false, alMenu = { abrirOpciones(it) }, enlace = null, tipoOrigen = if (deReglas != null) TipoOrigen.LISTA else TipoOrigen.MIX,
                                        debajo = {
                                            if (deReglas != null) {
                                                BotonContorno(onClick = { editarReglas = true }) { Icon(Iconos.Editar, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Editar reglas") }
                                                Spacer(Modifier.height(10.dp))
                                            }
                                            MezclaDeLaColeccion(clave, mix.canciones, rep) { abrir(Destino.EditorMezcla(clave)) }
                                            // Ignis Tube: si un mix gusta, se guarda como lista y se le van añadiendo canciones.
                                            Spacer(Modifier.height(10.dp))
                                            dev.arranque.musica.tube.BotonGuardarComoLista(mix.titulo, mix.canciones)
                                        },
                                    )
                                }
                            }
                            is Destino.Album -> {
                                val pistas = remember(todas, d.nombre) { todas.filter { it.album == d.nombre }.sortedWith(compareBy({ it.pista }, { it.titulo.lowercase() })) }
                                // Los archivos sin etiqueta comparten «Álbum desconocido», que no es un álbum.
                                val esAlbum = pistas.firstOrNull()?.albumConocido != null
                                // Ignis Tube: también las pistas del disco que no tienes, de YouTube Music.
                                val completo = dev.arranque.musica.tube.rememberAlbumCompleto(d.nombre.takeIf { esAlbum }, pistas)
                                val faltan = completo.size - pistas.size
                                androidx.compose.runtime.CompositionLocalProvider(LocalPortadaDelDisco provides pistas.firstOrNull()?.uri) {
                                    DetalleColeccion(
                                        titulo = d.nombre, subtitulo = pistas.firstOrNull()?.artista ?: "", canciones = completo, rep = rep, numerar = true,
                                        tipoOrigen = TipoOrigen.ALBUM.takeIf { esAlbum }, ficha = pistas,
                                        extra = if (faltan <= 0) null else { { Text("${pistas.size} en tu biblioteca", color = Paleta.TextoSec, fontSize = 13.sp) } },
                                        alMenu = { abrirOpciones(it) }, enlace = pistas.firstOrNull()?.artistas?.firstOrNull()?.let { a -> "Ver discografía completa" to { abrir(Destino.Artista(a)) } },
                                    )
                                }
                            }
                            is Destino.Artista -> {
                                val pistas = remember(todas, d.nombre) { todas.filter { it.tieneArtista(d.nombre) }.sortedWith(compareBy({ it.album.lowercase() }, { it.pista })) }
                                // Ignis Tube: la misma página junta lo local y lo de YouTube Music.
                                dev.arranque.musica.tube.PaginaArtista(
                                    d.nombre, pistas, rep, { abrirOpciones(it) }, { explorar(it) }, { volverDestino() },
                                    abrirDisco = { abrir(Destino.DiscoEnLinea(it.id, it.titulo)) },
                                    abrirMas = { t, e -> abrir(Destino.MasEnLinea(t, e.id, e.params.orEmpty())) },
                                    abrirArtista = { abrir(Destino.Artista(it)) },
                                )
                            }
                            is Destino.DiscoEnLinea -> dev.arranque.musica.tube.PaginaDisco(d.id, d.titulo, rep, { abrirOpciones(it) }) { abrir(Destino.Artista(it)) }
                            is Destino.RadioEnLinea -> dev.arranque.musica.tube.PaginaRadio(d.artista, rep, { abrirOpciones(it) }) { abrir(Destino.Artista(it)) }
                            is Destino.ListaEnLinea -> dev.arranque.musica.tube.PaginaListaEnLinea(d.id, d.titulo, rep) { abrirOpciones(it) }
                            is Destino.GeneroEnLinea -> dev.arranque.musica.tube.PaginaGenero(remember(d) { d.genero() }, { volverDestino() }) {
                                abrir(Destino.ListaEnLinea(it.id, it.titulo))
                            }
                            is Destino.MasEnLinea -> dev.arranque.musica.tube.PantallaMasEnLinea(dev.arranque.musica.domain.EnlaceEnLinea(d.id, d.params.ifEmpty { null })) {
                                abrir(Destino.DiscoEnLinea(it.id, it.titulo))
                            }
                            is Destino.AnadirALista -> PantallaAnadirCanciones(d.id, todas, bib) { volverDestino() }
                            is Destino.EditorTransicion -> {
                                val de = todas.firstOrNull { it.id == d.de }
                                val a = todas.firstOrNull { it.id == d.a }
                                if (de != null && a != null) PantallaEditorTransicion(de, a, rep) { volverDestino() }
                                else EstadoVacio(Iconos.Orden, "Transición no disponible", "Alguna de las dos canciones ya no está en la biblioteca.")
                            }
                            is Destino.EditorMezcla -> {
                                val listaId = dev.arranque.musica.domain.ClaveMezcla.listaId(d.clave)
                                val mixClave = dev.arranque.musica.domain.ClaveMezcla.mixClave(d.clave)
                                // null mientras se leen las canciones: así no se prepara una mezcla vacía.
                                val deLista by remember(listaId) { listaId?.let { bib.cancionesDeLista(it) } ?: kotlinx.coroutines.flow.flowOf(null) }
                                    .collectAsState(initial = null as List<Cancion>?)
                                val cs = if (mixClave != null) mixDe(mixClave)?.canciones else deLista
                                if (cs != null) PantallaEditorMezcla(d.clave, cs, rep) { de, a -> abrir(Destino.EditorTransicion(de.id, a.id)) }
                                else if (mixClave != null) EstadoVacio(Iconos.Aleatorio, "Mix no disponible", "Vuelve a Inicio para ver tus mixes.")
                            }
                            is Destino.Descubrir -> listas.firstOrNull { it.id == d.id }?.let { l ->
                                PantallaDescubrir(l.id, l.nombre, d.semilla, bib, rep) { volverDestino() }
                            } ?: EstadoVacio(Iconos.ColaMusica, "Lista no disponible", "Puede que se haya eliminado.")
                            is Destino.Lista -> listas.firstOrNull { it.id == d.id }?.let { l ->
                                DetalleLista(
                                    l, bib, rep, { abrir(Destino.AnadirALista(l.id)) }, { abrir(Destino.Descubrir(l.id, null)) },
                                    { abrir(Destino.EditorMezcla(dev.arranque.musica.domain.ClaveMezcla.lista(l.id))) }, { c, extra -> abrirOpciones(c, extra) },
                                ) { portada, extra, mezcla, cs ->
                                    DetalleColeccion(
                                        titulo = l.nombre, subtitulo = "Lista", canciones = cs, rep = rep, numerar = false, alMenu = {}, enlace = null, tipoOrigen = TipoOrigen.LISTA,
                                        extras = { c, i ->
                                            buildList {
                                                add(Accion("Quitar de esta lista", Iconos.Borrar) { bib.quitarDeLista(l.id, c.id) })
                                                if (i > 0) add(Accion("Subir", Iconos.Anterior) { bib.moverEnLista(l.id, i, i - 1) })
                                                if (i < cs.lastIndex) add(Accion("Bajar", Iconos.Siguiente) { bib.moverEnLista(l.id, i, i + 1) })
                                            }
                                        },
                                        alMenuExtra = { c, ex -> abrirOpciones(c, ex) }, portada = portada, extra = extra, debajo = mezcla,
                                    )
                                }
                            }
                            null -> if (v.buscar) PantallaBusqueda(
                                busquedaAplicada, canciones, todas, bib, rep, seleccion, { seleccion = it }, { abrirOpciones(it) },
                                { abrir(Destino.Album(it)) }, { abrir(Destino.Artista(it)) }, { bib.busqueda.value = "" },
                            ) else {
                            // Lo mismo en el Inicio del móvil y en el de la tele, en cualquier estilo.
                            val accionesInicio = dev.arranque.musica.inicio.AccionesInicio(
                                abrirMix = { destino = Destino.Mix(it.clave) }, abrirAlbum = { destino = Destino.Album(it) }, abrirArtista = { abrir(Destino.Artista(it)) },
                                abrirLista = { destino = Destino.Lista(it.id, it.nombre) }, abrirRadio = { destino = Destino.RadioEnLinea(it) },
                                abrirListaEnLinea = { destino = Destino.ListaEnLinea(it.id, it.titulo) }, abrirDisco = { abrir(Destino.DiscoEnLinea(it.id, it.titulo)) },
                                menuCancion = { abrirOpciones(it) },
                            )
                            var recapAbierto by rememberSaveable { mutableStateOf(false) }
                            if (recapAbierto) RecapVivo(bib) { recapAbierto = false }
                            val pagina: @Composable (Int) -> Unit = { pag -> when {
                                pag == 0 && dev.arranque.musica.tele.Tele.activa -> dev.arranque.musica.tele.InicioTele(
                                    todas, mixes, listas, resumen, rep, accionesInicio,
                                    alConectar = { destino = Destino.Carpetas }, alExplorar = { elegirPestana(PESTANA_EXPLORAR) },
                                    alHistorial = { destino = Destino.Historial }, alEstadisticas = { destino = Destino.Estadisticas }, alEcualizador = { destino = Destino.Ecualizador },
                                )
                                pag == 0 -> dev.arranque.musica.inicio.PantallaInicio(
                                    todas, mixes, listas, resumen, bib.escaneando.collectAsState().value, estado, rep, accionesInicio,
                                    alEcualizador = { destino = Destino.Ecualizador }, alEstadisticas = { destino = Destino.Estadisticas },
                                    alHistorial = { destino = Destino.Historial }, alCarpetas = { destino = Destino.Carpetas },
                                    alExplorar = { elegirPestana(PESTANA_EXPLORAR) }, alRecap = { bib.rangoRecap.value = it; recapAbierto = true },
                                )
                                pag == PESTANA_EXPLORAR -> dev.arranque.musica.tube.PantallaExplorar(
                                    consultaExplorar, { consultaExplorar = it }, estado.actual?.id, { l, i -> rep.reproducir(l, i) },
                                    { abrirOpciones(it) },
                                    { irA(Destino.AjustesYouTube) },
                                    abrirArtista = { irA(Destino.Artista(it)) },
                                    abrirDisco = { irA(Destino.DiscoEnLinea(it.id, it.titulo)) },
                                    abrirGenero = { g -> irA(Destino.GeneroEnLinea(g.id, g.params.orEmpty(), g.titulo, g.color ?: -1L, g.grupo.orEmpty())) },
                                    estadoLista = listaExplorar,
                                )
                                // Ignis Tube TV: «Tu biblioteca», con filtros para el mando.
                                pag == PESTANA_BIBLIOTECA && tele -> dev.arranque.musica.tele.BibliotecaTele(
                                    todas, listas, automaticas, { destino = Destino.Mix(it.clave) }, { destino = Destino.Album(it) }, { abrir(Destino.Artista(it)) },
                                    { destino = Destino.Lista(it.id, it.nombre) }, { dialogoNuevaLista = true },
                                )
                                pag == PESTANA_BIBLIOTECA -> PestanaBiblioteca(
                                    todas, listas, bib, automaticas, { destino = Destino.Mix(it.clave) }, { destino = Destino.Album(it) }, { abrir(Destino.Artista(it)) },
                                    { destino = Destino.Lista(it.id, it.nombre) }, { dialogoNuevaLista = true }, { abrir(Destino.Descubrir(it.id, null)) },
                                    rep, { destino = Destino.Carpeta(it) }, { abrirOpciones(it) },
                                )
                                // Ignis Tube TV: arriba, el perfil y los accesos grandes; debajo, todos los ajustes.
                                tele -> PantallaAjustes(
                                    { abrir(Destino.AjustesApariencia) }, { abrir(Destino.AjustesLibreria) }, { abrir(Destino.AjustesLetra) },
                                    { abrir(Destino.Estadisticas) }, { abrir(Destino.Ecualizador) }, { abrir(Destino.AjustesSonido) }, { abrir(Destino.AjustesTele) }, alOverlay,
                                    { abrir(Destino.AjustesYouTube) },
                                ) {
                                    dev.arranque.musica.tele.PerfilTele(
                                        { abrir(Destino.AjustesLibreria) }, { abrir(Destino.AjustesYouTube) }, { abrir(Destino.AjustesApariencia) }, { abrir(Destino.AjustesSonido) },
                                    )
                                }
                                else -> PantallaAjustes(
                                    { abrir(Destino.AjustesApariencia) }, { abrir(Destino.AjustesLibreria) }, { abrir(Destino.AjustesLetra) },
                                    { abrir(Destino.Estadisticas) }, { abrir(Destino.Ecualizador) }, { abrir(Destino.AjustesSonido) }, { abrir(Destino.AjustesTele) }, alOverlay,
                                    { abrir(Destino.AjustesYouTube) },
                                    alAnimaciones = { abrir(Destino.AjustesAnimaciones) },
                                )
                            } }
                            if (tele) key(pestana) { Box(Modifier.fillMaxSize()) { pagina(pestana) } }
                            else HorizontalPager(paginas, Modifier.fillMaxSize(), userScrollEnabled = !enSeleccion && !dev.arranque.musica.tele.Tele.enPc, key = { it }) { pag -> pagina(pag) }
                            }
                        }
                    } }
                }
                // Cristal: las listas se difuminan poco a poco al llegar bajo la barra superior.
                // Al principio no: ahí no hay nada pasando por debajo y emborronaba lo primero (el filtro de Inicio, el título de un disco).
                // En Explorar tampoco: el buscador se queda fijo arriba y ya funde él lo que pasa por detrás.
                // En Prisma, tampoco en Biblioteca ni en el buscador: lo que flota allí ya desvanece lo suyo (ver BajoFiltros).
                val yaFundida = if (esPrisma && buscandoAhora) destino == null else destino == null && (pestanaVista == PESTANA_EXPLORAR || (esPrisma && pestanaVista == PESTANA_BIBLIOTECA)) && !buscandoAhora
                if (!yaFundida) FranjaArriba(bajada, Modifier.padding(top = m.calculateTopPadding()))
                }
                }
            }
          }
            // El reproductor sube desde el mini reproductor (abajo) y baja al cerrarse. Con la animación activa,
            // un velo oscuro crece detrás y la entrada usa una curva más suave.
            val conexion = Animacion.MINI_A_COMPLETO.activa
            val velo by androidx.compose.animation.core.animateFloatAsState(if (conexion && mostrar && estado.actual != null) 0.55f else 0f, tween(ms(280)), label = "velo")
            if (velo > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = velo)))
            AnimatedVisibility(
                visible = mostrar && estado.actual != null,
                enter = slideInVertically(tween(ms(if (conexion) 320 else 240), easing = if (conexion) EaseOutCubic else suavizado)) { it / 3 } + fadeIn(tween(ms(160))),
                exit = slideOutVertically(tween(ms(200), easing = suavizado)) { it / 3 } + fadeOut(tween(ms(140))),
            ) {
                CompositionLocalProvider(LocalVisibilidadAnimada provides this) {
                    // Ignis Tube TV: mientras está abierto, el foco no sale de él (antes el mando movía a ciegas lo de detrás).
                    // Y si se pierde (el botón enfocado deja de existir: otra canción, la letra, volver de la cola), vuelve
                    // a él: sin nada enfocado, el mando no hacía nada o movía lo de detrás.
                    Box(
                        if (tele) Modifier.focusRequester(focoReproductor).focusProperties { onExit = { cancelFocusChange() } }
                            .onFocusChanged { if (!it.hasFocus) focoPerdidoReproductor++ }.focusGroup()
                        else Modifier,
                    ) {
                        PantallaReproductorVivo(rep, onAnadir = { paraListas = listOf(it) }, onOpciones = { c, extra -> abrirOpciones(c, extra) }, onArtista = { irAlArtistaDe(it) })
                    }
                }
            }
            LaunchedEffect(focoPerdidoReproductor) {
                if (!tele || focoPerdidoReproductor == 0 || !(mostrar && estado.actual != null)) return@LaunchedEffect
                // Unos fotogramas: lo nuevo (la otra canción, la cola) ya está compuesto; si algo tomó el foco, se deja.
                repeat(3) { androidx.compose.runtime.withFrameNanos { } }
                if (mostrar && estado.actual != null) runCatching { focoReproductor.requestFocus() }
            }
            // Ignis Tube TV: al abrir el reproductor el foco va a él y, al cerrarlo, vuelve a la pantalla.
            LaunchedEffect(mostrar && estado.actual != null) {
                if (!tele) return@LaunchedEffect
                androidx.compose.runtime.withFrameNanos { }
                androidx.compose.runtime.withFrameNanos { }
                runCatching { if (mostrar && estado.actual != null) focoReproductor.requestFocus() else focoContenido.requestFocus() }
            }
            // La pregunta de «¿seguir añadiendo?» va por encima de todo: también se ve con el reproductor abierto.
            AvisosInferiores(
                pregunta,
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(
                    bottom = when {
                        mostrar && estado.actual != null -> 140.dp
                        estado.actual != null -> 150.dp   // encima del mini reproductor y la barra de pestañas
                        else -> 88.dp
                    },
                ),
            )
        }
    }
    }
    }

    opciones?.let { (c, acciones) -> HojaOpciones(c, acciones) { opciones = null } }
    compartiendo?.let { c -> dev.arranque.musica.compartir.HojaCompartir(c, dev.arranque.musica.escena.rememberVideoclip(c), if (c.id == estado.actual?.id) rep.desfaseMs.value else 0) { compartiendo = null } }
    info?.let { c -> DialogoInfo(c) { info = null } }
    VentanaImportar(bib)
    eligiendoVersion?.let { yt ->
        DialogoVersion(yt, { eligiendoVersion = null }) { eleccion ->
            eligiendoVersion = null
            rep.elegirVersion(yt, eleccion)
            val queda = dev.arranque.musica.tube.CopiasLocales.indice.de(yt)
            ambito.launch {
                snack.currentSnackbarData?.dismiss()
                snack.showSnackbar(if (queda == null) "«${yt.titulo}» suena desde YouTube Music" else "«${yt.titulo}» suena desde tu archivo «${queda.titulo}»")
            }
        }
    }
    editando?.let { cs ->
        DialogoEtiquetas(
            cs,
            alGuardar = { t, a, al -> bib.editarEtiquetas(cs.map { it.id }, t, a, al); seleccion = emptySet() },
            alRestaurar = { bib.restaurarEtiquetas(cs.map { it.id }); seleccion = emptySet() },
        ) { editando = null }
    }
    /**
     * Tras añadir una canción a una lista (o crear una), pregunta si seguir llenándola con «Descubrir», empezando por
     * canciones parecidas a esa.
     */
    fun preguntarDescubrir(texto: String, accion: String, listaId: Long, semilla: String?) {
        ambito.launch {
            pregunta.currentSnackbarData?.dismiss()
            if (pregunta.showSnackbar(texto, accion, withDismissAction = true, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) {
                irA(Destino.Descubrir(listaId, semilla))
            }
        }
    }
    paraListas?.let { cs ->
        DialogoListas(
            cs, listas, bib, alNueva = { dialogoNuevaLista = true }, alCerrar = { paraListas = null; seleccion = emptySet() },
            alAnadida = { c, nuevas ->
                val l = listas.firstOrNull { it.id == nuevas.singleOrNull() }
                if (l != null) preguntarDescubrir("«${c.titulo}» añadida a «${l.nombre}»", "Seguir añadiendo", l.id, c.id)
            },
        )
    }
    if (dialogoNuevaLista) DialogoTexto("Nueva lista", "Nombre de la lista", "", { dialogoNuevaLista = false }) { nombre ->
        val cs = paraListas
        val una = cs?.singleOrNull()
        bib.crearLista(nombre) { id ->
            if (una != null) bib.fijarListas(una.id, emptySet(), setOf(id)) else if (cs != null) bib.anadirVariasAListas(cs.map { it.id }, setOf(id))
            // Con una sola canción (o ninguna), se ofrece seguir llenándola deslizando; desde esa canción, si la hay.
            if (cs == null || una != null) {
                preguntarDescubrir("Lista «$nombre» creada", if (una != null) "Seguir añadiendo" else "Llenarla deslizando", id, una?.id)
            } else ambito.launch { snack.showSnackbar("Lista «$nombre» creada") }
        }
        dialogoNuevaLista = false
    }
}

@Composable
private fun AvisoSync(texto: String, alCerrar: () -> Unit) {
    // Se cierra solo a los pocos segundos; la ✕ lo quita al momento.
    LaunchedEffect(texto) { delay(5000); alCerrar() }
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paleta.Superficie)
            .filoTarjeta(Paleta.Borde, RoundedCornerShape(12.dp)).padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(texto, Modifier.weight(1f), color = Paleta.Texto, fontSize = 14.sp)
        IconButton(onClick = alCerrar) { Icon(Iconos.Cerrar, "Cerrar aviso", tint = Paleta.TextoSec) }
    }
}

/** Biblioteca: Álbumes, Artistas y Listas juntos, con un selector arriba. */
@Composable
private fun PestanaBiblioteca(
    todas: List<Cancion>, listas: List<ListaReproduccion>, bib: BibliotecaViewModel, automaticas: List<Mix>, alMix: (Mix) -> Unit,
    alAlbum: (String) -> Unit, alArtista: (String) -> Unit, alLista: (ListaReproduccion) -> Unit, alCrearLista: () -> Unit,
    alDescubrir: (ListaReproduccion) -> Unit,
    rep: ReproductorViewModel, alCarpeta: (dev.arranque.musica.domain.RutaCarpeta) -> Unit, alMenuCancion: (Cancion) -> Unit,
) {
    var seccion by rememberSaveable { mutableIntStateOf(0) }
    val secciones = listOf("Álbumes" to Iconos.Disco, "Artistas" to Iconos.Persona, "Listas" to Iconos.ColaMusica, "Carpetas" to Iconos.Carpeta)
    val contenido: @Composable () -> Unit = {
        // Deslizamiento corto en la dirección del chip elegido, como entre pestañas.
        val anim = Animacion.SUBSECCIONES
        AnimatedContent(
            seccion, label = "seccion-biblioteca",
            transitionSpec = {
                if (!anim.activa) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                else {
                    val d = if (targetState > initialState) 1 else -1
                    val ti = tween<androidx.compose.ui.unit.IntOffset>(ms(180), easing = suavizado)
                    (slideInHorizontally(ti) { d * it / 10 } + fadeIn(tween(ms(180)))) togetherWith (slideOutHorizontally(ti) { -d * it / 10 } + fadeOut(tween(ms(120))))
                }
            },
        ) { s ->
            when (s) {
                0 -> PestanaAlbumes(todas, bib, alAlbum)
                1 -> PestanaArtistas(todas, alArtista)
                3 -> PestanaCarpetas(todas, rep, alCarpeta, alMenuCancion)
                else -> PestanaListas(listas, alLista, alCrearLista, bib, automaticas, alMix, alDescubrir)
            }
        }
    }
    // Prisma: el selector flota sobre las listas, que pasan por detrás.
    if (esPrisma && !dev.arranque.musica.tele.Tele.activa) {
        BajoFiltros({
            SelectorSegmentado(secciones.mapIndexed { i, (t, _) -> i to t }, seccion, Modifier.padding(horizontal = Rejilla.margen).widthIn(max = 560.dp)) { seccion = it }
        }, contenido)
        return
    }
    Column(Modifier.fillMaxSize()) {
        // Cristal: la franja que se difumina bajo la barra superior tapaba los chips.
        if (esCristal) Spacer(Modifier.height(if (esPrisma) Rejilla.xs else 22.dp))
        FilaDeslizante(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            secciones.forEachIndexed { i, (t, ic) ->
                item { ChipFiltro(t, seccion == i, ic) { seccion = i } }
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.weight(1f)) { contenido() }
    }
}

@Composable
private fun PestanaAlbumes(todas: List<Cancion>, bib: BibliotecaViewModel, alAbrir: (String) -> Unit) {
    var f by rememberSaveable { mutableStateOf(FiltroFormato.TODOS) }
    val grupos = remember(todas, f) { todas.filter { f.admite(it) }.groupBy { it.album }.entries.sortedBy { it.key.lowercase() } }
    // Prisma: cuántos hay y el formato van con los discos y se van al bajar; en los demás, fijos encima.
    val arriba = !esPrisma || dev.arranque.musica.tele.Tele.activa
    val formatos: @Composable (Modifier) -> Unit = { m ->
        FilaDeslizante(m, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(FiltroFormato.TODOS to "Todos", FiltroFormato.SIN_PERDIDA to "Sin pérdida", FiltroFormato.CON_PERDIDA to "Con pérdida", FiltroFormato.DSD to "DSD").forEach { (fi, t) ->
                item { ChipFiltro(t, f == fi) { f = fi } }
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        if (arriba) {
            Text("${grupos.size} álbumes", Modifier.padding(horizontal = 20.dp), color = Paleta.TextoSec, fontSize = 14.sp)
            Spacer(Modifier.height(10.dp))
        }
        else if (grupos.isEmpty()) Spacer(Modifier.height(LocalRellenoSuperior.current))
        if (arriba || grupos.isEmpty()) { formatos(Modifier); Spacer(Modifier.height(8.dp)) }
        if (grupos.isEmpty()) EstadoVacio(Iconos.Disco, "Sin álbumes", "No hay álbumes con este filtro.")
        else LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.fillMaxSize(), contentPadding = conInferior(PaddingValues(start = 16.dp, end = 16.dp, top = if (arriba) 16.dp else 8.dp, bottom = 16.dp)), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (!arriba) item(key = "formatos", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(Rejilla.s)) {
                    formatos(Modifier.aSangre())
                    Text("${grupos.size} álbumes", color = Paleta.TextoSec, fontSize = 13.sp)
                }
            }
            items(grupos, key = { it.key }, contentType = { "grupo" }) { e ->
                Column(Modifier.clickable { alAbrir(e.key) }) {
                    BoxWithConstraints { Portada(e.value.firstOrNull()?.uri, maxWidth, lado = 400) }
                    Spacer(Modifier.height(8.dp))
                    Text(e.key, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    Text("${e.value.firstOrNull()?.artista ?: ""} · ${e.value.size} canciones", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = Paleta.TextoSec)
                }
            }
        }
    }
}

@Composable
private fun PestanaArtistas(todas: List<Cancion>, alAbrir: (String) -> Unit) {
    // Cada artista por separado y sin distinguir mayúsculas: «Xiyo, Fernandezz, dn.aire» cuenta para los tres.
    val grupos = remember(todas) { agruparPorArtista(todas) }
    Column(Modifier.fillMaxSize()) {
        val cuantos: @Composable () -> Unit = { Text("${grupos.size} artistas", Modifier.padding(horizontal = if (esPrisma) 16.dp else 20.dp, vertical = if (esPrisma) 8.dp else 4.dp), color = Paleta.TextoSec, fontSize = 14.sp) }
        if (!esPrisma) cuantos()
        LazyColumn(Modifier.fillMaxSize(), contentPadding = conInferior()) {
            if (esPrisma) item(key = "cuantos") { cuantos() }
            items(grupos.size, key = { grupos[it].clave }, contentType = { "artista" }) { i ->
                val g = grupos[i]
                Row(Modifier.fillMaxWidth().height(64.dp).clickable { alAbrir(g.nombre) }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Portada(g.canciones.firstOrNull()?.uri, 44.dp, lado = 96, esquina = 22.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(g.nombre, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 16.sp)
                        Text("${g.canciones.map { it.album }.distinct().size} álbumes · ${g.canciones.size} canciones", fontSize = 12.sp, color = Paleta.TextoSec)
                    }
                }
            }
        }
    }
}

/** Lo que se está editando: `lista` null es una nueva. */
private class EdicionReglas(val lista: dev.arranque.musica.domain.ListaPorReglas?)

@Composable
private fun PestanaListas(
    listas: List<ListaReproduccion>, alAbrir: (ListaReproduccion) -> Unit, alCrear: () -> Unit, bib: BibliotecaViewModel,
    automaticas: List<Mix> = emptyList(), alMix: (Mix) -> Unit = {}, alDescubrir: (ListaReproduccion) -> Unit = {},
) {
    var renombrar by remember { mutableStateOf<ListaReproduccion?>(null) }
    var borrar by remember { mutableStateOf<ListaReproduccion?>(null) }
    val porReglas by bib.porReglas.collectAsState()
    var editor by remember { mutableStateOf<EdicionReglas?>(null) }
    var borrarReglas by remember { mutableStateOf<dev.arranque.musica.domain.ListaPorReglas?>(null) }
    // En Prisma, lo de arriba va con las listas y se va al bajar.
    val cabecera: @Composable () -> Unit = { Column {
        Text("${listas.size} listas · Almacenamiento local", Modifier.padding(horizontal = if (esPrisma) 16.dp else 20.dp).padding(top = if (esPrisma) 8.dp else 0.dp), color = Paleta.TextoSec, fontSize = 14.sp)
        Spacer(Modifier.height(if (esPrisma) Rejilla.xs else 10.dp))
        Row(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paleta.Superficie)
                .filoTarjeta(Paleta.Borde, RoundedCornerShape(12.dp)).clickable(onClick = alCrear).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(Paleta.ContenedorPrimario), contentAlignment = Alignment.Center) { Icon(Iconos.Mas, null, tint = Paleta.Primario) }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Crear lista nueva", fontWeight = FontWeight.SemiBold)
                Text("Agrupa tus canciones para cada momento", fontSize = 12.sp, color = Paleta.TextoSec)
            }
        }
        val ctx = androidx.compose.ui.platform.LocalContext.current.applicationContext
        val ambito = rememberCoroutineScope()
        var explicar by remember { mutableStateOf(false) }
        val importar = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) ambito.launch { if (!dev.arranque.musica.tube.ImportarLista.abrir(ctx, uri)) bib.importarM3u(uri.toString(), dev.arranque.musica.tube.ImportarLista.nombreDe(ctx, uri)) }
        }
        Row(Modifier.padding(horizontal = 8.dp)) {
            TextButton(onClick = { editor = EdicionReglas(null) }) { Text("Nueva por reglas", color = Paleta.Secundario) }
            TextButton(onClick = { explicar = true }) { Text("Importar lista", color = Paleta.Secundario) }
        }
        if (explicar) Ventana("Importar lista", { explicar = false }, botones = {
            TextButton(onClick = { explicar = false }) { Text("Cancelar") }
            TextButton(onClick = { explicar = false; importar.launch(arrayOf("*/*")) }) { Text("Elegir archivo", fontWeight = FontWeight.Bold) }
        }) {
            Text("De Spotify", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text("Saca la lista en un archivo .csv con Exportify y elígelo aquí. De cada canción se pone tu archivo, si lo tienes, o la de YouTube Music.", Modifier.padding(top = 4.dp), fontSize = 14.sp, lineHeight = 20.sp, color = Paleta.TextoSec)
            TextButton(onClick = { runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse("https://exportify.app")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } }) { Text("Abrir exportify.app") }
            Text("De otro reproductor", Modifier.padding(top = 8.dp), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text("Un archivo .m3u con canciones que estén en tu biblioteca.", Modifier.padding(top = 4.dp), fontSize = 14.sp, lineHeight = 20.sp, color = Paleta.TextoSec)
        }
    } }
    Column(Modifier.fillMaxSize()) {
        val sinNada = listas.isEmpty() && automaticas.isEmpty() && porReglas.isEmpty()
        if (sinNada) Spacer(Modifier.height(LocalRellenoSuperior.current))
        if (sinNada || !esPrisma) cabecera()
        if (sinNada) EstadoVacio(Iconos.ColaMusica, "Sin listas de reproducción", "Organiza tu música en listas personalizadas para tus sesiones de escucha.", "+ Crear lista", alCrear)
        else LazyColumn(Modifier.fillMaxSize(), contentPadding = conInferior()) {
            if (esPrisma) item(key = "cabecera") { cabecera() }
            if (automaticas.isNotEmpty()) {
                item { Text("AUTOMÁTICAS", Modifier.padding(horizontal = 16.dp, vertical = 6.dp), color = Paleta.TextoSec, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                items(automaticas.size, key = { "auto" + automaticas[it].clave }) { i ->
                    val m = automaticas[i]
                    Row(Modifier.fillMaxWidth().height(64.dp).clickable { alMix(m) }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Portada(m.portadaUri, 44.dp, lado = 96, esquina = 10.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(m.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 16.sp)
                            Text("${m.canciones.size} canciones · ${m.subtitulo}", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = Paleta.TextoSec)
                        }
                    }
                }
            }
            if (porReglas.isNotEmpty()) {
                item { Text("POR REGLAS", Modifier.padding(horizontal = 16.dp, vertical = 6.dp), color = Paleta.TextoSec, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                items(porReglas.size, key = { porReglas[it].lista.clave }) { i ->
                    val l = porReglas[i]
                    var menu by remember { mutableStateOf(false) }
                    Row(Modifier.fillMaxWidth().height(64.dp).clickable { alMix(l.mix) }.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Portada(l.mix.portadaUri, 44.dp, lado = 96, esquina = 10.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(l.lista.nombre, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 16.sp)
                            Text("${l.mix.canciones.size} canciones · ${l.lista.resumen}", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = Paleta.TextoSec)
                        }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Iconos.Mas3, "Opciones de ${l.lista.nombre}", tint = Paleta.TextoSec) }
                            Menu(menu, { menu = false }, shape = Flotantes.FormaMenu, containerColor = Flotantes.Fondo) {
                                DropdownMenuItem(text = { Text("Editar reglas") }, onClick = { menu = false; editor = EdicionReglas(l.lista) })
                                DropdownMenuItem(text = { Text("Eliminar") }, onClick = { menu = false; borrarReglas = l.lista })
                            }
                        }
                    }
                }
            }
            if ((automaticas.isNotEmpty() || porReglas.isNotEmpty()) && listas.isNotEmpty()) item { Text("TUS LISTAS", Modifier.padding(horizontal = 16.dp, vertical = 6.dp), color = Paleta.TextoSec, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            itemsIndexed(listas, key = { _, l -> l.id }, contentType = { _, _ -> "lista" }) { _, l ->
                var menu by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().height(68.dp).clickable { alAbrir(l) }.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    MiniaturaLista(l)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(l.nombre, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 16.sp)
                        Text(
                            "${l.canciones} canciones · ${formatearDuracionLarga(l.duracionMs)}" + if (l.descripcion.isNotBlank()) " · ${l.descripcion}" else "",
                            maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = Paleta.TextoSec,
                        )
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Iconos.Mas3, "Opciones de ${l.nombre}", tint = Paleta.TextoSec) }
                        Menu(menu, { menu = false }, shape = Flotantes.FormaMenu, containerColor = Flotantes.Fondo) {
                            DropdownMenuItem(
                                text = { Text("Descubrir canciones") }, onClick = { menu = false; alDescubrir(l) },
                                leadingIcon = { Icon(Iconos.Descubrir, null) },
                            )
                            DropdownMenuItem(text = { Text("Renombrar") }, onClick = { menu = false; renombrar = l })
                            DropdownMenuItem(text = { Text("Eliminar") }, onClick = { menu = false; borrar = l })
                        }
                    }
                }
                HorizontalDivider(color = Paleta.Borde.copy(alpha = 0.35f), modifier = Modifier.padding(start = 72.dp))
            }
        }
    }
    editor?.let { EditorReglas(it.lista, bib) { editor = null } }
    borrarReglas?.let { l ->
        Dialogo(
            onDismissRequest = { borrarReglas = null }, containerColor = Paleta.Elevada, title = { Text("¿Eliminar «${l.nombre}»?") },
            text = { Text("Las canciones no se borran, solo la lista.") },
            confirmButton = { TextButton(onClick = { bib.borrarReglas(l); borrarReglas = null }) { Text("Eliminar", color = Paleta.Error) } },
            dismissButton = { TextButton(onClick = { borrarReglas = null }) { Text("Cancelar") } },
        )
    }
    renombrar?.let { l -> DialogoTexto("Renombrar lista", "Nombre", l.nombre, { renombrar = null }) { bib.renombrarLista(l.id, it); renombrar = null } }
    borrar?.let { l ->
        Dialogo(
            onDismissRequest = { borrar = null }, containerColor = Paleta.Elevada, title = { Text("¿Eliminar «${l.nombre}»?") },
            text = { Text("Las canciones no se borran, solo la lista.") },
            confirmButton = { TextButton(onClick = { bib.eliminarLista(l.id); borrar = null }) { Text("Eliminar", color = Paleta.Error) } },
            dismissButton = { TextButton(onClick = { borrar = null }) { Text("Cancelar") } },
        )
    }
}

/** Portada y ficha de una colección: una encima de la otra y, en horizontal, la portada a la izquierda. */
@Composable
private fun ConPortadaAlLado(modifier: Modifier, alineacion: Alignment.Horizontal, portada: @Composable () -> Unit, ficha: @Composable ColumnScope.() -> Unit) {
    val apaisado = androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    if (apaisado) Row(modifier, horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
        portada()
        Column(Modifier.weight(1f), content = ficha)
    }
    else Column(modifier, horizontalAlignment = alineacion) {
        Box(Modifier.align(Alignment.CenterHorizontally)) { portada() }
        Spacer(Modifier.height(16.dp))
        ficha()
    }
}

/** Álbum, artista: cabecera con portada, botones y pistas. */
@Composable
internal fun DetalleColeccion(
    titulo: String, subtitulo: String, canciones: List<Cancion>, rep: ReproductorViewModel, numerar: Boolean,
    alMenu: (Cancion) -> Unit, enlace: Pair<String, () -> Unit>?,
    extras: (Cancion, Int) -> List<Accion> = { _, _ -> emptyList() }, alMenuExtra: ((Cancion, List<Accion>) -> Unit)? = null,
    esArtista: Boolean = false,
    portada: (@Composable () -> Unit)? = null, extra: (@Composable ColumnScope.() -> Unit)? = null,
    /** Debajo de «Reproducir» y «Aleatorio» (en las listas, la mezcla). */
    debajo: (@Composable ColumnScope.() -> Unit)? = null,
    /** Lo que suena con «Reproducir» y «Aleatorio» (en la página de artista, también lo de YouTube Music). */
    cola: List<Cancion> = canciones,
    rotuloPistas: String = "PISTAS",
    /** Más filas tras las canciones (en la página de artista, lo de YouTube Music). */
    mas: (androidx.compose.foundation.lazy.LazyListScope.() -> Unit)? = null,
    /** Ignis Tube: más enlaces como `enlace`, debajo de él (en un disco de varios artistas, uno por cada uno). */
    masEnlaces: List<Pair<String, () -> Unit>> = emptyList(),
    /** Qué es esta colección: el reproductor lo enseña arriba («Reproduciendo desde la lista…»). Null = que lo deduzca. */
    tipoOrigen: TipoOrigen? = null,
    /** De qué canciones salen la portada, el color y el formato (en un álbum incompleto, de las tuyas). */
    ficha: List<Cancion> = canciones,
) {
    val origen = tipoOrigen?.let { OrigenCola(it, titulo) }
    val actual by rep.actualId.collectAsState()
    // Las mismas formas de ver las canciones que en la pestaña Canciones (lista, compacta, cuadrícula, por álbum...).
    val vista = Ajustes.vistaCanciones
    // Ignis Tube: sin conexión (o sin Wi-Fi con «Solo con Wi-Fi»), las de YouTube salen atenuadas: no suenan y se saltan.
    val ytDisponible = dev.arranque.musica.tube.rememberYouTubeDisponible()
    val guardadas = dev.arranque.musica.tube.rememberGuardadas()
    /** Suena sin conexión: es tuya, tienes el archivo o ya se había oído entera. */
    fun suenaSinRed(c: Cancion) = c.origen != dev.arranque.musica.domain.Origen.YOUTUBE || dev.arranque.musica.tube.CopiasLocales.indice.de(c) != null ||
        dev.arranque.musica.domain.UriEnLinea.videoId(c.uri) in guardadas
    fun atenuar(c: Cancion): Modifier = if (!ytDisponible && !suenaSinRed(c)) Modifier.alpha(0.38f) else Modifier
    // «Reproducir» y «Aleatorio» van directos a lo que ahora puede sonar, sin ir saltando las atenuadas.
    val suenan = remember(cola, ytDisponible, guardadas, dev.arranque.musica.tube.CopiasLocales.indice) {
        if (ytDisponible) cola
        else cola.filter(::suenaSinRed).ifEmpty { cola }
    }
    val columnas = if (androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) 5 else 3
    val grupos = remember(canciones, vista) { if (vista.agrupada) agruparVista(canciones, vista) else emptyList() }
    var cerrados by remember(vista) { mutableStateOf(emptySet<String>()) }
    // Estilo Escena: al bajar, la portada se difumina y encoge y el título pasa a la barra (ver CabeceraEscena).
    val tele = dev.arranque.musica.tele.Tele.activa
    val escena = esEscena && !esArtista && !tele
    val estadoDetalle = androidx.compose.foundation.lazy.rememberLazyListState()
    var altoCabecera by remember { mutableIntStateOf(1) }
    if (escena || (esPrisma && !tele)) {
        val tono = colorDePortada(ficha.firstOrNull()?.uri)
        val tinte = Color(tono.red * 0.5f, tono.green * 0.5f, tono.blue * 0.5f)
        androidx.compose.runtime.DisposableEffect(Unit) {
            dev.arranque.musica.escena.CabeceraEscena.abrir()
            onDispose { dev.arranque.musica.escena.CabeceraEscena.cerrar() }
        }
        LaunchedEffect(tinte) { dev.arranque.musica.escena.CabeceraEscena.tinte = tinte }
        LaunchedEffect(estadoDetalle) {
            snapshotFlow {
                if (estadoDetalle.firstVisibleItemIndex > 0) 1f
                else (estadoDetalle.firstVisibleItemScrollOffset / (altoCabecera * 0.62f)).coerceIn(0f, 1f)
            }.collect { dev.arranque.musica.escena.CabeceraEscena.progreso = it }
        }
    }
    LazyColumn(Modifier.fillMaxSize(), state = estadoDetalle, contentPadding = conInferior(PaddingValues(bottom = 8.dp))) {
        if (escena) item(key = "cabecera-escena") {
            CabeceraDetalleEscena(
                titulo, subtitulo, ficha, canciones.size, cola, suenan, esArtista, portada, extra, debajo, rep, origen,
                Modifier.onSizeChanged { altoCabecera = it.height.coerceAtLeast(1) },
            ) { estadoDetalle.firstVisibleItemScrollOffset.toFloat() / altoCabecera }
        }
        if (tele) item(key = "cabecera-tele") {
            dev.arranque.musica.tele.CabeceraDetalleTele(
                titulo, subtitulo, "${cola.size} canciones · ${formatearDuracionLarga(cola.sumOf { it.duracionMs })}", ficha.firstOrNull()?.uri,
                portada = { if (portada != null) portada() else if (esArtista) FotoArtista(titulo, 200.dp, respaldo = ficha.firstOrNull()?.uri) else Portada(ficha.firstOrNull()?.uri, 200.dp, lado = 600, esquina = if (esEscena) 6.dp else 16.dp) },
                alReproducir = { if (cola.isNotEmpty()) rep.reproducir(suenan, 0, origen) }, alAleatorio = { if (cola.isNotEmpty()) rep.reproducir(mezclar(suenan), 0, origen) },
                extra = extra, debajo = debajo,
            )
        }
        if (!escena && !tele) item {
            ConPortadaAlLado(Modifier.onSizeChanged { altoCabecera = it.height.coerceAtLeast(1) }.fillMaxWidth().padding(16.dp), Alignment.CenterHorizontally, portada = {
                // La ficha de un artista lleva su foto de perfil, la misma que en el podio de estadísticas.
                if (portada != null) portada()
                else if (esArtista) FotoArtista(titulo, 200.dp, respaldo = ficha.firstOrNull()?.uri)
                else Portada(ficha.firstOrNull()?.uri, if (esPrisma) 240.dp else 200.dp, lado = 600, esquina = if (esPrisma) 24.dp else 14.dp)
            }) {
                if (esPrisma) Spacer(Modifier.height(Rejilla.xs))
                Text(titulo, fontSize = if (esPrisma) 32.sp else 24.sp, textAlign = if (esPrisma) TextAlign.Center else null, fontWeight = FontWeight.Bold, fontFamily = Manrope, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (subtitulo.isNotEmpty()) Text(subtitulo, color = Paleta.Secundario, fontWeight = FontWeight.SemiBold)
                Text("${cola.size} canciones · ${formatearDuracionLarga(cola.sumOf { it.duracionMs })}", color = Paleta.TextoSec, fontSize = 13.sp)
                extra?.invoke(this)
                InsigniasDetalle(ficha, canciones.size)
                Spacer(Modifier.height(if (esPrisma) Rejilla.m else 14.dp))
                if (esPrisma) Row(horizontalArrangement = Arrangement.spacedBy(Rejilla.xs), verticalAlignment = Alignment.CenterVertically) {
                    BotonPrincipalPrisma(Iconos.Reproducir, "Reproducir") { if (cola.isNotEmpty()) rep.reproducir(suenan, 0, origen) }
                    BotonTonal(onClick = { if (cola.isNotEmpty()) rep.reproducir(mezclar(suenan), 0, origen) }, Modifier.height(Rejilla.toque)) {
                        Icon(Iconos.Aleatorio, null); Spacer(Modifier.width(Rejilla.xs)); Text("Aleatorio")
                    }
                }
                else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { if (cola.isNotEmpty()) rep.reproducir(suenan, 0, origen) }, colors = ButtonDefaults.buttonColors(containerColor = Paleta.Primario, contentColor = Paleta.SobrePrimario)) {
                        Icon(Iconos.Reproducir, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Reproducir", fontWeight = FontWeight.Bold)
                    }
                    BotonTonal(onClick = { if (cola.isNotEmpty()) rep.reproducir(mezclar(suenan), 0, origen) }) {
                        Icon(Iconos.Aleatorio, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Aleatorio")
                    }
                }
                debajo?.invoke(this)
            }
        }
        if (canciones.isNotEmpty() || mas == null) item {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("$rotuloPistas  ${canciones.size}", Modifier.weight(1f), color = Paleta.TextoSec, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                SelectorVista(vista)
            }
        }
        val abrirMenu: (Cancion) -> Unit = { c -> val i = canciones.indexOfFirst { it.id == c.id }; if (alMenuExtra != null) alMenuExtra(c, extras(c, i)) else alMenu(c) }
        when {
            vista == VistaCanciones.CUADRICULA -> itemsIndexed(canciones.chunked(columnas), key = { r, _ -> "${vista.name}|fila$r" }, contentType = { _, _ -> "fila-cuadricula" }) { r, fila ->
                Row(Modifier.then(if (Animacion.VISTAS_CANCIONES.activa) Modifier.animateItem(fadeInSpec = tween(ms(160)), fadeOutSpec = tween(ms(120))) else Modifier).fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    fila.forEachIndexed { k, c ->
                        CeldaCancion(Modifier.weight(1f).then(atenuar(c)), c, dev.arranque.musica.tube.CopiasLocales.suena(c, actual), { rep.reproducir(canciones, r * columnas + k, origen) }, { abrirMenu(c) })
                    }
                    repeat(columnas - fila.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            vista.agrupada -> grupos.forEach { g ->
                val abierto = g.clave !in cerrados
                item(key = "h|${g.clave}") {
                    CabeceraGrupo(g, abierto, { cerrados = if (abierto) cerrados + g.clave else cerrados - g.clave }, { rep.reproducir(g.canciones, 0, origen) })
                }
                if (abierto) itemsIndexed(g.canciones, key = { _, c -> "${g.clave}|${c.id}" }, contentType = { _, _ -> "cancion" }) { i, c ->
                    Box(if (Animacion.VISTAS_CANCIONES.activa) Modifier.animateItem(fadeInSpec = tween(ms(160)), fadeOutSpec = tween(ms(120))) else Modifier) {
                        FilaCancion(
                            c, dev.arranque.musica.tube.CopiasLocales.suena(c, actual), { rep.reproducir(g.canciones, i, origen) }, { abrirMenu(c) }, atenuar(c),
                            numero = if (vista == VistaCanciones.ALBUM) (if (c.pista > 0 && canciones.size == ficha.size) c.pista else i + 1) else null,
                        )
                    }
                }
            }
            else -> itemsIndexed(canciones, key = { _, c -> "${vista.name}|${c.id}" }, contentType = { _, _ -> "cancion" }) { i, c ->
                // Al cambiar de vista en el detalle, las filas se funden (las claves cambian entre vistas).
                Box(if (Animacion.VISTAS_CANCIONES.activa) Modifier.animateItem(fadeInSpec = tween(ms(160)), fadeOutSpec = tween(ms(120))) else Modifier) {
                    FilaCancion(
                        c, dev.arranque.musica.tube.CopiasLocales.suena(c, actual), { rep.reproducir(canciones, i, origen) }, { abrirMenu(c) }, atenuar(c),
                        numero = if (numerar && vista == VistaCanciones.LISTA) (if (c.pista > 0 && canciones.size == ficha.size) c.pista else i + 1) else null,
                        compacta = vista == VistaCanciones.COMPACTA,
                    )
                }
            }
        }
        mas?.invoke(this)
        val enlaces = listOfNotNull(enlace) + masEnlaces
        itemsIndexed(enlaces) { i, e ->
            Row(
                Modifier.padding(start = 16.dp, end = 16.dp, top = if (i == 0) 16.dp else 0.dp, bottom = if (i == enlaces.lastIndex) 16.dp else 8.dp)
                    .fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paleta.Superficie).clickable(onClick = e.second).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Iconos.Persona, null, tint = Paleta.Secundario)
                Spacer(Modifier.width(12.dp))
                Text(e.first, Modifier.weight(1f))
                Icon(Iconos.Siguiente, null, tint = Paleta.TextoSec)
            }
        }
    }
}

/** Formato, canales, año y número de pistas de un disco o una lista. */
@Composable
private fun InsigniasDetalle(canciones: List<Cancion>, pistas: Int) {
    val ctxDetalle = LocalContext.current.applicationContext
    val canales by produceState(0, canciones.firstOrNull()?.id) {
        value = canciones.firstOrNull()?.let { c -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { dev.arranque.musica.data.EtiquetasAudio.canales(ctxDetalle, Uri.parse(c.uri)) } } ?: 0
    }
    canciones.groupingBy { it.etiquetaFormato }.eachCount().maxByOrNull { it.value }?.key?.let { f ->
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Insignia(f)
            when (canales) { 0 -> {}; 1 -> Insignia("MONO"); 2 -> Insignia("ESTÉREO"); else -> Insignia("$canales CANALES") }
            canciones.maxOf { it.anio }.takeIf { it > 0 }?.let { Insignia(it.toString()) }
            Insignia("$pistas PISTAS")
        }
    }
}

/**
 * Cabecera de álbum o lista en el estilo Escena: el color de la portada fundiéndose con el negro, la portada grande
 * en el centro (al bajar se difumina, encoge y se queda atrás), el título a la izquierda, los datos y, a la derecha,
 * aleatorio y el botón verde redondo de reproducir.
 */
@Composable
private fun CabeceraDetalleEscena(
    titulo: String, subtitulo: String, canciones: List<Cancion>, pistas: Int, cola: List<Cancion>, suenan: List<Cancion>, esArtista: Boolean,
    portada: (@Composable () -> Unit)?, extra: (@Composable ColumnScope.() -> Unit)?, debajo: (@Composable ColumnScope.() -> Unit)?,
    rep: ReproductorViewModel, origen: OrigenCola?, modifier: Modifier, desplazado: () -> Float,
) {
    val tinte = dev.arranque.musica.escena.CabeceraEscena.tinte.takeIf { it != Color.Unspecified } ?: Paleta.Lienzo
    val apaisado = androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val lado = if (apaisado) 180.dp else 240.dp
    ConPortadaAlLado(
        modifier.fillMaxWidth().background(Brush.verticalGradient(0f to tinte, 0.75f to Paleta.Lienzo))
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
        Alignment.Start,
        portada = {
        Box(
            Modifier.graphicsLayer {
                val p = desplazado().coerceIn(0f, 1f)
                alpha = (1f - p * 1.6f).coerceIn(0f, 1f)
                val s = 1f - 0.22f * p
                scaleX = s; scaleY = s
                translationY = p * size.height * 0.35f
            },
        ) {
            if (portada != null) portada()
            else if (esArtista) FotoArtista(titulo, lado, respaldo = canciones.firstOrNull()?.uri)
            else Portada(canciones.firstOrNull()?.uri, lado, lado = 600, esquina = 4.dp)
        }
        },
    ) {
        Text(titulo, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope, maxLines = 2, overflow = TextOverflow.Ellipsis, letterSpacing = (-0.6).sp, lineHeight = 30.sp)
        if (subtitulo.isNotEmpty()) Text(subtitulo, Modifier.padding(top = 6.dp), fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text("${cola.size} canciones · ${formatearDuracionLarga(cola.sumOf { it.duracionMs })}", Modifier.padding(top = 4.dp), color = Paleta.TextoSec, fontSize = 14.sp)
        extra?.invoke(this)
        InsigniasDetalle(canciones, pistas)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!apaisado) Spacer(Modifier.weight(1f))
            IconButton(onClick = { if (cola.isNotEmpty()) rep.reproducir(mezclar(suenan), 0, origen) }) {
                Icon(Iconos.Aleatorio, "Aleatorio", Modifier.size(28.dp), tint = Paleta.Primario)
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(58.dp).clip(CircleShape).background(Paleta.Primario)
                    .clickable(onClickLabel = "Reproducir") { if (cola.isNotEmpty()) rep.reproducir(suenan, 0, origen) },
                contentAlignment = Alignment.Center,
            ) { Icon(Iconos.Reproducir, null, Modifier.size(30.dp), tint = Paleta.SobrePrimario) }
        }
        debajo?.invoke(this)
    }
}

/** Discos, listas y mixes: en la tele llevan su propia cabecera a pantalla completa, sin barra arriba. */
private val Destino?.esColeccion: Boolean
    get() = this is Destino.Album || this is Destino.DiscoEnLinea || this is Destino.ListaEnLinea || this is Destino.RadioEnLinea || this is Destino.Lista || this is Destino.Mix

fun nombreCarpeta(uri: String): String {
    val d = Uri.decode(uri)
    val ultimo = d.substringAfterLast("/tree/").substringAfterLast(':').substringAfterLast('/')
    return ultimo.ifBlank { "Almacenamiento" }
}

@Composable
private fun PantallaCarpetas(bib: BibliotecaViewModel) {
    val carpetas by bib.carpetas.collectAsState()
    val todas by bib.canciones.collectAsState()
    val noDisp by bib.noDisponibles.collectAsState()
    val ignorar by bib.ignorarCortas.collectAsState()
    val aviso by bib.aviso.collectAsState()
    val ctx = LocalContext.current
    val elegir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            try {
                // Lectura y escritura: la escritura solo se usa si el usuario decide borrar duplicados. Si no se concede, basta con leer.
                try { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
                catch (_: SecurityException) { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                bib.anadirCarpeta(uri.toString())
            } catch (_: SecurityException) { }
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = conInferior(PaddingValues(16.dp)), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                aviso?.let { AvisoSync(it.texto, bib::descartarAviso) }
                if (noDisp.isNotEmpty()) Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Paleta.Superficie).filoTarjeta(Paleta.Borde, RoundedCornerShape(16.dp)).padding(16.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Paleta.Elevada), contentAlignment = Alignment.Center) { Icon(Iconos.Aviso, null, tint = Paleta.Primario) }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("Una carpeta no está disponible", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text("Se conserva lo guardado. La música de esta carpeta seguirá en tu biblioteca y se volverá a reproducir en cuanto conectes el dispositivo o la tarjeta SD.", fontSize = 13.sp, color = Paleta.TextoSec)
                    }
                }
                Text("La biblioteca se actualiza sola con lo que haya dentro de estas carpetas.", color = Paleta.TextoSec, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { elegir.launch(null) }, Modifier.weight(1f).height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Paleta.Primario, contentColor = Paleta.SobrePrimario),
                    ) { Icon(Iconos.CarpetaMas, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text("Añadir carpeta", fontWeight = FontWeight.Bold) }
                    BotonContorno(onClick = { bib.sincronizar() }, Modifier.weight(1f).height(48.dp)) {
                        Icon(Iconos.Refrescar, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text("Sincronizar")
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("UBICACIONES MONITORIZADAS (${carpetas.size})", Modifier.weight(1f), color = Paleta.TextoSec, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("Lectura local", color = Paleta.Secundario, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (carpetas.isEmpty()) item { Text("Aún no hay carpetas. Pulsa «Añadir carpeta».", color = Paleta.TextoSec) }
        items(carpetas.size, key = { carpetas[it] }) { i ->
            val c = carpetas[i]
            val fallo = c in noDisp
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (fallo) Paleta.ErrorFondo else Paleta.Superficie)
                    .border(1.dp, if (fallo) Paleta.ErrorFuerte else Paleta.Borde, RoundedCornerShape(12.dp)).padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(Paleta.Elevada), contentAlignment = Alignment.Center) {
                    Icon(if (fallo) Iconos.Aviso else Iconos.Carpeta, null, tint = if (fallo) Paleta.Error else Paleta.Primario)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(nombreCarpeta(c), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 16.sp)
                    Text(
                        if (fallo) "No disponible · ${todas.count { it.carpeta == c }} pistas guardadas" else "Almacenamiento local · ${todas.count { it.carpeta == c }} pistas",
                        fontSize = 12.sp, color = if (fallo) Paleta.Error else Paleta.TextoSec,
                    )
                }
                IconButton(onClick = {
                    try { ctx.contentResolver.releasePersistableUriPermission(Uri.parse(c), Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } catch (_: Exception) {}
                    bib.quitarCarpeta(c)
                }) { Icon(Iconos.Borrar, "Quitar carpeta ${nombreCarpeta(c)}", tint = Paleta.TextoSec) }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paleta.Superficie).filoTarjeta(Paleta.Borde, RoundedCornerShape(12.dp)).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Ignorar audios menores de 30 s", fontWeight = FontWeight.SemiBold)
                    Text("Omite notas de voz, ringtones y fragmentos breves", fontSize = 12.sp, color = Paleta.TextoSec)
                }
                Switch(ignorar, bib::ignorarCortas, colors = coloresInterruptor())
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HojaOpciones(c: Cancion, acciones: List<Accion>, alCerrar: () -> Unit) {
    val horizontal = androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    Hoja(
        onDismissRequest = alCerrar, containerColor = Flotantes.Fondo, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        // En horizontal la hoja usa todo el ancho en vez de quedarse en una columna estrecha.
        sheetMaxWidth = if (horizontal) androidx.compose.ui.unit.Dp.Unspecified else BottomSheetDefaults.SheetMaxWidth,
    ) {
        if (horizontal && !esCristal) {
            // Canción a la izquierda y las acciones en dos columnas a la derecha: se ven todas casi sin deslizar.
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(Modifier.width(190.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Portada(c.uri, 110.dp, lado = 240, esquina = if (esEscena) 4.dp else 14.dp)
                    Spacer(Modifier.height(10.dp))
                    Text(c.titulo, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    Text(c.artista, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = Paleta.TextoSec, textAlign = TextAlign.Center)
                }
                Column(Modifier.weight(1f).heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                    acciones.chunked(2).forEach { par ->
                        Row(Modifier.fillMaxWidth()) {
                            par.forEach { a -> FilaAccion(a, Modifier.weight(1f), alCerrar) }
                            if (par.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        } else if (esCristal) HojaOpcionesCristal(c, acciones, alCerrar, if (horizontal) 2 else 1)
        else Column(Modifier.verticalScroll(rememberScrollState())) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Portada(c.uri, 48.dp, lado = 96, esquina = if (esEscena) 4.dp else 10.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(c.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    Text(c.artista, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = Paleta.TextoSec)
                }
            }
            HorizontalDivider(color = Paleta.Borde)
            acciones.forEach { a -> FilaAccion(a, Modifier.fillMaxWidth().height(56.dp), alCerrar, 24.dp) }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Bloque de la hoja de opciones de Cristal al que va cada acción (según su icono): cola, ir a, reproducción, letra y archivo. */
private fun grupoAccion(a: Accion): Int = when (a.icono) {
    Iconos.Siguiente, Iconos.ColaMusica, Iconos.ColaNueva, Iconos.Corazon, Iconos.CorazonVacio, Iconos.ListaMas -> 0
    Iconos.Disco, Iconos.Persona -> 1
    Iconos.Reloj, Iconos.Velocidad, Iconos.Marcador, Iconos.Repetir, Iconos.Orden, Iconos.Ecualizador -> 2
    Iconos.Letra, Iconos.Sincronizar, Iconos.Editar, Iconos.Info -> 3
    else -> 4
}

/**
 * Hoja de opciones de Cristal, como los menús de iOS: la canción arriba y las acciones en tarjetas por bloques, con
 * separaciones finas y los iconos en gris (solo el corazón de favorita lleva el acento). Dentro de cada bloque se
 * respeta el orden de siempre.
 */
@Composable
private fun HojaOpcionesCristal(c: Cancion, acciones: List<Accion>, alCerrar: () -> Unit, columnas: Int = 1) {
    val grupos = remember(acciones) { acciones.groupBy(::grupoAccion).entries.sortedBy { (g, _) -> acciones.indexOfFirst { grupoAccion(it) == g } }.map { it.value } }
    val tarjeta = Paleta.Texto.copy(alpha = if (Paleta.datos.oscuro) 0.08f else 0.05f)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Portada(c.uri, 52.dp, lado = 104, esquina = 12.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(c.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Paleta.Texto)
                // Los artistas ya separados: algunas etiquetas traen comas o «&» sueltos («Xiyo, ,, Fernandezz, &, …»).
                Text(c.artistas.joinToString(", "), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp, color = Paleta.TextoSec)
            }
        }
        // En horizontal, los bloques en dos columnas.
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(columnas) { n -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                grupos.filterIndexed { g, _ -> g % columnas == n }.forEach { grupo ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(tarjeta)) {
                    grupo.forEachIndexed { i, a ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 46.dp).then(if (i < grupo.lastIndex) Modifier.separacionCristal(52.dp) else Modifier)
                                .clickable { alCerrar(); a.alPulsar() }.padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(a.icono, null, Modifier.size(20.dp), tint = if (a.icono == Iconos.Corazon) Paleta.Primario else Paleta.Texto.copy(alpha = 0.7f))
                            Spacer(Modifier.width(16.dp))
                            Text(a.texto, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, color = Paleta.Texto, fontWeight = FontWeight.Normal)
                        }
                    }
                }
                }
            } }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun FilaAccion(a: Accion, modifier: Modifier, alCerrar: () -> Unit, margen: androidx.compose.ui.unit.Dp = 8.dp) {
    Row(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable { alCerrar(); a.alPulsar() }.padding(horizontal = margen, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // En Escena los iconos van en gris; solo la favorita marcada, en verde.
        Icon(a.icono, null, tint = if (esEscena && a.icono != Iconos.Corazon) Paleta.TextoSec else Paleta.Secundario)
        Spacer(Modifier.width(16.dp))
        Text(a.texto, fontSize = if (esEscena) 16.sp else 15.sp, fontWeight = if (esEscena) FontWeight.SemiBold else FontWeight.Normal, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DialogoInfo(c: Cancion, alCerrar: () -> Unit) {
    val archivo = Uri.decode(c.uri).substringAfterLast('/').substringAfterLast(':')
    val ctx = LocalContext.current.applicationContext
    val tecnica by produceState(emptyList<Pair<String, String>>(), c.uri) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { dev.arranque.musica.data.EtiquetasAudio.tecnica(ctx, Uri.parse(c.uri), c.duracionMs) }
    }
    Dialogo(
        onDismissRequest = alCerrar, containerColor = Paleta.Elevada, title = { Text("Información del archivo") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "Título" to c.titulo, "Artista" to c.artista, "Álbum" to (c.albumConocido ?: "Sin álbum"), "Formato" to c.etiquetaFormato,
                    "Duración" to formatearTiempo(c.duracionMs), "Carpeta" to nombreCarpeta(c.carpeta), "Archivo" to archivo,
                ).plus(listOfNotNull(c.anio.takeIf { it > 0 }?.let { "Año" to it.toString() }, c.genero.takeIf { it.isNotBlank() }?.let { "Género" to it }))
                    .plus(tecnica).forEach { (k, v) ->
                    Column { Text(k.uppercase(), fontSize = 10.sp, color = Paleta.TextoSec, fontWeight = FontWeight.Bold); Text(v, fontSize = 14.sp) }
                }
            }
        },
        confirmButton = { TextButton(onClick = alCerrar) { Text("Cerrar") } },
    )
}

/**
 * Corrige título, artista y álbum solo dentro de la app (el archivo no se toca) y se mantiene tras reescanear.
 * Con varias canciones seleccionadas solo se edita el artista.
 */
@Composable
private fun DialogoEtiquetas(
    cs: List<Cancion>, alGuardar: (titulo: String?, artista: String?, album: String?) -> Unit, alRestaurar: () -> Unit, alCerrar: () -> Unit,
) {
    val una = cs.singleOrNull()
    var titulo by remember { mutableStateOf(una?.titulo ?: "") }
    var album by remember { mutableStateOf(una?.album ?: "") }
    var artista by remember { mutableStateOf(if (una != null) una.artista else cs.map { it.artista }.distinct().singleOrNull() ?: "") }
    DialogoFormulario(
        if (una != null) "Editar etiquetas" else "Editar artista de ${cs.size} canciones", alCerrar,
        alGuardar = {
            if (una != null) alGuardar(titulo.takeIf { it != una.titulo }, artista.takeIf { it != una.artista }, album.takeIf { it != una.album })
            else alGuardar(null, artista.takeIf { it.isNotBlank() }, null)
            alCerrar()
        },
    ) {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (una != null) CampoTexto(titulo, { titulo = it.take(200) }, label = { Text("Título") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                CampoTexto(
                    artista, { artista = it.take(200) }, label = { Text("Artistas") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    placeholder = { if (cs.size > 1 && artista.isEmpty()) Text("Varios: escribe para cambiarlos todos") },
                )
                Text("Separa los artistas con comas. Se verán como: " + dev.arranque.musica.domain.Artistas.separar(artista).joinToString(" · "), fontSize = 12.sp, color = Paleta.TextoSec)
                if (una != null) CampoTexto(album, { album = it.take(200) }, label = { Text("Álbum") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { alRestaurar(); alCerrar() }) { Text("Restaurar los originales del archivo", color = Paleta.Secundario, fontSize = 13.sp) }
            }
    }
}

@Composable
private fun DialogoListas(
    canciones: List<Cancion>, listas: List<ListaReproduccion>, bib: BibliotecaViewModel, alNueva: () -> Unit, alCerrar: () -> Unit,
    /** Una sola canción añadida a listas en las que no estaba (`nuevas`). */
    alAnadida: (Cancion, Set<Long>) -> Unit = { _, _ -> },
) {
    val una = canciones.singleOrNull()
    val actuales by remember(una?.id) { if (una != null) bib.listasDeCancion(una.id) else kotlinx.coroutines.flow.flowOf(emptySet()) }.collectAsState(null)
    val base = actuales
    var marcadas by remember(una?.id, base) { mutableStateOf(base ?: emptySet()) }
    Dialogo(
        onDismissRequest = alCerrar, containerColor = Paleta.Elevada,
        title = { Text("Añadir a listas") },
        text = {
            Column {
                Row(Modifier.clip(RoundedCornerShape(10.dp)).background(Paleta.Superficie).fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Portada(canciones.firstOrNull()?.uri, 40.dp, lado = 96)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(una?.titulo ?: "${canciones.size} canciones", maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                        Text(una?.artista ?: "Selección múltiple", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = Paleta.TextoSec)
                    }
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.heightIn(max = 280.dp)) {
                    items(listas.size, key = { listas[it].id }, contentType = { "lista" }) { i ->
                        val l = listas[i]
                        Row(
                            Modifier.fillMaxWidth().height(52.dp).clickable { marcadas = if (l.id in marcadas) marcadas - l.id else marcadas + l.id },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Casilla(l.id in marcadas)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(l.nombre, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${l.canciones} canciones", fontSize = 12.sp, color = Paleta.TextoSec)
                            }
                        }
                    }
                }
                if (listas.isEmpty()) Text("Aún no tienes listas.", color = Paleta.TextoSec)
                TextButton(onClick = alNueva) { Icon(Iconos.Mas, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Nueva lista") }
            }
        },
        confirmButton = {
            Button(
                enabled = una == null || base != null, onClick = {
                    if (una != null) bib.fijarListas(una.id, base ?: emptySet(), marcadas) else bib.anadirVariasAListas(canciones.map { it.id }, marcadas)
                    alCerrar()
                    if (una != null) (marcadas - (base ?: emptySet())).takeIf { it.isNotEmpty() }?.let { alAnadida(una, it) }
                }, colors = ButtonDefaults.buttonColors(containerColor = Paleta.Primario, contentColor = Paleta.SobrePrimario),
            ) { Text("Guardar", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
    )
}

@Composable
fun DialogoTexto(titulo: String, etiqueta: String, inicial: String, alCerrar: () -> Unit, alAceptar: (String) -> Unit) {
    var texto by remember { mutableStateOf(inicial) }
    // Con teclado de verdad se escribe sin tocar antes el campo, y con Intro se acepta.
    val foco = remember { androidx.compose.ui.focus.FocusRequester() }
    if (dev.arranque.musica.tele.Tele.enPc) LaunchedEffect(Unit) { androidx.compose.runtime.withFrameNanos { }; runCatching { foco.requestFocus() } }
    DialogoFormulario(titulo, alCerrar, { alAceptar(texto) }, texto.isNotBlank(), "Aceptar") {
        CampoTexto(
            texto, { texto = it.take(80) }, label = { Text(etiqueta) }, singleLine = true, modifier = Modifier.fillMaxWidth().focusRequester(foco),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions { if (texto.isNotBlank()) alAceptar(texto) },
        )
    }
}

@Composable
private fun SinResultados(consulta: String, alBorrar: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(96.dp).clip(RoundedCornerShape(28.dp)).background(Paleta.Superficie), contentAlignment = Alignment.Center) {
            Icon(Iconos.Buscar, null, Modifier.size(44.dp), tint = Paleta.Primario)
        }
        Spacer(Modifier.height(20.dp))
        Text("Sin resultados", fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope)
        Spacer(Modifier.height(8.dp))
        Text(
            androidx.compose.ui.text.buildAnnotatedString {
                append("No se encontraron canciones, álbumes ni artistas que coincidan con ")
                pushStyle(androidx.compose.ui.text.SpanStyle(color = Paleta.Primario, fontWeight = FontWeight.SemiBold)); append("«$consulta»"); pop()
                append(". Comprueba que el archivo esté en tus carpetas sincronizadas.")
            },
            color = Paleta.TextoSec, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        BotonTonal(onClick = alBorrar, colors = ButtonDefaults.filledTonalButtonColors(containerColor = Paleta.Elevada, contentColor = Paleta.Primario)) { Text("Borrar búsqueda", fontWeight = FontWeight.Bold) }
    }
}

/** Resultados de búsqueda con filtros Todo / Canciones / Artistas / Álbumes / En la letra / YouTube. */
@Composable
private fun PantallaBusqueda(
    consulta: String, canciones: List<Cancion>, todas: List<Cancion>, bib: BibliotecaViewModel, rep: ReproductorViewModel,
    seleccion: Set<String>, cambiarSeleccion: (Set<String>) -> Unit, alMenu: (Cancion) -> Unit,
    alAlbum: (String) -> Unit, alArtista: (String) -> Unit, alBorrar: () -> Unit,
) {
    var tipo by rememberSaveable { mutableIntStateOf(0) }
    val q = consulta.trim()
    // Agrupar toda la biblioteca solo cuando cambia; con cada búsqueda solo se filtran los grupos.
    val todosArtistas = remember(todas) { agruparPorArtista(todas) }
    val todosAlbumes = remember(todas) { todas.groupBy { it.album }.entries.sortedWith { x, y -> String.CASE_INSENSITIVE_ORDER.compare(x.key, y.key) } }
    val artistas = remember(todosArtistas, q) { todosArtistas.filter { it.nombre.contains(q, true) } }
    val albumes = remember(todosAlbumes, q) { todosAlbumes.filter { it.key.contains(q, true) } }
    // Ignis Tube: también se busca en YouTube Music (pestaña «YouTube» y sección al final de «Todo»).
    var reintentoEnLinea by remember { mutableIntStateOf(0) }
    val enLinea = dev.arranque.musica.tube.rememberBusquedaEnLinea(q, reintentoEnLinea)
    // Por una frase de la letra: las que ya salen por el título no se repiten en «Todo».
    val halladas by bib.enLetras.collectAsState()
    val titulos = remember(canciones) { canciones.mapTo(HashSet()) { it.id } }
    val vacio = canciones.isEmpty() && artistas.isEmpty() && albumes.isEmpty() && q.length < 2
    val anim = Animacion.BUSQUEDA
    // Fundido entre «sin resultados» y la lista; dentro, las filas se recolocan al filtrar.
    Crossfade(vacio, animationSpec = anim.specFinita(tween(ms(180))), label = "busqueda-vacia") { sinNada ->
    if (sinNada) { SinResultados(q, alBorrar); return@Crossfade }
    val fila = if (anim.activa) Modifier else null
    val actual by rep.actualId.collectAsState()
    val filtros: @Composable () -> Unit = {
        FilaDeslizante(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Todo", "Canciones (${canciones.size})", "Artistas (${artistas.size})", "Álbumes (${albumes.size})", "En la letra (${halladas.size})", "YouTube").forEachIndexed { i, t ->
                item { ChipFiltro(t, tipo == i) { tipo = i } }
            }
        }
    }
    val resultados: @Composable () -> Unit = {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = conInferior()) {
            if (tipo == 0 || tipo == 2) {
                artistas.firstOrNull()?.let { e ->
                    item(key = "ar1-${e.nombre}") {
                        Row(
                            Modifier.then(if (fila != null) Modifier.animateItem() else Modifier).padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Paleta.Superficie)
                                .filoTarjeta(Paleta.Borde, RoundedCornerShape(16.dp)).clickable { alArtista(e.nombre) }.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Portada(e.canciones.firstOrNull()?.uri, 56.dp, lado = 128, esquina = 28.dp)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text("ARTISTA ENCONTRADO", fontSize = 10.sp, color = Paleta.Primario, fontWeight = FontWeight.Bold)
                                Text(e.nombre, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${e.canciones.map { it.album }.distinct().size} álbumes locales · ${e.canciones.size} archivos", fontSize = 12.sp, color = Paleta.TextoSec)
                            }
                            BotonPlay(false, 44) { rep.reproducir(e.canciones, 0) }
                        }
                    }
                }
                if (artistas.size > 1) item(key = "cab-artistas") { Text("MÁS ARTISTAS", Modifier.then(if (fila != null) Modifier.animateItem() else Modifier).padding(horizontal = 16.dp, vertical = 6.dp), color = Paleta.TextoSec, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                items((artistas.size - 1).coerceAtLeast(0), key = { "ar-" + artistas[it + 1].nombre }, contentType = { "artista" }) { idx ->
                    val e = artistas[idx + 1]
                    Row(Modifier.then(if (fila != null) Modifier.animateItem() else Modifier).fillMaxWidth().height(64.dp).clickable { alArtista(e.nombre) }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Portada(e.canciones.firstOrNull()?.uri, 44.dp, lado = 96, esquina = 22.dp)
                        Spacer(Modifier.width(12.dp))
                        Column { Text(e.nombre, maxLines = 1, overflow = TextOverflow.Ellipsis); Text("${e.canciones.map { it.album }.distinct().size} álbumes · ${e.canciones.size} canciones", fontSize = 12.sp, color = Paleta.TextoSec) }
                    }
                }
            }
            if ((tipo == 0 || tipo == 1) && canciones.isNotEmpty()) {
                item(key = "cab-canciones") { Text("CANCIONES COINCIDENTES (${canciones.size})", Modifier.then(if (fila != null) Modifier.animateItem() else Modifier).padding(horizontal = 16.dp, vertical = 6.dp), color = Paleta.TextoSec, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                itemsIndexed(canciones.take(if (tipo == 0) 6 else canciones.size), key = { _, c -> c.id }, contentType = { _, _ -> "cancion" }) { i, c ->
                    val enSel = seleccion.isNotEmpty()
                    Box(if (fila != null) Modifier.animateItem() else Modifier) {
                        FilaCancion(
                            c, c.id == actual,
                            { if (enSel) cambiarSeleccion(if (c.id in seleccion) seleccion - c.id else seleccion + c.id) else rep.reproducir(canciones, i) },
                            if (enSel) null else { { alMenu(c) } }, alMantener = { cambiarSeleccion(if (c.id in seleccion) seleccion - c.id else seleccion + c.id) },
                            seleccionado = if (enSel) c.id in seleccion else null,
                        )
                    }
                }
            }
            if (tipo == 0 || tipo == 3) {
                if (albumes.isNotEmpty()) item(key = "cab-albumes") { Text("ÁLBUMES (${albumes.size})", Modifier.then(if (fila != null) Modifier.animateItem() else Modifier).padding(horizontal = 16.dp, vertical = 6.dp), color = Paleta.TextoSec, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                items(albumes.size, key = { "al-" + albumes[it].key }, contentType = { "album" }) { i ->
                    val e = albumes[i]
                    Row(Modifier.then(if (fila != null) Modifier.animateItem() else Modifier).fillMaxWidth().height(64.dp).clickable { alAlbum(e.key) }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Portada(e.value.firstOrNull()?.uri, 44.dp, lado = 96)
                        Spacer(Modifier.width(12.dp))
                        Column { Text(e.key, maxLines = 1, overflow = TextOverflow.Ellipsis); Text("${e.value.firstOrNull()?.artista ?: ""} · ${e.value.size} pistas", fontSize = 12.sp, color = Paleta.TextoSec) }
                    }
                }
            }
            if (tipo == 4 && halladas.isEmpty()) item(key = "sin-letra") {
                Text(
                    if (q.length < dev.arranque.musica.domain.BuscadorLetras.MINIMO) "Escribe una frase de la canción" else "Ninguna letra guardada lleva «$q». Se guardan al verlas en el reproductor, y también valen los .lrc de tus carpetas",
                    Modifier.padding(horizontal = 16.dp, vertical = 12.dp), color = Paleta.TextoSec, fontSize = 13.sp, lineHeight = 18.sp,
                )
            }
            if (tipo == 0 || tipo == 4) {
                val lista = if (tipo == 0) halladas.filter { it.cancion.id !in titulos }.take(4) else halladas
                if (lista.isNotEmpty()) item(key = "cab-letra") { Text("EN LA LETRA (${halladas.size})", Modifier.then(if (fila != null) Modifier.animateItem() else Modifier).padding(horizontal = 16.dp, vertical = 6.dp), color = Paleta.TextoSec, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                itemsIndexed(lista, key = { _, h -> "le-" + h.cancion.id }, contentType = { _, _ -> "letra" }) { i, h ->
                    Box(if (fila != null) Modifier.animateItem() else Modifier) {
                        FilaLetra(h, q, h.cancion.id == actual, { rep.reproducir(lista.map { it.cancion }, i) }, { ms -> rep.reproducirDesde(lista.map { it.cancion }, i, ms) }, { alMenu(h.cancion) })
                    }
                }
            }
            if (tipo == 0 || tipo == 5) {
                resultadosEnLinea(enLinea, resumen = tipo == 0, actual = actual, reproducir = { l, i -> rep.reproducir(l, i) }, reintentar = { reintentoEnLinea++ }, alMenu = alMenu)
            }
        }
    }
    // En Prisma los filtros flotan sobre los resultados.
    if (esPrisma && !dev.arranque.musica.tele.Tele.activa) BajoFiltros(filtros, resultados)
    else Column(Modifier.fillMaxSize()) {
        if (esCristal) Spacer(Modifier.height(if (esPrisma) Rejilla.xs else 22.dp))   // como en Biblioteca: la franja difuminada de arriba tapaba los chips
        filtros()
        Spacer(Modifier.height(8.dp))
        resultados()
    }
    }
}

/** Una canción encontrada por su letra: el verso debajo, con lo buscado resaltado, y un botón para oírla desde ahí. */
@Composable
private fun FilaLetra(h: dev.arranque.musica.domain.LetraEncontrada, frase: String, sonando: Boolean, alPulsar: () -> Unit, alOirVerso: (Long) -> Unit, alMenu: () -> Unit) {
    val c = h.cancion
    val primario = Paleta.Primario
    val verso = remember(h.verso, frase, primario) {
        val t = dev.arranque.musica.domain.BuscadorLetras.tramo(h.verso, frase)
        androidx.compose.ui.text.buildAnnotatedString {
            append(h.verso)
            if (t != null) addStyle(androidx.compose.ui.text.SpanStyle(color = primario, fontWeight = FontWeight.SemiBold), t.first, t.last + 1)
        }
    }
    Row(Modifier.fillMaxWidth().clickable(onClick = alPulsar).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Portada(c.uri, 48.dp, lado = 128)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(verso, fontSize = 15.sp, lineHeight = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${c.titulo} · ${c.artista}", Modifier.padding(top = 2.dp), fontSize = 12.sp, color = if (sonando) Paleta.Primario else Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        h.ms?.let { ms ->
            Row(
                Modifier.padding(start = 8.dp).heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp)).clickable(onClickLabel = "Oírla desde ese verso") { alOirVerso(ms) }.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Iconos.Reproducir, null, Modifier.size(16.dp), tint = Paleta.Primario)
                Text(formatearTiempo(ms), Modifier.padding(start = 4.dp), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Paleta.Primario)
            }
        }
        IconButton(onClick = alMenu) { Icon(Iconos.Mas3, "Más opciones", tint = Paleta.TextoSec) }
    }
}

/** El mini reproductor sí pinta la posición: solo él se redibuja con ella. */
@Composable
private fun MiniReproductorVivo(rep: ReproductorViewModel) {
    // La posición se lee solo al dibujar la barrita de progreso: el mini reproductor no se recompone cuatro veces por segundo.
    val e by rep.estadoSinPosicion.collectAsState()
    val posicion = rep.posicion.collectAsState()
    val abierto by rep.mostrarReproductor.collectAsState()
    MiniReproductor(e, rep, abierto) { posicion.value }
}

@Composable
private fun PantallaReproductorVivo(rep: ReproductorViewModel, onAnadir: (Cancion) -> Unit, onOpciones: (Cancion, List<Accion>) -> Unit, onArtista: (Cancion) -> Unit) {
    // Sin la posición: solo la barra de progreso y la letra la leen (ver `rep.posicion`), no toda la pantalla y la cola.
    val e by rep.estadoSinPosicion.collectAsState()
    PantallaReproductor(e, rep, onAnadir, onOpciones, onArtista)
}

/** Estadísticas del periodo elegido; solo se calculan mientras esta pantalla está abierta. */
@Composable
private fun EstadisticasVivas(bib: BibliotecaViewModel, alHistorial: () -> Unit, alArtista: (String) -> Unit) {
    val r by bib.resumenPeriodo.collectAsState()
    val periodo by bib.periodo.collectAsState()
    val ampliadas by bib.recapPeriodo.collectAsState()
    var recapAbierto by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    // Al cambiar de periodo, el contenido se funde (los datos llegan justo después y se ven ya en la pantalla nueva).
    androidx.compose.animation.AnimatedContent(
        Triple(periodo, r, ampliadas), contentKey = { it.first }, label = "periodo",
        transitionSpec = {
            if (!Animacion.ESTADISTICAS.activa) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
            else fadeIn(tween(ms(200), delayMillis = ms(60))) togetherWith fadeOut(tween(ms(120)))
        },
    ) { (p, rr, xx) ->
        PantallaEstadisticas(rr, bib::borrarEstadisticas, alArtista, p, { bib.periodo.value = it }, xx, alHistorial = alHistorial) { rango ->
            bib.rangoRecap.value = rango
            recapAbierto = true
        }
    }
    if (recapAbierto) RecapVivo(bib) { recapAbierto = false }
}

/** El recap del tramo elegido, en historias. */
@Composable
private fun RecapVivo(bib: BibliotecaViewModel, alCerrar: () -> Unit) {
    val recap by bib.recap.collectAsState()
    val rango by bib.rangoRecap.collectAsState()
    // Mientras se recalcula para otro tramo se muestra «preparando», no el recap anterior.
    DialogoRecap(recap?.takeIf { it.rango == rango }, rango, alCerrar, bib::crearListaCon)
}
