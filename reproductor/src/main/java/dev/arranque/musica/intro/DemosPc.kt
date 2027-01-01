package dev.arranque.musica.intro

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Manrope
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.esCristal
import dev.arranque.musica.presentation.esEscena

/*
 * El tutorial del PC: una ventana en miniatura, con su puntero, su rueda y sus teclas. Las piezas y el reloj son los del móvil
 * (DemosTutorial.kt).
 */

internal val paginasPc = listOf(
    PaginaTutorial("Busca y escucha", "En Explorar (Ctrl + F) buscas en YouTube Music, sin cuenta. Escribe una canción o un artista, haz clic en el resultado y empieza a sonar.") { DemoExplorarPc(it) },
    PaginaTutorial("Siempre a mano", "Lo que suena te acompaña abajo. Haz clic en él para abrir el reproductor y pulsa Esc para volver. Con la barra espaciadora se pausa y sigue.") { DemoBarraPc(it) },
    PaginaTutorial("Muévete por el reproductor", "Baja con la rueda para ver la letra, el artista y lo que viene después. Ctrl + ← y → cambian de canción, y F11 lo pone a pantalla completa.") { DemoReproductorPc(it) },
    PaginaTutorial("Sigue la letra", "Se abre con el botón de la letra. Si está sincronizada avanza sola: haz clic en un verso y la canción salta a él.") { DemoLetraPc(it) },
    PaginaTutorial("Llena tus listas", "Crea una lista y elige «Descubrir». Arrastra a la derecha para añadir la canción, a la izquierda para descartarla y hacia arriba para saltarla, o usa los botones.") { DemoListasPc(it) },
    PaginaTutorial("Con tu móvil y tu tele", "Conéctalos en Ajustes → Tu móvil. Lo que suena en uno se ve y se maneja desde los demás, y el botón de salida pasa la música de uno a otro por donde iba.") { DemoAparatosPc(it) },
    PaginaTutorial("Ajusta el sonido", "En el menú ⋮ del reproductor están el ecualizador, el temporizador de apagado y la transición con la siguiente canción.") { DemoSonidoPc(it) },
    PaginaTutorial("Ahora, a tu aire", "En Ajustes cambias el estilo, la letra, el sonido, el vídeo y mucho más. Al cerrar la ventana la música sigue junto al reloj. Puedes volver a ver este tutorial cuando quieras.") { DemoAjustesPc(it) },
)

/** Lo que mide la ventana en miniatura, en sus propias unidades. */
private val ANCHO_PC = 460.dp
private val ALTO_PC = 290.dp
private val MARCO = 22.dp
private val RIEL = 50.dp

/** Escala el dibujo entero al hueco que haya; la letra del sistema no le afecta. */
@Composable
private fun Escena(contenido: @Composable BoxScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val d = LocalDensity.current
        val escala = minOf(maxHeight / (ALTO_PC + 10.dp), maxWidth / (ANCHO_PC + 10.dp)).coerceIn(0.2f, 2.2f)
        CompositionLocalProvider(LocalDensity provides Density(d.density * escala, 1f)) { Box(Modifier.size(ANCHO_PC, ALTO_PC), content = contenido) }
    }
}

