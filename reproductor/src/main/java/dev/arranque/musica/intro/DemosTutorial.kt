package dev.arranque.musica.intro

import android.animation.ValueAnimator
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.presentation.Ajustes
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Manrope
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.bucle
import dev.arranque.musica.presentation.esCristal
import dev.arranque.musica.presentation.esEscena
import kotlin.math.PI
import kotlin.math.sin

/*
 * Las animaciones del tutorial. Cada una es un móvil en miniatura, con los colores y las formas del estilo elegido, y un dedo
 * que hace el gesto. Todo sale de un único reloj de 0 a 1 que se repite: se lee al dibujar, sin recomponer. Con las animaciones
 * apagadas (en la app o en Android) se queda en el momento que mejor lo cuenta.
 */

/** Lo que mide el móvil en miniatura, en sus propias unidades: se escala entero al hueco que haya. */
private val ANCHO = 236.dp
private val ALTO = 420.dp

internal class CancionDemo(val titulo: String, val artista: String, val a: Color, val b: Color)

/** Canciones inventadas. */
internal val CANCIONES = listOf(
    CancionDemo("Luces de marzo", "Las Farolas", Color(0xFFFF7A59), Color(0xFF7A2E8E)),
    CancionDemo("Marea baja", "Nora Vidal", Color(0xFF2EC4B6), Color(0xFF16425B)),
    CancionDemo("Kilómetro 12", "Autovía Sur", Color(0xFFFFC145), Color(0xFFD1495B)),
    CancionDemo("Azotea", "Bruma", Color(0xFF7B8CFF), Color(0xFF2B1B5A)),
)

internal val radioPieza: Dp get() = if (esEscena) 6.dp else if (esCristal) 18.dp else 12.dp
private val radioPortada: Dp get() = if (esEscena) 4.dp else if (esCristal) 14.dp else 10.dp

/** El reloj de una animación. Parado si no es la página que se ve; `reposo`, el momento que se enseña sin animaciones. */
@Composable
internal fun reloj(activa: Boolean, duracion: Int, reposo: Float): State<Float> {
    val quieto = remember { !Ajustes.animaciones || !ValueAnimator.areAnimatorsEnabled() }
    if (quieto) return remember { mutableFloatStateOf(reposo) }
    if (!activa) return remember { mutableFloatStateOf(0f) }
    return rememberInfiniteTransition(label = "tutorial").bucle(0f, 1f, duracion, "reloj", LinearEasing)
}

/** Cuánto se ha hecho (0-1, con suavidad) de lo que pasa entre `a` y `b`. */
internal fun avance(t: Float, a: Float, b: Float): Float = FastOutSlowInEasing.transform(((t - a) / (b - a)).coerceIn(0f, 1f))
internal fun entre(a: Float, b: Float, q: Float) = a + (b - a) * q
/** Aparece en `a`, se queda y se va en `b`. */
internal fun presencia(t: Float, a: Float, b: Float, borde: Float = 0.03f) = avance(t, a, a + borde) * (1 - avance(t, b - borde, b))

@Composable
private fun Movil(contenido: @Composable BoxScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val d = LocalDensity.current
        val escala = minOf(maxHeight / ALTO, maxWidth / ANCHO).coerceIn(0.2f, 1.6f)
        // Escalando la densidad (y no la capa) el texto se dibuja nítido. El tamaño de letra del sistema no le afecta: es un dibujo.
        CompositionLocalProvider(LocalDensity provides Density(d.density * escala, 1f)) {
            val forma = RoundedCornerShape(30.dp)
            Box(
                Modifier.size(ANCHO, ALTO).clip(forma).background(Paleta.Lienzo).background(Paleta.Superficie.copy(alpha = 0.6f))
                    .border(2.dp, Paleta.Borde, forma).padding(2.dp).clip(RoundedCornerShape(28.dp)),
                content = contenido,
            )
        }
    }
}

