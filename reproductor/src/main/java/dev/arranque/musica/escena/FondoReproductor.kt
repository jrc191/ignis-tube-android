package dev.arranque.musica.escena

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.Franjas
import dev.arranque.musica.domain.FranjasVideo
import dev.arranque.musica.domain.ReglasVideo
import dev.arranque.musica.presentation.PortadaLlena
import dev.arranque.musica.presentation.ReproductorViewModel
import dev.arranque.musica.tube.imagenApaisada
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/**
 * Fondo del reproductor del estilo Escena: la portada de la canción a pantalla completa y, encima, su videoclip en cuanto
 * se ve de verdad. Sin videoclip (o si YouTube no lo da) queda la portada.
 */
@Composable
fun FondoReproductor(c: Cancion, e: EstadoReproductor, rep: ReproductorViewModel, videoclip: String?) {
    Box(Modifier.fillMaxSize().clipToBounds()) {
        PortadaLlena(c.uri, Modifier.fillMaxSize(), lado = 900)
        CapaVideoclip(c, e, rep, videoclip)
    }
}

/** Solo el videoclip, transparente mientras no se ve: cada estilo lo pone en su sitio. */
@Composable
fun CapaVideoclip(c: Cancion, e: EstadoReproductor, rep: ReproductorViewModel, videoclip: String?, modifier: Modifier = Modifier, alVerse: (Boolean) -> Unit = {}) {
    if (videoclip != null) androidx.compose.runtime.key(videoclip) {
        // Algunos «vídeos» son una imagen quieta con el audio: se sabe comparando sus fotogramas, y entonces no se ponen.
        // De paso se miden sus franjas negras, para que el vídeo llene su sitio sin ellas.
        var franjas by remember { mutableStateOf(Franjas.NINGUNA) }
        val conMovimiento by produceState(false) {
            val fotogramas = coroutineScope { ReglasVideo.fotogramas(videoclip).map { async { imagenApaisada(it) } }.awaitAll() }.filterNotNull()
            franjas = withContext(Dispatchers.Default) { FranjasVideo.medir(fotogramas.map { puntos(it, 320, 180) }, 320, 180) }
            value = !withContext(Dispatchers.Default) { ReglasVideo.imagenFija(fotogramas.map { puntos(it, 16, 9) }) }
            if (!value) EstadoVideo.texto = "El vídeo de «${c.titulo}» es una imagen fija: queda la portada"
        }
        if (conMovimiento) VideoFondo(videoclip, c, e.reproduciendo, e.duracionMs, e.velocidad, { rep.refrescar(); rep.estado.value.posicionMs }, modifier, franjas, alVerse)
    }
}

/** El brillo de la imagen en `ancho` × `alto` puntos, para comparar fotogramas y medir franjas. */
private fun puntos(b: Bitmap, ancho: Int, alto: Int): IntArray {
    val m = Bitmap.createScaledBitmap(b, ancho, alto, true)
    val px = IntArray(ancho * alto)
    m.getPixels(px, 0, ancho, 0, 0, ancho, alto)
    return IntArray(px.size) { (android.graphics.Color.red(px[it]) + android.graphics.Color.green(px[it]) + android.graphics.Color.blue(px[it])) / 3 }
}
