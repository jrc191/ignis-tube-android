package dev.arranque.musica.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.extractor.DefaultExtractorsFactory
import dev.arranque.musica.domain.AudioNoDisponible
import dev.arranque.musica.domain.RedNoPermitida
import dev.arranque.musica.domain.ReglasRed
import dev.arranque.musica.domain.UriEnLinea
import kotlinx.coroutines.ensureActive

/** Portada en línea de una canción `yt://` para la notificación; null si es local o no se sabe. */
internal fun portadaEnLinea(c: dev.arranque.musica.domain.Cancion): android.net.Uri? =
    UriEnLinea.videoId(c.uri)?.let { FuentesEnLinea.portada?.invoke(it) }?.let(android.net.Uri::parse)

/** ¿Viene este error (o alguna de sus causas) de que la red no permite YouTube Music? */
fun Throwable.esRedNoPermitida(): Boolean = generateSequence(this) { it.cause }.take(10).any { it is RedNoPermitida }

/** ¿Viene este error de que YouTube Music no da la canción? */
fun Throwable.esAudioNoDisponible(): Boolean = generateSequence(this) { it.cause }.take(10).any { it is AudioNoDisponible }

/** Sin red permitida no se reintenta: así se salta o se pausa enseguida, en lugar de esperar varios segundos. */
@OptIn(UnstableApi::class)
private class ErroresConRed : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(info: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        if (info.exception.esRedNoPermitida() || info.exception.esAudioNoDisponible()) return C.TIME_UNSET
        // Una de YouTube sin conexión: tampoco se reintenta, para saltarla enseguida (vuelve a sonar con conexión).
        val deYouTube = listOf(info.loadEventInfo.uri, info.loadEventInfo.dataSpec.uri).any { it.toString().startsWith(UriEnLinea.ESQUEMA) }
        if (deYouTube && FuentesEnLinea.politica?.disponible() == false) return C.TIME_UNSET
        return super.getRetryDelayMsFor(info)
    }
}

/** Baja entera a [CacheAudio] el audio de un vídeo (solo lo que falte). False si no se puede guardar. */
@OptIn(UnstableApi::class)
internal suspend fun bajarEntera(contexto: Context, videoId: String): Boolean = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    val datos = FabricaDatos(contexto).createDataSource() as DatosEnLinea
    try {
        datos.open(androidx.media3.datasource.DataSpec(android.net.Uri.parse(UriEnLinea.de(videoId))))
        val b = ByteArray(64 * 1024)
        while (datos.seGuarda) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (datos.read(b, 0, b.size) == C.RESULT_END_OF_INPUT) break
        }
    } finally {
        datos.close()
    }
    CacheAudio.tiene(videoId)
}

/** Fábrica de fuentes de todos los reproductores del motor: archivos, canciones `yt://` y la política de red. */
@OptIn(UnstableApi::class)
fun fabricaMedios(contexto: Context): DefaultMediaSourceFactory =
    DefaultMediaSourceFactory(FabricaDatos(contexto), { DefaultExtractorsFactory().createExtractors() + ExtractorAiff() }).setLoadErrorHandlingPolicy(ErroresConRed())

/**
 * Carga del reproductor principal. Con «Ahorro de datos», mientras lo que se está cargando es una canción de YouTube no
 * se guardan más de [ReglasRed.ADELANTO_AHORRO_MS] por delante: la siguiente de YouTube no se pide hasta el final de la
 * actual, lo justo para el fundido.
 */
@OptIn(UnstableApi::class)
internal class CargaConAhorro : DefaultLoadControl() {
    private val periodo = Timeline.Period()
    private val ventana = Timeline.Window()

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean {
        if (FuentesEnLinea.politica?.ahorro == true && cargaYouTube(parameters) &&
            parameters.bufferedDurationUs >= ReglasRed.ADELANTO_AHORRO_MS * 1000
        ) return false
        return super.shouldContinueLoading(parameters)
    }

    private fun cargaYouTube(p: LoadControl.Parameters): Boolean {
        val t = p.timeline
        if (t.isEmpty) return false
        return try {
            val i = t.getPeriodByUid(p.mediaPeriodId.periodUid, periodo).windowIndex
            val uri = t.getWindow(i, ventana).mediaItem.localConfiguration?.uri?.toString() ?: return false
            uri.startsWith(UriEnLinea.ESQUEMA)
        } catch (_: RuntimeException) {
            false
        }
    }
}
