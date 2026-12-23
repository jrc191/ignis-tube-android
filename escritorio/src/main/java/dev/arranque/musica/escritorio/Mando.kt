package dev.arranque.musica.escritorio

import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.Origen
import dev.arranque.musica.domain.Repetir
import dev.arranque.musica.escritorio.datos.Biblioteca
import dev.arranque.musica.escritorio.motor.MotorEscritorio
import dev.arranque.musica.escritorio.red.EstadoMovil
import dev.arranque.musica.escritorio.red.SincroniaMovil
import dev.arranque.musica.red.TipoOrden
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Dónde suena la música que se maneja desde esta ventana. */
enum class Destino { PC, MOVIL }

/**
 * Lo que usan todas las pantallas para reproducir. Con el destino en el PC manda en [motor]; con el destino en el móvil, enseña lo
 * que suena allí y todo lo que se toque (canción, lista, cola, volumen…) se hace en él.
 */
class Mando(private val ambito: CoroutineScope, private val motor: MotorEscritorio, private val movil: SincroniaMovil) {
    private val _destino = MutableStateFlow(Destino.PC)
    val destino: StateFlow<Destino> = _destino.asStateFlow()
    private val _avisos = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val avisos: SharedFlow<String> = _avisos

    /** Lo que suena en el destino. */
    val estado: StateFlow<EstadoReproductor> = combine(_destino, motor.estado, movil.movil) { d, pc, m ->
        if (d == Destino.PC) pc else m?.let(::deMovil) ?: EstadoReproductor()
    }.stateIn(ambito, SharingStarted.Eagerly, motor.estado.value)

    val volumen: StateFlow<Int?> = combine(_destino, motor.volumen, movil.movil) { d, pc, m -> if (d == Destino.PC) pc else m?.red?.volumen }
        .stateIn(ambito, SharingStarted.Eagerly, motor.volumen.value)

    init {
        ambito.launch { motor.avisos.collect(_avisos::tryEmit) }
        // Si el móvil pone algo aquí, la ventana lo enseña.
        ambito.launch { movil.puestoDesdeElMovil.collect { _destino.value = Destino.PC } }
        // Sin móvil no hay nada que manejar allí. Un corte corto (cambia de antena, se duerme un momento) no cuenta.
        ambito.launch {
            movil.movil.collect { m ->
                if (m != null || _destino.value == Destino.PC) return@collect
                kotlinx.coroutines.delay(12_000)
                if (movil.movil.value == null && _destino.value == Destino.MOVIL) { _destino.value = Destino.PC; _avisos.tryEmit("El móvil se ha desconectado") }
            }
        }
    }

    /** El estado del móvil en la forma de la interfaz. Su cola es el trozo que mandó: los índices se corrigen al ordenar. */
    private fun deMovil(m: EstadoMovil): EstadoReproductor {
        val e = m.red
        return EstadoReproductor(
            cola = movil.cola(e), indice = e.indiceCola, reproduciendo = e.reproduciendo, posicionMs = posicion(m), duracionMs = e.duracionMs,
            siguiente = if (e.indiceCola + 1 < e.cola.size) e.indiceCola + 1 else -1, aleatorio = e.aleatorio, repetir = movil.repetirDe(e),
        )
    }

    private fun posicion(m: EstadoMovil): Long =
        (m.red.posicionMs + if (m.red.reproduciendo) System.currentTimeMillis() - m.recibidoMs else 0).let { if (m.red.duracionMs > 0) it.coerceAtMost(m.red.duracionMs) else it }

    /** Por dónde va la canción ahora mismo. */
    fun posicionMs(): Long = if (_destino.value == Destino.PC) motor.estado.value.posicionMs else movil.movil.value?.let(::posicion) ?: 0L
    fun refrescar() { if (_destino.value == Destino.PC) motor.refrescarPosicion() }

    // ---------- Cambiar de aparato ----------

    /** Pasa a `nuevo` lo que suena, en la misma canción y el mismo punto. Si allí ya suena algo y aquí no, solo toma el mando. */
    fun elegir(nuevo: Destino) {
        if (nuevo == _destino.value) return
        if (nuevo == Destino.MOVIL) {
            val e = motor.estado.value
            _destino.value = Destino.MOVIL
            val alli = movil.movil.value?.red
            if (e.actual != null && (e.reproduciendo || alli?.cancion == null)) {
                motor.refrescarPosicion()
                mandar(e.cola, e.indice, motor.estado.value.posicionMs, tipo = TipoOrden.REPRODUCIR)
                if (e.reproduciendo) motor.alternar() else movil.ordenar(TipoOrden.PAUSAR)
            }
        } else {
            val m = movil.movil.value
            _destino.value = Destino.PC
            if (m?.red?.cancion != null && m.red.reproduciendo) {
                movil.ordenar(TipoOrden.PAUSAR)
                motor.reproducir(movil.cola(m.red), m.red.indiceCola)
                posicion(m).takeIf { it > 3_000 }?.let(motor::buscar)
            }
        }
    }

