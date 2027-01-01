@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package dev.arranque.musica.presentation

import dev.arranque.musica.domain.albumConocido
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.animation.togetherWith
import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.formatearTiempo
import dev.chrisbanes.haze.hazeSource

/** Alto de las barras de abajo: las listas lo suman a su final para que lo último no quede tapado por la barra translúcida. */
val LocalRellenoInferior = androidx.compose.runtime.compositionLocalOf { 0.dp }

/** Alto de los filtros que flotan arriba (ver [BajoFiltros]): las listas lo suman a su principio y luego pasan por debajo. */
internal val LocalRellenoSuperior = androidx.compose.runtime.compositionLocalOf { 0.dp }

@Composable
fun conInferior(p: PaddingValues = PaddingValues()): PaddingValues {
    val d = androidx.compose.ui.platform.LocalLayoutDirection.current
    return PaddingValues(p.calculateStartPadding(d), p.calculateTopPadding() + LocalRellenoSuperior.current, p.calculateEndPadding(d), p.calculateBottomPadding() + LocalRellenoInferior.current)
}

/**
 * Lo que dejan libre las barras del sistema y la cámara, con el mismo margen a los dos lados: en horizontal la cámara solo
 * quita sitio en uno, y lo que va centrado quedaba corrido hacia el otro.
 */
@Composable
fun Modifier.zonaSeguraCentrada(): Modifier {
    val d = androidx.compose.ui.platform.LocalDensity.current
    val direccion = androidx.compose.ui.platform.LocalLayoutDirection.current
    val zona = androidx.compose.foundation.layout.WindowInsets.safeDrawing
    val lado = with(d) { maxOf(zona.getLeft(d, direccion), zona.getRight(d, direccion)).toDp() }
    return windowInsetsPadding(zona.only(androidx.compose.foundation.layout.WindowInsetsSides.Vertical)).padding(horizontal = lado)
}

/**
 * Diálogo con campos de texto. En vertical es un cuadro normal; en horizontal (donde el teclado ocupa casi toda la altura)
 * y la pantalla es baja, pasa a pantalla completa con «Cancelar» y «Guardar» arriba, siempre a la vista, y el contenido se ajusta al hueco que deja el teclado.
 */
@Composable
fun DialogoFormulario(
    titulo: String, alCerrar: () -> Unit, alGuardar: () -> Unit, guardarHabilitado: Boolean = true, textoGuardar: String = "Guardar",
    contenido: @Composable ColumnScope.(horizontal: Boolean) -> Unit,
) {
    val horizontal = androidx.compose.ui.platform.LocalConfiguration.current.let { it.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE && it.screenHeightDp < 480 }
    if (!horizontal) {
        Dialogo(
            onDismissRequest = alCerrar, containerColor = Paleta.Elevada, title = { Text(titulo) },
            text = { Column { contenido(false) } },
            confirmButton = { TextButton(enabled = guardarHabilitado, onClick = alGuardar) { Text(textoGuardar) } },
            dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
        )
        return
    }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = alCerrar,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = Paleta.Elevada) {
            // safeDrawing incluye el teclado: lo de abajo sube y nada queda tapado.
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = alCerrar) { Text("Cancelar") }
                    Text(titulo, Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    TextButton(enabled = guardarHabilitado, onClick = alGuardar) { Text(textoGuardar, fontWeight = FontWeight.Bold) }
                }
                Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) { contenido(true) }
            }
        }
    }
}

/** true donde los filtros flotan sobre el contenido: en Cristal y Prisma, los [ChipFiltro] y el [SelectorSegmentado] van entonces de cristal. */
internal val LocalFiltrosDeCristal = androidx.compose.runtime.compositionLocalOf { false }

/**
 * Filtros que flotan sobre su contenido, de cristal o macizos según el estilo: las listas empiezan debajo, pasan por detrás al bajar y se
 * desvanecen poco a poco hasta el título, sin un corte. El cristal necesita un fondo pintado detrás: sin él no desenfoca los huecos.
 * Las listas tienen que usar [conInferior], que les deja el sitio de arriba.
 */
@Composable
internal fun BajoFiltros(filtros: @Composable () -> Unit, contenido: @Composable () -> Unit) {
    val fuente = dev.chrisbanes.haze.rememberHazeState()
    val densidad = androidx.compose.ui.platform.LocalDensity.current
    var alto by remember { mutableStateOf(Rejilla.toque + Rejilla.s) }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalRellenoSuperior provides alto) {
            Box(Modifier.fillMaxSize().then(if (esCristal) Modifier.hazeSource(fuente).background(Paleta.Lienzo) else Modifier).fundirBordes(alto, 0.dp)) { contenido() }
        }
        CompositionLocalProvider(LocalVidrio provides fuente, LocalFiltrosDeCristal provides true) {
            Box(Modifier.fillMaxWidth().onSizeChanged { alto = with(densidad) { it.height.toDp() } }.padding(vertical = Rejilla.xs)) { filtros() }
        }
    }
}

