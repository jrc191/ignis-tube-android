package dev.arranque.musica.intro

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import dev.arranque.musica.presentation.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.presentation.Ajustes
import dev.arranque.musica.presentation.Manrope
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.ms
import dev.arranque.musica.tube.Aperturas
import kotlinx.coroutines.launch

/**
 * El tutorial: lo principal del reproductor, con un móvil (o, en el PC, una ventana) en miniatura que hace cada gesto. Sale la primera vez,
 * después de la bienvenida, y se puede volver a ver desde Ajustes.
 */
object Tutorial {
    var visible by mutableStateOf(false)
        private set
    /** Es el de la primera vez (no el que se abre desde Ajustes). */
    internal var primeraVez = false
        private set

    fun abrir(primeraVez: Boolean = false) {
        this.primeraVez = primeraVez
        visible = true
    }

    internal fun cerrar() { visible = false }
}

/** Una página: qué se enseña, cómo se cuenta y su animación (`activa`: es la que está a la vista). */
internal class PaginaTutorial(val titulo: String, val texto: String, val demo: @Composable (activa: Boolean) -> Unit)

/** Las del móvil. Las del PC, con ventana, ratón y teclado, en [paginasPc]. */
private val paginasMovil = listOf(
    PaginaTutorial(
        "Busca y escucha", "En Explorar buscas en YouTube Music, sin cuenta. Escribe una canción o un artista, toca el resultado y empieza a sonar.",
        { DemoExplorar(it) },
    ),
    PaginaTutorial(
        "El mini reproductor", "Te acompaña por toda la app. Deslízalo a los lados para cambiar de canción, y hacia arriba (o tócalo) para abrir el reproductor.",
        { DemoMini(it) },
    ),
    PaginaTutorial(
        "Muévete por el reproductor", "Desliza hacia arriba para ver la letra, el artista y lo que viene después. Arrástralo hacia abajo para cerrarlo.",
        { DemoReproductor(it) },
    ),
    PaginaTutorial(
        "Sigue la letra", "Se abre con el botón de la letra. Si está sincronizada avanza sola: toca un verso y la canción salta a él.",
        { DemoLetra(it) },
    ),
    PaginaTutorial(
        "Llena tus listas", "Crea una lista y elige «Descubrir». Desliza a la derecha para añadir la canción, a la izquierda para descartarla y hacia arriba para saltarla.",
        { DemoListas(it) },
    ),
    PaginaTutorial(
        "Ajusta el sonido", "En el menú ⋮ del reproductor están el ecualizador, el temporizador de apagado y la transición con la siguiente canción.",
        { DemoSonido(it) },
    ),
    PaginaTutorial(
        "Ahora, a tu aire", "Siéntete libre de probarlo todo y de revisar los Ajustes: ahí cambias el estilo, la letra, el sonido, el vídeo y mucho más. También puedes volver a ver este tutorial.",
        { DemoAjustes(it) },
    ),
)

@Composable
internal fun PantallaTutorial(alTerminar: () -> Unit) {
    val paginas = if (dev.arranque.musica.tele.Tele.enPc) paginasPc else paginasMovil
    val estado = rememberPagerState { paginas.size }
    val ambito = rememberCoroutineScope()
    val ultima = estado.targetPage == paginas.lastIndex
    fun ir(i: Int) { ambito.launch { if (Ajustes.animaciones) estado.animateScrollToPage(i) else estado.scrollToPage(i) } }
    BackHandler { if (estado.currentPage > 0) ir(estado.currentPage - 1) else alTerminar() }

    BoxWithConstraints(
        // El fondo se queda con los toques: debajo está la app.
        Modifier.fillMaxSize().background(Paleta.Lienzo).pointerInput(Unit) { detectTapGestures { } }.safeDrawingPadding(),
    ) {
        val apaisado = maxWidth > maxHeight
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 12.dp), Arrangement.End, Alignment.CenterVertically) {
                if (!ultima) TextButton(alTerminar) { Text("Saltar", color = Paleta.TextoSec, fontSize = 15.sp) }
            }
            HorizontalPager(estado, Modifier.weight(1f).fillMaxWidth(), beyondViewportPageCount = 0) { i ->
                val p = paginas[i]
                val demo: @Composable (Modifier) -> Unit = { m -> Box(m.clearAndSetSemantics { }, contentAlignment = Alignment.Center) { p.demo(estado.settledPage == i) } }
                if (apaisado) Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    demo(Modifier.weight(if (dev.arranque.musica.tele.Tele.enPc) 1.4f else 1f).fillMaxHeight())
                    TextoPagina(p, Modifier.weight(1f).fillMaxHeight(), centrado = true)
                } else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    demo(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp))
                    TextoPagina(p, Modifier.fillMaxWidth().heightIn(min = 190.dp, max = 260.dp).padding(top = 20.dp), centrado = false)
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp).heightIn(min = 54.dp),
                Arrangement.SpaceBetween, Alignment.CenterVertically,
            ) {
                // En la última, en el sitio de los puntos (con todo no cabe en pantallas estrechas). Desde Ajustes sobra: ya se está en ellos.
                if (ultima && Tutorial.primeraVez) TextButton({ Aperturas.pantalla.value = Aperturas.Pantalla.AJUSTES; alTerminar() }) {
                    Text("Ver Ajustes", color = Paleta.Texto, fontSize = 16.sp)
                } else Puntos(paginas.size, estado.targetPage)
                Button(
                    { if (ultima) alTerminar() else ir(estado.currentPage + 1) }, Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Paleta.Primario, contentColor = Paleta.SobrePrimario),
                ) {
                    AnimatedContent(
                        if (!ultima) "Siguiente" else if (Tutorial.primeraVez) "Empezar" else "Listo", label = "boton-tutorial",
                        transitionSpec = { fadeIn(tween(ms(160))) togetherWith fadeOut(tween(ms(120))) },
                    ) { Text(it, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

/** Título y explicación. Con la letra muy grande se desliza. */
@Composable
private fun TextoPagina(p: PaginaTutorial, modifier: Modifier, centrado: Boolean) {
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
        if (centrado) Arrangement.Center else Arrangement.Top, Alignment.CenterHorizontally,
    ) {
        Text(
            p.titulo, Modifier.semantics { heading() }, color = Paleta.Texto, fontSize = 26.sp, lineHeight = 32.sp,
            fontWeight = FontWeight.ExtraBold, fontFamily = Manrope, textAlign = TextAlign.Center,
        )
        Text(p.texto, Modifier.widthIn(max = 440.dp).padding(top = 10.dp), color = Paleta.TextoSec, fontSize = 16.sp, lineHeight = 24.sp, textAlign = TextAlign.Center)
    }
}

/** Por qué página va: el punto de la actual se alarga. */
@Composable
private fun Puntos(cuantos: Int, actual: Int) {
    Row(
        Modifier.clearAndSetSemantics { contentDescription = "Página ${actual + 1} de $cuantos" },
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        repeat(cuantos) { i ->
            val ancho by animateDpAsState(if (i == actual) 20.dp else 7.dp, tween(ms(220)), label = "punto")
            Box(Modifier.size(ancho, 7.dp).clip(CircleShape).background(if (i == actual) Paleta.Primario else Paleta.Borde))
        }
    }
}
