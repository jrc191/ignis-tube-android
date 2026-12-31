package dev.arranque.musica.compartir

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import dev.arranque.musica.presentation.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.CalidadVideo
import dev.arranque.musica.domain.TrozoVideo
import dev.arranque.musica.domain.VideoEnDisco
import dev.arranque.musica.domain.formatearTiempo
import dev.arranque.musica.enlinea.YouTubeMusic
import dev.arranque.musica.presentation.Paleta
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.util.concurrent.atomic.AtomicLong

/** Cómo va el vídeo de la tarjeta: `archivo` cuando está listo; `fallo` si no se ha podido hacer. */
class EstadoVideoTarjeta(val progreso: Float = 0f, val archivo: File? = null, val fallo: String? = null) {
    val acabado get() = archivo != null || fallo != null
}

/**
 * El videoclip que se baja para la tarjeta. Dura lo que la hoja de compartir, así que al elegir otro trozo no se empieza de cero,
 * y solo llega hasta donde haga falta ([pedirHasta]).
 */
class DescargaTarjeta(ctx: Context, private val videoclip: String) : Closeable {
    internal val bruto: File = File.createTempFile("videoclip", ".tmp", ctx.cacheDir)
    internal val video = VideoEnDisco(bruto)
    private val meta = AtomicLong()
    @Volatile internal var error: Exception? = null
        private set
    /** Ya no llegará más: está entero, se ha cortado o ha fallado. */
    @Volatile internal var acabada = false
        private set

    fun pedirHasta(ms: Long) { meta.updateAndGet { maxOf(it, ms) } }

    fun tiene(hastaMs: Long) = video.hastaMs >= hastaMs || acabada

    /** Baja mientras no se cancele. Llamar una vez. */
    suspend fun descargar() = withContext(Dispatchers.IO) {
        try {
            // Mientras falte lo pedido, como si se fuera viendo justo por detrás de lo que llega; luego, parado: no se baja de más.
            YouTubeMusic.descargarVideo(videoclip, video, CalidadVideo.BASE) {
                (if (video.hastaMs < meta.get()) video.hastaMs - 5_000 else meta.get() - TrozoVideo.DURACION_MS).coerceAtLeast(0)
            }
            video.terminar(entero = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e
            video.terminar(entero = false)
        } finally {
            acabada = true
        }
    }

    override fun close() = video.close()
}

/**
 * La barra para elegir el trozo: el vídeo entero a lo largo y, encima, la ventana que se comparte. Se arrastra, se toca donde
 * se quiera o se afina de segundo en segundo.
 */
@Composable
internal fun SelectorTrozo(inicioMs: Long, totalMs: Long, modifier: Modifier = Modifier, alMover: (Long) -> Unit) {
    val inicio = TrozoVideo.inicio(inicioMs, totalMs)
    val dura = TrozoVideo.dura(totalMs)
    val actual by rememberUpdatedState(inicio)
    val mover by rememberUpdatedState(alMover)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(12.dp)).background(Paleta.Tonal)
                .semantics {
                    contentDescription = "Parte del vídeo que se comparte"
                    stateDescription = "De ${formatearTiempo(inicio)} a ${formatearTiempo(inicio + dura)}"
                    if (totalMs > dura) {
                        progressBarRangeInfo = ProgressBarRangeInfo(inicio.toFloat(), 0f..(totalMs - dura).toFloat())
                        setProgress { mover(TrozoVideo.inicio(it.toLong(), totalMs)); true }
                    }
                }
                .pointerInput(totalMs) { if (totalMs > 0) detectTapGestures { mover(TrozoVideo.centrado((it.x / size.width * totalMs).toLong(), totalMs)) } }
                .pointerInput(totalMs) {
                    if (totalMs <= 0) return@pointerInput
                    var exacto = 0f
                    detectHorizontalDragGestures(onDragStart = { exacto = actual.toFloat() }) { c, dx ->
                        c.consume()
                        exacto = (exacto + dx / size.width * totalMs).coerceIn(0f, (totalMs - dura).coerceAtLeast(0).toFloat())
                        mover(exacto.toLong())
                    }
                },
        ) {
            if (totalMs > 0) {
                val ancho = (maxWidth * (dura.toFloat() / totalMs)).coerceAtLeast(18.dp)
                Box(
                    Modifier.offset(x = (maxWidth - ancho) * (if (totalMs > dura) inicio.toFloat() / (totalMs - dura) else 0f)).width(ancho).fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp)).background(Paleta.Primario.copy(alpha = 0.3f)).border(2.dp, Paleta.Primario, RoundedCornerShape(12.dp)),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            TextButton(onClick = { alMover(TrozoVideo.inicio(inicio - 1_000, totalMs)) }, enabled = totalMs > 0 && inicio > 0) { Text("−1 s") }
            Text(
                if (totalMs > 0) "${formatearTiempo(inicio)} – ${formatearTiempo(inicio + dura)} de ${formatearTiempo(totalMs)}" else "Cargando el vídeo…",
                Modifier.widthIn(min = 150.dp), fontSize = 13.sp, color = Paleta.TextoSec, textAlign = TextAlign.Center,
            )
            TextButton(onClick = { alMover(TrozoVideo.inicio(inicio + 1_000, totalMs)) }, enabled = totalMs > 0 && inicio + dura < totalMs) { Text("+1 s") }
        }
    }
}
