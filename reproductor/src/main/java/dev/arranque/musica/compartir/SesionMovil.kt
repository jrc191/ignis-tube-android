package dev.arranque.musica.compartir

import android.content.Context
import android.media.AudioManager
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.ReproductorControl
import dev.arranque.musica.red.EstadoAparatoRed
import dev.arranque.musica.red.EstadoTeleRed
import dev.arranque.musica.red.MandoReproductor
import dev.arranque.musica.red.OrdenRed
import dev.arranque.musica.red.Sesion
import dev.arranque.musica.red.SesionRed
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
 * Ignis Tube: la sesión de todos los aparatos, que lleva el móvil mientras comparte (las reglas están en [Sesion]). Aquí se
 * enchufa a lo real: cuenta lo que suena en el móvil, recibe lo que cuentan la tele y el PC, reparte las órdenes y avisa a quien
 * espera cambios ([esperar]). [motor] es el reproductor de este móvil, no el que enseñan las pantallas.
 */
class SesionMovil(contexto: Context, override val yo: String, private val nombre: String, private val motor: ReproductorControl) : Aparatos.Via {
    private val audio = contexto.applicationContext.getSystemService(AudioManager::class.java)
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val cerrojo = Object()
    // Los números empiezan en la hora: si el servicio se reinicia, siguen creciendo.
    private val sesion = Sesion(System.currentTimeMillis(), ::ordenar) { it.videoId != null || it.id in Aparatos.biblioteca }

    /** Si suena algo en cualquier aparato (entonces no se deja de compartir). */
    val sonando: Boolean get() = Aparatos.vista.value?.sesion?.aparatos.orEmpty().any { it.estado.reproduciendo }

    fun iniciar() {
        contarme()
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
                if (sesion.revisar(System.currentTimeMillis(), yo)) avisar()
            }
        }
    }

    fun parar() {
        ambito.cancel()
        Aparatos.desconectar()
        synchronized(cerrojo) { cerrojo.notifyAll() }
    }

    private fun contarme(e: EstadoReproductor = motor.estado.value) =
        contar(yo, nombre, EstadoTeleRed.APARATO_MOVIL, MandoReproductor.estado(e, volumen()))

    /** Lo que cuentan la tele o el PC. */
    fun recibir(t: MandoTeles.Tele) {
        val e = t.estado
        // Si aún no ha llegado su cola, al menos la que suena.
        val conCola = t.cola.getOrNull(e.indiceCola)?.id == e.cancion?.id && e.cancion != null
        contar(
            e.tele, e.nombre, e.aparato,
            EstadoAparatoRed(
                e.reproduciendo, e.posicionMs, e.duracionMs, if (conCola) t.cola else listOfNotNull(e.cancion), if (conCola) e.indiceCola else if (e.cancion != null) 0 else -1,
                if (conCola) e.desdeCola else e.desdeCola + e.indiceCola.coerceAtLeast(0), e.aleatorio, e.repetir, e.volumen,
            ),
        )
    }

    private fun contar(id: String, nombre: String, aparato: String, e: EstadoAparatoRed) {
        val cambio = sesion.contar(id, nombre, aparato, e, System.currentTimeMillis())
        // En este móvil se ve siempre lo último; a los demás solo se les despierta si hay algo nuevo.
        if (cambio) avisar() else Aparatos.publicar(this, sesion.foto(System.currentTimeMillis()))
    }

    private fun avisar() {
        Aparatos.publicar(this, sesion.foto(System.currentTimeMillis()))
        synchronized(cerrojo) { cerrojo.notifyAll() }
    }

    /** Para el servidor (un hilo por petición): la sesión, en cuanto cambie respecto a `desde` (negativo: ya). */
    fun esperar(desde: Long, esperaMs: Long): SesionRed {
        val hasta = System.currentTimeMillis() + esperaMs.coerceIn(0, 30_000)
        synchronized(cerrojo) {
            while (true) {
                val s = sesion.foto(System.currentTimeMillis())
                val queda = hasta - System.currentTimeMillis()
                if (s.seq != desde || desde < 0 || queda <= 0) return s
                cerrojo.wait(queda)
            }
        }
    }

    override fun ordenar(para: String, orden: OrdenRed) {
        if (para != yo) { MandoTeles.ordenar(para, orden); return }
        ambito.launch {
            MandoReproductor.aplicar(orden, motor, { m -> if (m.videoId != null) m.aDominio(null) else Aparatos.biblioteca[m.id] }, ::fijarVolumen)
        }
    }

    override suspend fun pasar(a: String): Boolean = withContext(Dispatchers.Default) { pasarYa(a) }
    fun pasarYa(a: String): Boolean = sesion.pasar(a, System.currentTimeMillis()).also { if (it) avisar() }

    private fun volumen(): Int = audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    private fun fijarVolumen(v: Int) {
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (v / 100f * audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).roundToInt(), 0)
        contarme()
    }

    private companion object {
        const val CADA_MS = 2_000L
        const val SALTO_MS = 1_500L
    }
}