/** La ventana: barra de título, pestañas a la izquierda (`elegida`; -1, sin ellas) y lo demás. */
@Composable
private fun Ventana(elegida: Int, modifier: Modifier = Modifier.fillMaxSize(), contenido: @Composable BoxScope.() -> Unit) {
    val forma = RoundedCornerShape(10.dp)
    Column(modifier.clip(forma).background(Paleta.Lienzo).background(Paleta.Superficie.copy(alpha = 0.45f)).border(1.5.dp, Paleta.Borde, forma)) {
        Row(Modifier.fillMaxWidth().height(MARCO).background(Paleta.Elevada).padding(start = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("♪", color = Paleta.Primario, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            TextoDemo("Ignis Tube", Modifier.weight(1f), tam = 9, color = Paleta.TextoSec)
            BotonesVentana()
        }
        Box(Modifier.fillMaxSize().clipToBounds()) {
            if (elegida >= 0) Column(Modifier.width(RIEL).fillMaxHeight(), Arrangement.spacedBy(20.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                listOf(Iconos.Inicio, Iconos.Buscar, Iconos.Biblioteca, Iconos.Ajustes).forEachIndexed { i, ic -> Icon(ic, null, Modifier.size(19.dp), tint = if (i == elegida) Paleta.Primario else Paleta.TextoSec) }
            }
            contenido()
        }
    }
}

@Composable
private fun BotonesVentana() {
    val color = Paleta.TextoSec
    Canvas(Modifier.size(84.dp, MARCO)) {
        val r = 3.5.dp.toPx(); val g = 1.dp.toPx(); val y = center.y
        fun x(i: Int) = size.width * (i + 0.5f) / 3
        drawLine(color, Offset(x(0) - r, y), Offset(x(0) + r, y), g)
        drawRect(color, Offset(x(1) - r, y - r), androidx.compose.ui.geometry.Size(2 * r, 2 * r), style = Stroke(g))
        drawLine(color, Offset(x(2) - r, y - r), Offset(x(2) + r, y + r), g); drawLine(color, Offset(x(2) - r, y + r), Offset(x(2) + r, y - r), g)
    }
}

private fun flecha() = Path().apply {
    moveTo(0f, 0f); lineTo(0f, 16.5f); lineTo(3.9f, 12.9f); lineTo(6.4f, 18.7f); lineTo(9f, 17.6f); lineTo(6.5f, 11.9f); lineTo(11.8f, 11.9f); close()
}

/** El puntero del ratón. `x` e `y`, en dp desde la esquina de la escena; `clic` (0-1) enseña la onda. */
@Composable
private fun Puntero(t: State<Float>, x: (Float) -> Float, y: (Float) -> Float, visto: (Float) -> Float = { 1f }, clic: (Float) -> Float) {
    val onda = Paleta.Primario
    val figura = remember { flecha() }
    Canvas(Modifier.fillMaxSize()) {
        val v = t.value
        val alfa = visto(v).coerceIn(0f, 1f)
        if (alfa <= 0f) return@Canvas
        val px = x(v).dp.toPx(); val py = y(v).dp.toPx(); val p = clic(v).coerceIn(0f, 1f)
        if (p > 0f) drawCircle(onda.copy(alpha = 0.5f * alfa * p), (6 + 13 * p).dp.toPx(), Offset(px, py))
        val e = 1.dp.toPx() * entre(1.05f, 0.92f, p)
        withTransform({ translate(px, py); scale(e, e, Offset.Zero) }) {
            drawPath(figura, Color.White, alpha = alfa)
            drawPath(figura, Color(0xFF15181D), alpha = alfa, style = Stroke(1.3f))
        }
    }
}

/** Unas teclas que aparecen y se hunden al pulsarlas. */
@Composable
private fun Teclas(t: State<Float>, teclas: List<String>, modifier: Modifier, visto: (Float) -> Float, pulsa: (Float) -> Float) {
    Row(modifier.graphicsLayer { alpha = visto(t.value).coerceIn(0f, 1f) }, Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
        teclas.forEach { n ->
            Box(Modifier.graphicsLayer { translationY = 3.dp.toPx() * pulsa(t.value).coerceIn(0f, 1f) }.clip(RoundedCornerShape(6.dp)).background(Color(0xFF0C0E11)).padding(bottom = 3.dp)) {
                Box(Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFFF1F3F5)).padding(horizontal = 10.dp, vertical = 5.dp)) { TextoDemo(n, tam = 12, color = Color(0xFF15181D), peso = FontWeight.Bold) }
            }
        }
    }
}

/** La barra de abajo con lo que suena. */
@Composable
private fun BoxScope.BarraPc(c: CancionDemo, modifier: Modifier = Modifier, pausada: Boolean = false) {
    Row(
        modifier.align(Alignment.BottomCenter).padding(start = RIEL + 4.dp, end = 8.dp, bottom = 8.dp).fillMaxWidth().height(44.dp).clip(RoundedCornerShape(radioPieza)).background(Paleta.Elevada).padding(horizontal = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PortadaDemo(c, Modifier.size(31.dp))
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            TextoDemo(c.titulo, color = Paleta.Primario)
            TextoDemo(c.artista, tam = 10, color = Paleta.TextoSec, peso = FontWeight.Normal)
        }
        Icon(Iconos.Anterior, null, Modifier.size(18.dp), tint = Paleta.Texto)
        Spacer(Modifier.width(9.dp))
        Box(Modifier.size(29.dp).clip(CircleShape).background(Paleta.Primario), contentAlignment = Alignment.Center) { Icon(if (pausada) Iconos.Reproducir else Iconos.Pausa, null, Modifier.size(17.dp), tint = Paleta.SobrePrimario) }
        Spacer(Modifier.width(9.dp))
        Icon(Iconos.Siguiente, null, Modifier.size(18.dp), tint = Paleta.Texto)
        Spacer(Modifier.width(5.dp))
    }
}

@Composable
private fun InicioPc() {
    Column(Modifier.fillMaxSize().padding(start = RIEL + 6.dp, top = 13.dp, end = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TituloDemo("Inicio")
        repeat(2) { f ->
            Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                repeat(4) { i ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PortadaDemo(CANCIONES[(f + i + 1) % 4], Modifier.size(87.dp))
                        Barra(if (i % 2 == 0) 62.dp else 46.dp)
                    }
                }
            }
        }
    }
}

