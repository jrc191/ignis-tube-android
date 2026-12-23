package dev.arranque.musica.escritorio.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.Origen
import dev.arranque.musica.domain.UriEnLinea
import dev.arranque.musica.escritorio.datos.Biblioteca
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

fun tiempo(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}
/** «1 h 12 min», para duraciones de listas y estadísticas. */
fun duracion(ms: Long): String { val m = ms / 60_000; return if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min" }
fun canciones(n: Int) = if (n == 1) "1 canción" else "$n canciones"

// ---------- Botones ----------

@Composable
fun BotonIcono(
    icono: ImageVector, texto: String, modifier: Modifier = Modifier, tamano: Dp = 36.dp, lado: Dp = 20.dp, color: Color = Paleta.TextoSec, activo: Boolean = false, habilitado: Boolean = true, alPulsar: () -> Unit,
) {
    val i = remember { MutableInteractionSource() }
    val encima by i.collectIsHoveredAsState()
    Box(
        modifier.size(tamano).clip(CircleShape).background(if (encima && habilitado) Paleta.Texto.copy(alpha = 0.08f) else Color.Transparent)
            .clickable(i, null, habilitado, role = Role.Button, onClick = alPulsar).semantics { contentDescription = texto },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icono, null, Modifier.size(lado), tint = when { !habilitado -> color.copy(alpha = 0.35f); activo -> Paleta.Primario; encima -> Paleta.Texto; else -> color })
        // En Escena, lo activado lleva un punto debajo, como en la tele.
        if (activo && esEscena) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp).size(4.dp).clip(CircleShape).background(Paleta.Primario))
    }
}

/** El botón grande de reproducir de cabeceras y tarjetas. */
@Composable
fun BotonReproducir(sonando: Boolean, tamano: Dp = 52.dp, fondo: Color = Paleta.Primario, sobre: Color = Paleta.SobrePrimario, cargando: Boolean = false, alPulsar: () -> Unit) {
    val i = remember { MutableInteractionSource() }
    val encima by i.collectIsHoveredAsState()
    val forma: Shape = if (esMaterial) RoundedCornerShape(tamano * 0.34f) else CircleShape
    Box(
        Modifier.size(if (encima) tamano * 1.04f else tamano).clip(forma).background(fondo).clickable(i, null, role = Role.Button, onClick = alPulsar).semantics { contentDescription = if (sonando) "Pausa" else "Reproducir" },
        contentAlignment = Alignment.Center,
    ) {
        if (cargando) CircularProgressIndicator(Modifier.size(tamano * 0.5f), color = sobre, strokeWidth = 2.5.dp)
        else Icon(if (sonando) Iconos.Pausa else Iconos.Reproducir, null, Modifier.size(tamano * 0.52f), tint = sobre)
    }
}

