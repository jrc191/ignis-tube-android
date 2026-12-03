package dev.arranque.musica.presentation

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.data.FotosArtistas
import dev.arranque.musica.domain.conMiles
import dev.arranque.musica.domain.nombreMes
import kotlinx.coroutines.delay
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// ---------- Colores y tipografía ----------

internal val Acento = Color(0xFFFDE68A)
internal val TextoSecRecap = Color.White.copy(alpha = 0.82f)
/** Cifras de ancho fijo: los números no «bailan» mientras cuentan. */
internal val Tnum = TextStyle(fontFeatureSettings = "tnum")

/** Tintes para distinguir artistas o géneros entre sí (claros: se leen bien sobre los fondos oscuros). */
internal val Tintes = listOf(Acento, Color(0xFF7DD3FC), Color(0xFFF9A8D4), Color(0xFF86EFAC), Color(0xFFC4B5FD), Color(0xFFFDBA74))

/** Colores de una tarjeta: base de arriba, base de abajo y dos orbes de luz. */
internal class PaletaRecap(val arriba: Color, val abajo: Color, val orbe1: Color, val orbe2: Color)

internal val PaletasRecap = listOf(
    PaletaRecap(Color(0xFF1E1B4B), Color(0xFF5B21B6), Color(0xFF8B5CF6), Color(0xFFDB2777)), // morado
    PaletaRecap(Color(0xFF022C22), Color(0xFF065F46), Color(0xFF10B981), Color(0xFF0EA5E9)), // verde
    PaletaRecap(Color(0xFF3B0A0A), Color(0xFF991B1B), Color(0xFFEF4444), Color(0xFFF59E0B)), // rojo
    PaletaRecap(Color(0xFF0B1530), Color(0xFF1E40AF), Color(0xFF3B82F6), Color(0xFF8B5CF6)), // azul
    PaletaRecap(Color(0xFF3A1206), Color(0xFF9A3412), Color(0xFFF97316), Color(0xFFE11D48)), // naranja
    PaletaRecap(Color(0xFF4A0420), Color(0xFF9D174D), Color(0xFFEC4899), Color(0xFF8B5CF6)), // rosa
    PaletaRecap(Color(0xFF042F2E), Color(0xFF115E59), Color(0xFF14B8A6), Color(0xFF84CC16)), // turquesa
)

/** Paletas que se pueden elegir en la tarjeta final para la imagen que se comparte. */
internal val PaletasFinal = listOf(
    "Verde bosque" to PaletaRecap(Color(0xFF052E16), Color(0xFF14532D), Color(0xFF22C55E), Color(0xFF0D9488)),
    "Morado Ignis" to PaletasRecap[0],
    "Terracota" to PaletaRecap(Color(0xFF3B1408), Color(0xFF7C2D12), Color(0xFFEA580C), Color(0xFFB45309)),
    "Negro OLED" to PaletaRecap(Color(0xFF000000), Color(0xFF0A0A0A), Color(0xFF3F3F46), Color(0xFF27272A)),
)

internal val EaseOutExpo: Easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
internal val EaseOutCubic: Easing = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)
internal val EaseOutQuint: Easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
/** Rebote muy contenido (las barras se pasan un pelo y vuelven). */
internal val EaseOutBackSuave: Easing = CubicBezierEasing(0.34f, 1.25f, 0.64f, 1f)

/** La pantalla nueva empieza a entrar cuando la anterior ya ha salido (transición en dos tiempos). */
internal const val RETRASO_ENTRADA = 110

/** Para que una tarjeta pueda pausar la historia (p. ej. mientras se inspecciona el mapa de calor). */
internal val LocalPausaRecap = compositionLocalOf<(Boolean) -> Unit> { {} }

// ---------- Fondo con profundidad ----------

