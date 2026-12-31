package dev.arranque.musica.presentation

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.OpticalSizeValue
import dev.chrisbanes.haze.glass.hazeGlass
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/*
 * Estilo Prisma (Ajustes → Apariencia → Estilo de la aplicación): lo importante es la música y lo demás se aparta.
 *
 * - Color: neutros y un solo acento, que va en la acción principal, en lo que está activo y en el avance de la canción.
 * - Cristal líquido solo en lo que flota (pestañas, mini reproductor, controles, hojas y menús); lo de debajo es liso.
 * - Espacios de la rejilla de 8 ([Rejilla]), cuatro estilos de texto con dos pesos ([EstiloTexto]) e iconos de línea
 *   ([IconosPrisma]). Sin sombras ni degradados.
 *
 * Es de la familia de Cristal ([esCristal]): comparte su disposición donde aquí no se dice otra cosa.
 */

/** Los espacios de Prisma. Pegado dentro de un grupo, holgado entre grupos. */
internal object Rejilla {
    val xs = 8.dp
    val s = 16.dp
    val m = 24.dp
    val l = 32.dp
    val xl = 48.dp
    /** El margen de todas las pantallas. */
    val margen = s
    /** Lo que se toca, como poco. */
    val toque = 48.dp
}

// ---------- Color ----------

/** Neutros sin tinte; el acento es la brasa del logo. Los contrastes de texto pasan de 4,5:1 también sobre `elevada`. */
internal val paletaPrismaOscura = DatosPaleta(
    true, lienzo = Color(0xFF101113), superficie = Color(0xFF191B1E), elevada = Color(0xFF24272B), borde = Color(0xFF363A40),
    primario = Color(0xFFFF976C), secundario = Color(0xFFF4F5F6), sobrePrimario = Color(0xFF1A0F0A),
    texto = Color(0xFFF4F5F6), textoSec = Color(0xFFB4B9C0), error = Color(0xFFFFA39B), errorFondo = Color(0xFF2B1B1B), errorFuerte = Color(0xFF8C2F2A),
    contenedorPrimario = Color(0xFF2E3237), tonal = Color(0xFF24272B), activo = Color(0xFF2E3237), neutro = Color(0xFF24272B),
)
internal val paletaPrismaClara = DatosPaleta(
    false, lienzo = Color(0xFFF4F5F6), superficie = Color(0xFFFFFFFF), elevada = Color(0xFFE8EAED), borde = Color(0xFFCBD0D6),
    primario = Color(0xFFA33A0C), secundario = Color(0xFF14161A), sobrePrimario = Color(0xFFFFFFFF),
    texto = Color(0xFF14161A), textoSec = Color(0xFF4A5059), error = Color(0xFFA62B22), errorFondo = Color(0xFFFBEAE8), errorFuerte = Color(0xFFE9A8A2),
    contenedorPrimario = Color(0xFFDDE0E5), tonal = Color(0xFFE8EAED), activo = Color(0xFFDDE0E5), neutro = Color(0xFFE8EAED),
)

/** Con otro acento (el elegido en Apariencia) solo cambia el acento, ajustado hasta que se lea sobre las superficies. */
internal fun prismaConAcento(b: DatosPaleta, acento: Color): DatosPaleta {
    var c = acento
    repeat(20) {
        if (contraste(c, b.elevada) >= 4.5f) return@repeat
        c = lerp(c, if (b.oscuro) Color.White else Color.Black, 0.08f)
    }
    val tinta = if (contraste(Color.White, c) >= 4.5f) Color.White else Color(0xFF101113)
    return DatosPaleta(
        b.oscuro, b.lienzo, b.superficie, b.elevada, b.borde, c, b.secundario, tinta, b.texto, b.textoSec, b.error, b.errorFondo, b.errorFuerte,
        b.contenedorPrimario, b.tonal, b.activo, b.neutro,
    )
}

/** Contraste entre dos colores opacos, como lo mide WCAG. */
internal fun contraste(a: Color, b: Color): Float {
    val x = a.luminance(); val y = b.luminance()
    return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
}

// ---------- Texto ----------

/** Los cuatro estilos de texto de Prisma. */
internal enum class EstiloTexto(val tamano: TextUnit, val linea: TextUnit) {
    TITULO(32.sp, 40.sp), TITULAR(22.sp, 28.sp), CUERPO(16.sp, 24.sp), PIE(13.sp, 18.sp);

    companion object {
        /** El que le toca a un texto escrito con otro tamaño para los demás estilos. */
        fun de(tamano: TextUnit): EstiloTexto = when {
            !tamano.isSp -> CUERPO
            tamano.value <= 14f -> PIE
            tamano.value < 19f -> CUERPO
            tamano.value < 27f -> TITULAR
            else -> TITULO
        }

        /** Dos pesos: normal y seminegrita. */
        fun peso(p: FontWeight?): FontWeight = if (p != null && p.weight >= 600) FontWeight.SemiBold else FontWeight.Normal
    }
}