@Composable
fun Boton(texto: String, modifier: Modifier = Modifier, icono: ImageVector? = null, principal: Boolean = false, habilitado: Boolean = true, alPulsar: () -> Unit) {
    val i = remember { MutableInteractionSource() }
    val encima by i.collectIsHoveredAsState()
    val fondo = when { principal -> Paleta.Primario; encima -> Paleta.Texto.copy(alpha = 0.14f); else -> if (esMaterial) Paleta.Tonal else Paleta.Texto.copy(alpha = 0.08f) }
    Row(
        modifier.alpha(if (habilitado) 1f else 0.45f).height(36.dp).clip(Formas.boton).background(fondo).clickable(i, null, habilitado, role = Role.Button, onClick = alPulsar).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        val color = if (principal) Paleta.SobrePrimario else Paleta.Texto
        if (icono != null) { Icon(icono, null, Modifier.size(18.dp), tint = color); Spacer(Modifier.width(8.dp)) }
        Text(texto, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Un filtro: en Escena, blanco cuando está elegido; en Material, con filo; en Cristal, relleno. */
@Composable
fun Filtro(texto: String, elegido: Boolean, alPulsar: () -> Unit) {
    val fondo = when { elegido && esEscena -> Paleta.Texto; elegido && esMaterial -> Paleta.Tonal; elegido -> Paleta.Primario; else -> Paleta.Texto.copy(alpha = 0.08f) }
    val color = when { elegido && esEscena -> Color.Black; elegido && !esMaterial -> Paleta.SobrePrimario; else -> Paleta.Texto }
    Box(
        Modifier.height(32.dp).clip(Formas.boton).background(fondo).then(if (elegido && esMaterial) Modifier.border(1.dp, Paleta.Primario, Formas.boton) else Modifier).clickable(role = Role.Tab, onClick = alPulsar).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(texto, color = color, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1) }
}

@Composable
fun Campo(valor: String, alCambiar: (String) -> Unit, ayuda: String, modifier: Modifier = Modifier, icono: ImageVector? = null, alto: Dp = 44.dp, unaLinea: Boolean = true, foco: FocusRequester = remember { FocusRequester() }, alEntrar: (() -> Unit)? = null) {
    val nav = LocalNav.current
    Row(
        modifier.pointerInput(Unit) { detectTapGestures { foco.requestFocus() } }.height(alto).clip(if (unaLinea) Formas.boton else RoundedCornerShape(Formas.tarjeta)).background(if (Paleta.Oscuro) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.06f)).padding(horizontal = 14.dp),
        verticalAlignment = if (unaLinea) Alignment.CenterVertically else Alignment.Top,
    ) {
        if (icono != null) { Icon(icono, null, Modifier.size(20.dp), tint = Paleta.TextoSec); Spacer(Modifier.width(10.dp)) }
        Box(Modifier.weight(1f).padding(vertical = if (unaLinea) 0.dp else 12.dp)) {
            if (valor.isEmpty()) Text(ayuda, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
                valor, alCambiar, Modifier.fillMaxWidth().focusRequester(foco).onFocusChanged { nav.escribiendo = it.isFocused }, singleLine = unaLinea, textStyle = TextStyle(color = Paleta.Texto, fontSize = 14.sp, fontFamily = Inter), cursorBrush = SolidColor(Paleta.Primario),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { alEntrar?.invoke() }, onDone = { alEntrar?.invoke() }),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
            )
        }
        if (valor.isNotEmpty() && unaLinea) BotonIcono(Iconos.Cerrar, "Borrar", tamano = 28.dp, lado = 16.dp) { alCambiar("") }
    }
}

// ---------- Canciones ----------

/** Lo que se puede hacer con una canción, para el menú ⋮ y el del botón derecho. */
class AccionCancion(val texto: String, val icono: ImageVector, val hacer: () -> Unit)

@Composable
fun accionesDe(c: Cancion, extra: List<AccionCancion> = emptyList()): List<AccionCancion> {
    val app = LocalApp.current
    val nav = LocalNav.current
    val favoritas by app.biblioteca.favoritas.collectAsState()
    val esFavorita = favoritas.any { it.id == c.id }
    return buildList {
        add(AccionCancion("Reproducir a continuación", Iconos.ListaMas) { app.mando.anadir(listOf(c), true); app.avisar("Sonará después: «${c.titulo}»") })
        add(AccionCancion("Añadir a la cola", Iconos.ColaMusica) { app.mando.anadir(listOf(c), false); app.avisar("Añadida a la cola") })
        add(AccionCancion("Añadir a una lista…", Iconos.Mas) { nav.paraLista = listOf(c) })
        add(AccionCancion(if (esFavorita) "Quitar de favoritas" else "Añadir a favoritas", if (esFavorita) Iconos.Corazon else Iconos.CorazonVacio) { app.ambito.launch { app.biblioteca.alternarFavorita(c) } })
        if (c.origen == Origen.YOUTUBE) add(AccionCancion("Iniciar radio", Iconos.Radio) { app.ambito.launch { try { app.radioDe(c).let { app.mando.reproducir(it) } } catch (e: CancellationException) { throw e } catch (_: Exception) { app.avisar("No se pudo cargar la radio") } } })
        c.artistas.firstOrNull()?.let { a -> add(AccionCancion("Ir a $a", Iconos.Persona) { nav.ir(Pantalla.Artista(a)) }) }
        UriEnLinea.videoId(c.uri)?.let { id ->
            add(AccionCancion("Copiar enlace", Iconos.Enlace) {
                java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(java.awt.datatransfer.StringSelection("https://music.youtube.com/watch?v=$id"), null)
                app.avisar("Enlace copiado")
            })
        }
        addAll(extra)
    }
}

@Composable
private fun Menu(abierto: Boolean, alCerrar: () -> Unit, acciones: @Composable () -> List<AccionCancion>) {
    DropdownMenu(abierto, alCerrar, shape = RoundedCornerShape(Formas.tarjeta), containerColor = Paleta.Elevada) {
        acciones().forEach { a ->
            DropdownMenuItem({ Text(a.texto, fontSize = 13.sp) }, { alCerrar(); a.hacer() }, leadingIcon = { Icon(a.icono, null, Modifier.size(18.dp), tint = Paleta.TextoSec) }, modifier = Modifier.height(38.dp))
        }
    }
}

/** Icono pequeño de dónde está la canción, cuando no es de YouTube Music. */
@Composable
private fun Procedencia(c: Cancion) {
    if (c.uri.startsWith(Biblioteca.ESQUEMA_MOVIL)) Icon(Iconos.Movil, "En el móvil", Modifier.padding(end = 6.dp).size(13.dp), tint = Paleta.TextoSec)
}

/**
 * Una canción en una lista. Doble clic, Intro o el triángulo que sale al pasar por encima la reproducen; el botón derecho abre el
 * mismo menú que ⋮.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
fun FilaCancion(
    c: Cancion, alReproducir: () -> Unit, modifier: Modifier = Modifier, numero: Int? = null, conPortada: Boolean = true, album: Boolean = false, compacta: Boolean = false,
    extra: List<AccionCancion> = emptyList(), final: @Composable RowScope.() -> Unit = {},
) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val e by app.mando.estado.collectAsState()
    val esta = e.actual?.id == c.id
    val i = remember { MutableInteractionSource() }
    val encima by i.collectIsHoveredAsState()
    var menu by remember { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth().height(if (compacta) 52.dp else 56.dp).clip(RoundedCornerShape(Formas.fila)).background(if (encima || menu) Paleta.Texto.copy(alpha = 0.07f) else Color.Transparent)
            .hoverable(i).combinedClickable(interactionSource = null, indication = null, onDoubleClick = alReproducir, onClick = {})
            .onPointerEvent(PointerEventType.Press) { if (it.button == PointerButton.Secondary) menu = true }.padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (numero != null) Box(Modifier.width(36.dp), contentAlignment = Alignment.Center) {
            when {
                encima -> BotonIcono(if (esta && e.reproduciendo) Iconos.Pausa else Iconos.Reproducir, "Reproducir ${c.titulo}", tamano = 32.dp, color = Paleta.Texto) { if (esta) app.mando.alternar() else alReproducir() }
                esta -> Icon(Iconos.VolAlto, "Sonando", Modifier.size(18.dp), tint = Paleta.Primario)
                else -> Text("$numero", color = Paleta.TextoSec, fontSize = 13.sp)
            }
        }
        if (conPortada) Box(contentAlignment = Alignment.Center) {
            Miniatura(c.uri, 40.dp)
            if (numero == null && (encima || esta)) Box(Modifier.size(40.dp).clip(RoundedCornerShape(Formas.miniatura)).background(Color.Black.copy(alpha = 0.5f)).clickable { if (esta) app.mando.alternar() else alReproducir() }, contentAlignment = Alignment.Center) {
                Icon(if (esta && e.reproduciendo) (if (encima) Iconos.Pausa else Iconos.VolAlto) else Iconos.Reproducir, if (esta && e.reproduciendo) "Pausa" else "Reproducir ${c.titulo}", Modifier.size(22.dp), tint = if (esta && !encima) Paleta.Primario else Color.White)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(if (album) 1.3f else 1f)) {
            Text(c.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium, color = if (esta) Paleta.Primario else Paleta.Texto)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Procedencia(c)
                Text(c.artista, Modifier.clickable(interactionSource = null, indication = null) { c.artistas.firstOrNull()?.let { nav.ir(Pantalla.Artista(it)) } }, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = Paleta.TextoSec)
            }
        }
        if (album) Text(c.album, Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, color = Paleta.TextoSec)
        final()
        if (!compacta) {
            val favoritas by app.biblioteca.favoritas.collectAsState()
            val f = favoritas.any { it.id == c.id }
            if (encima || f) BotonIcono(if (f) Iconos.Corazon else Iconos.CorazonVacio, if (f) "Quitar de favoritas" else "Añadir a favoritas", tamano = 32.dp, lado = 17.dp, activo = f && !esEscena, color = if (f) Paleta.Primario else Paleta.TextoSec) { app.ambito.launch { app.biblioteca.alternarFavorita(c) } }
            else Spacer(Modifier.width(32.dp))
            Text(if (c.duracionMs > 0) tiempo(c.duracionMs) else "", Modifier.width(48.dp).padding(start = 6.dp), fontSize = 12.sp, color = Paleta.TextoSec)
        }
        Box {
            BotonIcono(Iconos.Mas3, "Más opciones de ${c.titulo}", tamano = 32.dp, lado = 18.dp, color = if (encima || menu) Paleta.TextoSec else Color.Transparent) { menu = true }
            Menu(menu, { menu = false }) { accionesDe(c, extra) }
        }
    }
}

// ---------- Tarjetas ----------

/** Un disco, lista, mix o artista con su imagen grande. */
@Composable
fun Tarjeta(uri: String?, titulo: String, detalle: String, modifier: Modifier = Modifier, redonda: Boolean = false, icono: ImageVector = Iconos.Nota, alReproducir: (() -> Unit)? = null, alAbrir: () -> Unit) {
    val i = remember { MutableInteractionSource() }
    val encima by i.collectIsHoveredAsState()
    Column(modifier.clip(RoundedCornerShape(Formas.tarjeta)).background(if (encima) Paleta.Texto.copy(alpha = 0.07f) else Color.Transparent).clickable(i, null, onClick = alAbrir).padding(10.dp)) {
        Box {
            Portada(uri, Modifier.fillMaxWidth().aspectRatio(1f), forma = if (redonda) CircleShape else RoundedCornerShape(Formas.portada), icono = icono)
            if (encima && alReproducir != null) Box(Modifier.align(Alignment.BottomEnd).padding(8.dp)) { BotonReproducir(false, 42.dp, alPulsar = alReproducir) }
        }
        Spacer(Modifier.height(10.dp))
        Text(titulo, Modifier.fillMaxWidth(), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, textAlign = if (redonda) androidx.compose.ui.text.style.TextAlign.Center else null)
        Text(detalle, Modifier.fillMaxWidth(), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = Paleta.TextoSec, textAlign = if (redonda) androidx.compose.ui.text.style.TextAlign.Center else null)
    }
}

@Composable
fun TituloSeccion(t: String, modifier: Modifier = Modifier, accion: Pair<String, () -> Unit>? = null) {
    Row(modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 22.dp, bottom = 6.dp), verticalAlignment = Alignment.Bottom) {
        Text(t, Modifier.weight(1f), fontFamily = Formas.titulo, fontSize = 21.sp, fontWeight = if (esMaterial) FontWeight.SemiBold else FontWeight.Bold)
        accion?.let { (x, f) -> Text(x, Modifier.clip(Formas.boton).clickable(onClick = f).padding(horizontal = 8.dp, vertical = 4.dp), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Paleta.TextoSec) }
    }
}