/** El dedo. `x` e `y`, en dp desde la esquina del móvil; `pulsa` (0-1) lo encoge y enseña la onda. */
@Composable
private fun Dedo(t: State<Float>, x: (Float) -> Float, y: (Float) -> Float, visto: (Float) -> Float, pulsa: (Float) -> Float) {
    val borde = if (Paleta.datos.oscuro) Color.Black else Color.White
    val relleno = if (Paleta.datos.oscuro) Color.White else Color(0xFF20262E)
    val onda = Paleta.Primario
    Canvas(Modifier.fillMaxSize()) {
        val v = t.value
        val alfa = visto(v)
        if (alfa <= 0f) return@Canvas
        val c = Offset(x(v).dp.toPx(), y(v).dp.toPx())
        val p = pulsa(v)
        if (p > 0f) drawCircle(onda.copy(alpha = 0.45f * alfa * p), (14 + 12 * p).dp.toPx(), c)
        val r = entre(14f, 11.5f, p).dp.toPx()
        drawCircle(borde.copy(alpha = 0.25f * alfa), r + 2.dp.toPx(), c)
        drawCircle(relleno.copy(alpha = 0.88f * alfa), r, c)
    }
}

@Composable
internal fun PortadaDemo(c: CancionDemo, modifier: Modifier, radio: Dp = radioPortada) {
    Canvas(modifier.clip(RoundedCornerShape(radio))) {
        drawRect(Brush.linearGradient(listOf(c.a, c.b), Offset.Zero, Offset(size.width, size.height)))
        drawCircle(Color.White.copy(alpha = 0.22f), size.minDimension * 0.3f, Offset(size.width * 0.68f, size.height * 0.36f))
        drawCircle(c.b.copy(alpha = 0.55f), size.minDimension * 0.42f, Offset(size.width * 0.24f, size.height * 0.92f))
    }
}

@Composable
internal fun Barra(ancho: Dp, modifier: Modifier = Modifier, alto: Dp = 6.dp, color: Color = Paleta.Borde) =
    Box(modifier.size(ancho, alto).clip(CircleShape).background(color))

@Composable
internal fun TextoDemo(texto: String, modifier: Modifier = Modifier, tam: Int = 12, color: Color = Paleta.Texto, peso: FontWeight = FontWeight.SemiBold) =
    Text(texto, modifier, color = color, fontSize = tam.sp, lineHeight = (tam * 1.3f).sp, fontWeight = peso, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
internal fun TituloDemo(texto: String, modifier: Modifier = Modifier) =
    Text(texto, modifier, color = Paleta.Texto, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope)

@Composable
internal fun FilaDemo(c: CancionDemo, modifier: Modifier = Modifier, colorTitulo: Color = Paleta.Texto) {
    Row(modifier.fillMaxWidth().height(46.dp), verticalAlignment = Alignment.CenterVertically) {
        PortadaDemo(c, Modifier.size(34.dp))
        Spacer(Modifier.width(9.dp))
        Column {
            TextoDemo(c.titulo, color = colorTitulo)
            TextoDemo(c.artista, tam = 10, color = Paleta.TextoSec, peso = FontWeight.Normal)
        }
    }
}

/** La pantalla de Inicio, de fondo. */
@Composable
private fun InicioDemo() {
    Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TituloDemo("Inicio")
        repeat(2) { f ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(2) { i ->
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PortadaDemo(CANCIONES[(f * 2 + i + 1) % 4], Modifier.fillMaxWidth().aspectRatio(1.05f))
                        Barra(if (i == 0) 62.dp else 48.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniDemo(c: CancionDemo, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        PortadaDemo(c, Modifier.size(34.dp))
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            TextoDemo(c.titulo)
            TextoDemo(c.artista, tam = 10, color = Paleta.TextoSec, peso = FontWeight.Normal)
        }
        Icon(Iconos.Pausa, null, Modifier.size(20.dp), tint = Paleta.Texto)
        Spacer(Modifier.width(4.dp))
    }
}

/** La tarjeta del mini reproductor, sobre la barra de pestañas. */
@Composable
private fun BoxScope.MarcoMini(modifier: Modifier = Modifier, contenido: @Composable BoxScope.() -> Unit) {
    Box(
        modifier.align(Alignment.BottomCenter).padding(start = 8.dp, end = 8.dp, bottom = 46.dp).fillMaxWidth().height(50.dp)
            .clip(RoundedCornerShape(radioPieza)).background(Paleta.Elevada),
    ) {
        contenido()
        Box(Modifier.fillMaxWidth(0.4f).height(2.dp).background(Paleta.Primario))
    }
}

@Composable
private fun BoxScope.PestanasDemo(elegida: Int) {
    Row(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(42.dp).background(Paleta.Superficie).padding(horizontal = 14.dp),
        Arrangement.SpaceBetween, Alignment.CenterVertically,
    ) {
        listOf(Iconos.Inicio, Iconos.Buscar, Iconos.Biblioteca, Iconos.Ajustes).forEachIndexed { i, ic ->
            Icon(ic, null, Modifier.size(20.dp), tint = if (i == elegida) Paleta.Primario else Paleta.TextoSec)
        }
    }
}

@Composable
internal fun ControlesDemo(modifier: Modifier = Modifier, progreso: (() -> Float)? = null) {
    val via = Paleta.Borde
    val lleno = Paleta.Primario
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().height(10.dp)) {
            val q = progreso?.invoke() ?: 0.4f
            val g = 3.dp.toPx()
            drawRoundRect(via, Offset(0f, center.y - g / 2), Size(size.width, g), CornerRadius(g))
            drawRoundRect(lleno, Offset(0f, center.y - g / 2), Size(size.width * q, g), CornerRadius(g))
            drawCircle(lleno, 4.5.dp.toPx(), Offset(size.width * q, center.y))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Iconos.Anterior, null, Modifier.size(26.dp), tint = Paleta.Texto)
            Box(Modifier.size(44.dp).clip(CircleShape).background(Paleta.Primario), contentAlignment = Alignment.Center) {
                Icon(Iconos.Pausa, null, Modifier.size(24.dp), tint = Paleta.SobrePrimario)
            }
            Icon(Iconos.Siguiente, null, Modifier.size(26.dp), tint = Paleta.Texto)
        }
    }
}

