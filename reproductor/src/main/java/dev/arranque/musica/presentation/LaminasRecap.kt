package dev.arranque.musica.presentation

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.arranque.musica.data.FotosArtistas
import dev.arranque.musica.domain.conMiles
import kotlinx.coroutines.delay

/*
 * Las piezas de las láminas del resumen: colores planos (nada de degradados), cifras y nombres que llenan el ancho, portadas
 * grandes y un solo adorno, los surcos de un disco.
 */

private val Tinta = Color(0xFF17110F)
private val Crema = Color(0xFFFFEFD6)
private val Violeta = Color(0xFF5636E8)
private val Lima = Color(0xFFD7FF3E)
private val Coral = Color(0xFFFF6242)
private val Rosa = Color(0xFFFF9FD0)
private val Cielo = Color(0xFF9CD8FF)
private val Bosque = Color(0xFF0C4F3C)
private val Noche = Color(0xFF17123F)

/** Los colores de una lámina: `tinta` es el del texto (siempre legible sobre `fondo`) y `tonos`, los de los dibujos. */
internal class Esquema(val fondo: Color, val tinta: Color, val tonos: List<Color>) {
    val suave: Color get() = tinta.copy(alpha = 0.74f)
    val a: Color get() = tonos[0]
    val b: Color get() = tonos[1 % tonos.size]
    val c: Color get() = tonos[2 % tonos.size]
    /** Si los iconos del sistema van oscuros. */
    val claro: Boolean get() = tinta == Tinta
}

internal object Esquemas {
    val portada = Esquema(Violeta, Crema, listOf(Coral, Lima, Rosa))
    val minutos = Esquema(Lima, Tinta, listOf(Violeta, Coral, Tinta))
    val quiz = Esquema(Tinta, Crema, listOf(Lima, Coral, Violeta))
    val canciones = Esquema(Tinta, Crema, listOf(Lima, Coral, Rosa))
    val artistas = Esquema(Coral, Tinta, listOf(Crema, Violeta, Lima))
    val album = Esquema(Crema, Tinta, listOf(Coral, Violeta, Tinta))
    val carrera = Esquema(Tinta, Crema, listOf(Lima, Coral, Cielo, Rosa, Crema))
    val generos = Esquema(Tinta, Crema, listOf(Lima, Rosa, Coral, Cielo, Crema))
    val epoca = Esquema(Rosa, Tinta, listOf(Violeta, Coral, Tinta))
    val momentos = Esquema(Noche, Crema, listOf(Lima, Violeta, Coral))
    val dias = Esquema(Crema, Tinta, listOf(Coral, Violeta, Tinta))
    val descubrimientos = Esquema(Bosque, Crema, listOf(Lima, Rosa, Coral))
    val calidad = Esquema(Cielo, Tinta, listOf(Violeta, Tinta, Crema))
    val personalidad = Esquema(Coral, Tinta, listOf(Violeta, Lima, Rosa))

    /** Los que se pueden elegir para la imagen que se comparte. */
    val finales = listOf(
        "Violeta" to portada,
        "Lima" to minutos,
        "Coral" to artistas,
        "Negro" to Esquema(Color.Black, Crema, listOf(Lima, Coral, Rosa)),
    )
}

internal val LocalEsquema = staticCompositionLocalOf { Esquemas.portada }

/** El sitio de una lámina: deja libres las barras del sistema, los controles de arriba y la firma de abajo. */
@Composable
internal fun Lamina(modifier: Modifier = Modifier, contenido: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxSize().systemBarsPadding().padding(start = 24.dp, end = 24.dp, top = 72.dp, bottom = 44.dp), content = contenido)

private val EstiloGigante = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.045).em, fontFeatureSettings = "tnum",
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))

/**
 * Texto tan grande como quepa en una línea del ancho disponible (hasta `maximo`). `medida` es el texto con el que se calcula
 * el tamaño: con un contador, el valor final, para que no cambie mientras cuenta.
 */