/** Una fila de tarjetas que se desplaza a los lados, con flechas (en un ratón no hay otra forma cómoda). */
@Composable
fun FilaTarjetas(titulo: String, accion: Pair<String, () -> Unit>? = null, contenido: LazyListScope.() -> Unit) {
    val estado = rememberLazyListState()
    val ambito = rememberCoroutineScope()
    Column {
        Row(verticalAlignment = Alignment.Bottom) {
            TituloSeccion(titulo, Modifier.weight(1f), accion)
            if (estado.canScrollBackward || estado.canScrollForward) Row(Modifier.padding(bottom = 2.dp, end = 6.dp)) {
                fun mover(s: Int) = ambito.launch { val v = estado.layoutInfo.visibleItemsInfo.size.coerceAtLeast(2) - 1; estado.animateScrollToItem((estado.firstVisibleItemIndex + s * v).coerceAtLeast(0)) }
                BotonIcono(Iconos.Atras, "Anteriores", tamano = 32.dp, lado = 18.dp, habilitado = estado.canScrollBackward) { mover(-1) }
                BotonIcono(Iconos.Flecha, "Siguientes", tamano = 32.dp, lado = 18.dp, habilitado = estado.canScrollForward) { mover(1) }
            }
        }
        LazyRow(state = estado, content = contenido)
    }
}
val ANCHO_TARJETA = 176.dp