/** El reproductor completo. */
@Composable
private fun ReproductorDemo(c: CancionDemo, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().height(ALTO).background(Brush.verticalGradient(listOf(lerp(c.b, Paleta.Lienzo, 0.35f), Paleta.Lienzo))).padding(horizontal = 18.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Icon(Iconos.Abajo, null, Modifier.size(20.dp), tint = Color.White)
            Puntitos(Color.White)
        }
        PortadaDemo(c, Modifier.fillMaxWidth().aspectRatio(1f))
        Spacer(Modifier.height(14.dp))
        TextoDemo(c.titulo, tam = 16, peso = FontWeight.Bold)
        TextoDemo(c.artista, color = Paleta.TextoSec, peso = FontWeight.Normal)
        Spacer(Modifier.height(10.dp))
        ControlesDemo()
    }
}

/** El botón ⋮. */
@Composable
internal fun Puntitos(color: Color) = Column(Modifier.size(20.dp), Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
    repeat(3) { Box(Modifier.size(3.5.dp).clip(CircleShape).background(color)) }
}

// ---------- 1. Buscar ----------

@Composable
internal fun DemoExplorar(activa: Boolean) {
    val t = reloj(activa, 6400, reposo = 0.75f)
    val consulta = "Luces"
    val letras by remember(t) { derivedStateOf { (tramoLineal(t.value, 0.08f, 0.3f) * consulta.length).toInt() } }
    val suena by remember(t) { derivedStateOf { t.value > 0.66f } }
    Movil {
        Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 22.dp)) {
            TituloDemo("Explorar")
            Row(
                Modifier.padding(top = 10.dp).fillMaxWidth().height(36.dp).clip(RoundedCornerShape(if (esEscena) 6.dp else 18.dp)).background(Paleta.Elevada).padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Iconos.Buscar, null, Modifier.size(17.dp), tint = Paleta.TextoSec)
                Spacer(Modifier.width(7.dp))
                TextoDemo(if (letras == 0) "Canciones, artistas…" else consulta.take(letras), color = if (letras == 0) Paleta.TextoSec else Paleta.Texto, peso = FontWeight.Normal)
            }
            Spacer(Modifier.height(10.dp))
            CANCIONES.forEachIndexed { i, c ->
                FilaDemo(
                    c, Modifier.graphicsLayer {
                        val q = avance(t.value, 0.32f + i * 0.03f, 0.4f + i * 0.03f) * (1 - avance(t.value, 0.96f, 1f))
                        alpha = q
                        translationY = (1 - q) * 14.dp.toPx()
                    },
                    colorTitulo = if (i == 0 && suena) Paleta.Primario else Paleta.Texto,
                )
            }
        }
        MarcoMini(Modifier.graphicsLayer {
            val q = avance(t.value, 0.68f, 0.76f) * (1 - avance(t.value, 0.96f, 1f))
            alpha = q
            translationY = (1 - q) * 40.dp.toPx()
        }) { MiniDemo(CANCIONES[0]) }
        PestanasDemo(1)
        Dedo(
            t, x = { entre(190f, 120f, avance(it, 0.48f, 0.6f)) }, y = { entre(300f, 127f, avance(it, 0.48f, 0.6f)) },
            visto = { presencia(it, 0.46f, 0.78f) }, pulsa = { presencia(it, 0.62f, 0.7f) },
        )
    }
}