/** Una acción de la hoja de opciones de una canción. */
class Accion(val texto: String, val icono: ImageVector, val alPulsar: () -> Unit)

/** Insignia de formato (FLAC, MP3, DSD). */
@Composable
fun Insignia(texto: String, modifier: Modifier = Modifier) {
    Text(
        texto, modifier.clip(RoundedCornerShape(4.dp)).background(Paleta.Elevada).padding(horizontal = 6.dp, vertical = 1.dp),
        color = Paleta.Secundario, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1,
    )
}

/** Fila de canción de 64 dp. La que suena lleva barra verde lateral y título verde (en Escena, solo el título). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FilaCancion(
    c: Cancion,
    sonando: Boolean,
    alPulsar: () -> Unit,
    alMenu: (() -> Unit)?,
    modifier: Modifier = Modifier,
    alMantener: (() -> Unit)? = null,
    numero: Int? = null,
    seleccionado: Boolean? = null,
    /** Fila baja y sin portada: caben muchas más canciones en pantalla. */
    compacta: Boolean = false,
) {
    val anim = Animacion.FILA_ACTIVA
    // Escena y Prisma: la que suena se distingue por el título (y las barritas), sin caja ni marca.
    val sinMarca = esEscena || esPrisma
    val fondo by androidx.compose.animation.animateColorAsState(if ((sonando && !sinMarca) || seleccionado == true) Paleta.Superficie else Paleta.Superficie.copy(alpha = 0f), anim.spec(androidx.compose.animation.core.tween(ms(220))), label = "fondo-fila")
    val colorTitulo by androidx.compose.animation.animateColorAsState(if (sonando) Paleta.Primario else Paleta.Texto, anim.spec(androidx.compose.animation.core.tween(ms(220))), label = "titulo-fila")
    val marca by androidx.compose.animation.core.animateFloatAsState(if (sonando && !sinMarca) 1f else 0f, anim.spec(androidx.compose.animation.core.tween(ms(220))), label = "marca-fila")
    // Barritas de audio solo en la que suena y mientras no está en pausa.
    val barritas = sonando && anim.activa && LocalReproduciendo.current
    val tiempo = remember(c.duracionMs) { formatearTiempo(c.duracionMs) }
    val descripcion = remember(c.titulo, c.artista, sonando) { "${c.titulo}, ${c.artista}${if (sonando) ", sonando" else ""}" }
    Row(
        modifier.fillMaxWidth().height(if (compacta) 48.dp else 64.dp).background(fondo)
            .drawBehind { if (marca > 0f) drawRect(Paleta.Primario, Offset(0f, size.height * (1f - marca) / 2f), Size(2.dp.toPx(), size.height * marca)) }
            .combinedClickable(onClick = alPulsar, onLongClick = alMantener)
            .semantics { contentDescription = descripcion }
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Las casillas entran deslizándose al activar la selección múltiple (sin empujar el contenido de golpe).
        androidx.compose.animation.AnimatedVisibility(
            seleccionado != null,
            enter = androidx.compose.animation.expandHorizontally(anim.specFinita(androidx.compose.animation.core.tween(ms(180)))) + androidx.compose.animation.fadeIn(anim.specFinita(androidx.compose.animation.core.tween(ms(160)))),
            exit = androidx.compose.animation.shrinkHorizontally(anim.specFinita(androidx.compose.animation.core.tween(ms(160)))) + androidx.compose.animation.fadeOut(anim.specFinita(androidx.compose.animation.core.tween(ms(120)))),
        ) {
            Row {
                Casilla(seleccionado == true)
                Spacer(Modifier.width(12.dp))
            }
        }
        if (numero != null) {
            Text(
                "%02d".format(numero), Modifier.width(28.dp), color = if (sonando) Paleta.Primario else Paleta.TextoSec,
                fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            )
        } else if (!compacta) {
            Box(contentAlignment = Alignment.Center) {
                val lado = if (esPrisma) 48.dp else 44.dp
                Portada(c.uri, lado, lado = if (esPrisma) 160 else 96)
                if (barritas) {
                    Box(Modifier.size(lado).clip(RoundedCornerShape(if (esPrisma) 8.dp else 10.dp)).background(Color.Black.copy(alpha = 0.45f)))
                    MiniEcualizador(Modifier.size(18.dp), Paleta.Primario)
                }
            }
            Spacer(Modifier.width(if (esPrisma) Rejilla.s else 12.dp))
        } else if (barritas) {
            MiniEcualizador(Modifier.size(12.dp), Paleta.Primario)
            Spacer(Modifier.width(8.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(c.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = if (compacta) 15.sp else 16.sp, color = colorTitulo)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (numero == null && !compacta) {
                    // De las de YouTube que ya tienes suena tu archivo: la carpeta lo dice, con el formato del tuyo.
                    val copias = dev.arranque.musica.tube.CopiasLocales.indice
                    val copia = remember(c, copias) { copias.de(c) }
                    if (copia != null) { Icon(Iconos.Carpeta, "En tu biblioteca", Modifier.size(14.dp), tint = Paleta.Secundario); Spacer(Modifier.width(4.dp)) }
                    // En Prisma el formato va al final, como un dato más: con su caja competía con el título.
                    if (!esPrisma) { Insignia((copia ?: c).etiquetaFormato); Spacer(Modifier.width(6.dp)) }
                }
                Text(
                    if (esPrisma && numero == null && !compacta) "${c.artista} · $tiempo · ${c.etiquetaFormato}" else "${c.artista} · $tiempo", maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontSize = 12.sp, color = Paleta.TextoSec,
                )
            }
        }
        if (alMenu != null) IconButton(onClick = alMenu) { Icon(Iconos.Mas3, "Opciones de ${c.titulo}", tint = Paleta.TextoSec) }
        else Spacer(Modifier.width(12.dp))
    }
}

@Composable
fun Casilla(marcada: Boolean) {
    val anim = Animacion.FILA_ACTIVA
    val fondo by androidx.compose.animation.animateColorAsState(if (marcada) Paleta.Primario else Paleta.Elevada, anim.spec(androidx.compose.animation.core.tween(ms(160))), label = "casilla")
    val check by androidx.compose.animation.core.animateFloatAsState(
        if (marcada) 1f else 0f,
        anim.spec(androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)), label = "check",
    )
    Box(
        Modifier.size(22.dp).clip(RoundedCornerShape(4.dp))
            .background(fondo)
            .then(if (marcada) Modifier else Modifier.border(2.dp, Paleta.Borde, RoundedCornerShape(4.dp))),
        contentAlignment = Alignment.Center,
    ) { if (check > 0.01f) Icon(Iconos.Check, null, Modifier.size(16.dp).graphicsLayer { scaleX = check; scaleY = check }, tint = Paleta.SobrePrimario) }
}