/** La zona central: una cuadrícula que se desplaza, con su barra. Lo que no sea una tarjeta ocupa todo el ancho ([ancho]). */
@Composable
fun Cuadricula(modifier: Modifier = Modifier, minimo: Dp = ANCHO_TARJETA, contenido: LazyGridScope.() -> Unit) {
    val estado = rememberLazyGridState()
    Box(modifier.fillMaxSize()) {
        LazyVerticalGrid(GridCells.Adaptive(minimo), Modifier.fillMaxSize(), estado, contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 32.dp), content = contenido)
        Barra(Modifier.align(Alignment.CenterEnd)) { VerticalScrollbar(rememberScrollbarAdapter(estado), Modifier.fillMaxHeight(), style = LocalScrollbarStyle.current) }
    }
}
fun LazyGridScope.ancho(clave: Any? = null, contenido: @Composable () -> Unit) = item(clave, { GridItemSpan(maxLineSpan) }) { contenido() }

@Composable
fun Barra(modifier: Modifier = Modifier, barra: @Composable () -> Unit) {
    val estilo = ScrollbarStyle(48.dp, 8.dp, RoundedCornerShape(4.dp), 200, Paleta.Texto.copy(alpha = 0.16f), Paleta.Texto.copy(alpha = 0.42f))
    androidx.compose.runtime.CompositionLocalProvider(LocalScrollbarStyle provides estilo) { Box(modifier.fillMaxHeight().padding(2.dp)) { barra() } }
}