internal fun tramoLineal(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)

// ---------- 2. Mini reproductor ----------

@Composable
internal fun DemoMini(activa: Boolean) {
    val t = reloj(activa, 7200, reposo = 0.17f)
    Movil {
        InicioDemo()
        MarcoMini(Modifier.graphicsLayer { translationY = -14.dp.toPx() * avance(t.value, 0.56f, 0.64f) * (1 - avance(t.value, 0.9f, 0.91f)) }) {
            // Hacia la izquierda: la que suena se va y entra la siguiente.
            MiniDemo(CANCIONES[0], Modifier.graphicsLayer {
                val v = t.value
                translationX = -size.width * avance(v, 0.12f, 0.3f)
                alpha = 1 - avance(v, 0.18f, 0.28f)
            })
            MiniDemo(CANCIONES[1], Modifier.graphicsLayer {
                val v = t.value
                translationX = size.width * (1 - avance(v, 0.16f, 0.34f))
                alpha = avance(v, 0.2f, 0.3f)
            })
        }
        PestanasDemo(0)
        // Hacia arriba: se abre el reproductor.
        ReproductorDemo(CANCIONES[1], Modifier.graphicsLayer {
            val v = t.value
            translationY = size.height * (1 - avance(v, 0.6f, 0.74f))
            alpha = if (v < 0.6f) 0f else 1 - avance(v, 0.95f, 1f)
        })
        Dedo(
            t,
            x = { if (it < 0.45f) entre(178f, 62f, avance(it, 0.12f, 0.28f)) else 118f },
            y = { if (it < 0.45f) 347f else entre(347f, 190f, avance(it, 0.56f, 0.7f)) },
            visto = { presencia(it, 0.05f, 0.34f) + presencia(it, 0.48f, 0.76f) },
            pulsa = { presencia(it, 0.09f, 0.3f) + presencia(it, 0.52f, 0.72f) },
        )
    }
}

// ---------- 3. Reproductor ----------

@Composable
internal fun DemoReproductor(activa: Boolean) {
    val t = reloj(activa, 8000, reposo = 0.34f)
    Movil {
        InicioDemo()
        PestanasDemo(0)
        Box(Modifier.fillMaxSize().graphicsLayer {
            val v = t.value
            // Se cierra hacia abajo y, al empezar otra vez, ya está puesto.
            translationY = size.height * avance(v, 0.7f, 0.86f) * (1 - avance(v, 0.96f, 1f))
            val q = avance(v, 0.68f, 0.8f) * (1 - avance(v, 0.96f, 1f))
            shape = RoundedCornerShape((26 * q).dp)
            clip = true
        }.background(Paleta.Lienzo)) {
            // Una sola tira, más alta que la pantalla: el reproductor y lo que hay debajo.
            Column(
                Modifier.fillMaxWidth().align(Alignment.TopCenter).sinLimiteDeAlto().graphicsLayer {
                    val v = t.value
                    translationY = -270.dp.toPx() * avance(v, 0.12f, 0.28f) * (1 - avance(v, 0.46f, 0.6f))
                },
            ) {
                ReproductorDemo(CANCIONES[2], Modifier.height(ALTO - 8.dp))
                Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    TarjetaDemo("Letra", CANCIONES[2].b) {
                        listOf(150.dp, 120.dp, 138.dp).forEach { Barra(it, alto = 7.dp, color = Color.White.copy(alpha = 0.75f)) }
                    }
                    TarjetaDemo("Artista", Paleta.Elevada) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PortadaDemo(CANCIONES[3], Modifier.size(34.dp), radio = 17.dp)
                            Spacer(Modifier.width(9.dp))
                            TextoDemo(CANCIONES[2].artista)
                        }
                    }
                    TarjetaDemo("A continuación", Paleta.Elevada) { FilaDemo(CANCIONES[0]) }
                }
            }
        }
        Dedo(
            t, x = { 118f },
            y = { if (it < 0.42f) entre(330f, 130f, avance(it, 0.12f, 0.26f)) else if (it < 0.64f) entre(140f, 320f, avance(it, 0.46f, 0.58f)) else entre(110f, 340f, avance(it, 0.7f, 0.84f)) },
            visto = { presencia(it, 0.05f, 0.33f) + presencia(it, 0.4f, 0.625f) + presencia(it, 0.645f, 0.9f) },
            pulsa = { presencia(it, 0.09f, 0.29f) + presencia(it, 0.43f, 0.6f) + presencia(it, 0.67f, 0.86f) },
        )
    }
}

