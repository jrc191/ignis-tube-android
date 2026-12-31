package dev.arranque.musica.presentation

import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import dev.arranque.musica.presentation.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import dev.arranque.musica.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.data.EtiquetasAudio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Duración de animación ajustada a la velocidad elegida en Ajustes; con las animaciones apagadas, instantánea. */
fun ms(base: Int): Int = if (!Ajustes.animaciones) 1 else (base / Ajustes.velocidadAnim).toInt().coerceAtLeast(1)

/** Juego completo de colores de un tema. */
class DatosPaleta(
    val oscuro: Boolean,
    val lienzo: Color, val superficie: Color, val elevada: Color, val borde: Color,
    val primario: Color, val secundario: Color, val sobrePrimario: Color,
    val texto: Color, val textoSec: Color, val error: Color, val errorFondo: Color, val errorFuerte: Color,
    val contenedorPrimario: Color, val tonal: Color, val activo: Color, val neutro: Color,
)

private val paletaOscura = DatosPaleta(
    true, Color(0xFF0E1116), Color(0xFF151A22), Color(0xFF1D2430), Color(0xFF3A4252),
    Color(0xFF76F265), Color(0xFF97FF8A), Color(0xFF0E1116),
    Color(0xFFEEF1F6), Color(0xFFA9B2C1), Color(0xFFFFB4AB), Color(0xFF2A1416), Color(0xFF93000A),
    Color(0xFF123A12), Color(0xFF2A3D27), Color(0xFF2F4A1F), Color(0xFF22262B),
)
private val paletaAmoled = DatosPaleta(
    true, Color(0xFF000000), Color(0xFF0B0E13), Color(0xFF151A21), Color(0xFF2B323E),
    Color(0xFF76F265), Color(0xFF97FF8A), Color(0xFF000000),
    Color(0xFFEEF1F6), Color(0xFFA9B2C1), Color(0xFFFFB4AB), Color(0xFF220F11), Color(0xFF93000A),
    Color(0xFF0F2F0F), Color(0xFF1F3020), Color(0xFF26401A), Color(0xFF181B20),
)
private val paletaClara = DatosPaleta(
    false, Color(0xFFF6F8FB), Color(0xFFFFFFFF), Color(0xFFE8EDF4), Color(0xFFC3CCD8),
    Color(0xFF1C7A12), Color(0xFF2E7D32), Color(0xFFFFFFFF),
    Color(0xFF10151C), Color(0xFF4A5565), Color(0xFFB3261E), Color(0xFFFDECEA), Color(0xFFD93025),
    Color(0xFFDDF5D8), Color(0xFFD3E8CE), Color(0xFFC4E6BC), Color(0xFFE1E6EE),
)

/** Estilo Cristal: negro puro y grises de iOS en oscuro; gris claro y blanco en claro. Acento azul por defecto. */
private val paletaCristalOscura = DatosPaleta(
    true, Color(0xFF000000), Color(0xFF1C1C1E), Color(0xFF2C2C2E), Color(0xFF38383A),
    Color(0xFF0A84FF), Color(0xFF409CFF), Color(0xFFFFFFFF),
    Color(0xFFFFFFFF), Color(0xFF98989F), Color(0xFFFF453A), Color(0xFF2A1416), Color(0xFFD70015),
    Color(0xFF0A2A4D), Color(0xFF1C2A3A), Color(0xFF103A66), Color(0xFF3A3A3C),
)
private val paletaCristalClara = DatosPaleta(
    false, Color(0xFFF2F2F7), Color(0xFFFFFFFF), Color(0xFFE5E5EA), Color(0xFFC6C6C8),
    Color(0xFF007AFF), Color(0xFF0062CC), Color(0xFFFFFFFF),
    Color(0xFF000000), Color(0xFF6C6C70), Color(0xFFFF3B30), Color(0xFFFDECEA), Color(0xFFD70015),
    Color(0xFFD6E8FF), Color(0xFFE1ECFA), Color(0xFFCFE2FF), Color(0xFFE5E5EA),
)

/**
 * Estilo Escena: el de las apps de música de la tele. Siempre oscuro (casi negro, superficies grises sin tinte), verde
 * intenso de acento con el texto negro encima y gris neutro para lo secundario.
 */
private val paletaEscena = DatosPaleta(
    true, Color(0xFF121212), Color(0xFF181818), Color(0xFF282828), Color(0xFF3E3E3E),
    Color(0xFF1ED760), Color(0xFF3BE477), Color(0xFF000000),
    Color(0xFFFFFFFF), Color(0xFFB3B3B3), Color(0xFFF15E6C), Color(0xFF2A1416), Color(0xFFE91429),
    Color(0xFF0F3D21), Color(0xFF2A2A2A), Color(0xFF1A4D2E), Color(0xFF242424),
)
/** En la tele, el lienzo es negro puro: así la imagen de lo enfocado se funde sin borde con el fondo. */
private val paletaEscenaTele = DatosPaleta(
    true, Color(0xFF000000), Color(0xFF121212), Color(0xFF242424), Color(0xFF3E3E3E),
    Color(0xFF1ED760), Color(0xFF3BE477), Color(0xFF000000),
    Color(0xFFFFFFFF), Color(0xFFB3B3B3), Color(0xFFF15E6C), Color(0xFF2A1416), Color(0xFFE91429),
    Color(0xFF0F3D21), Color(0xFF2A2A2A), Color(0xFF1A4D2E), Color(0xFF1F1F1F),
)

/**
 * El estilo Cristal está activo (Ajustes → Apariencia), o Prisma, que es de su familia: donde Prisma no tiene nada suyo, se
 * dispone como Cristal. Lo que solo es de Prisma se mira antes, con [esPrisma].
 */
val esCristal: Boolean get() = Ajustes.estilo == EstiloApp.CRISTAL || esPrisma

/** El estilo Prisma está activo (Ajustes → Apariencia): neutros, un acento y cristal líquido en lo que flota. */
val esPrisma: Boolean get() = Ajustes.estilo == EstiloApp.PRISMA

/** El estilo Escena está activo (Ajustes → Apariencia): negro, verde y portadas grandes. */
val esEscena: Boolean get() = Ajustes.estilo == EstiloApp.ESCENA

/** Colores de acento que se pueden elegir en Ajustes → Apariencia (además del propio de cada estilo). */
object Acentos {
    val lista: List<Pair<String, Color>> = listOf(
        "Rojo" to Color(0xFFFF453A), "Naranja" to Color(0xFFFF9F0A), "Verde" to Color(0xFF30D158), "Cian" to Color(0xFF64D2FF),
        "Azul" to Color(0xFF0A84FF), "Morado" to Color(0xFFBF5AF2), "Rosa" to Color(0xFFFF375F),
    )
    /** El acento propio del estilo, para pintar la opción «Predeterminado». */
    val delEstilo: Color get() = if (esPrisma) (if (Paleta.datos.oscuro) paletaPrismaOscura else paletaPrismaClara).primario else if (esCristal) Color(0xFF0A84FF) else if (esEscena) Color(0xFF1ED760) else Color(0xFF76F265)
    val elegido: Color? get() = lista.getOrNull(Ajustes.acento)?.second
}