/** Grano muy fino que quita el «banding» de los degradados. Se genera una vez (128×128) y se repite. */
private val ruido: ImageBitmap by lazy {
    val lado = 128
    val px = IntArray(lado * lado)
    val r = java.util.Random(7)
    for (i in px.indices) {
        val blanco = r.nextBoolean()
        val a = r.nextInt(18)
        px[i] = (a shl 24) or (if (blanco) 0xFFFFFF else 0x000000)
    }
    Bitmap.createBitmap(px, lado, lado, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/**
 * Fondo de las tarjetas: degradado base + 3 orbes de luz muy difuminados que flotan despacio + grano.
 * Los colores se interpolan solos al cambiar de paleta.
 */
@Composable
internal fun FondoRecap(p: PaletaRecap, modifier: Modifier = Modifier, animarColores: Boolean = true) {
    val dur = if (animarColores) ms(420) else 0
    val arriba by animateColorAsState(p.arriba, tween(dur), label = "fondo-a")
    val abajo by animateColorAsState(p.abajo, tween(dur), label = "fondo-b")
    val o1 by animateColorAsState(p.orbe1, tween(dur), label = "orbe-1")
    val o2 by animateColorAsState(p.orbe2, tween(dur), label = "orbe-2")
    val t = rememberInfiniteTransition(label = "orbes")
    val fase by t.bucle(0f, (2 * Math.PI).toFloat(), 18_000, "fase", LinearEasing)
    val grano = remember { ShaderBrush(ImageShader(ruido, TileMode.Repeated, TileMode.Repeated)) }
    Canvas(modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(arriba, abajo)))
        val w = size.width
        val h = size.height
        fun orbe(c: Color, cx: Float, cy: Float, radio: Float, alfa: Float) =
            drawCircle(Brush.radialGradient(listOf(c.copy(alpha = alfa), c.copy(alpha = 0f)), Offset(cx, cy), radio), radio, Offset(cx, cy))
        orbe(o1, w * (0.25f + 0.10f * sin(fase)), h * (0.18f + 0.05f * cos(fase * 1.3f)), w * 0.75f, 0.45f)
        orbe(o2, w * (0.85f + 0.08f * cos(fase)), h * (0.42f + 0.06f * sin(fase * 0.7f)), w * 0.65f, 0.30f)
        orbe(o1, w * (0.35f + 0.12f * sin(fase * 0.5f + 2f)), h * (0.88f + 0.04f * cos(fase)), w * 0.8f, 0.30f)
        drawRect(grano)
    }
}

// ---------- Texto ----------

/** Aparece desde abajo, con un retraso según su orden. Con `visible = false` espera (para coreografías por fases). */
@Composable
internal fun Aparece(orden: Int, modifier: Modifier = Modifier, visible: Boolean = true, paso: Int = 110, desplazamiento: Dp = 24.dp, contenido: @Composable () -> Unit) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        delay(ms(RETRASO_ENTRADA + paso * orden).toLong())
        a.animateTo(1f, tween(ms(460), easing = EaseOutCubic))
    }
    Box(modifier.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * desplazamiento.toPx() }) { contenido() }
}

@Composable
internal fun Antetitulo(texto: String, modifier: Modifier = Modifier, color: Color = Acento) =
    Text(texto.uppercase(), modifier, color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)

@Composable
internal fun Titular(texto: String, tam: TextUnit = 32.sp, modifier: Modifier = Modifier, color: Color = Color.White) = Text(
    texto, modifier.semantics { heading() }, color = color, fontSize = tam, lineHeight = tam * 1.1f,
    fontWeight = FontWeight.ExtraBold, fontFamily = Manrope,
)

@Composable
internal fun Secundario(texto: String, modifier: Modifier = Modifier, tam: TextUnit = 16.sp) =
    Text(texto, modifier, color = TextoSecRecap, fontSize = tam, lineHeight = tam * 1.38f)