/** Chip de filtro o de orden; el seleccionado lleva borde verde. */
@Composable
fun ChipFiltro(texto: String, seleccionado: Boolean, icono: ImageVector? = null, relleno: Boolean = false, alPulsar: () -> Unit) {
    val forma = RoundedCornerShape(50)
    val anim = Animacion.CHIPS
    val t = anim.spec(androidx.compose.animation.core.tween<Color>(ms(180)))
    // Escena: píldoras grises sin borde; la elegida, verde con el texto negro.
    val escena = esEscena
    // Prisma: sin borde; el elegido, sobre un gris más claro y con el texto en el acento.
    val prisma = esPrisma && !relleno
    val flota = esCristal && !relleno && LocalFiltrosDeCristal.current
    val fondo by androidx.compose.animation.animateColorAsState(
        if (flota) Paleta.Texto.copy(alpha = if (seleccionado) 0.08f else 0f) else if (prisma) (if (seleccionado) Paleta.ContenedorPrimario else Paleta.Superficie) else if (relleno || (escena && seleccionado)) Paleta.Primario else if (escena) Paleta.Tonal else Paleta.Superficie, t, label = "chip-fondo",
    )
    val color by androidx.compose.animation.animateColorAsState(
        if (prisma) (if (seleccionado) Paleta.Primario else Paleta.Texto) else if (relleno || (escena && seleccionado)) Paleta.SobrePrimario else if (seleccionado || escena) Paleta.Texto else Paleta.TextoSec, t, label = "chip-texto",
    )
    val borde by androidx.compose.animation.animateColorAsState(
        if (escena || prisma) Color.Transparent else if (seleccionado && !relleno) Paleta.Primario else Paleta.Borde.copy(alpha = if (relleno) 0f else 0.7f), t, label = "chip-borde",
    )
    Row(
        Modifier.height(if (esPrisma) Rejilla.toque else 36.dp).then(if (flota) Modifier.vidrio(forma) else Modifier.clip(forma)).background(fondo)
            .border(1.dp, borde, forma)
            .clickable(onClick = alPulsar).padding(horizontal = if (esPrisma) Rejilla.s else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icono != null) { Icon(icono, null, Modifier.size(if (esPrisma) 24.dp else 18.dp), tint = color); Spacer(Modifier.width(if (esPrisma) Rejilla.xs else 6.dp)) }
        Text(texto, color = color, fontSize = if (esPrisma) 16.sp else 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Chip que abre un menú: con «▾» en el texto o, en Prisma, con su icono y en neutro (abre algo, no está activo). */
@Composable
fun ChipMenu(texto: String, icono: ImageVector? = null, alPulsar: () -> Unit) {
    if (!esPrisma) { ChipFiltro("$texto ▾", true, icono, alPulsar = alPulsar); return }
    Row(
        Modifier.height(Rejilla.toque).clip(CircleShape).background(Paleta.Superficie).clickable(onClick = alPulsar).padding(horizontal = Rejilla.s),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Rejilla.xs),
    ) {
        if (icono != null) Icon(icono, null, tint = Paleta.TextoSec)
        Text(texto, fontSize = 16.sp, maxLines = 1)
        FlechaMenu()
    }
}

/** La flecha de lo que despliega un menú. */
@Composable
internal fun FlechaMenu() {
    if (esPrisma) Icon(Iconos.Abajo, null, Modifier.size(24.dp), tint = Paleta.TextoSec) else Text("▾", fontSize = 14.sp, color = Paleta.TextoSec)
}

/** Índice alfabético lateral: arrastrar o tocar salta a la letra. */
@Composable
fun IndiceAlfabetico(alLetra: (Char) -> Unit, modifier: Modifier = Modifier) {
    val letras = remember { listOf('#') + ('A'..'Z').toList() }
    var alto by remember { mutableIntStateOf(1) }
    val alLetraActual by rememberUpdatedState(alLetra)
    // Burbuja junto al dedo con la letra actual, mientras se arrastra.
    var burbuja by remember { mutableStateOf<Pair<Char, Float>?>(null) }
    // Última letra a la que se ha saltado en este arrastre (aunque la burbuja esté apagada).
    var letraArrastre by remember { mutableStateOf<Char?>(null) }
    val haptica = androidx.compose.ui.platform.LocalHapticFeedback.current
    fun letraEn(y: Float) = letras[((y / alto) * letras.size).toInt().coerceIn(0, letras.lastIndex)]
    fun ir(y: Float, arrastrando: Boolean) {
        val l = letraEn(y)
        if (l != letraArrastre) {
            if (letraArrastre != null) haptica.vibrar(androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick)
            letraArrastre = l
            alLetraActual(l)
        }
        burbuja = if (arrastrando && Animacion.BURBUJA_INDICE.activa) l to y.coerceIn(0f, alto.toFloat()) else null
    }
    val densidad = androidx.compose.ui.platform.LocalDensity.current
    Box(modifier.width(24.dp).fillMaxHeight()) {
        Column(
            Modifier.fillMaxSize().padding(vertical = 8.dp)
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { letraArrastre = null; ir(it.y, true) },
                        onDragEnd = { burbuja = null; letraArrastre = null }, onDragCancel = { burbuja = null; letraArrastre = null },
                    ) { cambio, _ -> ir(cambio.position.y, true) }
                }
                .pointerInput(Unit) { detectTapGestures { alLetraActual(letraEn(it.y)) } }
                .androidxOnSize { alto = it.coerceAtLeast(1) },
            verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Cada letra ocupa exactamente 1/27 del alto (lo mismo que supone letraEn): así caben todas siempre,
            // en vez de salirse por abajo cuando el texto con su interlineado no cabe.
            letras.forEach { l ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(l.toString(), fontSize = 10.sp, lineHeight = 10.sp, color = if (l == burbuja?.first) Paleta.Primario else Paleta.TextoSec)
                }
            }
        }
        var ultima by remember { mutableStateOf('A' to 0f) }
        burbuja?.let { ultima = it }
        val yBurbuja = with(densidad) {
            val tamPx = 56.dp.toPx()
            (ultima.second - tamPx / 2f).coerceIn(0f, (alto - tamPx).coerceAtLeast(0f)).toDp()
        }
        Box(
            Modifier.align(Alignment.TopStart).wrapContentSize(Alignment.TopStart, unbounded = true)
                .offset(x = (-68).dp, y = yBurbuja),
        ) {
            androidx.compose.animation.AnimatedVisibility(
                burbuja != null,
                enter = androidx.compose.animation.scaleIn(androidx.compose.animation.core.tween(ms(140)), 0.6f) + androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(ms(120))),
                exit = androidx.compose.animation.scaleOut(androidx.compose.animation.core.tween(ms(140)), 0.6f) + androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(ms(120))),
            ) {
                Box(Modifier.requiredSize(56.dp).clip(CircleShape).background(Paleta.Primario), contentAlignment = Alignment.Center) {
                    Text(ultima.first.toString(), color = Paleta.SobrePrimario, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun Modifier.androidxOnSize(f: (Int) -> Unit): Modifier = this.then(Modifier.onSizeChanged { f(it.height) })

/** Primera letra para el índice: sin tildes, y «#» para lo que no empieza por letra. */
fun letraIndice(titulo: String): Char {
    val c = java.text.Normalizer.normalize(titulo.trim().take(1), java.text.Normalizer.Form.NFD).firstOrNull()?.uppercaseChar() ?: '#'
    return if (c in 'A'..'Z') c else '#'
}

/**
 * Mini reproductor: toque abre, deslizar a los lados cambia de canción, deslizar hacia arriba abre.
 * Con los gestos animados, portada y título siguen al dedo y la canción nueva entra desde el lado contrario.
 * La tarjeta se estira un poco hacia donde se arrastra y rebota al soltar ([estirar]).
 * `abierto` = el reproductor completo está a la vista (la portada «viaja» hasta él).
 */
@Composable
fun MiniReproductor(e: EstadoReproductor, rep: ReproductorViewModel, abierto: Boolean = false, posicion: () -> Long) {
    val c = e.actual ?: return
    val ambito = rememberCoroutineScope()
    val densidad = androidx.compose.ui.platform.LocalDensity.current
    var dx by remember { mutableFloatStateOf(0f) }
    var dy by remember { mutableFloatStateOf(0f) }
    val desX = remember { androidx.compose.animation.core.Animatable(0f) }
    val desY = remember { androidx.compose.animation.core.Animatable(0f) }
    val estiron = remember { androidx.compose.animation.core.Animatable(0f) }
    var dedoX by remember { mutableFloatStateOf(0f) }
    val suelto = with(densidad) { 90.dp.toPx() }
    fun soltar() = ambito.launch { estiron.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.42f, stiffness = 420f)) }
    var anchoInfoPx by remember { mutableFloatStateOf(1f) }
    var dirPendiente by remember { mutableIntStateOf(0) }
    val tiron = with(densidad) { 22.dp.toPx() }
    val umbralX = with(densidad) { 64.dp.toPx() }
    val umbralY = with(densidad) { 36.dp.toPx() }
    // Vibra al pasar el punto de cambiar de canción (a los lados) o de abrir el reproductor (hacia arriba).
    val haptica = androidx.compose.ui.platform.LocalHapticFeedback.current
    val umbralLados = remember { Umbral() }
    val umbralArriba = remember { Umbral() }
    // Cuando cambia la canción tras un deslizamiento horizontal, entra desde el lado contrario.
    LaunchedEffect(c.id) {
        val dir = dirPendiente
        if (dir != 0) {
            dirPendiente = 0
            if (Animacion.GESTOS_REPRODUCTOR.activa) {
                desX.snapTo(-dir * anchoInfoPx * 0.35f)
                desX.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.75f, stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow))
            } else desX.snapTo(0f)
        }
    }
    // Escena: la tarjeta toma el color de la portada, oscurecido, como el mini reproductor de las apps de música.
    val tonoEscena = if (esEscena) colorDePortada(c.uri) else Color.Unspecified
    val fondoEscena by androidx.compose.animation.animateColorAsState(
        if (esEscena) Color(tonoEscena.red * 0.42f, tonoEscena.green * 0.42f, tonoEscena.blue * 0.42f) else Color.Transparent,
        androidx.compose.animation.core.tween(ms(450)), label = "mini-escena",
    )
    // Prisma: en vertical va dentro del cristal del muelle, con las pestañas; en horizontal, en el suyo.
    val enMuelle = LocalEnMuelle.current
    val margen = if (enMuelle) 0.dp else if (esPrisma) Rejilla.margen else if (esCristal) 20.dp else if (esEscena) 8.dp else 12.dp
    Column(
        Modifier.padding(horizontal = margen, vertical = if (enMuelle) 0.dp else if (esPrisma) Rejilla.xs else 6.dp).fillMaxWidth()
            .graphicsLayer { translationY = desY.value }
            .then(if (enMuelle) Modifier else Modifier.estirar(margen) { estiron.value })
            // En Cristal, del mismo vidrio que la barra de pestañas; en Material, la tarjeta elevada de siempre.
            .then(
                if (esEscena) Modifier.clip(RoundedCornerShape(8.dp)).background(fondoEscena)
                else if (enMuelle) Modifier
                else if (esPrisma) Modifier.vidrio(Curvas.dentro)
                else if (esCristal) Modifier.vidrio(RoundedCornerShape(24.dp))
                else Modifier.clip(RoundedCornerShape(16.dp)).background(Paleta.Elevada.copy(alpha = 0.88f))
                    .filoTarjeta(Paleta.Borde.copy(alpha = 0.6f), RoundedCornerShape(16.dp)),
            )
            .then(if (esCristal && !esPrisma) Modifier.luzDelDedo({ kotlin.math.abs(estiron.value) * 1.6f }) { dedoX } else Modifier)
            .clickable { rep.abrirReproductor(true) }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val gestos = Animacion.GESTOS_REPRODUCTOR.activa
                        val dir = if (dx > umbralX) 1 else if (dx < -umbralX) -1 else 0
                        dx = 0f
                        umbralLados.reiniciar()
                        soltar()
                        ambito.launch {
                            if (dir == 0) { desX.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.65f)); return@launch }
                            dirPendiente = dir
                            if (gestos) desX.animateTo(dir * anchoInfoPx * 0.45f, androidx.compose.animation.core.tween(ms(100)))
                            if (dir > 0) rep.anterior() else rep.siguiente()
                            // Si la canción no cambia (p. ej. cola de 1 pista o reinicio al principio), vuelve suavemente al centro.
                            kotlinx.coroutines.delay(80)
                            if (dirPendiente == dir) {
                                dirPendiente = 0
                                desX.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.7f))
                            }
                        }
                    },
                    onDragCancel = { dx = 0f; dirPendiente = 0; umbralLados.reiniciar(); soltar(); ambito.launch { desX.animateTo(0f) } },
                ) { toque, d ->
                    dx += d
                    umbralLados.actualizar(haptica, kotlin.math.abs(dx) > umbralX)
                    if (Animacion.GESTOS_REPRODUCTOR.activa) {
                        val limite = anchoInfoPx * 0.65f
                        dedoX = toque.position.x
                        ambito.launch { desX.snapTo(dx.coerceIn(-limite, limite)); estiron.snapTo(goma(dx, suelto)) }
                    }
                }
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        val abrir = dy < -umbralY
                        dy = 0f
                        umbralArriba.reiniciar()
                        if (abrir) {
                            ambito.launch { desY.snapTo(0f) }
                            rep.abrirReproductor(true)
                        } else {
                            ambito.launch { desY.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium)) }
                        }
                    },
                    onDragCancel = { dy = 0f; umbralArriba.reiniciar(); ambito.launch { desY.animateTo(0f) } },
                ) { _, d ->
                    dy += d
                    umbralArriba.actualizar(haptica, dy < -umbralY)
                    // Respuesta elástica al tirar hacia arriba; si se vuelve hacia abajo, regresa a 0.
                    if (Animacion.GESTOS_REPRODUCTOR.activa) {
                        val objetivo = if (dy < 0f) -tiron * (1f - 1f / (1f + -dy / 120f)) else 0f
                        ambito.launch { desY.snapTo(objetivo) }
                    }
                }
            },
    ) {
        if (!esPrisma) BarraProgreso(
            progress = { if (e.duracionMs > 0) (posicion().toFloat() / e.duracionMs).coerceIn(0f, 1f) else 0f },
            Modifier.fillMaxWidth().height(3.dp), color = Paleta.Primario, trackColor = Paleta.Borde,
        )
        Row(Modifier.padding(horizontal = 8.dp, vertical = if (esPrisma) 8.dp else 6.dp), verticalAlignment = Alignment.CenterVertically) {
            // Sin recortar aquí: al deslizar, el título pasa por detrás de los botones y solo lo corta el borde de la tarjeta.
            Box(Modifier.weight(1f).onSizeChanged { anchoInfoPx = it.width.toFloat().coerceAtLeast(1f) }) {
                Row(
                    Modifier.fillMaxWidth().graphicsLayer {
                        translationX = desX.value
                        alpha = 1f - (kotlin.math.abs(desX.value) / anchoInfoPx).coerceIn(0f, 0.85f)
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(LADO_MINI)) { PortadaMini(c.uri, abierto) }
                    Spacer(Modifier.width(if (esPrisma) Rejilla.s else 10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (esPrisma) Paleta.Texto else Paleta.Primario, fontWeight = FontWeight.SemiBold)
                        Text(if (esPrisma) c.artista else listOfNotNull(c.artista, c.albumConocido).joinToString(" • "), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = Paleta.TextoSec)
                    }
                }
            }
            // En Prisma, lo justo y sin relleno: la anterior sale deslizando, y está en el reproductor.
            if (esPrisma) IconButton(onClick = rep::alternar) { Icon(if (e.reproduciendo) Iconos.Pausa else Iconos.Reproducir, if (e.reproduciendo) "Pausa" else "Reproducir") }
            else {
                IconButton(onClick = rep::anterior) { Icon(Iconos.Anterior, "Anterior") }
                BotonPlay(e.reproduciendo, 44, rep::alternar)
            }
            IconButton(onClick = rep::siguiente) { Icon(Iconos.Siguiente, "Siguiente") }
        }
        // El avance hace también de separación con las pestañas.
        if (esPrisma) BarraProgreso(
            progress = { if (e.duracionMs > 0) (posicion().toFloat() / e.duracionMs).coerceIn(0f, 1f) else 0f },
            Modifier.fillMaxWidth().padding(horizontal = Rejilla.m).height(2.dp), color = Paleta.Primario, trackColor = Paleta.Borde,
        )
    }
}

