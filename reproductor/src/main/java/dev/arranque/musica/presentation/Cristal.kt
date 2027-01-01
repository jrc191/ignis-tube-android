package dev.arranque.musica.presentation

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import dev.arranque.musica.presentation.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

/**
 * Piezas del estilo Cristal (Ajustes → Apariencia → Estilo de la aplicación): vidrio desenfocado, barra de pestañas
 * flotante, control segmentado e interruptores verdes. En Material no se usan, o se dibujan como superficies normales.
 */

/** Contenido que se ve borroso detrás del vidrio. Lo da la pantalla principal; `null` donde no hay nada que difuminar. */
val LocalVidrio = staticCompositionLocalOf<HazeState?> { null }

/** Verde de los interruptores encendidos, como en iOS. */
private val VerdeInterruptor = Color(0xFF34C759)

/** Color del filo del vidrio y de las separaciones finas: blanco tenue en oscuro, negro tenue en claro. */
private val Filo: Color get() = if (Paleta.datos.oscuro) Color.White else Color.Black

/**
 * Vidrio: desenfoca lo que pasa por detrás y lo tiñe con la superficie del tema. Cuanto más alta la «Transparencia del
 * vidrio», menos tinte y más se ve el fondo. Sin fuente de desenfoque (o antes de Android 12) queda un tinte casi opaco.
 */
@Composable
fun Modifier.vidrio(forma: Shape): Modifier {
    if (esPrisma) return vidrioLiquido(forma as? RoundedCornerShape ?: Curvas.flotante)
    val estado = LocalVidrio.current
    // El bloque lee estado de Compose: Haze lo vuelve a resolver solo cuando cambian el ajuste o el tema.
    val estilo = remember {
        HazeBlurStyle {
            val t = Ajustes.transparenciaVidrio
            blurRadius(28.dp)
            noiseFactor(0.03f)
            colorEffects(listOf(HazeColorEffect.tint(Paleta.Superficie.copy(alpha = (0.9f - 0.65f * t).coerceIn(0.2f, 0.95f)))))
            fallbackColorEffect(HazeColorEffect.tint(Paleta.Superficie.copy(alpha = 0.96f)))
        }
    }
    val base = clip(forma)
    val conFondo = if (estado != null) base.hazeBlur(HazeInput.Sources(estado), estilo) else base.background(Paleta.Superficie.copy(alpha = 0.96f))
    return conFondo.border(0.5.dp, Filo.copy(alpha = 0.12f), forma)
}

/**
 * Desenfoque progresivo de los bordes (Cristal): una franja que difumina lo que pasa por detrás, nada en el lado que da
 * al contenido y del todo en el que da al borde de la pantalla. Solo con Android 12+ (antes Haze pintaría una franja
 * opaca) y con el borde activado en Apariencia → Vidrio (arriba y abajo van por separado); si no, no dibuja nada.
 */
@Composable
fun Modifier.bordeDesenfocado(haciaArriba: Boolean): Modifier {
    val estado = LocalVidrio.current
    val activo = if (haciaArriba) Ajustes.desenfoqueArriba else Ajustes.desenfoqueAbajo
    if (estado == null || !esCristal || esPrisma || !activo || android.os.Build.VERSION.SDK_INT < 31) return this
    val estilo = remember(haciaArriba) {
        HazeBlurStyle {
            blurRadius(22.dp)
            noiseFactor(0f)
            colorEffects(listOf(HazeColorEffect.tint(Paleta.Lienzo.copy(alpha = 0.25f))))
            progressive(
                if (haciaArriba) HazeProgressive.verticalGradient(startIntensity = 1f, endIntensity = 0f)
                else HazeProgressive.verticalGradient(startIntensity = 0f, endIntensity = 1f),
            )
        }
    }
    return hazeBlur(HazeInput.Sources(estado), estilo)
}

/** Cuánto se ha bajado por la lista de cada pantalla, para saber si hay algo pasando bajo la barra de arriba. */
internal class BajadaLista : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
    private val porVista = androidx.compose.runtime.mutableStateMapOf<String, Float>()
    private var vista by mutableStateOf("")
    val hay: Boolean get() = (porVista[vista] ?: 0f) > 1f

    fun fijarVista(pestana: Int, destino: Any?, buscar: Boolean) {
        val nueva = "$pestana|$destino|$buscar"
        if (nueva == vista) return
        // De vuelta en la pestaña, los discos y listas que se abrieron empezarán otra vez por arriba.
        if (destino == null) porVista.keys.filter { "|null|" !in it }.forEach { porVista.remove(it) }
        vista = nueva
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
        // Si sobra hacia abajo, se ha llegado al principio.
        porVista[vista] = if (available.y > 0.5f) 0f else ((porVista[vista] ?: 0f) - consumed.y).coerceAtLeast(0f)
        return Offset.Zero
    }
}

