package dev.arranque.musica.escritorio.motor

import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.Repetir
import kotlin.random.Random

/**
 * La cola y el orden en que suena. Con el aleatorio la cola no se toca: se recorre por [orden], como en el móvil. Inmutable: cada
 * cambio da otra.
 */
class ColaReproduccion private constructor(
    val canciones: List<Cancion>, val indice: Int, val aleatorio: Boolean,
    /** Posiciones de la cola en el orden en que suenan (la identidad sin aleatorio). */
    private val orden: List<Int>,
) {
    val actual: Cancion? get() = canciones.getOrNull(indice)

    /** La posición que suena después, o null si se acaba. Al repetir una, la que sigue al saltar es la siguiente de verdad. */
    fun siguiente(repetir: Repetir): Int? {
        if (indice < 0) return null
        val p = orden.indexOf(indice) + 1
        return orden.getOrNull(p) ?: if (repetir == Repetir.NO) null else orden.firstOrNull()
    }

    fun anterior(repetir: Repetir): Int? {
        if (indice < 0) return null
        return orden.getOrNull(orden.indexOf(indice) - 1) ?: if (repetir == Repetir.TODO) orden.lastOrNull() else null
    }

    fun en(i: Int) = ColaReproduccion(canciones, i.coerceIn(-1, canciones.lastIndex), aleatorio, orden)

    fun conAleatorio(activo: Boolean, azar: Random = Random.Default): ColaReproduccion =
        if (activo == aleatorio) this else ColaReproduccion(canciones, indice, activo, ordenDe(canciones.size, indice, activo, azar))

    /** Mete `nuevas` en `posicion`. Con el aleatorio, detrás de la que suena van seguidas y el resto se reparte entre lo que queda. */
    fun insertar(posicion: Int, nuevas: List<Cancion>, azar: Random = Random.Default): ColaReproduccion {
        if (nuevas.isEmpty()) return this
        val pos = posicion.coerceIn(0, canciones.size)
        val n = nuevas.size
        val lista = canciones.subList(0, pos) + nuevas + canciones.subList(pos, canciones.size)
        val i = if (indice >= pos) indice + n else if (indice < 0) 0 else indice
        if (!aleatorio) return ColaReproduccion(lista, i, false, lista.indices.toList())
        val o = orden.mapTo(ArrayList(lista.size)) { if (it >= pos) it + n else it }
        val suena = o.indexOf(i)
        if (pos == indice + 1) o.addAll(suena + 1, (pos until pos + n).toList())
        else (pos until pos + n).forEach { o.add(azar.nextInt(suena + 1, o.size + 1), it) }
        return ColaReproduccion(lista, i, true, o)
    }

    /** Sin la canción de `i`. Si era la que sonaba, pasa a serlo la que iba detrás en el orden (o ninguna). */
    fun quitar(i: Int): ColaReproduccion {
        if (i !in canciones.indices) return this
        val lista = canciones.toMutableList().apply { removeAt(i) }
        val nuevo = when {
            i == indice -> orden.getOrNull(orden.indexOf(i) + 1) ?: orden.getOrNull(orden.indexOf(i) - 1) ?: -1
            else -> indice
        }
        return ColaReproduccion(lista, if (nuevo > i) nuevo - 1 else nuevo, aleatorio, orden.filter { it != i }.map { if (it > i) it - 1 else it })
    }

    fun mover(desde: Int, hasta: Int): ColaReproduccion {
        if (desde !in canciones.indices || hasta !in canciones.indices || desde == hasta) return this
        val lista = canciones.toMutableList().apply { add(hasta, removeAt(desde)) }
        fun destino(k: Int) = when {
            k == desde -> hasta
            desde < hasta && k in desde + 1..hasta -> k - 1
            hasta < desde && k in hasta until desde -> k + 1
            else -> k
        }
        return ColaReproduccion(lista, if (indice < 0) -1 else destino(indice), aleatorio, if (aleatorio) orden.map(::destino) else orden)
    }

    fun soloActual(): ColaReproduccion = actual?.let { ColaReproduccion(listOf(it), 0, aleatorio, listOf(0)) } ?: this

    /** Las mismas posiciones con otros datos (se corrigió una etiqueta o se supo la duración). */
    fun conDatos(cambio: (Cancion) -> Cancion) = ColaReproduccion(canciones.map(cambio), indice, aleatorio, orden)

    fun cambiarActual(c: Cancion) = cambiar(indice, c)
    fun cambiar(i: Int, c: Cancion) = ColaReproduccion(canciones.toMutableList().also { it[i] = c }, indice, aleatorio, orden)

    companion object {
        val VACIA = ColaReproduccion(emptyList(), -1, false, emptyList())

        fun de(canciones: List<Cancion>, indice: Int, aleatorio: Boolean, azar: Random = Random.Default): ColaReproduccion {
            if (canciones.isEmpty()) return ColaReproduccion(emptyList(), -1, aleatorio, emptyList())
            val i = indice.coerceIn(0, canciones.lastIndex)
            return ColaReproduccion(canciones, i, aleatorio, ordenDe(canciones.size, i, aleatorio, azar))
        }

        private fun ordenDe(n: Int, indice: Int, aleatorio: Boolean, azar: Random): List<Int> =
            if (!aleatorio) (0 until n).toList() else listOfNotNull(indice.takeIf { it >= 0 }) + (0 until n).filter { it != indice }.shuffled(azar)
    }
}