/** El reproductor en horizontal: la portada a un lado y los mandos al otro. */
@Composable
private fun ReproductorPc(c: CancionDemo, modifier: Modifier = Modifier, letra: Boolean = false) {
    Row(
        modifier.fillMaxWidth().height(ALTO_PC - MARCO).background(Brush.horizontalGradient(listOf(lerp(c.b, Paleta.Lienzo, 0.2f), Paleta.Lienzo))).padding(14.dp),
        Arrangement.spacedBy(20.dp),
    ) {
        PortadaDemo(c, Modifier.size(238.dp))
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp, Alignment.End), Alignment.CenterVertically) {
                Icon(Iconos.Letra, null, Modifier.size(18.dp), tint = if (letra) Paleta.Primario else Paleta.Texto)
                Icon(Iconos.Altavoz, null, Modifier.size(18.dp), tint = Paleta.Texto)
                Puntitos(Paleta.Texto)
            }
            Spacer(Modifier.weight(1f))
            TextoDemo(c.titulo, tam = 17, peso = FontWeight.Bold)
            TextoDemo(c.artista, color = Paleta.TextoSec, peso = FontWeight.Normal)
            Spacer(Modifier.height(14.dp))
            ControlesDemo()
        }
    }
}

// ---------- 1. Buscar ----------

@Composable
private fun DemoExplorarPc(activa: Boolean) {
    val t = reloj(activa, 7600, reposo = 0.78f)
    val consulta = "Luces"
    val enExplorar by remember(t) { derivedStateOf { t.value > 0.14f } }
    val letras by remember(t) { derivedStateOf { (tramoLineal(t.value, 0.2f, 0.36f) * consulta.length).toInt() } }
    val suena by remember(t) { derivedStateOf { t.value > 0.68f } }
    Escena {
        Ventana(if (enExplorar) 1 else 0) {
            if (!enExplorar) InicioPc() else Column(Modifier.fillMaxSize().padding(start = RIEL + 6.dp, end = 12.dp, top = 13.dp)) {
                TituloDemo("Explorar")
                val forma = RoundedCornerShape(if (esEscena) 6.dp else 16.dp)
                Row(
                    Modifier.padding(top = 8.dp, bottom = 6.dp).fillMaxWidth().height(32.dp).clip(forma).background(Paleta.Elevada).border(1.5.dp, Paleta.Primario, forma).padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Iconos.Buscar, null, Modifier.size(15.dp), tint = Paleta.TextoSec)
                    Spacer(Modifier.width(7.dp))
                    TextoDemo(if (letras == 0) "Buscar en YouTube Music" else consulta.take(letras), color = if (letras == 0) Paleta.TextoSec else Paleta.Texto, peso = FontWeight.Normal)
                }
                CANCIONES.take(3).forEachIndexed { i, c ->
                    FilaDemo(
                        c, Modifier.graphicsLayer {
                            val q = avance(t.value, 0.38f + i * 0.03f, 0.45f + i * 0.03f)
                            alpha = q; translationY = (1 - q) * 12.dp.toPx()
                        },
                        colorTitulo = if (i == 0 && suena) Paleta.Primario else Paleta.Texto,
                    )
                }
            }
            BarraPc(CANCIONES[0], Modifier.graphicsLayer { val q = avance(t.value, 0.69f, 0.76f); alpha = q; translationY = (1 - q) * 40.dp.toPx() })
        }
        Teclas(t, listOf("Ctrl", "F"), Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp), visto = { presencia(it, 0.03f, 0.24f) }, pulsa = { presencia(it, 0.1f, 0.18f) })
        Puntero(t, x = { entre(350f, 150f, avance(it, 0.5f, 0.62f)) }, y = { entre(240f, 121f, avance(it, 0.5f, 0.62f)) }, visto = { presencia(it, 0.46f, 0.95f) }, clic = { presencia(it, 0.63f, 0.7f) })
    }
}

