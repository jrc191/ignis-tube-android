package dev.arranque.musica.compartir

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import dev.arranque.musica.presentation.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.CalidadVideo
import dev.arranque.musica.domain.SincroniaVideo
import dev.arranque.musica.domain.TramoVideo
import dev.arranque.musica.domain.Trozo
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

/** Lo que se ve de cerca al elegir: con el vídeo entero a lo largo, quince segundos son un dedo de ancho y no hay de dónde tirar. */
private const val DE_CERCA_MS = 60_000L
private enum class Agarre { INICIO, FIN, TODO }

/**
 * Elegir el trozo: dónde empieza y dónde acaba, en letra; un minuto del vídeo de cerca, con un tirador en cada extremo para
 * recortar o alargar (y arrastrando el centro se mueve entero); y debajo, el vídeo entero, para ir a otra parte. Los tiempos son los
 * de la canción si se sabe cómo encaja con el vídeo (`tramos`): es lo que se ve en el reproductor.
 */
@Composable
internal fun SelectorTrozo(trozo: Trozo, totalMs: Long, tramos: List<TramoVideo>, enTrozo: () -> Long, modifier: Modifier = Modifier, alCambiar: (Trozo) -> Unit) {
    val t by rememberUpdatedState(trozo)
    val cambiar by rememberUpdatedState(alCambiar)
    val hay = totalMs > 0
    val deCancion = remember(trozo, tramos) {
        val i = SincroniaVideo.enCancion(tramos, trozo.inicioMs); val f = SincroniaVideo.enCancion(tramos, trozo.finMs - 1)
        if (i != null && f != null && f > i) i to f + 1 else null
    }
    val inicio = deCancion?.first ?: trozo.inicioMs
    val fin = deCancion?.second ?: trozo.finMs
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Extremo("Empieza", inicio, hay, { cambiar(TrozoVideo.conInicio(t, t.inicioMs + it)) })
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${(trozo.duraMs + 500) / 1000} s", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Paleta.Primario)
                Text("máx. ${TrozoVideo.MAXIMA_MS / 1000}", fontSize = 11.sp, color = Paleta.TextoSec)
            }
            Extremo("Acaba", fin, hay, { cambiar(TrozoVideo.conFin(t, t.finMs + it, totalMs)) })
        }
        val cerca = if (hay) minOf(DE_CERCA_MS, totalMs) else DE_CERCA_MS
        var vista by remember(totalMs) { mutableLongStateOf(TrozoVideo.vista(trozo.inicioMs + trozo.duraMs / 2 - cerca / 2, trozo, cerca, totalMs)) }
        // Aunque lo muevan los botones o la barra de abajo, siempre a la vista.
        val v = if (hay) TrozoVideo.vista(vista, trozo, cerca, totalMs) else 0L
        SideEffect { vista = v }
        val primario = Paleta.Primario; val texto = Paleta.Texto; val sobre = Paleta.SobrePrimario
        Canvas(
            Modifier.padding(top = 10.dp).fillMaxWidth().height(56.dp)
                .semantics { contentDescription = "Parte que se comparte"; stateDescription = "De ${formatearTiempo(inicio)} a ${formatearTiempo(fin)}" }
                .pointerInput(totalMs) {
                    if (totalMs <= 0) return@pointerInput
                    val lado = TIRADOR.toPx(); val msPorPx = cerca / (size.width - 2 * lado)
                    fun x(ms: Long) = lado + (ms - vista) / msPorPx
                    detectTapGestures { p -> if (p.x < x(t.inicioMs) - lado || p.x > x(t.finMs) + lado) cambiar(TrozoVideo.centrado(t, (vista + (p.x - lado) * msPorPx).toLong(), totalMs)) }
                }
                .pointerInput(totalMs) {
                    if (totalMs <= 0) return@pointerInput
                    val lado = TIRADOR.toPx(); val msPorPx = cerca / (size.width - 2 * lado)
                    fun x(ms: Long) = lado + (ms - vista) / msPorPx
                    awaitEachGesture {
                        // Se mira dónde se apoyó el dedo, no dónde estaba al empezar a contar como arrastre: ya se habría salido del tirador.
                        val abajo = awaitFirstDown(requireUnconsumed = false)
                        val p = abajo.position.x; val de = t
                        // El tirador va por fuera del trozo; se coge también un poco por dentro, sin quitarle el sitio al centro.
                        val dentro = minOf(8.dp.toPx(), de.duraMs / msPorPx / 4)
                        val agarre = when (p) {
                            in x(de.inicioMs) - lado * 1.6f..x(de.inicioMs) + dentro -> Agarre.INICIO
                            in x(de.finMs) - dentro..x(de.finMs) + lado * 1.6f -> Agarre.FIN
                            else -> Agarre.TODO
                        }
                        fun llevar(c: PointerInputChange) {
                            c.consume()
                            val d = ((c.position.x - p) * msPorPx).toLong()
                            cambiar(
                                when (agarre) {
                                    Agarre.INICIO -> TrozoVideo.conInicio(de, de.inicioMs + d)
                                    Agarre.FIN -> TrozoVideo.conFin(de, de.finMs + d, totalMs)
                                    Agarre.TODO -> TrozoVideo.mover(de, de.inicioMs + d, totalMs)
                                },
                            )
                        }
                        awaitHorizontalTouchSlopOrCancellation(abajo.id) { c, _ -> llevar(c) }?.let { horizontalDrag(it.id, ::llevar) }
                    }
                },
        ) {
            val lado = TIRADOR.toPx(); val r = CornerRadius(10.dp.toPx())
            drawRoundRect(texto.copy(alpha = 0.08f), cornerRadius = r)
            if (!hay) return@Canvas
            fun x(ms: Long) = lado + (ms - v).toFloat() / cerca * (size.width - 2 * lado)
            // Una raya cada segundo y otra más alta cada cinco: así se ve cuánto se recorta.
            for (s in (v + 999) / 1000..(v + cerca) / 1000) {
                val h = size.height * if (s % 5 == 0L) 0.42f else 0.2f
                val dentro = s * 1000 in trozo.inicioMs..trozo.finMs
                drawLine(texto.copy(alpha = if (dentro) 0.6f else 0.22f), Offset(x(s * 1000), (size.height - h) / 2), Offset(x(s * 1000), (size.height + h) / 2), 1.5.dp.toPx())
            }
            val a = x(trozo.inicioMs); val z = x(trozo.finMs)
            drawRect(primario.copy(alpha = 0.22f), Offset(a, 0f), Size(z - a, size.height))
            for (y in listOf(0f, size.height - 3.dp.toPx())) drawRect(primario, Offset(a - 1f, y), Size(z - a + 2f, 3.dp.toPx()))
            for ((izq, donde) in listOf(true to a - lado, false to z)) {
                drawPath(Path().apply { addRoundRect(RoundRect(Rect(donde, 0f, donde + lado, size.height), if (izq) r else CornerRadius.Zero, if (izq) CornerRadius.Zero else r, if (izq) CornerRadius.Zero else r, if (izq) r else CornerRadius.Zero)) }, primario)
                drawLine(sobre, Offset(donde + lado / 2, size.height * 0.34f), Offset(donde + lado / 2, size.height * 0.66f), 2.5.dp.toPx(), StrokeCap.Round)
            }
            // Por dónde va la vista previa.
            val p = enTrozo().coerceIn(0, trozo.duraMs)
            drawLine(texto, Offset(x(trozo.inicioMs + p), 3.dp.toPx()), Offset(x(trozo.inicioMs + p), size.height - 3.dp.toPx()), 2.dp.toPx())
        }
        // El vídeo entero, con el trozo donde cae.
        Canvas(
            Modifier.padding(top = 4.dp).fillMaxWidth().height(24.dp).semantics { contentDescription = "Vídeo entero" }
                .pointerInput(totalMs) { if (totalMs > 0) detectTapGestures { cambiar(TrozoVideo.centrado(t, (it.x / size.width * totalMs).toLong(), totalMs)) } }
                .pointerInput(totalMs) { if (totalMs > 0) detectHorizontalDragGestures { c, _ -> c.consume(); cambiar(TrozoVideo.centrado(t, (c.position.x / size.width * totalMs).toLong(), totalMs)) } },
        ) {
            val alto = 5.dp.toPx(); val y = (size.height - alto) / 2; val r = CornerRadius(alto / 2)
            drawRoundRect(texto.copy(alpha = 0.16f), Offset(0f, y), Size(size.width, alto), r)
            if (!hay) return@Canvas
            val w = maxOf(trozo.duraMs.toFloat() / totalMs * size.width, 6.dp.toPx())
            val gordo = 11.dp.toPx()
            drawRoundRect(primario, Offset((trozo.inicioMs.toFloat() / totalMs * size.width).coerceAtMost(size.width - w), (size.height - gordo) / 2), Size(w, gordo), CornerRadius(gordo / 2))
        }
        Text(
            when {
                !hay -> "Cargando el vídeo…"
                deCancion != null -> "Tiempos de la canción"
                tramos.isNotEmpty() -> "Tiempos del vídeo: esta parte no es de la canción"
                else -> "Tiempos del vídeo"
            },
            fontSize = 12.sp, color = Paleta.TextoSec, textAlign = TextAlign.Center,
        )
    }
}

private val TIRADOR = 16.dp

/** Un extremo del trozo: en qué segundo cae y dos botones para afinarlo. */
@Composable
private fun Extremo(nombre: String, ms: Long, activo: Boolean, alMover: (Long) -> Unit) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(nombre, fontSize = 11.sp, color = Paleta.TextoSec)
    Row(verticalAlignment = Alignment.CenterVertically) {
        @Composable fun boton(signo: String, que: String, d: Long) = Box(
            Modifier.size(34.dp).clip(CircleShape).background(Paleta.Tonal).clickable(activo, onClickLabel = "$nombre un segundo $que", role = Role.Button) { alMover(d) }.semantics { contentDescription = "$nombre un segundo $que" },
            contentAlignment = Alignment.Center,
        ) { Text(signo, fontSize = 18.sp, color = Paleta.Texto) }
        boton("−", "antes", -1_000)
        Text(formatearTiempo(ms), Modifier.widthIn(min = 54.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Paleta.Texto, textAlign = TextAlign.Center)
        boton("+", "después", 1_000)
    }
}