/** La franja difuminada (o desvanecida) bajo la barra superior; solo cuando hay algo pasando por debajo. */
@Composable
internal fun FranjaArriba(bajada: BajadaLista, modifier: Modifier) {
    // Los demás: se desvanece, sin emborronarse. En un disco o una lista de Escena no: ahí la barra lleva el color de la portada.
    if (bajada.hay && (!esCristal || esPrisma)) {
        if (esEscena && dev.arranque.musica.escena.CabeceraEscena.activa) return
        Box(modifier.fillMaxWidth().height(Rejilla.s).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Paleta.Lienzo, Paleta.Lienzo.copy(alpha = 0f))))); return }
    if (bajada.hay) Box(modifier.fillMaxWidth().height(26.dp).bordeDesenfocado(haciaArriba = true))
}

/**
 * Barra de pestañas de Cristal: una píldora de vidrio que flota sobre el contenido. La pestaña activa va dentro de una
 * píldora más oscura que se desliza de una a otra, con el icono y el texto en el color de acento.
 *
 * Plegada (al bajar por una lista) la píldora se encoge hasta un círculo con el icono de la pestaña actual, a la
 * izquierda, y a la derecha aparece otro con la lupa. Tocar el círculo la vuelve a abrir.
 */
@Composable
fun BarraPestanasCristal(
    iconos: List<ImageVector>, titulos: List<String>, seleccionada: Int?, actual: Int, plegada: Boolean,
    alDesplegar: () -> Unit, alBuscar: (() -> Unit)?, alElegir: (Int) -> Unit,
) {
    val p by androidx.compose.animation.core.animateFloatAsState(
        if (plegada) 1f else 0f,
        Animacion.MARCA_PESTANAS.spec(androidx.compose.animation.core.spring(dampingRatio = 0.82f, stiffness = 420f)),
        label = "barra-plegada",
    )
    val circulo = 62.dp
    BoxWithConstraints(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 8.dp).height(circulo)) {
        val completo = maxWidth
        // La píldora se encoge hacia la izquierda; su contenido sigue midiendo lo de siempre y el vidrio lo recorta.
        Box(Modifier.width(androidx.compose.ui.unit.lerp(completo, circulo, p.coerceIn(0f, 1f))).fillMaxHeight().vidrio(CircleShape)) {
            if (p < 0.999f) PestanasCompletas(
                iconos, titulos, seleccionada, alElegir,
                Modifier.wrapContentWidth(Alignment.Start, unbounded = true).width(completo).fillMaxHeight()
                    .graphicsLayer { alpha = (1f - p * 1.6f).coerceIn(0f, 1f) },
            )
            if (p > 0.001f) Box(
                Modifier.size(circulo).graphicsLayer { alpha = ((p - 0.35f) / 0.65f).coerceIn(0f, 1f) }
                    .clickable(role = Role.Button, onClickLabel = "Mostrar las pestañas", onClick = alDesplegar),
                contentAlignment = Alignment.Center,
            ) { Icon(iconos[actual.coerceIn(0, iconos.lastIndex)], titulos[actual.coerceIn(0, titulos.lastIndex)], Modifier.size(26.dp), tint = Paleta.Primario) }
        }
        if (alBuscar != null && p > 0.001f) Box(
            Modifier.align(Alignment.CenterEnd).size(circulo)
                .graphicsLayer { alpha = p.coerceIn(0f, 1f); val e = 0.6f + 0.4f * p; scaleX = e; scaleY = e }
                .vidrio(CircleShape).clickable(role = Role.Button, onClickLabel = "Buscar", onClick = alBuscar),
            contentAlignment = Alignment.Center,
        ) { Icon(Iconos.Buscar, "Buscar", Modifier.size(26.dp), tint = Paleta.Primario) }
    }
}

/**
 * El color de una pestaña, entre el del texto y el acento. Se anima cuánto está elegida y no el color: si no, al cambiar de tema se
 * quedaba con el del anterior y las demás pestañas no se veían.
 */