/** El lado de la portada del mini reproductor. */
private val LADO_MINI get() = if (esPrisma) 48.dp else 44.dp

/** Portada del mini reproductor; con la animación activa, es la misma pieza que la portada grande del reproductor. */
@Composable
private fun PortadaMini(uri: String, abierto: Boolean) {
    if (!Animacion.MINI_A_COMPLETO.activa || LocalTransicionCompartida.current == null) { PortadaDelMini(uri); return }
    androidx.compose.animation.AnimatedVisibility(!abierto, enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(ms(120))), exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(ms(120)))) {
        androidx.compose.runtime.CompositionLocalProvider(LocalVisibilidadAnimada provides this) {
            PortadaDelMini(uri, Modifier.compartido("portada-reproductor"))
        }
    }
}

@Composable
private fun PortadaDelMini(uri: String, modifier: Modifier = Modifier) =
    // En Prisma, a 8 dp del borde de un cristal de 24 o 32: la esquina queda concéntrica.
    if (esPrisma) Portada(uri, LADO_MINI, modifier, lado = 160, esquina = if (LocalEnMuelle.current) 24.dp else 16.dp) else Portada(uri, LADO_MINI, modifier, lado = 96)

@Composable
fun BotonPlay(reproduciendo: Boolean, tamano: Int, alPulsar: () -> Unit) {
    val a = Animacion.CONTROLES
    val interaccion = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(
        Modifier.size(tamano.dp).encogerAlPulsar(interaccion, a).clip(CircleShape).background(Paleta.Primario)
            .clickable(interaccion, androidx.compose.foundation.LocalIndication.current, onClick = alPulsar)
            .semantics { contentDescription = if (reproduciendo) "Pausa" else "Reproducir" },
        contentAlignment = Alignment.Center,
    ) {
        IconoPlayPausa(reproduciendo, Paleta.SobrePrimario, Modifier.size((tamano * 0.5f).dp))
    }
}