/**
 * Colores activos. Cada propiedad lee el tema actual (estado de Compose), así que cambiar de tema
 * redibuja toda la interfaz sin tocar el resto del código.
 */
object Paleta {
    var datos by mutableStateOf(paletaOscura)
    val Lienzo: Color get() = datos.lienzo
    val Superficie: Color get() = datos.superficie
    val Elevada: Color get() = datos.elevada
    val Borde: Color get() = datos.borde
    val Primario: Color get() = datos.primario
    val Secundario: Color get() = datos.secundario
    val SobrePrimario: Color get() = datos.sobrePrimario
    val Texto: Color get() = datos.texto
    val TextoSec: Color get() = datos.textoSec
    val Error: Color get() = datos.error
    val ErrorFondo: Color get() = datos.errorFondo
    val ErrorFuerte: Color get() = datos.errorFuerte
    val ContenedorPrimario: Color get() = datos.contenedorPrimario
    val Tonal: Color get() = datos.tonal
    val Activo: Color get() = datos.activo
    val Neutro: Color get() = datos.neutro
}

private fun paletaDinamica(esquema: androidx.compose.material3.ColorScheme, oscuro: Boolean) = DatosPaleta(
    oscuro, esquema.background, esquema.surfaceContainerLow, esquema.surfaceContainerHigh, esquema.outlineVariant,
    esquema.primary, esquema.tertiary, esquema.onPrimary,
    esquema.onSurface, esquema.onSurfaceVariant, esquema.error, esquema.errorContainer, esquema.error,
    esquema.primaryContainer, esquema.secondaryContainer, esquema.primaryContainer, esquema.surfaceContainerHighest,
)

/**
 * Esquema de Material sacado entero de la paleta. Todos los colores van definidos: los que se dejan sin dar se quedan
 * con los de serie de Material 3 (morados), y los usan componentes como los avisos inferiores, los botones tonales o
 * la parte vacía de las barras de progreso.
 */
private fun esquemaMaterial(d: DatosPaleta) = (if (d.oscuro) darkColorScheme() else lightColorScheme()).copy(
    primary = d.primario, onPrimary = d.sobrePrimario, primaryContainer = d.contenedorPrimario, onPrimaryContainer = d.secundario,
    inversePrimary = d.primario,
    secondary = d.secundario, onSecondary = d.sobrePrimario, secondaryContainer = d.tonal, onSecondaryContainer = d.secundario,
    tertiary = d.secundario, onTertiary = d.sobrePrimario, tertiaryContainer = d.contenedorPrimario, onTertiaryContainer = d.secundario,
    background = d.lienzo, onBackground = d.texto, surface = d.superficie, onSurface = d.texto,
    surfaceVariant = d.elevada, onSurfaceVariant = d.textoSec, surfaceTint = d.primario,
    // Los avisos inferiores (Snackbar) usan los colores «inversos»: aquí, una tarjeta elevada con la acción en el acento.
    inverseSurface = d.elevada, inverseOnSurface = d.texto,
    error = d.error, errorContainer = d.errorFondo, onErrorContainer = d.error,
    outline = d.borde, outlineVariant = d.borde,
    surfaceBright = d.elevada, surfaceDim = d.lienzo,
    surfaceContainerLowest = d.lienzo, surfaceContainerLow = d.superficie, surfaceContainer = d.superficie,
    surfaceContainerHigh = d.elevada, surfaceContainerHighest = d.neutro,
)

/** Fuentes del diseño (Manrope para títulos, Inter para texto), ambas con licencia OFL e incluidas en la app. */
@OptIn(ExperimentalTextApi::class)
private fun familia(recurso: Int) = FontFamily(
    listOf(300, 400, 500, 600, 700, 800).map { peso ->
        Font(recurso, FontWeight(peso), variationSettings = FontVariation.Settings(FontVariation.weight(peso)))
    },
)
private val ManropeReal = familia(R.font.manrope)
private val InterReal = familia(R.font.inter)
// En Cristal los títulos van también en Inter, más cerca de la fuente del sistema de iOS.
val Manrope: FontFamily get() = if (Ajustes.fuenteSistema) FontFamily.Default else if (esCristal) InterReal else ManropeReal
val Inter: FontFamily get() = if (Ajustes.fuenteSistema) FontFamily.Default else InterReal

/**
 * Tipografía de la app. Material trae un espaciado entre letras pensado para Roboto (0,5 sp en el texto normal), que
 * con Inter deja las palabras sueltas y cuesta leer; en Cristal se ajusta como el texto de iOS: algo más apretado.
 */