@Composable
internal fun tintePestana(activa: Boolean): Color {
    val fuerza by androidx.compose.animation.core.animateFloatAsState(if (activa) 1f else 0f, label = "tinte-pestana")
    return androidx.compose.ui.graphics.lerp(Paleta.Texto, Paleta.Primario, fuerza)
}

@Composable
private fun PestanasCompletas(iconos: List<ImageVector>, titulos: List<String>, seleccionada: Int?, alElegir: (Int) -> Unit, modifier: Modifier) {
    BoxWithConstraints(modifier.padding(4.dp)) {
        val ancho = maxWidth / iconos.size.coerceAtLeast(1)
        val x by animateDpAsState(ancho * (seleccionada ?: 0), Animacion.MARCA_PESTANAS.spec(androidx.compose.animation.core.tween(ms(260), easing = androidx.compose.animation.core.FastOutSlowInEasing)), label = "pastilla")
        val alfa by androidx.compose.animation.core.animateFloatAsState(if (seleccionada != null) 1f else 0f, label = "pastilla-alfa")
        Box(
            Modifier.offset(x = x).width(ancho).fillMaxHeight().clip(CircleShape)
                .background(Filo.copy(alpha = (if (Paleta.datos.oscuro && !esPrisma) 0.14f else 0.08f) * alfa)),
        )
        Row(Modifier.fillMaxSize().selectableGroup()) {
            iconos.forEachIndexed { i, ic ->
                val activa = i == seleccionada
                val tinte = tintePestana(activa)
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(CircleShape).selectable(activa, role = Role.Tab) { alElegir(i) },
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(ic, null, Modifier.size(24.dp), tint = tinte)
                    Text(titulos[i], fontSize = 10.sp, color = tinte, fontWeight = if (activa) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
                }
            }
        }
    }
}

/**
 * Barra lateral de Cristal (en horizontal): la misma píldora de vidrio que la barra de abajo, pero en vertical y
 * flotando a la izquierda, con la pestaña activa en una píldora más oscura que sube y baja.
 */
@Composable
fun RielCristal(iconos: List<ImageVector>, titulos: List<String>, seleccionada: Int?, alElegir: (Int) -> Unit) {
    val alto = 64.dp
    Box(
        Modifier.fillMaxHeight().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical))
            .padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.width(80.dp).vidrio(RoundedCornerShape(40.dp)).padding(4.dp)) {
            val y by animateDpAsState(alto * (seleccionada ?: 0), Animacion.MARCA_PESTANAS.spec(androidx.compose.animation.core.tween(ms(260), easing = androidx.compose.animation.core.FastOutSlowInEasing)), label = "pastilla-riel")
            val alfa by androidx.compose.animation.core.animateFloatAsState(if (seleccionada != null) 1f else 0f, label = "pastilla-riel-alfa")
            Box(
                Modifier.offset(y = y).fillMaxWidth().height(alto).clip(RoundedCornerShape(36.dp))
                    .background(Filo.copy(alpha = (if (Paleta.datos.oscuro && !esPrisma) 0.14f else 0.08f) * alfa)),
            )
            Column(Modifier.selectableGroup()) {
                iconos.forEachIndexed { i, ic ->
                    val activa = i == seleccionada
                    val tinte = tintePestana(activa)
                    Column(
                        Modifier.fillMaxWidth().height(alto).clip(RoundedCornerShape(36.dp)).selectable(activa, role = Role.Tab) { alElegir(i) },
                        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(ic, null, Modifier.size(24.dp), tint = tinte)
                        Text(titulos[i], fontSize = 10.sp, color = tinte, fontWeight = if (activa) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
                    }
                }
            }
        }
    }
}

/**
 * Pliega la barra de Cristal al bajar por cualquier lista de la pantalla y la despliega al subir. Solo mira el
 * desplazamiento vertical, así que deslizar entre pestañas o por un carrusel no la mueve.
 */
class PlegadoBarra : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
    var plegada by mutableStateOf(false)
    override fun onPreScroll(available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
        if (kotlin.math.abs(available.y) > kotlin.math.abs(available.x)) {
            if (available.y < -6f) plegada = true else if (available.y > 6f) plegada = false
        }
        return Offset.Zero
    }
}