// ---------- Cargas ----------

sealed interface Carga<out T> {
    data object EnCurso : Carga<Nothing>
    data object Fallo : Carga<Nothing>
    data class Listo<T>(val valor: T) : Carga<T>
}

/** Pide algo de la red al entrar (y al reintentar). */
@Composable
fun <T> cargar(clave: Any?, pedir: suspend () -> T): Pair<Carga<T>, () -> Unit> {
    var intento by remember(clave) { mutableStateOf(0) }
    var r by remember(clave) { mutableStateOf<Carga<T>>(Carga.EnCurso) }
    LaunchedEffect(clave, intento) {
        if (r is Carga.Listo) return@LaunchedEffect
        r = Carga.EnCurso
        r = try { Carga.Listo(pedir()) } catch (e: CancellationException) { throw e } catch (_: Exception) { Carga.Fallo }
    }
    return r to { intento++ }
}

@Composable
fun Cargando(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(32.dp), color = Paleta.Primario, strokeWidth = 3.dp) }

@Composable
fun Mensaje(titulo: String, detalle: String, icono: ImageVector = Iconos.Info, accion: Pair<String, () -> Unit>? = null) {
    Column(Modifier.fillMaxWidth().padding(vertical = 56.dp, horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icono, null, Modifier.size(36.dp), tint = Paleta.TextoSec)
        Spacer(Modifier.height(12.dp))
        Text(titulo, fontFamily = Formas.titulo, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(detalle, color = Paleta.TextoSec, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        accion?.let { (t, f) -> Spacer(Modifier.height(16.dp)); Boton(t, principal = true, alPulsar = f) }
    }
}
@Composable
fun FalloRed(reintentar: () -> Unit) = Mensaje("No se pudo cargar de YouTube Music", "Comprueba la conexión y vuelve a intentarlo", Iconos.Aviso, "Reintentar" to reintentar)

/** El fondo de los paneles: gris liso, o vidrio con su filo en Cristal. */
@Composable
fun Lamina(modifier: Modifier = Modifier, forma: Shape = RoundedCornerShape(Formas.panel), contenido: @Composable BoxScope.() -> Unit) =
    Box(modifier.clip(forma).background(if (esMaterial) Paleta.Lienzo else Paleta.Superficie).then(if (esCristal) Modifier.border(1.dp, Paleta.Borde, forma) else Modifier), content = contenido)

/** Avisa cuando el ratón se mueve por encima (o se pulsa). */
@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.alMover(f: () -> Unit) = onPointerEvent(PointerEventType.Move) { f() }.onPointerEvent(PointerEventType.Press) { f() }

/** Arrastre en vertical, de 0 (arriba) a 1 (abajo); el doble clic avisa aparte. */
fun Modifier.arrastrarVertical(alDoble: () -> Unit, alMover: (Float) -> Unit) = pointerInput(Unit) {
    var ultima = 0L
    awaitPointerEventScope {
        while (true) {
            val baja = awaitPointerEvent().changes.first()
            if (!baja.pressed || baja.previousPressed) continue
            val ahora = System.currentTimeMillis()
            if (ahora - ultima < 300) { alDoble(); ultima = 0; continue }
            ultima = ahora
            var movido = false
            while (true) {
                val c = awaitPointerEvent().changes.first()
                if (!c.pressed) break
                if (movido || kotlin.math.abs(c.position.y - baja.position.y) > 3) { movido = true; alMover((c.position.y / size.height).coerceIn(0f, 1f)); c.consume() }
            }
            if (!movido) alMover((baja.position.y / size.height).coerceIn(0f, 1f))
        }
    }
}