    /** Manda canciones al móvil. Las archivos de este PC no se pueden oír allí: se quitan y se avisa. */
    private fun mandar(canciones: List<Cancion>, indice: Int, ms: Long = 0, valor: Int = 0, tipo: TipoOrden) {
        val valen = canciones.withIndex().filter { (_, c) -> c.origen == Origen.YOUTUBE || c.uri.startsWith(Biblioteca.ESQUEMA_MOVIL) }
        val fuera = canciones.size - valen.size
        if (fuera > 0) _avisos.tryEmit(if (valen.isEmpty()) "Los archivos de este PC no se pueden oír en el móvil" else "$fuera ${if (fuera == 1) "archivo de este PC no se puede" else "archivos de este PC no se pueden"} oír en el móvil")
        if (valen.isEmpty()) return
        // Si la elegida no vale, la siguiente que sí.
        val i = valen.indexOfFirst { it.index >= indice }.coerceAtLeast(0)
        val desde = (i - 100).coerceAtLeast(0)
        val trozo = valen.subList(desde, (desde + MAX_MANDAR).coerceAtMost(valen.size)).map { it.value }
        movil.ordenar(tipo, trozo, i - desde, if (valen[i].index == indice) ms else 0, valor)
    }

    // ---------- Órdenes ----------

    private val aqui get() = _destino.value == Destino.PC
    private fun real(i: Int) = i + (movil.movil.value?.red?.desdeCola ?: 0)

    fun reproducir(canciones: List<Cancion>, indice: Int = 0) { if (canciones.isEmpty()) return; if (aqui) motor.reproducir(canciones, indice) else mandar(canciones, indice, tipo = TipoOrden.REPRODUCIR) }
    fun mezclar(canciones: List<Cancion>) { if (canciones.isNotEmpty()) reproducir(dev.arranque.musica.domain.Mezcla.inteligente(canciones)) }
    fun alternar() = if (aqui) motor.alternar() else movil.ordenar(TipoOrden.ALTERNAR)
    fun siguiente() = if (aqui) motor.siguiente() else movil.ordenar(TipoOrden.SIGUIENTE)
    fun anterior() = if (aqui) motor.anterior() else movil.ordenar(TipoOrden.ANTERIOR)
    fun buscar(ms: Long) = if (aqui) motor.buscar(ms) else movil.ordenar(TipoOrden.BUSCAR, ms = ms)
    fun saltarA(i: Int) = if (aqui) motor.saltarA(i) else movil.ordenar(TipoOrden.SALTAR, indice = real(i), cancionId = idEn(i))
    fun quitarDeCola(i: Int) = if (aqui) motor.quitarDeCola(i) else movil.ordenar(TipoOrden.QUITAR, indice = real(i), cancionId = idEn(i))
    fun moverEnCola(desde: Int, hasta: Int) = if (aqui) motor.moverEnCola(desde, hasta) else movil.ordenar(TipoOrden.MOVER, indice = real(desde), valor = real(hasta), cancionId = idEn(desde))
    fun limpiarCola() { if (aqui) motor.limpiarCola() }
    fun anadir(canciones: List<Cancion>, tras: Boolean) {
        if (canciones.isEmpty()) return
        if (!aqui) { mandar(canciones, 0, valor = if (tras) 1 else 0, tipo = TipoOrden.ANADIR); return }
        if (motor.estado.value.cola.isEmpty()) motor.reproducir(canciones, 0)
        else if (tras) canciones.asReversed().forEach { motor.anadirALaCola(it, true) } else canciones.forEach { motor.anadirALaCola(it, false) }
    }
    fun aleatorio(activo: Boolean) = if (aqui) motor.aleatorio(activo) else movil.ordenar(TipoOrden.ALEATORIO, valor = if (activo) 1 else 0)
    fun repetir(modo: Repetir) = if (aqui) motor.repetir(modo) else movil.ordenar(TipoOrden.REPETIR, texto = modo.name)
    fun fijarVolumen(v: Int) = if (aqui) motor.fijarVolumen(v) else movil.ordenar(TipoOrden.VOLUMEN, valor = v)

    private fun idEn(i: Int) = movil.movil.value?.red?.cola?.getOrNull(i)?.id

    private companion object { const val MAX_MANDAR = 1_000 }
}
