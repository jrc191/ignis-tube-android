package dev.arranque.musica.compartir

import android.content.Context
import android.media.AudioManager
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.ReproductorControl
import dev.arranque.musica.presentation.ContenedorMusica
import dev.arranque.musica.red.CancionMando
import dev.arranque.musica.red.CentroSesion
import dev.arranque.musica.red.EstadoTeleRed
import dev.arranque.musica.red.MandoReproductor
import dev.arranque.musica.red.OrdenRed
import dev.arranque.musica.tube.Aparatos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Ignis Tube: la sesión de todos los aparatos cuando la lleva este (el móvil mientras comparte o, si no está, la tele). Lo que hay
 * que decidir está en [CentroSesion]; aquí se enchufa a lo real: el reproductor de este aparato ([motor], no el que enseñan las
 * pantallas), su volumen y lo que se ve en él ([Aparatos]).
 */
class SesionPropia(
    contexto: Context,
    override val yo: String,
    nombre: String,
    private val aparato: String,
    private val motor: ReproductorControl,
    private val resolver: (CancionMando) -> Cancion?,
    transferible: (CancionMando, String) -> Boolean,
) : Aparatos.Via {
    private val app = contexto.applicationContext
    private val audio = app.getSystemService(AudioManager::class.java)
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val centro = CentroSesion(yo, nombre, aparato, ::hacer, transferible) { Aparatos.publicar(this, it) }

    /** Si suena algo en cualquier aparato (entonces no se deja de compartir). */
    val sonando: Boolean get() = centro.foto().aparatos.any { it.estado.reproduciendo }

    /** Con `eraActivo`, en la sesión de antes se estaba escuchando en este aparato. */
    fun iniciar(eraActivo: Boolean = false) {
        contarme(eraActivo = eraActivo)
        ambito.launch { ContenedorMusica.obtener(app).sincronia.rev.collect { centro.listas = it } }
        ambito.launch {
            var antes: EstadoReproductor? = null
            var hora = 0L
            motor.estado.collect { e ->
                // El avance normal no hace falta contarlo cada vez: los demás lo calculan.
                val a = antes
                val ahora = System.currentTimeMillis()
                val salto = a != null && abs(e.posicionMs - a.posicionMs - if (a.reproduciendo) ahora - hora else 0) > SALTO_MS
                if (a == null || salto || a.copy(posicionMs = 0) != e.copy(posicionMs = 0)) contarme(e)
                antes = e; hora = ahora
            }
        }
        ambito.launch {
            while (true) {
                delay(CADA_MS)
                motor.refrescarPosicion()
                contarme()
                centro.revisar()
            }
        }
    }

    /** Deja de llevarla. Lo que se ve en este aparato no cambia: lo decide quien la pare. */
    fun parar() {
        ambito.cancel()
        centro.cerrar()
    }

    private fun contarme(e: EstadoReproductor = motor.estado.value, eraActivo: Boolean = false) =
        centro.contarme(MandoReproductor.estado(e, volumen()), eraActivo)

    private fun hacer(o: OrdenRed) { ambito.launch { MandoReproductor.aplicar(o, motor, resolver, ::fijarVolumen) } }

    override fun ordenar(para: String, orden: OrdenRed) = centro.ordenar(para, orden)
    override suspend fun pasar(a: String): Boolean = withContext(Dispatchers.Default) { centro.pasar(a) }
    override fun ver(c: CancionMando): Cancion? = resolver(c)

    /** El de la tele se cambia con su mando: muchas no dejan hacerlo desde una app. */
    private fun volumen(): Int? = if (aparato == EstadoTeleRed.APARATO_TELE) null
    else audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)

    private fun fijarVolumen(v: Int) {
        if (volumen() == null) return
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (v / 100f * audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).roundToInt(), 0)
        contarme()
    }

    private companion object {
        const val CADA_MS = 2_000L
        const val SALTO_MS = 1_500L
    }
}
