package dev.arranque.musica.red

import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.ColaAnterior
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.Repetir
import dev.arranque.musica.domain.ReproductorControl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** La sesión y cuándo se recibió (hora de este aparato), para calcular por dónde va la canción ahora. */
class SesionVista(val sesion: SesionRed, val recibidaMs: Long)

/** Cómo llega este aparato a la sesión. La implementa cada app. */
interface EnlaceSesion {
    /** El id de este aparato en ella. */
    val yo: String
    /** Null si no hay conexión con el móvil (o el móvil no está compartiendo): cada aparato va por su cuenta. */
    val vista: StateFlow<SesionVista?>
    fun ordenar(para: String, orden: OrdenRed)
    /** La canción de otro aparato, para enseñarla aquí (con su portada y su letra, si se puede). */
    fun ver(c: CancionMando): Cancion
    /** Quita de `canciones` las que solo se pueden oír en este aparato, avisando si hace falta. */
    fun transferibles(canciones: List<Cancion>): List<Cancion> = canciones
}

/**
 * El reproductor que usan las pantallas. Si se está escuchando en otro aparato, enseña lo de allí y todo lo que se toque va para él;
 * si no, es `local`. Lo que es propio de este aparato (sonido, salida, temporizador, preescuchas) va siempre al local.
 */
