package dev.arranque.musica.compartir

import dev.arranque.musica.red.CancionMando
import dev.arranque.musica.red.ColaOrdenes
import dev.arranque.musica.red.EstadoTeleRed
import dev.arranque.musica.red.MandoRed
import dev.arranque.musica.red.OrdenRed
import dev.arranque.musica.red.TipoOrden
import dev.arranque.musica.red.teleViva
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap

/**
 * Ignis Tube: el móvil como mando de las teles y los PC emparejados (aquí, «teles»). Guarda las órdenes de cada tele hasta que esta las pide
 * (la tele espera en [esperar] a que haya alguna) y lo último que contó cada tele de lo que suena.
 */
object MandoTeles {
    /** Lo que contó una tele y cuándo (hora del móvil), con la última cola que mandó (para seguirla en el móvil). */
    class Tele(val estado: EstadoTeleRed, val avisoMs: Long, val cola: List<CancionMando> = emptyList())

    private val colas = ConcurrentHashMap<String, ColaOrdenes>()
    private val cerrojo = Object()
    private val _teles = MutableStateFlow<Map<String, Tele>>(emptyMap())
    /** Todas las teles que han avisado alguna vez en esta sesión; [vivas] dice cuáles siguen conectadas. */
    val teles: StateFlow<Map<String, Tele>> = _teles.asStateFlow()

    fun vivas(ahoraMs: Long = System.currentTimeMillis()): List<Tele> = _teles.value.values.filter { teleViva(it.avisoMs, ahoraMs) }

    private fun cola(tele: String) = colas.getOrPut(tele) { ColaOrdenes() }

    fun ordenar(tele: String, tipo: TipoOrden, canciones: List<CancionMando> = emptyList(), indice: Int = 0, ms: Long = 0) {
        ordenar(tele, OrdenRed(0, tipo.name, canciones, indice, ms))
    }

    /** Cualquier orden, también las de la cola y el volumen. */
    fun ordenar(tele: String, orden: OrdenRed) {
        cola(tele).poner(orden)
        synchronized(cerrojo) { cerrojo.notifyAll() }
    }

    /** Para el servidor (un hilo por petición): espera hasta `esperaMs` a que haya órdenes posteriores a `desde`. */
    fun esperar(tele: String, desde: Long, esperaMs: Long): MandoRed {
        val hasta = System.currentTimeMillis() + esperaMs.coerceIn(0, 30_000)
        while (true) {
            val r = cola(tele).respuesta(desde)
            val queda = hasta - System.currentTimeMillis()
            if (r.ordenes.isNotEmpty() || desde < 0 || queda <= 0) return r
            synchronized(cerrojo) { cerrojo.wait(queda) }
        }
    }

    /** Apunta lo que cuenta una tele y lo devuelve con su cola. */
    fun recibir(e: EstadoTeleRed): Tele {
        _teles.update { m ->
            // Sin cola en el aviso: sigue la de antes si es la misma (misma firma); si no, aún no se sabe.
            val antes = m[e.tele]
            val cola = e.cola ?: antes?.cola?.takeIf { antes.estado.firmaCola == e.firmaCola }.orEmpty()
            m + (e.tele to Tele(e.copy(cola = null), System.currentTimeMillis(), cola))
        }
        return _teles.value.getValue(e.tele)
    }
}