/** La escala de Material llevada a los cuatro estilos, para lo que toma su texto del tema (botones, diálogos, campos…). */
internal fun tipografiaPrisma(familia: FontFamily): Typography {
    fun t(e: EstiloTexto, fuerte: Boolean = false) =
        TextStyle(fontFamily = familia, fontSize = e.tamano, lineHeight = e.linea, letterSpacing = 0.sp, fontWeight = if (fuerte) FontWeight.SemiBold else FontWeight.Normal)
    val titulo = t(EstiloTexto.TITULO, true); val titular = t(EstiloTexto.TITULAR, true)
    val fuerte = t(EstiloTexto.CUERPO, true); val cuerpo = t(EstiloTexto.CUERPO); val pie = t(EstiloTexto.PIE)
    return Typography(
        displayLarge = titulo, displayMedium = titulo, displaySmall = titulo, headlineLarge = titulo, headlineMedium = titulo, headlineSmall = titular,
        titleLarge = titular, titleMedium = fuerte, titleSmall = pie.copy(fontWeight = FontWeight.SemiBold), bodyLarge = cuerpo, bodyMedium = cuerpo, bodySmall = pie,
        labelLarge = fuerte, labelMedium = pie, labelSmall = pie,
    )
}

// ---------- Cristal líquido ----------

/**
 * Cristal líquido: desenfoca poco lo de detrás, lo dobla en los bordes y le pone un filo de luz. El tinte es lo que mantiene el
 * texto legible sobre cualquier portada: por muy arriba que se ponga la «Transparencia del vidrio», no baja de donde se pierde.
 * Sin nada que ver detrás, o en un Android sin sombreadores, queda una superficie casi opaca.
 */
@Composable
internal fun Modifier.vidrioLiquido(forma: RoundedCornerShape): Modifier {
    val estado = LocalVidrio.current ?: return clip(forma).background(Paleta.Superficie.copy(alpha = 0.96f)).border(1.dp, Paleta.Borde, forma)
    // El bloque lee estado de Compose: se vuelve a resolver solo cuando cambian el ajuste o el tema.
    val estilo = remember(forma) {
        GlassStyle.regular.then {
            val oscuro = Paleta.datos.oscuro
            val t = Ajustes.transparenciaVidrio
            shape(forma)
            optics { copy(blurRadius = OpticalSizeValue.Fixed(10.dp)) }
            chromaMultiplier(1.1f)
            contrast(if (oscuro) -0.31f else 0f)
            whitePoint(if (oscuro) -0.23f else 0.4f)
            specularIntensity(if (oscuro) 0.5f else 0.4f)
            rimHighlight(if (oscuro) 0.4f else 0.8f, 1.dp, 0.4f)
            edgeShadow(Color.Transparent)
            edgeOutline(Color.Black.copy(alpha = if (oscuro) 0.4f else 0.12f), 0.5.dp)
            // Donde detrás no hay nada pintado, el fondo de la app: sin él, el cristal quedaba transparente y no tapaba.
            backgroundColor(Paleta.Lienzo)
            tint(Paleta.Superficie.copy(alpha = 0.9f - 0.06f * t))
            fallbackColor(Paleta.Superficie.copy(alpha = 0.96f))
        }
    }
    return hazeGlass(HazeInput.Sources(estado), estilo).clip(forma)
}

/** true donde los filtros flotan sobre el contenido: los [ChipFiltro] y el [SelectorSegmentado] van entonces de cristal. */
internal val LocalFiltrosDeCristal = compositionLocalOf { false }

/**
 * Filtros (o un buscador) de cristal que flotan sobre su contenido: las listas empiezan debajo, pasan por detrás al bajar y se
 * desvanecen poco a poco hasta el título, sin un corte. Las listas tienen que usar [conInferior], que les deja el sitio de arriba.
 */
@Composable
internal fun BajoFiltros(filtros: @Composable () -> Unit, contenido: @Composable () -> Unit) {
    val fuente = rememberHazeState()
    val densidad = LocalDensity.current
    var alto by remember { mutableStateOf(Rejilla.toque + Rejilla.s) }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalRellenoSuperior provides alto) {
            Box(Modifier.fillMaxSize().hazeSource(fuente).fundirBordes(alto, 0.dp)) { contenido() }
        }
        CompositionLocalProvider(LocalVidrio provides fuente, LocalFiltrosDeCristal provides true) {
            Box(Modifier.fillMaxWidth().onSizeChanged { alto = with(densidad) { it.height.toDp() } }.padding(vertical = Rejilla.xs)) { filtros() }
        }
    }
}