/** Deja que el contenido mida lo que necesite aunque no quepa, pegado arriba. */
internal fun Modifier.sinLimiteDeAlto() = layout { m, r ->
    val p = m.measure(r.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    layout(p.width, r.maxHeight) { p.place(0, 0) }
}

@Composable
internal fun TarjetaDemo(titulo: String, color: Color, contenido: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(radioPieza)).background(color).padding(11.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TextoDemo(titulo, color = if (color == Paleta.Elevada) Paleta.Texto else Color.White, peso = FontWeight.Bold)
        contenido()
    }
}

// ---------- 4. Letra ----------

internal val VERSOS = listOf("Se encienden las luces", "y la calle respira", "marzo llega sin prisa", "a dormir en tu esquina", "si la noche se alarga", "que nos lleve la brisa")

@Composable
internal fun DemoLetra(activa: Boolean) {
    val t = reloj(activa, 7000, reposo = 0.68f)
    /** El verso que suena: avanza solo y, al tocar el quinto, salta a él. */
    fun verso(v: Float) = when { v < 0.18f -> 0; v < 0.36f -> 1; v < 0.6f -> 2; v < 0.84f -> 4; else -> 5 }
    val actual by remember(t) { derivedStateOf { verso(t.value) } }
    val c = CANCIONES[0]
    Movil {
        Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(lerp(c.b, Color.Black, 0.2f), lerp(c.b, Color.Black, 0.7f)))).padding(horizontal = 16.dp)) {
            Row(Modifier.padding(top = 22.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                PortadaDemo(c, Modifier.size(34.dp))
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    TextoDemo(c.titulo, color = Color.White)
                    TextoDemo(c.artista, tam = 10, color = Color.White.copy(alpha = 0.7f), peso = FontWeight.Normal)
                }
                Icon(Iconos.Letra, null, Modifier.size(20.dp), tint = Paleta.Primario)
            }
            VERSOS.forEachIndexed { i, texto ->
                val tinte by androidx.compose.animation.animateColorAsState(
                    Color.White.copy(alpha = if (i == actual) 1f else if (i < actual) 0.55f else 0.35f), androidx.compose.animation.core.tween(260), label = "verso",
                )
                Text(texto, Modifier.height(38.dp), color = tinte, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, maxLines = 1)
            }
            Spacer(Modifier.weight(1f))
            ControlesDemo(Modifier.padding(bottom = 18.dp)) {
                val v = t.value
                if (v < 0.6f) entre(0.12f, 0.3f, v / 0.6f) else entre(0.58f, 0.7f, (v - 0.6f) / 0.4f)
            }
        }
        // El quinto verso: 72 de cabecera y 38 por verso.
        Dedo(
            t, x = { entre(190f, 110f, avance(it, 0.44f, 0.55f)) }, y = { entre(320f, 236f, avance(it, 0.44f, 0.55f)) },
            visto = { presencia(it, 0.42f, 0.72f) }, pulsa = { presencia(it, 0.57f, 0.65f) },
        )
    }
}

