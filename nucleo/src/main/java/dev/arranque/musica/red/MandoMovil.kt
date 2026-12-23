package dev.arranque.musica.red

import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.Repetir
import dev.arranque.musica.domain.ReproductorControl
import kotlinx.serialization.Serializable

/**
 * El sentido contrario de [RutasMando]: el PC ve y maneja lo que suena en el móvil. El móvil sigue siendo el servidor y las
 * dos rutas piden el token de emparejamiento. Es una ampliación del contrato v1: un móvil sin actualizar responde 404 y el PC
 * lo dice.
 */
object RutasMovil {
    /** `GET ?desde=<seq>&espera=<ms>`: lo que suena en el móvil, en cuanto cambie respecto a `desde` o al acabar la espera. */
    const val ESTADO = "/v1/movil/estado"
    /** `POST` con [OrdenRed]. */
    const val ORDEN = "/v1/movil/orden"
}

/** Lo que suena en el móvil. `cola` es el trozo que rodea a la que suena, como en [EstadoTeleRed]; siempre va. */
@Serializable
data class EstadoMovilRed(
    /** Crece con cada cambio que se ve (canción, pausa, cola, salto…): se manda de vuelta en `desde`. */
    val seq: Long,
    val reproduciendo: Boolean = false,
    val posicionMs: Long = 0,
    val duracionMs: Long = 0,
    val cola: List<CancionMando> = emptyList(),
    val indiceCola: Int = -1,
    val desdeCola: Int = 0,
    val aleatorio: Boolean = false,
    val repetir: String = "NO",
    val volumen: Int? = null,
    /** Id del aparato que está manejando el móvil (suena allí y no aquí), o null si suena en el propio móvil. */
    val suenaEn: String? = null,
) {
    val cancion: CancionMando? get() = cola.getOrNull(indiceCola)
}

/** Lo común a los dos sentidos: contar un reproductor y hacerle caso a una orden. */
object MandoReproductor {
    fun repetirDe(nombre: String?): Repetir = Repetir.entries.firstOrNull { it.name == nombre } ?: Repetir.NO

    /** Lo que se cuenta de `e` con el número `seq`. */
    fun estado(e: EstadoReproductor, seq: Long, volumen: Int?, suenaEn: String?): EstadoMovilRed {
        val (trozo, indice) = ColaTele.trozo(e.cola.map(CancionMando::de), e.indice)
        return EstadoMovilRed(
            seq, e.reproduciendo, e.posicionMs, e.duracionMs, trozo, indice, if (indice < 0) 0 else e.indice - indice,
            e.aleatorio, e.repetir.name, volumen, suenaEn,
        )
    }

    /** La posición de la cola a la que se refiere la orden, o -1 si esa canción ya no está. */
    fun indiceDe(o: OrdenRed, cola: List<Cancion>): Int {
        val id = o.cancionId ?: return o.indice.takeIf { it in cola.indices } ?: -1
        if (cola.getOrNull(o.indice)?.id == id) return o.indice
        // La cola cambió por el camino: la misma canción que quede más cerca.
        return cola.indices.filter { cola[it].id == id }.minByOrNull { kotlin.math.abs(it - o.indice) } ?: -1
    }

    /**
     * Hace la orden en `motor`. `resolver` convierte cada canción mandada en una que se pueda oír aquí (null = no se puede).
     * El volumen no es cosa del reproductor: va a `volumen`. Las órdenes que no se conocen se ignoran.
     */
    fun aplicar(o: OrdenRed, motor: ReproductorControl, resolver: (CancionMando) -> Cancion?, volumen: (Int) -> Unit = {}) {
        val e = motor.estado.value
        when (o.tipoOrden) {
            TipoOrden.REPRODUCIR -> {
                // Si alguna no se puede oír aquí, la elegida sigue siendo la misma canción.
                val lista = ArrayList<Cancion>(o.canciones.size)
                var indice = 0
                o.canciones.forEachIndexed { i, m -> resolver(m)?.let { if (i <= o.indice) indice = lista.size; lista += it } }
                if (lista.isEmpty()) return
                motor.reproducir(lista, indice)
                if (o.ms > 0) motor.buscar(o.ms)
            }
            TipoOrden.ALTERNAR -> motor.alternar()
            TipoOrden.PAUSAR -> if (e.reproduciendo) motor.alternar()
            TipoOrden.SIGUIENTE -> motor.siguiente()
            TipoOrden.ANTERIOR -> motor.anterior()
            TipoOrden.BUSCAR -> motor.buscar(o.ms)
            TipoOrden.SALTAR -> indiceDe(o, e.cola).let { if (it >= 0) motor.saltarA(it) }
            TipoOrden.QUITAR -> indiceDe(o, e.cola).let { if (it >= 0) motor.quitarDeCola(it) }
            TipoOrden.MOVER -> indiceDe(o, e.cola).let { if (it >= 0) motor.moverEnCola(it, o.valor.coerceIn(0, e.cola.lastIndex)) }
            TipoOrden.ANADIR -> {
                val nuevas = o.canciones.mapNotNull(resolver)
                // Detrás de la que suena se añaden del revés, para que queden en su orden.
                if (o.valor == 1 && e.cola.isNotEmpty()) nuevas.asReversed().forEach { motor.anadirALaCola(it, true) }
                else nuevas.forEach { motor.anadirALaCola(it, false) }
            }
            TipoOrden.ALEATORIO -> motor.aleatorio(o.valor == 1)
            TipoOrden.REPETIR -> motor.repetir(repetirDe(o.texto))
            TipoOrden.VOLUMEN -> volumen(o.valor.coerceIn(0, 100))
            null -> Unit
        }
    }
}

/**
 * Cuándo ha cambiado lo que se ve de un reproductor, para avisar enseguida al otro aparato. El avance normal de la posición no
 * cuenta (el otro lo calcula solo), pero un salto sí.
 */
class CambiosReproductor {
    private var firma = 0
    private var posicion = 0L
    private var hora = 0L
    private var sonaba = false

    /** true si `e` (con lo demás que se enseña, en `extra`) no es lo que se esperaba ver a la hora `ahoraMs`. */
    fun hay(e: EstadoReproductor, ahoraMs: Long, extra: Any? = null): Boolean {
        val f = listOf(e.cola.size, e.cola.map { it.id }.hashCode(), e.indice, e.reproduciendo, e.duracionMs, e.aleatorio, e.repetir, extra).hashCode()
        val esperada = posicion + if (sonaba) ahoraMs - hora else 0
        val cambio = f != firma || kotlin.math.abs(e.posicionMs - esperada) > SALTO_MS
        // La posición se apunta también sin cambios: si no, un pequeño desvío de reloj acabaría pareciendo un salto.
        firma = f; posicion = e.posicionMs; hora = ahoraMs; sonaba = e.reproduciendo
        return cambio
    }

    private companion object {
        const val SALTO_MS = 1_500L
    }
}
