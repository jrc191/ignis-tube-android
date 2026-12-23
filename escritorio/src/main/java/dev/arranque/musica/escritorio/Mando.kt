package dev.arranque.musica.escritorio

import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.Repetir
import dev.arranque.musica.escritorio.motor.MotorEscritorio
import dev.arranque.musica.escritorio.red.SincroniaMovil
import dev.arranque.musica.red.AparatoRed
import dev.arranque.musica.red.ReproductorConectado
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException

/**
 * Lo que usan todas las pantallas para reproducir. Si se escucha en este PC manda en [motor]; si se escucha en otro aparato (el móvil
 * o la tele), enseña lo de allí y todo lo que se toque (canción, lista, cola, volumen…) se hace en él.
 */
class Mando(private val ambito: CoroutineScope, private val motor: MotorEscritorio, private val movil: SincroniaMovil) {
    private val rep = ReproductorConectado(motor, movil, ambito)
    private val _avisos = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val avisos: SharedFlow<String> = _avisos

    /** El otro aparato en el que se está escuchando, o null si es este PC. */
    val otro: StateFlow<AparatoRed?> = movil.vista.map { rep.otro }.stateIn(ambito, SharingStarted.Eagerly, null)
    /** Lo que suena, aquí o allí. */
    val estado: StateFlow<EstadoReproductor> = rep.estado
    val volumen: StateFlow<Int?> = combine(otro, motor.volumen) { o, pc -> if (o == null) pc else o.estado.volumen }
        .stateIn(ambito, SharingStarted.Eagerly, motor.volumen.value)

    init {
        ambito.launch { motor.avisos.collect(_avisos::tryEmit) }
        ambito.launch { movil.avisos.collect(_avisos::tryEmit) }
    }

    /** Por dónde va la canción ahora mismo. */
    fun posicionMs(): Long = estado.value.posicionMs
    fun refrescar() = rep.refrescarPosicion()

    /** Pasa lo que suena al aparato `id` (de la sesión), en la misma canción y el mismo punto. */
    fun elegir(a: AparatoRed) {
        if (a.id == (otro.value?.id ?: movil.yo)) return
        ambito.launch {
            val aviso = try { if (movil.pasar(a.id)) null else "Lo que suena no se puede oír en ${a.nombre}" } catch (_: IOException) { "No se ha podido pasar la música a ${a.nombre}" }
            aviso?.let(_avisos::tryEmit)
        }
    }

    fun reproducir(canciones: List<Cancion>, indice: Int = 0) { if (canciones.isNotEmpty()) rep.reproducir(canciones, indice) }
    fun mezclar(canciones: List<Cancion>) { if (canciones.isNotEmpty()) reproducir(dev.arranque.musica.domain.Mezcla.inteligente(canciones)) }
    fun alternar() = rep.alternar()
    fun siguiente() = rep.siguiente()
    fun anterior() = rep.anterior()
    fun buscar(ms: Long) = rep.buscar(ms)
    fun saltarA(i: Int) = rep.saltarA(i)
    fun quitarDeCola(i: Int) = rep.quitarDeCola(i)
    fun moverEnCola(desde: Int, hasta: Int) = rep.moverEnCola(desde, hasta)
    fun limpiarCola() = rep.limpiarCola()
    fun anadir(canciones: List<Cancion>, tras: Boolean) {
        val valen = if (rep.otro == null) canciones else movil.transferibles(canciones)
        if (valen.isEmpty()) return
        if (estado.value.cola.isEmpty()) rep.reproducir(valen, 0)
        // Detrás de la que suena se añaden del revés, para que queden en su orden.
        else if (tras) valen.asReversed().forEach { rep.anadirALaCola(it, true) } else valen.forEach { rep.anadirALaCola(it, false) }
    }
    fun aleatorio(activo: Boolean) = rep.aleatorio(activo)
    fun repetir(modo: Repetir) = rep.repetir(modo)
    fun fijarVolumen(v: Int) { if (rep.otro == null) motor.fijarVolumen(v) else rep.volumenDelOtro(v) }
}