@Composable
internal fun Gigante(texto: String, modifier: Modifier = Modifier, maximo: TextUnit = 150.sp, minimo: TextUnit = 34.sp, color: Color = LocalEsquema.current.tinta, medida: String = texto, alinear: TextAlign = TextAlign.Start) {
    val medidor = rememberTextMeasurer()
    val densidad = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val ancho = constraints.maxWidth
        val tam = remember(medida, ancho, maximo, densidad) {
            val base = 100.sp
            val m = medidor.measure(medida, EstiloGigante.copy(fontSize = base), maxLines = 1, softWrap = false).size.width.coerceAtLeast(1)
            (100f * ancho / m * 0.985f).coerceIn(minimo.value, maximo.value).sp
        }
        // Al tamaño mínimo, un nombre muy largo pasa a dos líneas.
        val largo = tam.value <= minimo.value
        // Las cifras no tienen nada que cuelgue: sin ese hueco debajo.
        val cifra = medida.none { it.isLetter() }
        Text(
            texto,
            Modifier.fillMaxWidth().layout { m, c ->
                val p = m.measure(c)
                val sobra = if (cifra) (p.height * 0.09f).toInt() else 0
                layout(p.width, p.height - sobra * 2) { p.place(0, -sobra) }
            }.semantics { heading(); contentDescription = medida }, color = color, style = EstiloGigante,
            fontSize = tam, lineHeight = tam * (if (largo) 1.05f else 1.02f), maxLines = if (largo) 2 else 1, softWrap = largo, textAlign = alinear,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}

/** La cifra grande de una lámina, contando desde cero. */
@Composable
internal fun GiganteQueCuenta(objetivo: Long, modifier: Modifier = Modifier, maximo: TextUnit = 190.sp, color: Color = LocalEsquema.current.tinta, desde: Long = 0, duracion: Int = 1200, formato: (Long) -> String = ::conMiles, alTerminar: () -> Unit = {}) {
    val a = remember(objetivo) { Animatable(0f) }
    LaunchedEffect(objetivo) {
        delay(ms(RETRASO_ENTRADA).toLong())
        a.animateTo(1f, tween(ms(duracion), easing = EaseOutExpo))
        alTerminar()
    }
    Gigante(formato(desde + Math.round((objetivo - desde) * a.value.toDouble())), modifier, maximo, color = color, medida = formato(objetivo))
}

/** La frase que presenta la lámina. */
@Composable
internal fun Frase(texto: String, modifier: Modifier = Modifier, tam: TextUnit = 24.sp, color: Color = LocalEsquema.current.tinta) =
    Text(texto, modifier, color = color, fontSize = tam, lineHeight = tam * 1.18f, fontWeight = FontWeight.Bold, fontFamily = Manrope, letterSpacing = (-0.01).em)

@Composable
internal fun Nota(texto: String, modifier: Modifier = Modifier, tam: TextUnit = 16.sp, color: Color = LocalEsquema.current.suave) =
    Text(texto, modifier, color = color, fontSize = tam, lineHeight = tam * 1.35f, fontWeight = FontWeight.Medium)

/** Una cifra con su nombre debajo, para las filas de datos. */
@Composable
internal fun Dato(valor: String, nombre: String, modifier: Modifier = Modifier, tam: TextUnit = 32.sp) {
    val e = LocalEsquema.current
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(valor, color = e.tinta, fontSize = tam, lineHeight = tam * 1.05f, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope, style = Tnum, maxLines = 1, letterSpacing = (-0.03).em)
        Text(nombre, color = e.suave, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** Una imagen que llena su sitio; sin imagen, dos tonos y la inicial. */
@Composable
private fun Llena(b: Bitmap?, semilla: String, texto: String, descripcion: String?, modifier: Modifier) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val lado = minOf(maxWidth, maxHeight)
        if (b != null) Image(b.asImageBitmap(), descripcion, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else {
            val (fondo, letra) = remember(semilla) { TONOS_VACIO[Math.floorMod(semilla.hashCode(), TONOS_VACIO.size)] }
            Box(Modifier.fillMaxSize().background(fondo), contentAlignment = Alignment.Center) {
                Text(texto.trim().take(1).uppercase(), color = letra, fontSize = (lado.value * 0.5f / LocalDensity.current.fontScale).sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope)
            }
        }
    }
}

private val TONOS_VACIO = listOf(Violeta to Crema, Bosque to Lima, Rosa to Tinta, Cielo to Tinta, Lima to Tinta, Noche to Rosa)

/** La portada de una canción, a la resolución que haga falta (`lado`). */
@Composable
internal fun PortadaLamina(uri: String?, titulo: String, modifier: Modifier, lado: Int = 256) {
    val ctx = LocalContext.current.applicationContext
    val bmp by produceState(uri?.let { CachePortadas.enMemoria(it, lado) }, uri) {
        value = if (uri == null) null else CachePortadas.enMemoria(uri, lado) ?: CachePortadas.obtener(ctx, uri, lado)
    }
    Llena(bmp, uri ?: titulo, titulo, null, modifier)
}

/** La foto de un artista; sin foto, la portada de una canción suya (`respaldo`). */
@Composable
internal fun FotoLamina(nombre: String, modifier: Modifier, respaldo: String? = null, lado: Int = 256) {
    val ctx = LocalContext.current.applicationContext
    val activa = Ajustes.fotosArtistas
    val foto by produceState(FotosArtistas.enMemoria(nombre).takeIf { activa }, nombre, activa) { value = if (activa) FotosArtistas.obtener(ctx, nombre) else null }
    if (foto == null && respaldo != null) PortadaLamina(respaldo, nombre, modifier, lado) else Llena(foto, nombre, nombre, "Foto de $nombre", modifier)
}

/**
 * Los surcos de un disco: arcos gruesos y concéntricos que giran despacio, cada uno a su ritmo. `centro` y `radio` van en
 * partes del ancho y del alto; lo que se sale, se corta.
 */
@Composable
internal fun Surcos(centro: Offset, radio: Float, modifier: Modifier = Modifier, tonos: List<Color> = LocalEsquema.current.tonos, anillos: Int = 6, grosor: Float = 0.62f) {
    val t = rememberInfiniteTransition(label = "surcos")
    val fase by t.bucle(0f, 360f, 60_000, "surcos", LinearEasing, reposo = 40f)
    val entra = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(ms(RETRASO_ENTRADA).toLong()); entra.animateTo(1f, tween(ms(1300), easing = EaseOutExpo)) }
    Canvas(modifier.fillMaxSize()) {
        val c = Offset(size.width * centro.x, size.height * centro.y)
        val r = size.width * radio
        val paso = r / anillos
        for (k in 0 until anillos) {
            val rk = r - paso * (k + 0.5f)
            val giro = (if (k % 2 == 0) fase else -fase) * (1f + k * 0.35f) + k * 71f
            val largo = (130f + (k * 67) % 170) * entra.value
            drawArc(tonos[k % tonos.size], giro, largo, false, c - Offset(rk, rk), Size(rk * 2, rk * 2), style = Stroke(paso * grosor, cap = StrokeCap.Round))
        }
    }
}

/** Llena de 0 a 1 al entrar, tras `retraso`. */
@Composable
internal fun alEntrar(retraso: Int = 0, duracion: Int = 900): Animatable<Float, androidx.compose.animation.core.AnimationVector1D> {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(ms(RETRASO_ENTRADA + retraso).toLong()); a.animateTo(1f, tween(ms(duracion), easing = EaseOutQuint)) }
    return a
}