// ---------- 5. Descubrir ----------

@Composable
internal fun DemoListas(activa: Boolean) {
    val t = reloj(activa, 8200, reposo = 0.21f)
    val anadidas by remember(t) { derivedStateOf { if (t.value > 0.26f) 1 else 0 } }
    /** Cuándo empieza a arrastrarse cada tarjeta: la primera a la derecha, la segunda a la izquierda y la tercera hacia arriba. */
    val inicios = floatArrayOf(0.08f, 0.38f, 0.68f)
    /** Lo que ha salido (0-1): sigue al dedo un trozo, da tiempo a leer el sello y, al soltarla, vuela. */
    fun fuera(i: Int, v: Float) = 0.3f * avance(v, inicios[i], inicios[i] + 0.1f) + 0.7f * avance(v, inicios[i] + 0.15f, inicios[i] + 0.22f)
    Movil {
        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                TituloDemo("Descubrir")
                Row(
                    Modifier.clip(CircleShape).background(Paleta.ContenedorPrimario).padding(horizontal = 9.dp, vertical = 4.dp),
                    Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
                ) {
                    Icon(Iconos.Corazon, null, Modifier.size(12.dp), tint = Paleta.Primario)
                    TextoDemo("$anadidas", color = Paleta.Primario, peso = FontWeight.Bold)
                }
            }
            Box(Modifier.fillMaxWidth().height(262.dp)) {
                for (i in 3 downTo 0) {
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        val v = t.value
                        if (i < 3) {
                            val q = fuera(i, v)
                            when (i) {
                                0 -> { translationX = size.width * 1.3f * q; rotationZ = 16f * q }
                                1 -> { translationX = -size.width * 1.3f * q; rotationZ = -16f * q }
                                else -> translationY = -size.height * 1.4f * q
                            }
                        }
                        // Las de detrás, algo más pequeñas hasta que les toca.
                        val delante = if (i == 0) 1f else fuera(i - 1, v)
                        val e = entre(0.92f, 1f, delante)
                        scaleX = e; scaleY = e
                        alpha = if (i > 1 && fuera(i - 2, v) < 1f) 0f else 1f
                    }.clip(RoundedCornerShape(if (esEscena) 10.dp else 22.dp)).background(Paleta.Elevada)) {
                        val c = CANCIONES[(i + 1) % 4]
                        PortadaDemo(c, Modifier.fillMaxSize(), radio = 0.dp)
                        Column(
                            Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)))).padding(14.dp),
                        ) {
                            TextoDemo(c.titulo, tam = 16, color = Color.White, peso = FontWeight.Bold)
                            TextoDemo(c.artista, color = Color.White.copy(alpha = 0.8f), peso = FontWeight.Normal)
                        }
                        if (i < 3) Sello(
                            listOf("Añadir", "Descartar", "Saltar")[i], if (i == 0) Paleta.Primario else if (i == 1) Paleta.ErrorFuerte else Color(0xFF3A4252),
                            Modifier.align(if (i == 0) Alignment.TopStart else if (i == 1) Alignment.TopEnd else Alignment.BottomCenter).padding(14.dp)
                                .graphicsLayer { alpha = (fuera(i, t.value) * 5f).coerceIn(0f, 1f) },
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                listOf(Iconos.Cerrar to Paleta.Error, Iconos.Arriba to Paleta.TextoSec, Iconos.Corazon to Paleta.Primario).forEach { (ic, color) ->
                    Box(Modifier.size(40.dp).clip(CircleShape).background(Paleta.Elevada), contentAlignment = Alignment.Center) { Icon(ic, null, Modifier.size(20.dp), tint = color) }
                }
            }
        }
        Dedo(
            t,
            x = { v -> if (v < 0.33f) entre(90f, 171f, avance(v, 0.08f, 0.18f)) else if (v < 0.63f) entre(146f, 65f, avance(v, 0.38f, 0.48f)) else 118f },
            y = { v -> if (v < 0.63f) 220f else entre(260f, 150f, avance(v, 0.68f, 0.78f)) },
            visto = { presencia(it, 0.02f, 0.28f) + presencia(it, 0.33f, 0.58f) + presencia(it, 0.63f, 0.88f) },
            pulsa = { presencia(it, 0.05f, 0.24f) + presencia(it, 0.35f, 0.54f) + presencia(it, 0.65f, 0.84f) },
        )
    }
}