/** Número que cuenta de 0 a `objetivo` (cifras tabulares). `alTerminar` se llama una vez al clavarse. */
@Composable
internal fun Contador(
    objetivo: Long, tam: TextUnit, color: Color = Color.White, duracion: Int = 1500, easing: Easing = FastOutSlowInEasing,
    retraso: Int = 0, iniciar: Boolean = true, modifier: Modifier = Modifier, formato: (Long) -> String = ::conMiles, alTerminar: () -> Unit = {},
) {
    val a = remember(objetivo) { Animatable(0f) }
    LaunchedEffect(objetivo, iniciar) {
        if (!iniciar) return@LaunchedEffect
        delay(ms(retraso).toLong())
        a.animateTo(objetivo.toFloat(), tween(ms(duracion), easing = easing))
        alTerminar()
    }
    Text(
        formato(a.value.roundToLong()), modifier.semantics { contentDescription = formato(objetivo) }, style = Tnum,
        color = color, fontSize = tam, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope, maxLines = 1,
    )
}

private fun Float.roundToLong(): Long = kotlin.math.round(this.toDouble()).toLong()

internal fun fechaLarga(d: LocalDate) = "${d.dayOfMonth} de ${nombreMes(d.monthValue)}"
internal fun fechaCorta(d: LocalDate) = "${d.dayOfMonth} ${nombreMes(d.monthValue).take(3)}"
internal fun porcentaje(parte: Long, total: Long) = if (total <= 0) 0 else (parte * 100.0 / total).roundToInt()

// ---------- Portadas y fotos sin cuadros blancos ----------

/** Dos tonos derivados del nombre: siempre los mismos para el mismo artista o canción. */
internal fun duotono(semilla: String): Pair<Color, Color> {
    val h = (abs(semilla.hashCode()) % 360).toFloat()
    val a = Color(android.graphics.Color.HSVToColor(floatArrayOf(h, 0.55f, 0.32f)))
    val b = Color(android.graphics.Color.HSVToColor(floatArrayOf((h + 38f) % 360f, 0.6f, 0.58f)))
    return a to b
}

/** Relleno cuando no hay imagen: degradado duotono con el monograma grande en el color de acento. */
@Composable
private fun Monograma(semilla: String, texto: String, tam: Dp, acento: Color) {
    val (a, b) = remember(semilla) { duotono(semilla) }
    Box(
        Modifier.size(tam).background(Brush.linearGradient(listOf(a, b))),
        contentAlignment = Alignment.Center,
    ) {
        Text(texto.trim().take(1).uppercase(), color = acento, fontSize = (tam.value * 0.44f).sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope)
    }
}

/** Portada de canción para el recap; sin carátula, duotono con la inicial del título. */
@Composable
internal fun PortadaRecap(uri: String?, titulo: String, tam: Dp, modifier: Modifier = Modifier, esquina: Dp = 10.dp, lado: Int = 256, acento: Color = Acento) {
    val ctx = LocalContext.current.applicationContext
    val bmp by produceState(uri?.let { CachePortadas.enMemoria(it, lado) }, uri) {
        value = if (uri == null) null else CachePortadas.enMemoria(uri, lado) ?: CachePortadas.obtener(ctx, uri, lado)
    }
    Box(modifier.size(tam).clip(RoundedCornerShape(esquina)), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) Image(b.asImageBitmap(), null, Modifier.size(tam), contentScale = ContentScale.Crop)
        else Monograma(uri ?: titulo, titulo, tam, acento)
    }
}

/** Foto redonda del artista; sin foto, su portada de respaldo y, sin nada, monograma duotono. `kenBurns` acerca la foto despacio. */
@Composable
internal fun AvatarRecap(nombre: String, tam: Dp, modifier: Modifier = Modifier, respaldo: String? = null, kenBurns: Boolean = false, acento: Color = Acento) {
    val ctx = LocalContext.current.applicationContext
    val activa = Ajustes.fotosArtistas
    val foto by produceState<Bitmap?>(null, nombre, activa) { value = if (activa) FotosArtistas.obtener(ctx, nombre) else null }
    val zoom = remember(nombre) { Animatable(1f) }
    LaunchedEffect(foto, kenBurns) { if (kenBurns && foto != null && Ajustes.animaciones) zoom.animateTo(1.06f, tween(ms(9000), easing = LinearEasing)) }
    Box(modifier.size(tam).clip(CircleShape), contentAlignment = Alignment.Center) {
        val f = foto
        when {
            f != null -> Image(
                f.asImageBitmap(), "Foto de $nombre", Modifier.size(tam).graphicsLayer { scaleX = zoom.value; scaleY = zoom.value },
                contentScale = ContentScale.Crop,
            )
            respaldo != null -> PortadaRecap(respaldo, nombre, tam, esquina = 0.dp, lado = 400, acento = acento)
            else -> Monograma(nombre, nombre, tam, acento)
        }
    }
}