private fun tipografia(): Typography = if (esPrisma && !dev.arranque.musica.tele.Tele.activa) tipografiaPrisma(Inter) else Typography().let { base ->
    val t = if (!esCristal) base else base.copy(
        titleLarge = base.titleLarge.copy(letterSpacing = (-0.3).sp), titleMedium = base.titleMedium.copy(letterSpacing = (-0.2).sp),
        titleSmall = base.titleSmall.copy(letterSpacing = (-0.1).sp), bodyLarge = base.bodyLarge.copy(letterSpacing = (-0.2).sp),
        bodyMedium = base.bodyMedium.copy(letterSpacing = (-0.1).sp), bodySmall = base.bodySmall.copy(letterSpacing = 0.sp),
        labelLarge = base.labelLarge.copy(letterSpacing = 0.sp), labelMedium = base.labelMedium.copy(letterSpacing = 0.sp),
        labelSmall = base.labelSmall.copy(letterSpacing = 0.sp),
    )
    // Escena: títulos muy gruesos y apretados, como los de las apps de música de la tele.
    if (esEscena) return@let t.copy(
        displayLarge = t.displayLarge.copy(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp),
        displayMedium = t.displayMedium.copy(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.8).sp),
        displaySmall = t.displaySmall.copy(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp),
        headlineLarge = t.headlineLarge.copy(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp),
        headlineMedium = t.headlineMedium.copy(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp),
        headlineSmall = t.headlineSmall.copy(fontFamily = Manrope, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
        titleLarge = t.titleLarge.copy(fontFamily = Manrope, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
        titleMedium = t.titleMedium.copy(fontFamily = Manrope, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
        titleSmall = t.titleSmall.copy(fontFamily = Inter, fontWeight = FontWeight.SemiBold), bodyLarge = t.bodyLarge.copy(fontFamily = Inter, letterSpacing = 0.sp),
        bodyMedium = t.bodyMedium.copy(fontFamily = Inter, letterSpacing = 0.sp), bodySmall = t.bodySmall.copy(fontFamily = Inter, letterSpacing = 0.sp),
        labelLarge = t.labelLarge.copy(fontFamily = Inter, fontWeight = FontWeight.Bold, letterSpacing = 0.sp),
        labelMedium = t.labelMedium.copy(fontFamily = Inter, letterSpacing = 0.sp), labelSmall = t.labelSmall.copy(fontFamily = Inter, letterSpacing = 0.sp),
    )
    t.copy(
        displayLarge = t.displayLarge.copy(fontFamily = Manrope), displayMedium = t.displayMedium.copy(fontFamily = Manrope),
        displaySmall = t.displaySmall.copy(fontFamily = Manrope), headlineLarge = t.headlineLarge.copy(fontFamily = Manrope),
        headlineMedium = t.headlineMedium.copy(fontFamily = Manrope), headlineSmall = t.headlineSmall.copy(fontFamily = Manrope),
        titleLarge = t.titleLarge.copy(fontFamily = Manrope), titleMedium = t.titleMedium.copy(fontFamily = Manrope),
        titleSmall = t.titleSmall.copy(fontFamily = Inter), bodyLarge = t.bodyLarge.copy(fontFamily = Inter),
        bodyMedium = t.bodyMedium.copy(fontFamily = Inter), bodySmall = t.bodySmall.copy(fontFamily = Inter),
        labelLarge = t.labelLarge.copy(fontFamily = Inter), labelMedium = t.labelMedium.copy(fontFamily = Inter),
        labelSmall = t.labelSmall.copy(fontFamily = Inter),
    )
}

/** Saca el «color principal» de una portada: el tono más presente y vivo, no la media (que sale siempre apagada). */
object ColorPortada {
    suspend fun deUri(contexto: android.content.Context, uri: String): Color? {
        val b = CachePortadas.obtener(contexto, uri, 64) ?: return null
        return withContext(Dispatchers.Default) { principal(b) }
    }

    fun principal(origen: Bitmap): Color? {
        val b = Bitmap.createScaledBitmap(origen, 24, 24, true)
        val px = IntArray(24 * 24)
        b.getPixels(px, 0, 24, 0, 0, 24, 24)
        val peso = DoubleArray(12); val r = DoubleArray(12); val g = DoubleArray(12); val bl = DoubleArray(12)
        val hsv = FloatArray(3)
        for (p in px) {
            android.graphics.Color.colorToHSV(p, hsv)
            if (hsv[1] < 0.2f || hsv[2] < 0.15f) continue    // grises y negros no dan color
            val w = (hsv[1] * hsv[2]).toDouble()
            val k = (hsv[0] / 30f).toInt().coerceIn(0, 11)
            peso[k] += w
            r[k] += android.graphics.Color.red(p) * w; g[k] += android.graphics.Color.green(p) * w; bl[k] += android.graphics.Color.blue(p) * w
        }
        val mejor = peso.indices.maxByOrNull { peso[it] } ?: return null
        if (peso[mejor] < 4.0) return null     // portada casi gris: se queda el color de siempre
        return Color((r[mejor] / peso[mejor] / 255).toFloat(), (g[mejor] / peso[mejor] / 255).toFloat(), (bl[mejor] / peso[mejor] / 255).toFloat())
    }
}

private fun hsv(h: Float, s: Float, v: Float) = Color(android.graphics.Color.HSVToColor(floatArrayOf(h, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))))

/**
 * Paleta con otro acento (el de la canción o el elegido): cambia solo los colores de énfasis, el fondo y el texto siguen
 * siendo los del tema. En Cristal el texto sobre el acento va en blanco, como en iOS.
 */
private fun paletaConAcento(b: DatosPaleta, acento: Color, textoBlanco: Boolean = false): DatosPaleta {
    val h = FloatArray(3)
    android.graphics.Color.colorToHSV(android.graphics.Color.argb(255, (acento.red * 255).toInt(), (acento.green * 255).toInt(), (acento.blue * 255).toInt()), h)
    val s = h[1].coerceIn(0.5f, 0.9f)
    return if (b.oscuro) DatosPaleta(
        true, b.lienzo, b.superficie, b.elevada, b.borde,
        hsv(h[0], s, 0.95f), hsv(h[0], s * 0.65f, 1f), if (textoBlanco) Color.White else b.lienzo,
        b.texto, b.textoSec, b.error, b.errorFondo, b.errorFuerte,
        hsv(h[0], 0.65f, 0.22f), hsv(h[0], 0.45f, 0.27f), hsv(h[0], 0.55f, 0.31f), b.neutro,
    ) else DatosPaleta(
        false, b.lienzo, b.superficie, b.elevada, b.borde,
        hsv(h[0], s, 0.45f), hsv(h[0], s, 0.52f), Color.White,
        b.texto, b.textoSec, b.error, b.errorFondo, b.errorFuerte,
        hsv(h[0], 0.2f, 0.96f), hsv(h[0], 0.22f, 0.92f), hsv(h[0], 0.28f, 0.88f), b.neutro,
    )
}

@Composable
fun TemaMusica(acento: Color? = null, contenido: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val sistemaOscuro = androidx.compose.foundation.isSystemInDarkTheme()
    val oscuro = when (Ajustes.tema) { ModoTema.OSCURO -> true; ModoTema.CLARO -> false; ModoTema.SISTEMA -> sistemaOscuro }
    val dinamico = Ajustes.colorDinamico && android.os.Build.VERSION.SDK_INT >= 31
    val cristal = esCristal
    val datos0 = when {
        // Escena es siempre oscuro y con sus propios colores: ni claro, ni AMOLED, ni color dinámico.
        esEscena -> if (dev.arranque.musica.tele.Tele.activa) paletaEscenaTele else paletaEscena
        esPrisma -> if (oscuro) paletaPrismaOscura else paletaPrismaClara
        cristal -> if (oscuro) paletaCristalOscura else paletaCristalClara
        dinamico -> paletaDinamica(if (oscuro) androidx.compose.material3.dynamicDarkColorScheme(ctx) else androidx.compose.material3.dynamicLightColorScheme(ctx), oscuro)
        !oscuro -> paletaClara
        Ajustes.amoled -> paletaAmoled
        else -> paletaOscura
    }
    // Al cambiar entre claro, oscuro, AMOLED o acento de canción, los colores se funden en una sola pasada (sin doble animación).
    // El de la canción manda; si no, el elegido en Apariencia; si no, el propio del estilo (o el dinámico).
    // En Escena y en Prisma el acento no cambia con cada canción (salvo que se elija otro en Apariencia).
    val acentoFinal = (if (esEscena || esPrisma) null else acento) ?: Acentos.elegido
    val datos = paletaAnimada(if (acentoFinal != null && esPrisma) prismaConAcento(datos0, acentoFinal) else if (acentoFinal != null) paletaConAcento(datos0, acentoFinal, textoBlanco = cristal) else datos0)
    Paleta.datos = datos
    // Iconos de la barra de estado y de navegación legibles sobre el tema (claros en oscuro, oscuros en claro).
    val vista = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.SideEffect {
        val ventana = (vista.context as? android.app.Activity)?.window ?: return@SideEffect
        androidx.core.view.WindowCompat.getInsetsController(ventana, vista).apply {
            isAppearanceLightStatusBars = !datos.oscuro
            isAppearanceLightNavigationBars = !datos.oscuro
        }
    }
    // Tamaño de la interfaz: escala la densidad (todo, texto incluido, crece o se encoge).
    val base = LocalDensity.current
    val densidad = Density(base.density * Ajustes.tamanoUi, base.fontScale)
    CompositionLocalProvider(LocalDensity provides densidad) {
        MaterialTheme(colorScheme = esquemaMaterial(datos), typography = tipografia()) {
            // Ignis Tube TV: con el mando, el foco tiene que verse bien.
            if (dev.arranque.musica.tele.Tele.activa) dev.arranque.musica.tele.FocoTele(contenido)
            else contenido()
        }
    }
}

@Composable
private fun paletaAnimada(d: DatosPaleta): DatosPaleta {
    val s = Animacion.AJUSTES_TEMA.spec(androidx.compose.animation.core.tween<Color>(ms(380)))
    @Composable fun c(v: Color, n: String) = androidx.compose.animation.animateColorAsState(v, s, label = n).value
    return DatosPaleta(
        d.oscuro, c(d.lienzo, "lienzo"), c(d.superficie, "superficie"), c(d.elevada, "elevada"), c(d.borde, "borde"),
        c(d.primario, "primario"), c(d.secundario, "secundario"), c(d.sobrePrimario, "sobre-primario"),
        c(d.texto, "texto"), c(d.textoSec, "texto-sec"), c(d.error, "error"), c(d.errorFondo, "error-fondo"), c(d.errorFuerte, "error-fuerte"),
        c(d.contenedorPrimario, "contenedor"), c(d.tonal, "tonal"), c(d.activo, "activo"), c(d.neutro, "neutro"),
    )
}

/** Iconos vectoriales del conjunto Material (Apache 2.0), por su trazado, para no cargar la librería extendida. */
object Iconos {
    private fun v(nombre: String, vararg trazados: String): IconoDeEstilo {
        val b = ImageVector.Builder(nombre, 24.dp, 24.dp, 24f, 24f)
        for (t in trazados) b.addPath(PathParser().parsePathString(t).toNodes(), fill = SolidColor(Color.Black))
        return IconoDeEstilo(b.build())
    }
    val Microfono by v("mic", "M12 14c1.66 0 2.99-1.34 2.99-3L15 5c0-1.66-1.34-3-3-3S9 3.34 9 5v6c0 1.66 1.34 3 3 3zm5.3-3c0 3-2.54 5.1-5.3 5.1S6.7 14 6.7 11H5c0 3.41 2.72 6.23 6 6.72V21h2v-3.28c3.28-.48 6-3.3 6-6.72h-1.7z")
    val Reproducir by v("play", "M8 5v14l11-7z")
    val Pausa by v("pause", "M6 19h4V5H6v14zm8-14v14h4V5h-4z")
    val Siguiente by v("next", "M6 18l8.5-6L6 6v12zM16 6v12h2V6h-2z")
    val Anterior by v("prev", "M6 6h2v12H6zM9.5 12l8.5 6V6z")
    val Aleatorio by v("shuffle", "M10.59 9.17L5.41 4 4 5.41l5.17 5.17 1.42-1.41zM14.5 4l2.04 2.04L4 18.59 5.41 20 17.96 7.46 20 9.5V4h-5.5zm.33 9.41l-1.41 1.41 3.13 3.13L14.5 20H20v-5.5l-2.04 2.04-3.13-3.13z")
    val Repetir by v("repeat", "M7 7h10v3l4-4-4-4v3H5v6h2V7zm10 10H7v-3l-4 4 4 4v-3h12v-6h-2v4z")
    val RepetirUna by v("repeat1", "M7 7h10v3l4-4-4-4v3H5v6h2V7zm10 10H7v-3l-4 4 4 4v-3h12v-6h-2v4z", "M13 15V9h-1l-2 1v1h1.5v4H13z")
    val Cola by v("queue", "M3 13h2v-2H3v2zm0 4h2v-2H3v2zm0-8h2V7H3v2zm4 4h14v-2H7v2zm0 4h14v-2H7v2zM7 7v2h14V7H7z")
    val ColaMusica by v("queue_music", "M15 6H3v2h12V6zm0 4H3v2h12v-2zM3 16h8v-2H3v2zM17 6v8.18c-.31-.11-.65-.18-1-.18-1.66 0-3 1.34-3 3s1.34 3 3 3 3-1.34 3-3V8h3V6h-5z")
    val Ampliar by v("fullscreen", "M7 14H5v5h5v-2H7v-3zM5 10h2V7h3V5H5v5zM17 17h-3v2h5v-5h-2v3zM14 5v2h3v3h2V5h-5z")
    val VideoEntero by v("aspect_ratio", "M19 12h-2v3h-3v2h5v-5zM7 9h3V7H5v5h2V9zm14-6H3c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h18c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm0 16.01H3V4.99h18v14.02z")
    val Reducir by v("fullscreen_exit", "M5 16h3v3h2v-5H5v2zM8 8H5v2h5V5H8v3zM14 19h2v-3h3v-2h-5v5zM16 8V5h-2v5h5V8h-3z")
    val Letra by v("lyrics", "M4 4h16v2H4zM4 8h16v2H4zM4 12h10v2H4zM4 16h16v2H4z")
    val Ecualizador by v("tune", "M3 17v2h6v-2H3zM3 5v2h10V5H3zm10 16v-2h8v-2h-8v-2h-2v6h2zM7 9v2H3v2h4v2h2V9H7zm14 4v-2H11v2h10zm-6-4h2V7h4V5h-4V3h-2v6z")
    val Velocidad by v("speed", "M20.38 8.57l-1.23 1.85a8 8 0 0 1-.22 7.58H5.07A8 8 0 0 1 15.58 6.85l1.85-1.23A10 10 0 0 0 3.35 19a2 2 0 0 0 1.72 1h13.85a2 2 0 0 0 1.74-1 10 10 0 0 0-.27-10.44zM10.59 15.41a2 2 0 0 0 2.83 0l5.66-8.49-8.49 5.66a2 2 0 0 0 0 2.83z")
    val Sincronizar by v("av_timer", "M11 17c0 .55.45 1 1 1s1-.45 1-1-.45-1-1-1-1 .45-1 1zm0-14v4h2V5.08c3.39.49 6 3.39 6 6.92 0 3.87-3.13 7-7 7s-7-3.13-7-7c0-1.68.59-3.22 1.58-4.42L12 13l1.41-1.41-6.8-6.8v.02C4.42 6.45 3 9.05 3 12c0 4.97 4.02 9 9 9 4.97 0 9-4.03 9-9s-4.03-9-9-9h-1zm7 9c0-.55-.45-1-1-1s-1 .45-1 1 .45 1 1 1 1-.45 1-1zM6 12c0 .55.45 1 1 1s1-.45 1-1-.45-1-1-1-1 .45-1 1z")
    val ColaNueva by v("library_add", "M4 6H2v14c0 1.1.9 2 2 2h14v-2H4V6zm16-4H8c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm-1 9h-4v4h-2v-4H9V9h4V5h2v4h4v2z")
    val Historial by v("history", "M13 3a9 9 0 0 0-9 9H1l3.89 3.89.07.14L9 12H6c0-3.87 3.13-7 7-7s7 3.13 7 7-3.13 7-7 7c-1.93 0-3.68-.79-4.94-2.06l-1.42 1.42A8.954 8.954 0 0 0 13 21a9 9 0 0 0 0-18zm-1 5v5l4.28 2.54.72-1.21-3.5-2.08V8H12z")
    val Reloj by v("timer", "M15 1H9v2h6V1zm-4 13h2V8h-2v6zm8.03-6.61l1.42-1.42c-.43-.51-.9-.99-1.41-1.41l-1.42 1.42C16.07 4.74 14.12 4 12 4c-4.97 0-9 4.03-9 9s4.02 9 9 9 9-4.03 9-9c0-2.12-.74-4.07-1.97-5.61zM12 20c-3.87 0-7-3.13-7-7s3.13-7 7-7 7 3.13 7 7-3.13 7-7 7z")
    val Mas by v("add", "M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z")
    val ListaMas by v("playlist_add", "M14 10H2v2h12v-2zm0-4H2v2h12V6zm4 8v-4h-2v4h-4v2h4v4h2v-4h4v-2h-4zM2 16h8v-2H2v2z")
    val Buscar by v("search", "M15.5 14h-.79l-.28-.27C15.41 12.59 16 11.11 16 9.5 16 5.91 13.09 3 9.5 3S3 5.91 3 9.5 5.91 16 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z")
    val Cerrar by v("close", "M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z")
    val Deshacer by v("undo", "M12.5 8c-2.65 0-5.05.99-6.9 2.6L2 7v9h9l-3.62-3.62c1.39-1.16 3.16-1.88 5.12-1.88 3.54 0 6.55 2.31 7.6 5.5l2.37-.78C21.08 11.03 17.15 8 12.5 8z")
    val Arriba by v("arrow_upward", "M4 12l1.41 1.41L11 7.83V20h2V7.83l5.58 5.59L20 12l-8-8-8 8z")
    /** «Descubrir»: dos tarjetas, una inclinada. */
    val Descubrir by v("discover", "M9.6 3.2l8.9 2.4c.9.2 1.4 1.1 1.2 2l-3 11.2c-.2.9-1.1 1.4-2 1.2l-8.9-2.4c-.9-.2-1.4-1.1-1.2-2l3-11.2c.3-.9 1.1-1.4 2-1.2zm-.5 2L6.2 16l8.7 2.3 2.9-10.8L9.1 5.2z", "M3.4 8.4l1.9-.5-1.6 6c-.1.5.2 1 .7 1.1l.5.1-.4 1.6-.6-.2c-1.3-.3-2.1-1.7-1.8-3z")
    val Mas3 by v("more", "M12 8c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm0 2c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm0 6c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z")
    val Atras by v("back", "M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z")
    val Abajo by v("down", "M7.41 8.59L12 13.17l4.59-4.58L18 10l-6 6-6-6 1.41-1.41z")
    val Carpeta by v("folder", "M10 4H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V8c0-1.1-.9-2-2-2h-8l-2-2z")
    val CarpetaMas by v("create_new_folder", "M20 6h-8l-2-2H4c-1.11 0-1.99.89-1.99 2L2 18c0 1.11.89 2 2 2h16c1.11 0 2-.89 2-2V8c0-1.11-.89-2-2-2zm-1 8h-3v3h-2v-3h-3v-2h3V9h2v3h3v2z")
    val Borrar by v("delete", "M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z")
    val Limpiar by v("delete_sweep", "M15 16h4v2h-4zM15 8h7v2h-7zM15 12h6v2h-6zM3 18c0 1.1.9 2 2 2h6c1.1 0 2-.9 2-2V8H3v10zM14 5h-3l-1-1H6L5 5H2v2h12z")
    val Refrescar by v("refresh", "M17.65 6.35C16.2 4.9 14.21 4 12 4c-4.42 0-7.99 3.58-7.99 8s3.57 8 7.99 8c3.73 0 6.84-2.55 7.73-6h-2.08c-.82 2.33-3.04 4-5.65 4-3.31 0-6-2.69-6-6s2.69-6 6-6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z")
    val Altavoz by v("speaker", "M17 2H7c-1.1 0-2 .9-2 2v16c0 1.1.9 2 2 2h10c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm-5 2c1.1 0 2 .9 2 2s-.9 2-2 2-2-.9-2-2 .9-2 2-2zm0 16c-2.76 0-5-2.24-5-5s2.24-5 5-5 5 2.24 5 5-2.24 5-5 5zm0-8c-1.66 0-3 1.34-3 3s1.34 3 3 3 3-1.34 3-3-1.34-3-3-3z")
    val VolBajo by v("volume_down", "M18.5 12c0-1.77-1.02-3.29-2.5-4.03v8.05c1.48-.73 2.5-2.25 2.5-4.02zM5 9v6h4l5 5V4L9 9H5z")
    val VolAlto by v("volume_up", "M3 9v6h4l5 5V4L7 9H3zm13.5 3c0-1.77-1.02-3.29-2.5-4.03v8.05c1.48-.73 2.5-2.25 2.5-4.02zM14 3.23v2.06c2.89.86 5 3.54 5 6.71s-2.11 5.85-5 6.71v2.06c4.01-.91 7-4.49 7-8.77s-2.99-7.86-7-8.77z")
    val Chevron by v("chevron_right", "M10 6L8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z")
    val Inicio by v("home", "M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z")
    val Ajustes by v("settings", "M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58c.18-.14.23-.41.12-.61l-1.92-3.32c-.12-.22-.37-.29-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54c-.04-.24-.24-.41-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96c-.22-.08-.47 0-.59.22L2.74 8.87c-.12.21-.08.47.12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58c-.18.14-.23.41-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32c.12-.22.07-.47-.12-.61l-2.01-1.58zM12 15.6c-1.98 0-3.6-1.62-3.6-3.6s1.62-3.6 3.6-3.6 3.6 1.62 3.6 3.6-1.62 3.6-3.6 3.6z")
    val Estadisticas by v("insights", "M3.5 18.49l6-6.01 4 4L22 6.92l-1.41-1.41-7.09 7.97-4-4L2 16.99z")
    val Candado by v("lock", "M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zm3.1-9H8.9V6c0-1.71 1.39-3.1 3.1-3.1 1.71 0 3.1 1.39 3.1 3.1v2z")
    val Llama by v("fire", "M13.5.67s.74 2.65.74 4.8c0 2.06-1.35 3.73-3.41 3.73-2.07 0-3.63-1.67-3.63-3.73l.03-.36C5.21 7.51 4 10.62 4 14c0 4.42 3.58 8 8 8s8-3.58 8-8C20 8.61 17.41 3.8 13.5.67zM11.71 19c-1.78 0-3.22-1.4-3.22-3.14 0-1.62 1.05-2.76 2.81-3.12 1.77-.36 3.6-1.21 4.62-2.58.39 1.29.59 2.65.59 4.04 0 2.65-2.15 4.8-4.8 4.8z")
    val SonidoOn by v("volume_up", "M3 9v6h4l5 5V4L7 9H3zm13.5 3c0-1.77-1.02-3.29-2.5-4.03v8.05c1.48-.73 2.5-2.25 2.5-4.02zM14 3.23v2.06c2.89.86 5 3.54 5 6.71s-2.11 5.85-5 6.71v2.06c4.01-.91 7-4.49 7-8.77s-2.99-7.86-7-8.77z")
    val SonidoOff by v("volume_off", "M16.5 12c0-1.77-1.02-3.29-2.5-4.03v2.21l2.45 2.45c.03-.2.05-.41.05-.63zm2.5 0c0 .94-.2 1.82-.54 2.64l1.51 1.51C20.63 14.91 21 13.5 21 12c0-4.28-2.99-7.86-7-8.77v2.06c2.89.86 5 3.54 5 6.71zM4.27 3L3 4.27 7.73 9H3v6h4l5 5v-6.73l4.25 4.25c-.67.52-1.42.93-2.25 1.18v2.06c1.38-.31 2.63-.95 3.69-1.81L19.73 21 21 19.73l-9-9L4.27 3zM12 4L9.91 6.09 12 8.18V4z")
    val Repetir2 by v("replay", "M12 5V1L7 6l5 5V7c3.31 0 6 2.69 6 6s-2.69 6-6 6-6-2.69-6-6H4c0 4.42 3.58 8 8 8s8-3.58 8-8-3.58-8-8-8z")
    val Enlace by v("link", "M3.9 12c0-1.71 1.39-3.1 3.1-3.1h4V7H7c-2.76 0-5 2.24-5 5s2.24 5 5 5h4v-1.9H7c-1.71 0-3.1-1.39-3.1-3.1zM8 13h8v-2H8v2zm9-6h-4v1.9h4c1.71 0 3.1 1.39 3.1 3.1s-1.39 3.1-3.1 3.1h-4V17h4c2.76 0 5-2.24 5-5s-2.24-5-5-5z")
    val Mensaje by v("sms", "M20 2H4c-1.1 0-1.99.9-1.99 2L2 22l4-4h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zM9 11H7V9h2v2zm4 0h-2V9h2v2zm4 0h-2V9h2v2z")
    val Descargar by v("download", "M5 20h14v-2H5v2zM19 9h-4V3H9v6H5l7 7 7-7z")
    val Compartir by v("share", "M18 16.08c-.76 0-1.44.3-1.96.77L8.91 12.7c.05-.23.09-.46.09-.7s-.04-.47-.09-.7l7.05-4.11c.54.5 1.25.81 2.04.81 1.66 0 3-1.34 3-3s-1.34-3-3-3-3 1.34-3 3c0 .24.04.47.09.7L8.04 9.81C7.5 9.31 6.79 9 6 9c-1.66 0-3 1.34-3 3s1.34 3 3 3c.79 0 1.5-.31 2.04-.81l7.12 4.16c-.05.21-.08.43-.08.65 0 1.61 1.31 2.92 2.92 2.92 1.61 0 2.92-1.31 2.92-2.92s-1.31-2.92-2.92-2.92z")
    val Paleta by v("palette", "M12 3c-4.97 0-9 4.03-9 9s4.03 9 9 9c.83 0 1.5-.67 1.5-1.5 0-.39-.15-.74-.39-1.01-.23-.26-.38-.61-.38-.99 0-.83.67-1.5 1.5-1.5H16c2.76 0 5-2.24 5-5 0-4.42-4.03-8-9-8zm-5.5 9c-.83 0-1.5-.67-1.5-1.5S5.67 9 6.5 9 8 9.67 8 10.5 7.33 12 6.5 12zm3-4C8.67 8 8 7.33 8 6.5S8.67 5 9.5 5s1.5.67 1.5 1.5S10.33 8 9.5 8zm5 0c-.83 0-1.5-.67-1.5-1.5S13.67 5 14.5 5s1.5.67 1.5 1.5S15.33 8 14.5 8zm3 4c-.83 0-1.5-.67-1.5-1.5S16.67 9 17.5 9s1.5.67 1.5 1.5-.67 1.5-1.5 1.5z")
    val Luna by v("dark_mode", "M9.37 5.51c-.18.64-.27 1.31-.27 1.99 0 4.08 3.32 7.4 7.4 7.4.68 0 1.35-.09 1.99-.27C17.45 17.19 14.93 19 12 19c-3.86 0-7-3.14-7-7 0-2.93 1.81-5.45 4.37-6.49zM12 3c-4.97 0-9 4.03-9 9s4.03 9 9 9 9-4.03 9-9c0-.46-.04-.92-.1-1.36-.98 1.37-2.58 2.26-4.4 2.26-2.98 0-5.4-2.42-5.4-5.4 0-1.81.89-3.42 2.26-4.4-.44-.06-.9-.1-1.36-.1z")
    val Sol by v("light_mode", "M6.76 4.84l-1.8-1.79-1.41 1.41 1.79 1.79 1.42-1.41zM4 10.5H1v2h3v-2zm9-9.95h-2V3.5h2V.55zm7.45 3.91l-1.41-1.41-1.79 1.79 1.41 1.41 1.79-1.79zm-3.21 13.7l1.79 1.8 1.41-1.41-1.8-1.79-1.4 1.4zM20 10.5v2h3v-2h-3zm-8-5c-3.31 0-6 2.69-6 6s2.69 6 6 6 6-2.69 6-6-2.69-6-6-6zm-1 16.95h2V19.5h-2v2.95zm-7.45-3.91l1.41 1.41 1.79-1.8-1.41-1.41-1.79 1.8z")
    val Texto by v("text_fields", "M9 4v3h5v12h3V7h5V4H9zm-6 8h3v7h3v-7h3V9H3v3z")
    val Desenfoque by v("blur", "M12 4a8 8 0 100 16 8 8 0 000-16zm0 3a5 5 0 110 10 5 5 0 010-10z")
    val Nota by v("note", "M12 3v10.55c-.59-.34-1.27-.55-2-.55-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4V7h4V3h-6z")
    val Disco by v("album", "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 14.5c-2.49 0-4.5-2.01-4.5-4.5S9.51 7.5 12 7.5s4.5 2.01 4.5 4.5-2.01 4.5-4.5 4.5zm0-5.5c-.55 0-1 .45-1 1s.45 1 1 1 1-.45 1-1-.45-1-1-1z")
    val Persona by v("person", "M12 12c2.21 0 4-1.79 4-4s-1.79-4-4-4-4 1.79-4 4 1.79 4 4 4zm0 2c-2.67 0-8 1.34-8 4v2h16v-2c0-2.66-5.33-4-8-4z")
    val Info by v("info", "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm1 15h-2v-6h2v6zm0-8h-2V7h2v2z")
    val Marcador by v("bookmark", "M17 3H7c-1.1 0-1.99.9-1.99 2L5 21l7-3 7 3V5c0-1.1-.9-2-2-2z")
    val Auriculares by v("headphones", "M12 1c-4.97 0-9 4.03-9 9v7c0 1.66 1.34 3 3 3h3v-8H5v-2c0-3.87 3.13-7 7-7s7 3.13 7 7v2h-4v8h3c1.66 0 3-1.34 3-3v-7c0-4.97-4.03-9-9-9z")
    val Check by v("check", "M9 16.17L4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z")
    val Vibracion by v("vibration", "M0 15h2V9H0v6zm3 2h2V7H3v10zm19-8v6h2V9h-2zm-3 8h2V7h-2v10zM16.5 3h-9C6.67 3 6 3.67 6 4.5v15c0 .83.67 1.5 1.5 1.5h9c.83 0 1.5-.67 1.5-1.5v-15c0-.83-.67-1.5-1.5-1.5zM16 19H8V5h8v14z")
    val Arrastrar by v("drag_handle", "M20 9H4v2h16V9zM4 15h16v-2H4v2z")
    val Orden by v("sort", "M3 18h6v-2H3v2zM3 6v2h18V6H3zm0 7h12v-2H3v2z")
    val Aviso by v("error", "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm1 15h-2v-2h2v2zm0-4h-2V7h2v6z")
    val Biblioteca by v("library_music", "M20 2H8c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm-2 5h-3v5.5c0 1.38-1.12 2.5-2.5 2.5S10 13.88 10 12.5s1.12-2.5 2.5-2.5c.57 0 1.08.19 1.5.51V5h4v2zM4 6H2v14c0 1.1.9 2 2 2h14v-2H4V6z")
    val Corazon by v("favorite", "M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z")
    val CorazonVacio by v("favorite_border", "M16.5 3c-1.74 0-3.41.81-4.5 2.09C10.91 3.81 9.24 3 7.5 3 4.42 3 2 5.42 2 8.5c0 3.78 3.4 6.86 8.55 11.54L12 21.35l1.45-1.32C18.6 15.36 22 12.28 22 8.5 22 5.42 19.58 3 16.5 3zm-4.4 15.55l-.1.1-.1-.1C7.14 14.24 4 11.39 4 8.5 4 6.5 5.5 5 7.5 5c1.54 0 3.04.99 3.57 2.36h1.87C13.46 5.99 14.96 5 16.5 5c2 0 3.5 1.5 3.5 3.5 0 2.89-3.14 5.74-7.9 10.05z")
    val Editar by v("edit", "M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04c.39-.39.39-1.02 0-1.41l-2.34-2.34c-.39-.39-1.02-.39-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z")
    val Cuadricula by v("grid_view", "M3 3v8h8V3H3zm6 6H5V5h4v4zm-6 4v8h8v-8H3zm6 6H5v-4h4v4zm4-16v8h8V3h-8zm6 6h-4V5h4v4zm-6 4v8h8v-8h-8zm6 6h-4v-4h4v4z")
    val SinSincronizar by v("sync_disabled", "M10 6.35V4.26c-.8.21-1.55.54-2.23.96l1.46 1.46c.25-.12.5-.24.77-.33zm-7.14-.94l2.36 2.36C4.45 8.99 4 10.44 4 12c0 2.21.91 4.2 2.36 5.64L4 20h6v-6l-2.24 2.24C6.68 15.15 6 13.66 6 12c0-1 .25-1.94.68-2.77l8.08 8.08c-.25.13-.5.25-.77.34v2.09c.8-.21 1.55-.54 2.23-.96l2.36 2.36 1.27-1.27L4.14 4.14 2.86 5.41zM20 4h-6v6l2.24-2.24C17.32 8.85 18 10.34 18 12c0 1-.25 1.94-.68 2.77l1.46 1.46C19.55 15.01 20 13.56 20 12c0-2.21-.91-4.2-2.36-5.64L20 4z")
}

/** Portadas: se leen del fichero en segundo plano y se guardan en una caché pequeña. */
object CachePortadas {
    // Ignis Tube TV: más portadas en memoria (hasta un 15 % del montón; en RGB_565 caben el doble): al volver a una
    // lista no se leen ni se decodifican otra vez, que era lo que más se notaba al recorrerlas con el mando.
    private val bytesCache = if (dev.arranque.musica.tele.Tele.activa) (Runtime.getRuntime().maxMemory() * 3 / 20).coerceIn(24L shl 20, 64L shl 20).toInt()
        // En el PC caben muchas más a la vez en la ventana, y la memoria sobra.
        else if (dev.arranque.musica.tele.Tele.enPc) 96 * 1024 * 1024 else 24 * 1024 * 1024
    private val cache = object : LruCache<String, Bitmap>(bytesCache) {
        override fun sizeOf(clave: String, valor: Bitmap) = valor.byteCount
    }
    private val sinPortada = HashSet<String>()

    /** Solo 3 lecturas de ficheros a la vez: al deslizar rápido las filas que ya salieron se cancelan antes de empezar. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val lectores = Dispatchers.IO.limitedParallelism(3)

    /** Las de YouTube Music esperan a la red y no al disco: van aparte, más a la vez y sin frenar a las de los archivos. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val descargas = Dispatchers.IO.limitedParallelism(8)

    /** Portada ya en memoria (sin tocar disco), para pintarla en el mismo fotograma sin parpadeo. */
    fun enMemoria(uri: String, lado: Int): Bitmap? = cache.get("$lado|$uri")

    /**
     * Sube cada vez que conviene volver a pedir las que faltaban (Ignis Tube TV: el móvil vuelve a responder). Las
     * portadas la leen: las que se ven con «♪» lo intentan de nuevo solas.
     */
    val ronda = androidx.compose.runtime.mutableIntStateOf(0)

    fun reintentar() {
        synchronized(sinPortada) { sinPortada.clear() }
        ronda.intValue++
    }

    suspend fun obtener(contexto: android.content.Context, uri: String, lado: Int): Bitmap? {
        val clave = "$lado|$uri"
        cache.get(clave)?.let { return it }
        if (synchronized(sinPortada) { clave in sinPortada }) return null
        return withContext(if (uri.startsWith(dev.arranque.musica.domain.UriEnLinea.ESQUEMA)) descargas else lectores) {
            cache.get(clave) ?: EtiquetasAudio.portada(contexto, Uri.parse(uri), lado)?.also { cache.put(clave, it) }
                ?: run { if (faltaDefinitiva(uri)) synchronized(sinPortada) { sinPortada.add(clave) }; null }
        }
    }

    /**
     * Como [obtener], pero si no llega y no es seguro que no exista (una de YouTube o del móvil que no respondió a tiempo),
     * lo vuelve a intentar un par de veces al rato, en lugar de quedarse con el «♪» hasta salir de la pantalla. Se cancela
     * sola si la portada deja de verse.
     */
    suspend fun conReintentos(contexto: android.content.Context, uri: String, lado: Int): Bitmap? {
        enMemoria(uri, lado)?.let { return it }
        for (espera in longArrayOf(0L, 3_000L, 10_000L)) {
            if (espera > 0) kotlinx.coroutines.delay(espera)
            obtener(contexto, uri, lado)?.let { return it }
            if (synchronized(sinPortada) { "$lado|$uri" in sinPortada }) return null
        }
        return null
    }

    /**
     * Solo se recuerda que una portada no existe si es seguro: en un archivo del aparato, siempre; en una del móvil
     * emparejado, si el móvil lo dice (un fallo de red no cuenta); en una de YouTube, nunca (sin red tampoco llega).
     */
    private fun faltaDefinitiva(uri: String): Boolean = when {
        uri.startsWith("http") -> dev.arranque.musica.data.FuenteRemota.actual?.sinPortada(uri) ?: true
        uri.startsWith(dev.arranque.musica.domain.UriEnLinea.ESQUEMA) -> false
        else -> true
    }
}

/** Dentro de un álbum tuyo: su portada, que vale también para las pistas de YouTube Music (y sale sin conexión). */
val LocalPortadaDelDisco = androidx.compose.runtime.compositionLocalOf<String?> { null }

@Composable
fun Portada(uriCancion: String?, tamano: Dp, modifier: Modifier = Modifier, lado: Int = 256, esquina: Dp = if (esEscena) 4.dp else if (esPrisma) 8.dp else 10.dp) {
    val ctx = LocalContext.current.applicationContext
    val uri = LocalPortadaDelDisco.current?.takeIf { uriCancion?.startsWith(dev.arranque.musica.domain.UriEnLinea.ESQUEMA) == true } ?: uriCancion
    val inicial = remember(uri, lado) { uri?.let { CachePortadas.enMemoria(it, lado) } }
    val ronda = CachePortadas.ronda.intValue
    val bmp by produceState(inicial, uri, lado, ronda) {
        value = if (uri == null) null else CachePortadas.conReintentos(ctx, uri, lado)
    }
    Box(
        modifier.size(tamano).clip(RoundedCornerShape(esquina)).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        val b = bmp
        if (b != null) ImagenQueAparece(b, b === inicial, null, Modifier.fillMaxSize())
        else SinPortada(MaterialTheme.typography.titleLarge, (tamano / 2).coerceAtMost(48.dp))
    }
}

/** Lo que va donde falta la portada: una nota escrita o, en Prisma, su icono. */
@Composable
private fun SinPortada(estilo: androidx.compose.ui.text.TextStyle, lado: Dp) {
    if (esPrisma) androidx.compose.material3.Icon(Iconos.Nota, null, Modifier.size(lado), tint = Paleta.TextoSec)
    else Text("♪", color = MaterialTheme.colorScheme.onSurfaceVariant, style = estilo)
}

/** Color medio de la portada, oscurecido para teñir el fondo del reproductor. */
@Composable
fun colorDePortada(uri: String?): Color {
    val ctx = LocalContext.current.applicationContext
    val color by produceState(Paleta.Lienzo, uri) {
        value = if (uri == null) Paleta.Lienzo else {
            val b = CachePortadas.obtener(ctx, uri, 64)
            if (b == null) Paleta.Lienzo else withContext(Dispatchers.Default) {
                val p = Bitmap.createScaledBitmap(b, 1, 1, true).getPixel(0, 0)
                Color(android.graphics.Color.red(p) / 255f, android.graphics.Color.green(p) / 255f, android.graphics.Color.blue(p) / 255f)
            }
        }
    }
    return color
}

/**
 * Portada que rellena todo su espacio (recorta lo que sobra). Al cambiar de canción mantiene la anterior hasta que
 * la nueva está lista (así no parpadea el «♪») y, con la animación activa, funde una con otra.
 */
@Composable
fun PortadaLlena(uri: String?, modifier: Modifier = Modifier, lado: Int = 900, fundidoMs: Int = 300, encajar: Boolean = dev.arranque.musica.tele.Tele.enPc) {
    val ctx = LocalContext.current.applicationContext
    var bmp by remember { mutableStateOf<Bitmap?>(uri?.let { CachePortadas.enMemoria(it, lado) }) }
    var listo by remember { mutableStateOf(uri == null || bmp != null) }
    val ronda = CachePortadas.ronda.intValue
    LaunchedEffect(uri, ronda) {
        val nuevo = if (uri == null) null else CachePortadas.conReintentos(ctx, uri, lado)
        bmp = nuevo; listo = true
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        androidx.compose.animation.Crossfade(bmp, animationSpec = Animacion.CAMBIO_CANCION.specFinita(androidx.compose.animation.core.tween(ms(fundidoMs))), label = "portada") { b ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (b != null && encajar) dev.arranque.musica.escena.ImagenEncajada(b, Modifier.fillMaxSize())
                else if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else if (listo) SinPortada(MaterialTheme.typography.displayLarge, 48.dp)
            }
        }
    }
}
