package dev.arranque.musica.domain

/**
 * Radio al acabar la cola: cuando suena la última canción (sin repetir), se añaden canciones parecidas a la última de
 * YouTube Music de la cola. Las locales no sirven de semilla: el catálogo no las conoce.
 */
object RadioAutomatica {
    /** Como mucho, las que se añaden de una vez. */
    const val MAX = 20

    /** Si toca pedir radio: activada, sin canción siguiente y sin repetir. */
    fun toca(activa: Boolean, haySiguiente: Boolean, repetir: Boolean): Boolean = activa && !haySiguiente && !repetir

    /** La última canción de YouTube Music hasta la que suena (incluida), o null si no hay ninguna. */
    fun semilla(cola: List<Cancion>, actual: Int): Cancion? {
        if (actual !in cola.indices) return null
        return cola.subList(0, actual + 1).lastOrNull { it.origen == Origen.YOUTUBE }
    }

    /**
     * De lo que propone el catálogo, las que no están ya en la cola, sin repetir y como mucho [MAX]. «Ya está» cuenta
     * también otra versión de la misma canción: la radio trae a menudo el videoclip de una que sonó como audio (otro
     * id), y sonaba repetida al poco.
     */
    fun nuevas(cola: List<Cancion>, propuestas: List<Cancion>): List<Cancion> {
        val ya = cola.mapTo(HashSet()) { it.id }
        val obras = ObrasVistas().apply { cola.forEach { anotar(it) } }
        return propuestas.filter { ya.add(it.id) && obras.anotar(it) }.take(MAX)
    }
}