/** Las esquinas de lo que flota y, dentro, las que quedan concéntricas al restarle el margen. */
internal object Curvas {
    val flotante = RoundedCornerShape(32.dp)
    /** A 8 dp del borde de [flotante]. */
    val dentro = RoundedCornerShape(24.dp)
    val tarjeta = RoundedCornerShape(24.dp)
    val pieza = RoundedCornerShape(16.dp)
}

// ---------- Navegación ----------

/** true dentro del [MuellePrisma]: el mini reproductor va en el cristal del muelle y no lleva el suyo. */
internal val LocalEnMuelle = staticCompositionLocalOf { false }

/** El muelle de abajo: lo que suena y las pestañas, en una sola pieza de cristal que flota sobre el contenido. */
@Composable
internal fun MuellePrisma(contenido: @Composable ColumnScope.() -> Unit) = CompositionLocalProvider(LocalEnMuelle provides true) {
    Column(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Rejilla.margen).padding(top = Rejilla.xs, bottom = Rejilla.xs).vidrioLiquido(Curvas.flotante),
        content = contenido,
    )
}

/** Las pestañas del muelle: la elegida, en el acento y sobre una pastilla que se desliza de una a otra. */
@Composable
internal fun PestanasPrisma(iconos: List<ImageVector>, titulos: List<String>, seleccionada: Int?, alElegir: (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(64.dp).padding(Rejilla.xs)) {
        val ancho = maxWidth / iconos.size.coerceAtLeast(1)
        val x by animateDpAsState(ancho * (seleccionada ?: 0), Animacion.MARCA_PESTANAS.spec(tween(ms(260), easing = FastOutSlowInEasing)), label = "pastilla-prisma")
        val alfa by animateFloatAsState(if (seleccionada != null) 1f else 0f, label = "pastilla-prisma-alfa")
        Box(Modifier.offset(x = x).width(ancho).fillMaxHeight().graphicsLayer { alpha = alfa }.clip(Curvas.dentro).background(Paleta.Texto.copy(alpha = 0.08f)))
        Row(Modifier.fillMaxSize().selectableGroup()) {
            iconos.forEachIndexed { i, ic ->
                val activa = i == seleccionada
                val tinte = tintePestana(activa)
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(Curvas.dentro).selectable(activa, role = Role.Tab) { alElegir(i) },
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(ic, null, Modifier.size(24.dp), tint = tinte)
                    Text(titulos[i], fontSize = 13.sp, color = tinte, fontWeight = if (activa) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                }
            }
        }
    }
}

/**
 * Barra superior de Prisma. En las pestañas, el título de la pantalla. En las de detalle, atrás a la izquierda y el nombre centrado,
 * que en un disco o una lista solo sale al bajar: arriba ya está, en grande.
 */
@Composable
internal fun BarraSuperiorPrisma(titulo: String, alAtras: (() -> Unit)?, acciones: @Composable RowScope.() -> Unit) {
    // El dibujo de los botones queda en el margen de la pantalla; lo que sobresale es la zona que se toca.
    val borde = Rejilla.margen - 12.dp
    if (alAtras == null) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().height(64.dp).padding(start = Rejilla.margen, end = borde), verticalAlignment = Alignment.CenterVertically) {
            Text(titulo, Modifier.weight(1f).semantics { heading() }, fontSize = 32.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            acciones()
        }
        return
    }
    val cabecera = dev.arranque.musica.escena.CabeceraEscena
    Box(Modifier.fillMaxWidth().statusBarsPadding().height(64.dp).padding(horizontal = borde)) {
        IconButton(alAtras, Modifier.align(Alignment.CenterStart)) { Icon(Iconos.Atras, "Atrás") }
        Text(
            titulo, Modifier.align(Alignment.Center).padding(horizontal = 64.dp).graphicsLayer { alpha = if (cabecera.activa) ((cabecera.progreso - 0.55f) / 0.45f).coerceIn(0f, 1f) else 1f },
            fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
        Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically, content = acciones)
    }
}

/** El botón de la acción principal: el único relleno con el acento. */
@Composable
internal fun BotonPrincipalPrisma(icono: ImageVector, texto: String, modifier: Modifier = Modifier, alPulsar: () -> Unit) = Row(
    modifier.height(Rejilla.toque).clip(CircleShape).background(Paleta.Primario).clickable(role = Role.Button, onClick = alPulsar).padding(start = Rejilla.s, end = Rejilla.m),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Rejilla.xs, Alignment.CenterHorizontally),
) {
    Icon(icono, null, Modifier.size(24.dp), tint = Paleta.SobrePrimario)
    Text(texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Paleta.SobrePrimario, maxLines = 1)
}