@Composable
internal fun Sello(texto: String, color: Color, modifier: Modifier) =
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(color).padding(horizontal = 10.dp, vertical = 5.dp)) {
        TextoDemo(texto, color = if (color == Paleta.Primario) Paleta.SobrePrimario else Color.White, peso = FontWeight.Bold)
    }

// ---------- 6. Sonido ----------

@Composable
internal fun DemoSonido(activa: Boolean) {
    val t = reloj(activa, 7600, reposo = 0.36f)
    val pulsada by remember(t) { derivedStateOf { t.value in 0.44f..0.56f } }
    Movil {
        ReproductorDemo(CANCIONES[3])
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0.55f * avance(t.value, 0.17f, 0.25f) * (1 - avance(t.value, 0.93f, 0.99f)) }.background(Color.Black))
        Hoja(Modifier.graphicsLayer {
            val v = t.value
            translationY = size.height * (1 - avance(v, 0.17f, 0.28f) * (1 - avance(v, 0.5f, 0.58f)))
        }) {
            FilaMenu(Iconos.Ecualizador, "Ecualizador", pulsada)
            FilaMenu(Iconos.Reloj, "Temporizador de apagado")
            FilaMenu(Iconos.Orden, "Transición con la siguiente")
        }
        Hoja(Modifier.graphicsLayer {
            val v = t.value
            translationY = size.height * (1 - avance(v, 0.56f, 0.66f) * (1 - avance(v, 0.93f, 0.99f)))
        }) {
            TextoDemo("Ecualizador", tam = 14, peso = FontWeight.Bold)
            Bandas(t)
        }
        Dedo(
            t, x = { entre(207f, 92f, avance(it, 0.3f, 0.42f)) }, y = { entre(32f, 289f, avance(it, 0.3f, 0.42f)) },
            visto = { presencia(it, 0.05f, 0.56f) }, pulsa = { presencia(it, 0.11f, 0.19f) + presencia(it, 0.44f, 0.52f) },
        )
    }
}

@Composable
private fun BoxScope.Hoja(modifier: Modifier, contenido: @Composable () -> Unit) {
    val r = if (esEscena) 12.dp else 24.dp
    Column(
        modifier.align(Alignment.BottomCenter).fillMaxWidth().height(176.dp).clip(RoundedCornerShape(topStart = r, topEnd = r)).background(Paleta.Elevada).padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Barra(30.dp, Modifier.align(Alignment.CenterHorizontally), alto = 4.dp)
        Spacer(Modifier.height(10.dp))
        contenido()
    }
}

@Composable
internal fun FilaMenu(icono: ImageVector, texto: String, pulsada: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(radioPieza)).background(if (pulsada) Paleta.Primario.copy(alpha = 0.18f) else Color.Transparent).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icono, null, Modifier.size(19.dp), tint = if (pulsada) Paleta.Primario else Paleta.TextoSec)
        Spacer(Modifier.width(11.dp))
        TextoDemo(texto)
    }
}

/** Las bandas del ecualizador, que suben y bajan hasta quedarse en su sitio. */
@Composable
internal fun Bandas(t: State<Float>) {
    val via = Paleta.Borde
    val lleno = Paleta.Primario
    Canvas(Modifier.fillMaxWidth().padding(top = 12.dp).height(96.dp)) {
        val final = floatArrayOf(0.78f, 0.62f, 0.4f, 0.48f, 0.66f, 0.82f)
        val paso = size.width / final.size
        val g = 4.dp.toPx()
        final.forEachIndexed { i, f ->
            val q = avance(t.value, 0.64f + i * 0.02f, 0.78f + i * 0.02f)
            val alto = entre(0.5f, f, q) + 0.05f * sin(t.value * 14 * PI.toFloat() + i) * q
            val x = paso * (i + 0.5f)
            drawRoundRect(via, Offset(x - g / 2, 0f), Size(g, size.height), CornerRadius(g))
            drawRoundRect(lleno, Offset(x - g / 2, size.height * (1 - alto)), Size(g, size.height * alto), CornerRadius(g))
            drawCircle(lleno, 7.dp.toPx(), Offset(x, size.height * (1 - alto)))
        }
    }
}