/** Aviso de error de reproducción con botón «Saltar». */
@Composable
fun AvisoError(texto: String, alSaltar: () -> Unit) {
    Row(
        Modifier.padding(horizontal = if (esPrisma) Rejilla.margen else 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Paleta.ErrorFondo)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(Paleta.ErrorFuerte), contentAlignment = Alignment.Center) {
            Icon(Iconos.Aviso, null, tint = Paleta.Texto)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("No se pudo reproducir esta canción", color = Paleta.Error, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(texto, color = Paleta.TextoSec, fontSize = 12.sp)
        }
        TextButton(onClick = alSaltar) { Text("Saltar", color = Paleta.Error) }
    }
}

@Composable
fun BarraSuperior(titulo: String, alAtras: (() -> Unit)? = null, acciones: @Composable RowScope.() -> Unit = {}) {
    if (esPrisma) return BarraSuperiorPrisma(titulo, alAtras, acciones)
    if (esCristal) return BarraSuperiorCristal(titulo, alAtras, acciones)
    // Escena, en un álbum o una lista: la barra lleva el color de la portada y el título aparece al bajar.
    val cabecera = esEscena && alAtras != null && dev.arranque.musica.escena.CabeceraEscena.activa
    val c = dev.arranque.musica.escena.CabeceraEscena
    Row(
        Modifier.fillMaxWidth().then(if (cabecera && c.tinte != Color.Unspecified) Modifier.background(c.tinte) else Modifier)
            .statusBarsPadding().height(64.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (alAtras != null) IconButton(onClick = alAtras) { Icon(Iconos.Atras, "Atrás") }
        else Spacer(Modifier.width(8.dp))
        Text(
            titulo, Modifier.weight(1f).graphicsLayer { alpha = if (cabecera) ((c.progreso - 0.55f) / 0.45f).coerceIn(0f, 1f) else 1f },
            fontSize = if (alAtras == null) 28.sp else if (cabecera) 18.sp else 22.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        acciones()
    }
}

/**
 * Barra superior de Cristal. En las pestañas: título grande y en negrita a la izquierda y las acciones en una píldora.
 * En las pantallas de detalle: botón redondo de atrás, título centrado y las acciones también en píldora.
 */
@Composable
private fun BarraSuperiorCristal(titulo: String, alAtras: (() -> Unit)?, acciones: @Composable RowScope.() -> Unit) {
    val pildora = Modifier.clip(CircleShape).background(Paleta.Superficie)
    if (alAtras == null) {
        // En horizontal, algo más baja para no comerse media pantalla.
        val apaisado = androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        Row(Modifier.fillMaxWidth().statusBarsPadding().height(if (apaisado) 56.dp else 68.dp).padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(titulo, Modifier.weight(1f).entradaDesenfocada(titulo), fontSize = if (apaisado) 28.sp else 34.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, maxLines = 1, overflow = TextOverflow.Ellipsis, letterSpacing = (-0.5).sp)
            Row(pildora, verticalAlignment = Alignment.CenterVertically, content = acciones)
        }
    } else {
        Box(Modifier.fillMaxWidth().statusBarsPadding().height(60.dp).padding(horizontal = 12.dp)) {
            Box(Modifier.align(Alignment.CenterStart)) { BotonRedondo(Iconos.Atras, "Atrás", alPulsar = alAtras) }
            Text(
                titulo, Modifier.align(Alignment.Center).padding(horizontal = 64.dp).entradaDesenfocada(titulo), fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                fontFamily = Manrope, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            )
            Row(Modifier.align(Alignment.CenterEnd).then(pildora), verticalAlignment = Alignment.CenterVertically, content = acciones)
        }
    }
}

@Composable
fun EstadoVacio(icono: ImageVector, titulo: String, texto: String, boton: String? = null, alBoton: () -> Unit = {}) {
    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icono, null, Modifier.size(48.dp), tint = Paleta.TextoSec)
        Spacer(Modifier.height(12.dp))
        Text(titulo, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(texto, color = Paleta.TextoSec, textAlign = TextAlign.Center)
        if (boton != null) {
            Spacer(Modifier.height(if (esPrisma) Rejilla.m else 16.dp))
            Button(onClick = alBoton, colors = ButtonDefaults.buttonColors(containerColor = Paleta.Primario, contentColor = Paleta.SobrePrimario)) { Text(boton) }
        }
    }
}

/** Deslizador vertical (bandas del ecualizador): arrastrar o tocar cambia el valor. */
@Composable
fun DeslizadorVertical(valor: Float, rango: ClosedFloatingPointRange<Float>, alCambiar: (Float) -> Unit, modifier: Modifier = Modifier, descripcion: String) {
    var alto by remember { mutableIntStateOf(1) }
    fun aValor(y: Float): Float = rango.endInclusive - (y / alto).coerceIn(0f, 1f) * (rango.endInclusive - rango.start)
    Box(
        modifier.width(48.dp).onSizeChanged { alto = it.height.coerceAtLeast(1) }
            .semantics { contentDescription = descripcion }
            .pointerInput(rango) { detectTapGestures { alCambiar(aValor(it.y)) } }
            .pointerInput(rango) { detectVerticalDragGestures { cambio, _ -> alCambiar(aValor(cambio.position.y)) } }
            .drawBehind {
                val x = size.width / 2
                val frac = ((valor - rango.start) / (rango.endInclusive - rango.start)).coerceIn(0f, 1f)
                val yv = size.height * (1f - frac)
                val yCero = size.height * (1f - ((0f - rango.start) / (rango.endInclusive - rango.start)).coerceIn(0f, 1f))
                drawRoundRect(Paleta.Borde, Offset(x - 2.dp.toPx(), 0f), Size(4.dp.toPx(), size.height), CornerRadius(2.dp.toPx()))
                drawRoundRect(Paleta.Primario, Offset(x - 2.dp.toPx(), minOf(yv, yCero)), Size(4.dp.toPx(), kotlin.math.abs(yCero - yv)), CornerRadius(2.dp.toPx()))
                drawCircle(Paleta.Primario, 11.dp.toPx(), Offset(x, yv))
                drawCircle(Paleta.SobrePrimario, 4.dp.toPx(), Offset(x, yv))
            },
    )
}

/** Forma y fondo de las hojas, menús y avisos: los mismos en toda la app (redondeados y sobre `Paleta.Elevada`). */
object Flotantes {
    // En Cristal, más redondeadas, como las hojas y menús de iOS.
    val FormaMenu: RoundedCornerShape get() = RoundedCornerShape(if (esPrisma) 24.dp else if (esCristal) 22.dp else if (esEscena) 6.dp else 16.dp)
    val FormaAviso: RoundedCornerShape get() = RoundedCornerShape(if (esPrisma) 24.dp else if (esCristal) 22.dp else if (esEscena) 6.dp else 16.dp)
    val Fondo: Color get() = Paleta.Elevada
}

/** Zona de avisos inferiores con el aspecto de la app: tarjeta redondeada elevada, texto del tema y acción en el acento. */
@Composable
fun AvisosInferiores(estado: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(estado, modifier) { datos ->
        // Prisma: sin la sombra que trae el de Material.
        if (esPrisma) Row(
            Modifier.padding(horizontal = Rejilla.margen, vertical = Rejilla.xs).fillMaxWidth().clip(Curvas.dentro).background(Paleta.Elevada).border(1.dp, Paleta.Borde, Curvas.dentro)
                .heightIn(min = 56.dp).padding(start = Rejilla.s, end = Rejilla.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(datos.visuals.message, Modifier.weight(1f).padding(vertical = Rejilla.xs), fontSize = 16.sp)
            datos.visuals.actionLabel?.let { TextButton(onClick = datos::performAction) { Text(it) } }
        }
        else Snackbar(
            datos,
            if (esEscena) Modifier else Modifier.border(1.dp, Paleta.Borde.copy(alpha = 0.6f), Flotantes.FormaAviso),
            shape = Flotantes.FormaAviso,
            // Escena: el aviso va en blanco con el texto negro.
            containerColor = if (esEscena) Color.White else Flotantes.Fondo, contentColor = if (esEscena) Color.Black else Paleta.Texto,
            actionColor = if (esEscena) Color.Black else Paleta.Primario, actionContentColor = if (esEscena) Color.Black else Paleta.Primario, dismissActionContentColor = Paleta.TextoSec,
        )
    }
}