class ReproductorConectado(private val local: ReproductorControl, private val enlace: EnlaceSesion, ambito: CoroutineScope, private val reloj: () -> Long = System::currentTimeMillis) :
    ReproductorControl by local {
    private val _estado = MutableStateFlow(local.estado.value)
    private val _colaAnterior = MutableStateFlow(local.colaAnterior.value)
    override val estado: StateFlow<EstadoReproductor> = _estado.asStateFlow()
    override val colaAnterior: StateFlow<ColaAnterior?> = _colaAnterior.asStateFlow()

    /** El otro aparato en el que se escucha, o null si es aquí. */
    val otro: AparatoRed? get() = enlace.vista.value?.sesion?.let { s -> if (s.activo == null || s.activo == enlace.yo) null else s.de(s.activo) }

    init {
        // Sin pasar por otro hilo: quien pide algo al local y mira el estado después lo ve ya cambiado, como siempre.
        ambito.launch(Dispatchers.Unconfined) { local.estado.collect { if (otro == null) _estado.value = it } }
        ambito.launch(Dispatchers.Unconfined) { enlace.vista.collect { recalcular(); verAnterior() } }
        ambito.launch(Dispatchers.Unconfined) { local.colaAnterior.collect { verAnterior() } }
    }

    private var colaVista: List<CancionMando> = emptyList()
    private var canciones: List<Cancion> = emptyList()

    /** Se hace una vez por cola: puede llevar cientos y la posición se recalcula varias veces por segundo. */
    @Synchronized
    private fun cola(e: EstadoAparatoRed): List<Cancion> {
        if (e.cola != colaVista) { canciones = e.cola.map(enlace::ver); colaVista = e.cola }
        return canciones
    }

    private fun recalcular() {
        val v = enlace.vista.value
        val e = otro?.estado
        _estado.value = if (v == null || e == null) local.estado.value else EstadoReproductor(
            cola = cola(e), indice = e.indiceCola, reproduciendo = e.reproduciendo, siguiente = if (e.indiceCola + 1 < e.cola.size) e.indiceCola + 1 else -1,
            posicionMs = posicion(v, e), duracionMs = e.duracionMs, aleatorio = e.aleatorio, repetir = MandoReproductor.repetirDe(e.repetir),
        )
    }

    private fun posicion(v: SesionVista, e: EstadoAparatoRed): Long =
        (e.posicionMs + if (e.reproduciendo) reloj() - v.recibidaMs else 0).let { if (e.duracionMs > 0) it.coerceIn(0, e.duracionMs) else it }

    override fun refrescarPosicion() { if (otro == null) local.refrescarPosicion() else recalcular() }

    /** Manda la orden al otro aparato; false si se escucha aquí. */
    private fun mandar(o: OrdenRed): Boolean { val a = otro ?: return false; enlace.ordenar(a.id, o); return true }
    private fun mandar(t: TipoOrden) = mandar(OrdenRed(0, t.name))

    /** Una orden sobre la canción `i` de la cola que se ve. */
    private fun enCola(t: TipoOrden, i: Int, valor: Int = 0): Boolean {
        val e = otro?.estado ?: return false
        return mandar(OrdenRed(0, t.name, indice = e.desdeCola + i, valor = if (t == TipoOrden.MOVER) e.desdeCola + valor else valor, cancionId = e.cola.getOrNull(i)?.id))
    }

    override fun reproducir(canciones: List<Cancion>, indice: Int) {
        if (otro == null) { local.reproducir(canciones, indice); return }
        val elegida = canciones.getOrNull(indice) ?: return
        val valen = enlace.transferibles(canciones)
        if (valen.isEmpty()) return
        val i = valen.indexOfFirst { it === elegida }.takeIf { it >= 0 } ?: valen.indexOfFirst { v -> canciones.indexOfFirst { it === v } > indice }.coerceAtLeast(0)
        val desde = (i - ANTES).coerceAtLeast(0)
        mandar(OrdenRed(0, TipoOrden.REPRODUCIR.name, valen.subList(desde, (desde + MAX).coerceAtMost(valen.size)).map(CancionMando::de), i - desde))
    }

    override fun anadirALaCola(cancion: Cancion, tras: Boolean) {
        if (otro == null) { local.anadirALaCola(cancion, tras); return }
        val c = enlace.transferibles(listOf(cancion)).firstOrNull() ?: return
        mandar(OrdenRed(0, TipoOrden.ANADIR.name, listOf(CancionMando.de(c)), valor = if (tras) 1 else 0))
    }
    override fun insertarEnCola(posicion: Int, cancion: Cancion) { if (otro == null) local.insertarEnCola(posicion, cancion) else anadirALaCola(cancion, true) }
    override fun quitarDeCola(indice: Int) { if (!enCola(TipoOrden.QUITAR, indice)) local.quitarDeCola(indice) }
    override fun moverEnCola(desde: Int, hasta: Int) { if (!enCola(TipoOrden.MOVER, desde, hasta)) local.moverEnCola(desde, hasta) }
    override fun limpiarCola() { if (!mandar(TipoOrden.LIMPIAR)) local.limpiarCola() }
    override fun saltarA(indice: Int) { if (!enCola(TipoOrden.SALTAR, indice)) local.saltarA(indice) }
    override fun saltarError() { if (!mandar(TipoOrden.SIGUIENTE)) local.saltarError() }
    override fun alternar() { if (!mandar(TipoOrden.ALTERNAR)) local.alternar() }
    override fun siguiente() { if (!mandar(TipoOrden.SIGUIENTE)) local.siguiente() }
    override fun anterior() { if (!mandar(TipoOrden.ANTERIOR)) local.anterior() }
    override fun buscar(ms: Long) { if (!mandar(OrdenRed(0, TipoOrden.BUSCAR.name, ms = ms))) local.buscar(ms) }
    override fun aleatorio(activo: Boolean) { if (!mandar(OrdenRed(0, TipoOrden.ALEATORIO.name, valor = if (activo) 1 else 0))) local.aleatorio(activo) }
    override fun repetir(modo: Repetir) { if (!mandar(OrdenRed(0, TipoOrden.REPETIR.name, texto = modo.name))) local.repetir(modo) }

    // La cola de antes y las copias que suenan son las de este aparato: con la música en otro, no hay nada que recuperar ni que corregir.
    private fun verAnterior() { _colaAnterior.value = if (otro == null) local.colaAnterior.value else null }
    override fun recuperarCola() { if (otro == null) local.recuperarCola() }
    override fun olvidarColaAnterior() { if (otro == null) local.olvidarColaAnterior() }
    override fun enLineaDe(cancionId: String): Cancion? = if (otro == null) local.enLineaDe(cancionId) else null

    /** El volumen del otro aparato; false si se escucha aquí o no lo deja cambiar. */
    fun volumenDelOtro(v: Int): Boolean = otro?.estado?.volumen != null && mandar(OrdenRed(0, TipoOrden.VOLUMEN.name, valor = v.coerceIn(0, 100)))

    private companion object {
        /** De una lista enorme se manda lo que rodea a la elegida. */
        const val ANTES = 100
        const val MAX = 1_000
    }
}