// ---------- 2. Lo que suena ----------

@Composable
private fun DemoBarraPc(activa: Boolean) {
    val t = reloj(activa, 8600, reposo = 0.36f)
    val pausada by remember(t) { derivedStateOf { t.value in 0.74f..0.88f } }
    Escena {
        Ventana(0) {
            InicioPc()
            BarraPc(CANCIONES[1], pausada = pausada)
            // Un clic lo abre y Esc lo cierra.
            Box(Modifier.fillMaxSize().graphicsLayer {
                val v = t.value
                translationY = size.height * (1 - avance(v, 0.2f, 0.3f) * (1 - avance(v, 0.52f, 0.62f)))
            }) { ReproductorPc(CANCIONES[1]) }
        }
        Teclas(t, listOf("Esc"), Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp), visto = { presencia(it, 0.42f, 0.6f) }, pulsa = { presencia(it, 0.49f, 0.56f) })
        Teclas(t, listOf("        Espacio        "), Modifier.align(Alignment.Center), visto = { presencia(it, 0.66f, 0.95f) }, pulsa = { presencia(it, 0.72f, 0.77f) + presencia(it, 0.86f, 0.91f) })
        Puntero(t, x = { entre(330f, 190f, avance(it, 0.04f, 0.14f)) }, y = { entre(130f, 262f, avance(it, 0.04f, 0.14f)) }, visto = { presencia(it, 0.01f, 0.4f) }, clic = { presencia(it, 0.15f, 0.22f) })
    }
}

// ---------- 3. Reproductor ----------

@Composable
private fun DemoReproductorPc(activa: Boolean) {
    val t = reloj(activa, 9000, reposo = 0.34f)
    Escena {
        Ventana(-1) {
            @Composable fun tira(c: CancionDemo, modifier: Modifier) = Column(Modifier.fillMaxWidth().sinLimiteDeAlto().then(modifier)) {
                ReproductorPc(c)
                Row(Modifier.fillMaxWidth().background(Paleta.Lienzo).padding(12.dp), Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) { TarjetaDemo("Letra", c.b) { listOf(110.dp, 86.dp, 98.dp, 74.dp).forEach { Barra(it, alto = 7.dp, color = Color.White.copy(alpha = 0.75f)) } } }
                    Box(Modifier.weight(1f)) { TarjetaDemo("A continuación", Paleta.Elevada) { FilaDemo(CANCIONES[3]); FilaDemo(CANCIONES[1]) } }
                }
            }
            tira(CANCIONES[2], Modifier.graphicsLayer {
                val v = t.value
                translationY = -150.dp.toPx() * (avance(v, 0.12f, 0.18f) + avance(v, 0.2f, 0.26f)) / 2 * (1 - avance(v, 0.44f, 0.54f))
                translationX = -size.width * avance(v, 0.7f, 0.78f); alpha = 1 - avance(v, 0.71f, 0.78f) * (1 - avance(v, 0.98f, 1f))
            })
            tira(CANCIONES[0], Modifier.graphicsLayer { val q = avance(t.value, 0.7f, 0.78f); translationX = size.width * (1 - q); alpha = q * (1 - avance(t.value, 0.97f, 1f)) })
        }
        Raton(t, Modifier.offset(300.dp, 150.dp), visto = { presencia(it, 0.05f, 0.56f) }) { v -> tramoLineal(v, 0.12f, 0.26f) * 3 - tramoLineal(v, 0.44f, 0.54f) * 3 }
        Teclas(t, listOf("Ctrl", "→"), Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp), visto = { presencia(it, 0.6f, 0.92f) }, pulsa = { presencia(it, 0.68f, 0.76f) })
    }
}