// ---------- 7. Ajustes ----------

@Composable
internal fun DemoAjustes(activa: Boolean) {
    val t = reloj(activa, 7200, reposo = 0.3f)
    // Los tres estilos, uno detrás de otro, sobre una muestra que cambia de forma y de color.
    val estilo by remember(t) { derivedStateOf { if (t.value < 0.24f || t.value > 0.95f) 0 else if (t.value < 0.5f) 1 else 2 } }
    val vibracion by remember(t) { derivedStateOf { t.value in 0.74f..0.98f } }
    val color by androidx.compose.animation.animateColorAsState(listOf(Color(0xFF1ED760), Color(0xFF76F265), Color(0xFF0A84FF))[estilo], label = "estilo-color")
    val radio by androidx.compose.animation.core.animateDpAsState(listOf(6.dp, 16.dp, 28.dp)[estilo], label = "estilo-radio")
    Movil {
        Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 22.dp)) {
            TituloDemo("Ajustes")
            TextoDemo("Estilo de la aplicación", Modifier.padding(top = 12.dp, bottom = 8.dp), color = Paleta.TextoSec)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Escena", "Material", "Cristal").forEachIndexed { i, n ->
                    Box(
                        Modifier.weight(1f).height(30.dp).clip(CircleShape).background(if (i == estilo) color else Paleta.Elevada), contentAlignment = Alignment.Center,
                    ) { TextoDemo(n, tam = 11, color = if (i != estilo) Paleta.Texto else if (i == 2) Color.White else Color.Black) }
                }
            }
            Row(
                Modifier.padding(top = 12.dp, bottom = 14.dp).fillMaxWidth().height(66.dp).clip(RoundedCornerShape(radio)).background(Paleta.Elevada).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PortadaDemo(CANCIONES[1], Modifier.size(42.dp), radio = radio * 0.6f)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextoDemo(CANCIONES[1].titulo)
                    Barra(70.dp, alto = 4.dp, color = color)
                }
                Box(Modifier.size(32.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
                    Icon(Iconos.Reproducir, null, Modifier.size(19.dp), tint = if (estilo == 2) Color.White else Color.Black)
                }
            }
            FilaAjusteDemo(Iconos.Vibracion, "Vibración", vibracion)
            FilaAjusteDemo(Iconos.Desenfoque, "Controles transparentes", false)
            FilaAjusteDemo(Iconos.Paleta, "Animaciones", true)
        }
        PestanasDemo(3)
        // De chip en chip y, al final, al interruptor de la vibración.
        Dedo(
            t,
            x = { v -> entre(entre(entre(170f, 118f, avance(v, 0.1f, 0.2f)), 190f, avance(v, 0.36f, 0.46f)), 206f, avance(v, 0.58f, 0.7f)) },
            y = { v -> entre(entre(250f, 96f, avance(v, 0.1f, 0.2f)), 227f, avance(v, 0.58f, 0.7f)) },
            visto = { presencia(it, 0.08f, 0.86f) },
            pulsa = { presencia(it, 0.21f, 0.28f) + presencia(it, 0.47f, 0.54f) + presencia(it, 0.71f, 0.78f) },
        )
    }
}

@Composable
internal fun FilaAjusteDemo(icono: ImageVector, texto: String, encendido: Boolean) {
    val q by androidx.compose.animation.core.animateFloatAsState(if (encendido) 1f else 0f, label = "interruptor")
    val apagado = Paleta.Borde
    val lleno = Paleta.Primario
    Row(Modifier.fillMaxWidth().height(42.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icono, null, Modifier.size(19.dp), tint = Paleta.TextoSec)
        Spacer(Modifier.width(11.dp))
        TextoDemo(texto, Modifier.weight(1f))
        Canvas(Modifier.size(34.dp, 19.dp)) {
            drawRoundRect(lerp(apagado, lleno, q), cornerRadius = CornerRadius(size.height / 2))
            drawCircle(Color.White, size.height * 0.36f, Offset(entre(size.height / 2, size.width - size.height / 2, q), center.y))
        }
    }
}