// ---------- Efectos ----------

/**
 * Reflejo diagonal que recorre el contenido. `progreso` va de 0 a 1 (fuera de ese tramo no se dibuja nada).
 * Se pinta encima con mezcla normal y poca opacidad, así sirve sobre cualquier fondo.
 */
internal fun Modifier.reflejo(progreso: () -> Float, intensidad: Float = 0.22f): Modifier = drawWithContent {
    drawContent()
    val p = progreso()
    if (p <= 0f || p >= 1f) return@drawWithContent
    val ancho = size.width * 0.35f
    val x = -ancho + (size.width + ancho * 2) * p
    drawRect(
        Brush.linearGradient(
            listOf(Color.Transparent, Color.White.copy(alpha = intensidad), Color.Transparent),
            start = Offset(x - ancho, 0f), end = Offset(x + ancho, size.height),
        ),
    )
}

/** Chispas que salen del centro (acierto en el quiz). `t` va de 0 a 1. */
@Composable
internal fun Chispas(t: Float, modifier: Modifier = Modifier, color: Color = Acento, cantidad: Int = 18) {
    val semillas = remember { List(cantidad) { i -> Triple(i * (360f / cantidad) + (i * 37 % 13), 0.6f + (i * 53 % 40) / 100f, 2f + (i % 3)) } }
    Canvas(modifier) {
        if (t <= 0f || t >= 1f) return@Canvas
        val c = center
        val alcance = size.minDimension * 0.75f
        for ((ang, vel, grosor) in semillas) {
            val rad = Math.toRadians(ang.toDouble())
            val d0 = alcance * vel * EaseOutCubic.transform(t)
            val d1 = d0 - alcance * 0.12f * (1f - t)
            val p0 = Offset(c.x + (cos(rad) * d1).toFloat(), c.y + (sin(rad) * d1).toFloat())
            val p1 = Offset(c.x + (cos(rad) * d0).toFloat(), c.y + (sin(rad) * d0).toFloat())
            drawLine(color.copy(alpha = 1f - t), p0, p1, grosor.dp.toPx(), StrokeCap.Round)
        }
    }
}

/** Marca de verificación que se dibuja de un trazo (`t` de 0 a 1). */
@Composable
internal fun CheckDibujado(t: Float, modifier: Modifier = Modifier, color: Color = Color.White) {
    Canvas(modifier.size(24.dp)) {
        val p = Path().apply {
            moveTo(size.width * 0.18f, size.height * 0.52f)
            lineTo(size.width * 0.42f, size.height * 0.76f)
            lineTo(size.width * 0.84f, size.height * 0.26f)
        }
        val medida = PathMeasure().apply { setPath(p, false) }
        val parcial = Path()
        medida.getSegment(0f, medida.length * t.coerceIn(0f, 1f), parcial, true)
        drawPath(parcial, color, style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** Mini ecualizador de 3 barras (suena el fragmento de esta canción). */
@Composable
internal fun MiniEcualizador(modifier: Modifier = Modifier, color: Color = Acento) {
    val t = rememberInfiniteTransition(label = "ecualizador")
    val f by t.bucle(0f, (2 * Math.PI).toFloat(), 900, "eq", LinearEasing)
    Canvas(modifier.size(14.dp).semantics { contentDescription = "Sonando" }) {
        val w = size.width / 5f
        for (i in 0 until 3) {
            val alto = size.height * (0.35f + 0.65f * ((sin(f + i * 2.1f) + 1f) / 2f))
            drawRect(color, Offset(w * (i * 2), size.height - alto), androidx.compose.ui.geometry.Size(w, alto))
        }
    }
}