/** Un ratón cuya rueda gira: `giro`, en vueltas de sus rayas. */
@Composable
private fun Raton(t: State<Float>, modifier: Modifier, visto: (Float) -> Float, giro: (Float) -> Float) {
    val acento = Paleta.Primario
    Canvas(modifier.size(44.dp, 66.dp).graphicsLayer { alpha = visto(t.value).coerceIn(0f, 1f) }) {
        val r = androidx.compose.ui.geometry.CornerRadius(size.width / 2)
        drawRoundRect(Color(0xFFF1F3F5), cornerRadius = r)
        drawRoundRect(Color(0xFF15181D), cornerRadius = r, style = Stroke(1.5.dp.toPx()))
        drawLine(Color(0xFF15181D), Offset(0f, size.height * 0.42f), Offset(size.width, size.height * 0.42f), 1.dp.toPx())
        val w = 11.dp.toPx(); val h = 20.dp.toPx(); val x = center.x - w / 2; val y = size.height * 0.12f
        drawRoundRect(acento, Offset(x, y), androidx.compose.ui.geometry.Size(w, h), androidx.compose.ui.geometry.CornerRadius(w / 2))
        val fase = ((giro(t.value) % 1f) + 1f) % 1f
        repeat(3) { i ->
            val q = (i + fase) / 3f
            drawLine(Color.White.copy(alpha = 1 - 2 * kotlin.math.abs(q - 0.5f)), Offset(x + w * 0.22f, y + h * q), Offset(x + w * 0.78f, y + h * q), 1.6.dp.toPx())
        }
    }
}

// ---------- 4. Letra ----------

@Composable
private fun DemoLetraPc(activa: Boolean) {
    val t = reloj(activa, 7000, reposo = 0.68f)
    /** El verso que suena: avanza solo y, al pulsar el quinto, salta a él. */
    fun verso(v: Float) = when { v < 0.18f -> 0; v < 0.36f -> 1; v < 0.6f -> 2; v < 0.84f -> 4; else -> 5 }
    val actual by remember(t) { derivedStateOf { verso(t.value) } }
    val c = CANCIONES[0]
    Escena {
        Ventana(-1) {
            Row(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(lerp(c.b, Color.Black, 0.2f), lerp(c.b, Color.Black, 0.7f)))).padding(14.dp), Arrangement.spacedBy(20.dp)) {
                Column(Modifier.width(150.dp).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                    PortadaDemo(c, Modifier.size(150.dp))
                    Spacer(Modifier.height(9.dp))
                    TextoDemo(c.titulo, tam = 14, color = Color.White, peso = FontWeight.Bold)
                    TextoDemo(c.artista, tam = 10, color = Color.White.copy(alpha = 0.7f), peso = FontWeight.Normal)
                }
                Column(Modifier.weight(1f)) {
                    VERSOS.forEachIndexed { i, texto ->
                        val tinte by androidx.compose.animation.animateColorAsState(
                            Color.White.copy(alpha = if (i == actual) 1f else if (i < actual) 0.55f else 0.35f), androidx.compose.animation.core.tween(260), label = "verso",
                        )
                        Text(texto, Modifier.height(40.dp), color = tinte, fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, maxLines = 1)
                    }
                }
            }
        }
        // El quinto verso: 36 de marco y margen, y 40 por verso.
        Puntero(t, x = { entre(420f, 270f, avance(it, 0.44f, 0.55f)) }, y = { entre(270f, 208f, avance(it, 0.44f, 0.55f)) }, visto = { presencia(it, 0.4f, 0.8f) }, clic = { presencia(it, 0.57f, 0.65f) })
    }
}

// ---------- 5. Descubrir ----------