/** Botón redondo de Cristal (atrás, cerrar, acciones de la barra superior). */
@Composable
fun BotonRedondo(icono: ImageVector, descripcion: String, tamano: Dp = 44.dp, alPulsar: () -> Unit) {
    // En Prisma, el icono suelto: es secundario.
    if (esPrisma) { androidx.compose.material3.IconButton(alPulsar) { Icon(icono, descripcion, tint = Paleta.Texto) }; return }
    Box(
        Modifier.size(tamano).clip(CircleShape).background(Paleta.Superficie)
            .clickable(role = Role.Button, onClickLabel = descripcion, onClick = alPulsar),
        contentAlignment = Alignment.Center,
    ) { Icon(icono, descripcion, Modifier.size(22.dp), tint = Paleta.Texto) }
}

/** Control segmentado (Sistema / Claro / Oscuro…): la opción elegida va en una píldora clara que se desliza. */
@Composable
fun <T> SelectorSegmentado(opciones: List<Pair<T, String>>, elegida: T, modifier: Modifier = Modifier, alElegir: (T) -> Unit) {
    val flota = LocalFiltrosDeCristal.current
    BoxWithConstraints(modifier.fillMaxWidth().height(if (esPrisma) Rejilla.toque else 36.dp).then(if (flota) Modifier.vidrio(CircleShape) else Modifier.clip(CircleShape).background(if (esPrisma) Paleta.Superficie else Paleta.Elevada)).padding(if (esPrisma) 0.dp else 2.dp)) {
        val ancho = maxWidth / opciones.size.coerceAtLeast(1)
        val indice = opciones.indexOfFirst { it.first == elegida }.coerceAtLeast(0)
        val x by animateDpAsState(ancho * indice, Animacion.AJUSTES_TEMA.spec(androidx.compose.animation.core.tween(ms(220), easing = androidx.compose.animation.core.FastOutSlowInEasing)), label = "segmento")
        Box(
            Modifier.offset(x = x).width(ancho).fillMaxHeight().clip(CircleShape)
                .background(if (flota) Paleta.Texto.copy(alpha = 0.12f) else if (esEscena) Color.White else if (!esCristal || esPrisma) Paleta.ContenedorPrimario else if (Paleta.datos.oscuro) Color(0xFF636366) else Color.White),
        )
        Row(Modifier.fillMaxSize().selectableGroup()) {
            opciones.forEach { (valor, texto) ->
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(CircleShape).selectable(valor == elegida, role = Role.RadioButton) { alElegir(valor) },
                    contentAlignment = Alignment.Center,
                ) { Text(texto, fontSize = 13.sp, fontWeight = if (valor == elegida) FontWeight.SemiBold else FontWeight.Normal, color = if (esEscena && valor == elegida) Color.Black else Paleta.Texto) }
            }
        }
    }
}

/** Colores de los interruptores de toda la app: verdes y sin borde en Cristal, con el acento en Material y Prisma y con el acento y el punto blanco en Escena. */
@Composable
fun coloresInterruptor(): SwitchColors =
    if (esPrisma) SwitchDefaults.colors(
        checkedTrackColor = Paleta.Primario, checkedThumbColor = Paleta.SobrePrimario, checkedBorderColor = Color.Transparent,
        uncheckedTrackColor = Paleta.Elevada, uncheckedThumbColor = Paleta.TextoSec, uncheckedBorderColor = Paleta.TextoSec,
    ) else if (esCristal) SwitchDefaults.colors(
        checkedTrackColor = VerdeInterruptor, checkedThumbColor = Color.White, checkedBorderColor = Color.Transparent,
        uncheckedTrackColor = Paleta.Elevada, uncheckedThumbColor = Color.White, uncheckedBorderColor = Color.Transparent,
    ) else if (esEscena) SwitchDefaults.colors(
        checkedTrackColor = Paleta.Primario, checkedThumbColor = Color.White, checkedBorderColor = Color.Transparent,
        uncheckedTrackColor = Color(0xFF535353), uncheckedThumbColor = Color.White, uncheckedBorderColor = Color.Transparent,
    ) else SwitchDefaults.colors(checkedTrackColor = Paleta.Primario, checkedThumbColor = Paleta.SobrePrimario)

/** Separación fina bajo una fila de una tarjeta de Cristal, que empieza donde empieza el texto (no bajo el icono). */
fun Modifier.separacionCristal(desde: Dp): Modifier = drawBehind {
    val y = size.height - 0.5.dp.toPx()
    drawLine(Filo.copy(alpha = 0.16f), Offset(desde.toPx(), y), Offset(size.width, y), 0.5.dp.toPx())
}
