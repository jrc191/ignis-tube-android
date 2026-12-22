package dev.arranque.musica.escena

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import dev.arranque.musica.domain.ArtistaEnLinea
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.ReglasVideo
import dev.arranque.musica.presentation.Animacion
import dev.arranque.musica.presentation.PortadaLlena
import dev.arranque.musica.presentation.ReproductorViewModel
import dev.arranque.musica.tube.ImagenLlena
import dev.arranque.musica.tube.imagenApaisada
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Lo que dura cada escena del videoclip en pantalla. */
private const val ESCENA_MS = 7_000
private const val FUNDIDO_MS = 1_200

/**
 * Fondo del reproductor del estilo Escena, de abajo arriba: la foto del artista (o la portada), que cambia con cada
 * canción; las escenas de su videoclip pasando despacio; y el videoclip en marcha en cuanto llega. Cada capa tapa a la
 * de debajo solo cuando ya tiene imagen, así que siempre hay algo que ver.
 */
@Composable
fun FondoReproductor(c: Cancion, e: EstadoReproductor, rep: ReproductorViewModel, artista: ArtistaEnLinea?, videoclip: String?) {
    Box(Modifier.fillMaxSize().clipToBounds()) {
        val foto = artista?.banner ?: artista?.foto
        // La portada va siempre debajo: mientras llega la foto se ve la canción de ahora, no la anterior.
        PortadaLlena(c.uri, Modifier.fillMaxSize(), lado = 900)
        if (foto != null) Crossfade(foto, animationSpec = tween(500), label = "foto-fondo") { f -> ImagenLlena(f, esBanner = f == artista?.banner) }
        if (videoclip != null) androidx.compose.runtime.key(videoclip) {
            val escenas = remember { mutableStateListOf<Bitmap>() }
            // Null mientras no se sabe si es un vídeo de verdad o la portada quieta con el audio (entonces, ni escenas ni vídeo).
            var valido by remember { mutableStateOf<Boolean?>(null) }
            LaunchedEffect(Unit) {
                val todas = coroutineScope { ReglasVideo.escenas(videoclip).map { async { imagenApaisada(it) } }.awaitAll() }.filterNotNull()
                valido = !withContext(Dispatchers.Default) { ReglasVideo.imagenFija(todas.takeLast(3).map(::puntos)) }
                if (valido == true) escenas += todas else EstadoVideo.texto = "El vídeo de «${c.titulo}» es una imagen fija: queda la foto"
            }
            if (valido == true) {
                EscenasVideoclip(escenas, e.reproduciendo)
                VideoFondo(videoclip, c.titulo, e.reproduciendo, e.duracionMs, { rep.posicion.value })
            }
        }
    }
}

/** El brillo de la imagen en 16×9 puntos, para comparar escenas. */
private fun puntos(b: Bitmap): IntArray {
    val m = Bitmap.createScaledBitmap(b, 16, 9, true)
    val px = IntArray(16 * 9)
    m.getPixels(px, 0, 16, 0, 0, 16, 9)
    return IntArray(px.size) { (android.graphics.Color.red(px[it]) + android.graphics.Color.green(px[it]) + android.graphics.Color.blue(px[it])) / 3 }
}

/**
 * Los fotogramas del videoclip a pantalla completa: cada uno se acerca despacio y se funde con el siguiente. En pausa (o
 * con la animación del fondo apagada) se quedan quietos.
 */
@Composable
private fun EscenasVideoclip(escenas: List<Bitmap>, enMarcha: Boolean) {
    if (escenas.isEmpty()) return
    var n by remember { mutableIntStateOf(0) }
    val movimiento = enMarcha && Animacion.FONDO_REPRODUCTOR.activa
    LaunchedEffect(movimiento, escenas.size) {
        if (movimiento && escenas.size > 1) while (true) { delay(ESCENA_MS.toLong()); n++ }
    }
    Crossfade(n, animationSpec = tween(FUNDIDO_MS), label = "escenas-videoclip") { i ->
        val zoom = remember { Animatable(0f) }
        LaunchedEffect(movimiento) {
            if (movimiento) zoom.animateTo(1f, tween(((1f - zoom.value) * (ESCENA_MS + FUNDIDO_MS)).toInt().coerceAtLeast(1), easing = LinearEasing))
        }
        Image(
            escenas[i % escenas.size].asImageBitmap(), null,
            Modifier.fillMaxSize().graphicsLayer {
                // Unas se acercan y otras se alejan, derivando un poco a los lados.
                val p = if (i % 2 == 0) zoom.value else 1f - zoom.value
                val s = 1.06f + 0.12f * p
                scaleX = s; scaleY = s
                translationX = size.width * 0.025f * (if (i % 4 < 2) p else -p)
            },
            contentScale = ContentScale.Crop,
        )
    }
}