@Composable
private fun DemoListasPc(activa: Boolean) {
    val t = reloj(activa, 8200, reposo = 0.21f)
    val anadidas by remember(t) { derivedStateOf { if (t.value > 0.26f) 1 else 0 } }
    val inicios = floatArrayOf(0.08f, 0.38f, 0.68f)
    fun fuera(i: Int, v: Float) = 0.3f * avance(v, inicios[i], inicios[i] + 0.1f) + 0.7f * avance(v, inicios[i] + 0.15f, inicios[i] + 0.22f)
    Escena {
        Ventana(2) {
            Row(Modifier.fillMaxWidth().padding(start = RIEL + 6.dp, end = 14.dp, top = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                TituloDemo("Descubrir")
                Row(Modifier.clip(CircleShape).background(Paleta.ContenedorPrimario).padding(horizontal = 9.dp, vertical = 4.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                    Icon(Iconos.Corazon, null, Modifier.size(12.dp), tint = Paleta.Primario)
                    TextoDemo("$anadidas", color = Paleta.Primario, peso = FontWeight.Bold)
                }
            }
            Box(Modifier.align(Alignment.TopCenter).padding(start = RIEL, top = 40.dp).size(168.dp)) {
                for (i in 3 downTo 0) Box(Modifier.fillMaxSize().graphicsLayer {
                    val v = t.value
                    if (i < 3) {
                        val q = fuera(i, v)
                        when (i) {
                            0 -> { translationX = size.width * 1.5f * q; rotationZ = 14f * q }
                            1 -> { translationX = -size.width * 1.5f * q; rotationZ = -14f * q }
                            else -> translationY = -size.height * 1.6f * q
                        }
                        alpha = 1 - avance(q, 0.6f, 1f)
                    }
                    val e = entre(0.92f, 1f, if (i == 0) 1f else fuera(i - 1, v))
                    scaleX = e; scaleY = e
                    if (i > 1 && fuera(i - 2, v) < 1f) alpha = 0f
                }.clip(RoundedCornerShape(if (esEscena) 10.dp else 20.dp)).background(Paleta.Elevada)) {
                    val c = CANCIONES[(i + 1) % 4]
                    PortadaDemo(c, Modifier.fillMaxSize(), radio = 0.dp)
                    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)))).padding(12.dp)) {
                        TextoDemo(c.titulo, tam = 15, color = Color.White, peso = FontWeight.Bold)
                        TextoDemo(c.artista, color = Color.White.copy(alpha = 0.8f), peso = FontWeight.Normal)
                    }
                    if (i < 3) Sello(
                        listOf("Añadir", "Descartar", "Saltar")[i], if (i == 0) Paleta.Primario else if (i == 1) Paleta.ErrorFuerte else Color(0xFF3A4252),
                        Modifier.align(if (i == 0) Alignment.TopStart else if (i == 1) Alignment.TopEnd else Alignment.Center).padding(12.dp).graphicsLayer { alpha = (fuera(i, t.value) * 5f).coerceIn(0f, 1f) },
                    )
                }
            }
            Row(Modifier.align(Alignment.BottomCenter).padding(start = RIEL, bottom = 12.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
                listOf(Iconos.Cerrar to Paleta.Error, Iconos.Arriba to Paleta.TextoSec, Iconos.Corazon to Paleta.Primario).forEach { (ic, color) ->
                    Box(Modifier.size(34.dp).clip(CircleShape).background(Paleta.Elevada), contentAlignment = Alignment.Center) { Icon(ic, null, Modifier.size(17.dp), tint = color) }
                }
            }
        }
        Puntero(
            t,
            x = { v -> if (v < 0.33f) entre(255f, 331f, avance(v, 0.08f, 0.18f)) else if (v < 0.63f) entre(255f, 179f, avance(v, 0.38f, 0.48f)) else 255f },
            y = { v -> if (v < 0.63f) 150f else entre(180f, 99f, avance(v, 0.68f, 0.78f)) },
            visto = { presencia(it, 0.02f, 0.28f) + presencia(it, 0.33f, 0.58f) + presencia(it, 0.63f, 0.88f) },
            clic = { presencia(it, 0.05f, 0.24f) + presencia(it, 0.35f, 0.54f) + presencia(it, 0.65f, 0.84f) },
        )
    }
}

// ---------- 6. Los demás aparatos ----------

