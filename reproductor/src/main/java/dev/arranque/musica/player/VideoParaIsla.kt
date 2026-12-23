package dev.arranque.musica.player

import android.content.Context
import android.os.Bundle
import android.view.Surface
import androidx.core.os.BundleCompat
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.Franjas
import dev.arranque.musica.escena.PreparaVideos
import dev.arranque.musica.escena.VideoAlCompas
import dev.arranque.musica.escena.buscarVideoclip
import dev.arranque.musica.escena.franjasSiSeMueve
import dev.arranque.musica.escena.videoPermitido
import dev.arranque.musica.tube.RedDelMovil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * El videoclip de fondo de la tarjeta de Ignis Island. La isla no tiene internet ni sabe de vídeos: presta la superficie
 * donde dibujar (llega por la sesión de Media3) y aquí se pinta el mismo vídeo que en el reproductor ([VideoAlCompas]),
 * con las mismas reglas de red y ajustes. A la isla solo se le dice si se ve y qué forma tiene.
 *
 * Lo que se habla, con la acción [ORDEN]:
 * - de la isla: [SUPERFICIE] (dónde pintar; sin ella, se deja de pintar) y [PREPARAR] (si va a querer vídeo: entonces se
 *   encaja el de la canción que suena por adelantado, para que salga nada más abrir la tarjeta).
 * - a la isla: [SE_VE], [ASPECTO] y las franjas negras del vídeo ([FRANJA_ALTO], [FRANJA_ANCHO]).
 *
 * Solo se ofrece a Ignis Island (Media3 comprueba que el paquete sea de quien dice ser). Todo en el hilo principal.
 */
internal class VideoParaIsla(contexto: Context, private val motor: MotorMusica) {
    private val app = contexto.applicationContext
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Lo de la canción actual: se conserva al cerrar la tarjeta, para que al volver a abrirla el vídeo esté ya descargado. */
    private class Clip(val cancionId: String, val franjas: Franjas, val video: VideoAlCompas, val descarga: Job)

    private var clip: Clip? = null
    private var isla: MediaSession.ControllerInfo? = null
    private var superficie: Surface? = null
    private var pintar: Job? = null
    private var olvidar: Job? = null
    private var preparar: Job? = null
    private var quienPrepara: MediaSession.ControllerInfo? = null

    fun ordenesPara(c: MediaSession.ControllerInfo): List<SessionCommand> = if (c.packageName in ISLAS) listOf(ORDEN) else emptyList()

    fun alOrden(sesion: MediaSession, c: MediaSession.ControllerInfo, args: Bundle): ListenableFuture<SessionResult> {
        if (args.containsKey(PREPARAR)) fijarPreparar(c, args.getBoolean(PREPARAR))
        else {
            val s = BundleCompat.getParcelable(args, SUPERFICIE, Surface::class.java)
            if (s != null) empezar(sesion, c, s) else if (c == isla) parar()
        }
        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
    }

    fun alDesconectar(c: MediaSession.ControllerInfo) {
        if (c == isla) parar()
        if (c == quienPrepara) fijarPreparar(c, false)
    }

    fun soltar() {
        parar()
        ambito.cancel()
        soltarClip()
    }

    private fun fijarPreparar(c: MediaSession.ControllerInfo, si: Boolean) {
        preparar?.cancel()
        quienPrepara = c.takeIf { si }
        preparar = if (si) ambito.launch { PreparaVideos.seguir(app, motor.estado, soloLaQueSuena = true) } else null
    }

    private fun empezar(sesion: MediaSession, c: MediaSession.ControllerInfo, s: Surface) {
        parar()
        if (!s.isValid) return
        isla = c
        superficie = s
        olvidar?.cancel()
        pintar = ambito.launch {
            val cancion = motor.estado.map { it.actual }.distinctUntilChanged { a, b -> a?.id == b?.id }
            combine(cancion, RedDelMovil.estado) { x, red -> x.takeIf { videoPermitido(red) } }
                .distinctUntilChanged { a, b -> a?.id == b?.id }
                .collectLatest { x ->
                    if (clip?.cancionId != x?.id) soltarClip()
                    avisar(sesion, c, null, false)
                    if (x != null) seguir(sesion, c, x, s)
                }
        }
    }

    private suspend fun seguir(sesion: MediaSession, c: MediaSession.ControllerInfo, x: Cancion, s: Surface) {
        val actual = clip ?: cargar(x) ?: return
        actual.video.dibujarEn(s)
        coroutineScope {
            launch { combine(actual.video.seVe, actual.video.aspecto) { a, b -> a to b }.collect { (seVe, _) -> avisar(sesion, c, actual, seVe) } }
            actual.video.acompasar(
                x,
                sonando = { motor.estado.value.reproduciendo },
                duracionMs = { motor.estado.value.duracionMs },
                velocidad = { motor.estado.value.velocidad },
                posicion = { motor.refrescarPosicion(); motor.estado.value.posicionMs },
            )
        }
    }

    private suspend fun cargar(x: Cancion): Clip? {
        val id = buscarVideoclip(x) ?: return null
        val franjas = franjasSiSeMueve(id, x) ?: return null
        val video = VideoAlCompas(app, id)
        return Clip(x.id, franjas, video, ambito.launch { video.descargar(x.titulo) }).also { clip = it }
    }

    private fun parar() {
        pintar?.cancel()
        pintar = null
        isla = null
        val s = superficie ?: return
        superficie = null
        clip?.video?.dibujarEn(null)
        // Es una copia de la de la isla: soltarla no toca la suya.
        s.release()
        olvidar?.cancel()
        olvidar = ambito.launch {
            delay(RECUERDO_MS)
            soltarClip()
        }
    }

    private fun soltarClip() {
        val c = clip ?: return
        clip = null
        c.descarga.cancel()
        c.video.close()
    }

    private fun avisar(sesion: MediaSession, c: MediaSession.ControllerInfo, clip: Clip?, seVe: Boolean) {
        sesion.sendCustomCommand(
            c, ORDEN,
            Bundle().apply {
                putBoolean(SE_VE, seVe)
                if (clip != null) {
                    putFloat(ASPECTO, clip.video.aspecto.value)
                    putFloat(FRANJA_ALTO, clip.franjas.alto)
                    putFloat(FRANJA_ANCHO, clip.franjas.ancho)
                }
            },
        )
    }

    companion object {
        val ORDEN = SessionCommand("dev.arranque.musica.VIDEO_ISLA", Bundle.EMPTY)
        /** Ignis Island y su versión de pruebas. */
        private val ISLAS = setOf("dev.arranque.island", "dev.arranque.island.prueba")
        /** Lo que se guarda el vídeo descargado con la tarjeta cerrada. */
        private const val RECUERDO_MS = 120_000L
        private const val SUPERFICIE = "superficie"
        private const val PREPARAR = "preparar"
        private const val SE_VE = "se_ve"
        private const val ASPECTO = "aspecto"
        private const val FRANJA_ALTO = "franja_alto"
        private const val FRANJA_ANCHO = "franja_ancho"
    }
}
