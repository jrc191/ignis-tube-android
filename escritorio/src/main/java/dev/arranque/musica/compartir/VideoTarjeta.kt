package dev.arranque.musica.compartir

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.TrozoVideo
import dev.arranque.musica.escena.Fotograma
import dev.arranque.musica.escritorio.motor.EventoMpv
import dev.arranque.musica.escritorio.motor.Mpv
import dev.arranque.musica.escritorio.motor.PantallaMpv
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** El vídeo de la tarjeta «Vídeo musical», montado con mpv: el trozo elegido dentro de la tarjeta, sin sonido. */
object VideoTarjeta {
    private const val MINIMO_MS = 3_000L

    internal suspend fun crear(ctx: Context, descarga: DescargaTarjeta, inicioMs: Long, marco: Bitmap, letra: (Long, Long) -> CapaLetra?, alAvanzar: (Float) -> Unit): File {
        val dir = File(ctx.cacheDir, "compartir").apply { mkdirs() }
        dir.listFiles { f -> f.name.startsWith("cancion-") }?.forEach { it.delete() }
        val salida = File(dir, "cancion-${System.currentTimeMillis()}.mp4")
        val meta = inicioMs + TrozoVideo.DURACION_MS + 1_000
        descarga.pedirHasta(meta)
        while (!descarga.tiene(meta)) { alAvanzar((descarga.video.hastaMs.toFloat() / meta).coerceIn(0f, 1f) * 0.5f); delay(100) }
        if (descarga.video.hastaMs <= 0) throw descarga.error ?: IOException("YouTube no ha dado el vídeo")
        val fin = minOf(descarga.video.hastaMs, inicioMs + TrozoVideo.DURACION_MS)
        val inicio = if (fin - inicioMs >= MINIMO_MS) inicioMs else (fin - TrozoVideo.DURACION_MS).coerceAtLeast(0)
        if (fin - inicio < MINIMO_MS) throw IOException("YouTube no ha dado el vídeo")
        var bien = false
        try {
            withContext(Dispatchers.IO) { montar(dir, descarga.bruto, inicio, fin, marco, letra(inicio, fin), salida) { alAvanzar(0.5f + it * 0.5f) } }
            bien = true
            return salida
        } finally { if (!bien) salida.delete() }
    }

    internal suspend fun montar(dir: File, bruto: File, inicio: Long, fin: Long, marco: Bitmap, letra: CapaLetra?, salida: File, alAvanzar: (Float) -> Unit) {
        val h = TarjetaCancion.HUECO_VIDEO
        fun par(x: Float) = x.toInt() / 2 * 2
        val w = par(h.width()); val a = par(h.height())
        val png = File(dir, "marco.png").apply { outputStream().use { marco.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        // Va entre comillas simples: dentro, «:» y «'» llevan una barra y la comilla, además, sale y vuelve a entrar.
        fun ruta(f: File) = f.path.replace("\\", "/").replace(":", "\\:").replace("'", "\\'\\''")
        fun s(ms: Long) = "%.3f".format(java.util.Locale.ROOT, ms / 1000.0)
        // La letra es otro vídeo, transparente y del ancho de la tarjeta, que se pone encima. mpv cuenta el tiempo desde el principio del videoclip.
        val deLetra = letra?.let { l -> File(dir, "letra.png").also { l.escribir(it, fin - inicio) } }
        val encima = if (deLetra == null) "" else "[t];movie=filename='${ruta(deLetra)}':format_name=png_pipe,setpts=(N/${CapaLetra.POR_SEGUNDO}+${s(inicio)})/TB[l];[t][l]overlay=0:${letra.arriba.toInt()}"
        val grafo = "scale=$w:$a:force_original_aspect_ratio=increase,crop=$w:$a,pad=${TarjetaCancion.ANCHO}:${TarjetaCancion.ALTO}:${par(h.left)}:${par(h.top)},setsar=1[v];movie='${ruta(png)}'[m];[v][m]overlay=0:0$encima,format=yuv420p"
        val filtro = "lavfi=graph=%${grafo.toByteArray().size}%$grafo"
        val acabado = CompletableDeferred<String?>()
        Mpv(
            mapOf("o" to salida.path, "of" to "mp4", "ovc" to "libx264", "ovcopts" to "crf=20,preset=veryfast", "aid" to "no", "sid" to "no", "vf" to filtro, "start" to s(inicio), "end" to s(fin), "config" to "no", "terminal" to "no", "idle" to "yes", "ytdl" to "no"),
        ) { if (it is EventoMpv.Fin) acabado.complete(it.error) }.use { m ->
            m.orden("loadfile", bruto.path)
            while (!acabado.isCompleted) { m.ms("time-pos")?.let { alAvanzar(((it - inicio) / (fin - inicio).toFloat()).coerceIn(0f, 1f)) }; delay(150) }
            acabado.await()?.let { throw IOException(it) }
        }
        deLetra?.delete()
        if (salida.length() < 10_000) throw IOException("no se pudo montar")
    }
}

/** El trozo elegido, en bucle y dentro del hueco de la tarjeta, sin esperar a que esté montado. */
@Composable
internal fun VistaTrozo(descarga: DescargaTarjeta, inicioMs: Long, modifier: Modifier, alIr: (Long) -> Unit, alDurar: (Long) -> Unit) {
    val pantalla = remember(descarga) { PantallaMpv(descarga.video) }
    DisposableEffect(pantalla) { onDispose { pantalla.close() } }
    val inicio by rememberUpdatedState(inicioMs)
    val durar by rememberUpdatedState(alDurar)
    var listo by remember(descarga) { mutableStateOf(false) }
    LaunchedEffect(pantalla) {
        launch(Dispatchers.Default) { pantalla.pintar() }
        val m = pantalla.mpv
        while (true) {
            val total = if (descarga.acabada && !descarga.video.entero) descarga.video.hastaMs else m.ms("duration") ?: 0
            if (total > 0) durar(total)
            val i = TrozoVideo.inicio(inicio, total)
            descarga.pedirHasta(i + TrozoVideo.DURACION_MS + 1_000)
            if (pantalla.cargado && descarga.video.hastaMs > i + 1_000) {
                if ((m.ms("time-pos") ?: -1) !in i - 250..i + TrozoVideo.DURACION_MS) m.orden("seek", "%.3f".format(java.util.Locale.ROOT, i / 1000.0), "absolute+exact")
                m.poner("pause", "no"); pantalla.mostrar = true; listo = true
            } else { listo = false; m.poner("pause", "yes") }
            delay(120)
        }
    }
    val ir by rememberUpdatedState(alIr)
    LaunchedEffect(pantalla) { while (true) { androidx.compose.runtime.withFrameMillis { pantalla.mpv.ms("time-pos")?.let { ir(it - inicio) } }; delay(15) } }
    val alfa by animateFloatAsState(if (listo) 1f else 0f, label = "trozo")
    Box(modifier, contentAlignment = Alignment.Center) {
        Fotograma(pantalla.imagen, Modifier.graphicsLayer { alpha = alfa })
        if (!listo && !(descarga.acabada && descarga.video.hastaMs <= 0)) Box(Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 12.dp, vertical = 6.dp)) {
            Text("Cargando esa parte…", color = Color.White, fontSize = 12.sp)
        }
    }
}