@Composable
private fun DemoAparatosPc(activa: Boolean) {
    val t = reloj(activa, 7800, reposo = 0.75f)
    val enPc by remember(t) { derivedStateOf { t.value in 0.5f..0.97f } }
    val c = CANCIONES[3]
    Escena {
        Ventana(0, Modifier.align(Alignment.CenterStart).size(318.dp, 250.dp)) {
            Column(Modifier.fillMaxSize().padding(start = RIEL + 6.dp, top = 12.dp, end = 10.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                TituloDemo("Inicio")
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) { repeat(3) { PortadaDemo(CANCIONES[it], Modifier.size(56.dp)) } }
                // Dónde se escucha: se elige aquí mismo.
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(radioPieza)).background(Paleta.Elevada).padding(horizontal = 10.dp, vertical = 5.dp)) {
                    FilaAparato(Iconos.Altavoz, "Este PC", enPc)
                    FilaAparato(Iconos.Biblioteca, "Tu móvil", !enPc)
                }
            }
            BarraPc(c)
        }
        Column(
            Modifier.align(Alignment.CenterEnd).size(118.dp, 214.dp).clip(RoundedCornerShape(18.dp)).background(Paleta.Lienzo).background(Paleta.Superficie.copy(alpha = 0.6f)).border(1.5.dp, Paleta.Borde, RoundedCornerShape(18.dp)).padding(12.dp),
        ) {
            Spacer(Modifier.height(10.dp))
            PortadaDemo(c, Modifier.size(94.dp))
            Spacer(Modifier.height(9.dp))
            TextoDemo(c.titulo, peso = FontWeight.Bold)
            TextoDemo(if (enPc) "Suena en el PC" else "Suena aquí", tam = 9, color = Paleta.Primario)
            Spacer(Modifier.height(8.dp))
            Icon(Iconos.Pausa, null, Modifier.align(Alignment.CenterHorizontally).size(26.dp), tint = Paleta.Texto)
        }
        // La música cruza de uno a otro.
        val nota = Paleta.Primario
        Canvas(Modifier.fillMaxSize()) {
            val v = t.value
            val q = if (v < 0.9f) avance(v, 0.46f, 0.62f) else 0f
            if (q <= 0f || q >= 1f) return@Canvas
            repeat(3) { i ->
                val r = (q * 1.4f - i * 0.2f).coerceIn(0f, 1f)
                if (r > 0f && r < 1f) drawCircle(nota.copy(alpha = 1 - kotlin.math.abs(r - 0.5f)), (5 - i).dp.toPx(), Offset(entre(400f, 200f, r).dp.toPx(), (entre(130f, 236f, r) - 46f * kotlin.math.sin(r * 3.14f)).dp.toPx()))
            }
        }
        Puntero(t, x = { entre(270f, 120f, avance(it, 0.2f, 0.36f)) }, y = { entre(110f, 168f, avance(it, 0.2f, 0.36f)) }, visto = { presencia(it, 0.12f, 0.95f) }, clic = { presencia(it, 0.41f, 0.49f) })
    }
}

@Composable
private fun FilaAparato(icono: androidx.compose.ui.graphics.vector.ImageVector, nombre: String, suena: Boolean) =
    Row(Modifier.fillMaxWidth().height(23.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        val color = if (suena) Paleta.Primario else Paleta.TextoSec
        Icon(icono, null, Modifier.size(14.dp), tint = color)
        TextoDemo(nombre, Modifier.weight(1f), tam = 11, color = if (suena) Paleta.Primario else Paleta.Texto)
        if (suena) TextoDemo("Suena aquí", tam = 9, color = color)
    }

// ---------- 7. Sonido ----------

@Composable
private fun DemoSonidoPc(activa: Boolean) {
    val t = reloj(activa, 7600, reposo = 0.75f)
    val pulsada by remember(t) { derivedStateOf { t.value in 0.42f..0.56f } }
    Escena {
        Ventana(-1) {
            ReproductorPc(CANCIONES[3])
            Panel(Modifier.align(Alignment.TopEnd).padding(top = 40.dp, end = 12.dp).width(196.dp).graphicsLayer { val v = t.value; val q = avance(v, 0.2f, 0.27f) * (1 - avance(v, 0.5f, 0.56f)); alpha = q; translationY = -8.dp.toPx() * (1 - q) }) {
                FilaMenu(Iconos.Ecualizador, "Ecualizador", pulsada)
                FilaMenu(Iconos.Reloj, "Temporizador")
                FilaMenu(Iconos.Orden, "Transición")
            }
            Panel(Modifier.align(Alignment.Center).width(300.dp).graphicsLayer { val v = t.value; val q = avance(v, 0.56f, 0.63f) * (1 - avance(v, 0.94f, 0.99f)); alpha = q; scaleX = entre(0.95f, 1f, q); scaleY = scaleX }) {
                TextoDemo("Ecualizador", tam = 14, peso = FontWeight.Bold)
                Bandas(t)
            }
        }
        Puntero(t, x = { entre(entre(330f, 433f, avance(it, 0.04f, 0.14f)), 310f, avance(it, 0.29f, 0.39f)) }, y = { entre(entre(170f, 47f, avance(it, 0.04f, 0.14f)), 92f, avance(it, 0.29f, 0.39f)) }, visto = { presencia(it, 0.01f, 0.64f) }, clic = { presencia(it, 0.15f, 0.22f) + presencia(it, 0.42f, 0.5f) })
    }
}

@Composable
private fun Panel(modifier: Modifier, contenido: @Composable () -> Unit) =
    Column(modifier.clip(RoundedCornerShape(if (esEscena) 8.dp else if (esCristal) 18.dp else 14.dp)).background(Paleta.Elevada).border(1.dp, Paleta.Borde, RoundedCornerShape(if (esEscena) 8.dp else if (esCristal) 18.dp else 14.dp)).padding(10.dp)) { contenido() }

// ---------- 8. Ajustes ----------

@Composable
private fun DemoAjustesPc(activa: Boolean) {
    val t = reloj(activa, 7600, reposo = 0.4f)
    val estilo by remember(t) { derivedStateOf { if (t.value < 0.24f) 0 else if (t.value < 0.5f) 1 else 2 } }
    val seguir by remember(t) { derivedStateOf { t.value > 0.76f } }
    val colores = listOf(Color(0xFF1ED760), Color(0xFF7FD0FF), Color(0xFF0A84FF))
    Escena {
        Ventana(3) {
            Column(Modifier.fillMaxSize().padding(start = RIEL + 6.dp, end = 14.dp, top = 13.dp)) {
                TituloDemo("Ajustes")
                Row(Modifier.padding(top = 10.dp, bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
                    listOf("Escena", "Material", "Cristal").forEachIndexed { i, n ->
                        val radio = listOf(4.dp, 10.dp, 16.dp)[i]
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(radio)).background(Paleta.Elevada).border(1.5.dp, if (i == estilo) colores[i] else Color.Transparent, RoundedCornerShape(radio)).padding(9.dp),
                            Arrangement.spacedBy(6.dp),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                PortadaDemo(CANCIONES[i], Modifier.size(26.dp), radio = radio * 0.6f)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { Barra(48.dp, alto = 4.dp); Barra(34.dp, alto = 4.dp, color = colores[i]) }
                            }
                            TextoDemo(n, tam = 11, color = if (i == estilo) Paleta.Texto else Paleta.TextoSec)
                        }
                    }
                }
                FilaAjusteDemo(Iconos.Paleta, "Color de acento ${dev.arranque.musica.tele.Tele.delSistema}", true)
                FilaAjusteDemo(Iconos.Letra, "Letra en el título de la ventana", seguir)
                FilaAjusteDemo(Iconos.Cerrar, "Parar al cerrar la ventana", false)
            }
        }
        Puntero(
            t,
            x = { v -> entre(entre(entre(300f, 250f, avance(v, 0.08f, 0.18f)), 382f, avance(v, 0.34f, 0.44f)), 428f, avance(v, 0.6f, 0.7f)) },
            y = { v -> entre(entre(250f, 100f, avance(v, 0.08f, 0.18f)), 208f, avance(v, 0.6f, 0.7f)) },
            visto = { presencia(it, 0.04f, 0.93f) },
            clic = { presencia(it, 0.2f, 0.27f) + presencia(it, 0.46f, 0.53f) + presencia(it, 0.72f, 0.79f) },
        )
    }
}
