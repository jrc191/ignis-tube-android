package dev.arranque.musica.domain

/**
 * Una cola guardada: sus canciones (por id), la que sonaba y por dónde iba. Las de YouTube Music van enteras en
 * `enLinea`: no son de la biblioteca y las que aún no sonaron no están guardadas en ningún otro sitio.
 */
data class ColaGuardada(
    val id: Long, val nombre: String, val ids: List<String> = emptyList(), val indice: Int = 0, val posicionMs: Long = 0,
    val enLinea: List<Cancion> = emptyList(),
)

/**
 * Varias colas, como en Musicolet: la que suena es una de ellas y las demás esperan con su canción y su posición.
 * Solo lleva las cuentas; quien la usa guarda la cola que suena antes de cambiar y pone la nueva en el reproductor.
 */
data class VariasColas(val colas: List<ColaGuardada> = listOf(ColaGuardada(1, "Cola 1")), val activa: Long = 1) {
    val actual: ColaGuardada get() = colas.firstOrNull { it.id == activa } ?: colas.first()
    val caben: Boolean get() = colas.size < MAX

    /** Apunta en la cola activa lo que está sonando ahora. */
    fun guardarActual(canciones: List<Cancion>, indice: Int, posicionMs: Long): VariasColas {
        val caben = canciones.take(MAX_CANCIONES)
        val enLinea = caben.filter { UriEnLinea.origen(it.uri) == Origen.YOUTUBE }.distinctBy { it.id }
        return copy(
            colas = colas.map {
                if (it.id == activa) it.copy(ids = caben.map(Cancion::id), indice = indice.coerceAtLeast(0), posicionMs = posicionMs.coerceAtLeast(0), enLinea = enLinea) else it
            },
        )
    }

    /** Crea una cola vacía y la deja activa (con el primer nombre «Cola N» libre). Si no caben más, no cambia nada. */
    fun nueva(): VariasColas {
        if (!caben) return this
        val id = (colas.maxOf { it.id }) + 1
        val usados = colas.map { it.nombre }.toSet()
        val n = generateSequence(1) { it + 1 }.first { "Cola $it" !in usados }
        return copy(colas = colas + ColaGuardada(id, "Cola $n"), activa = id)
    }

    fun activar(id: Long) = if (colas.any { it.id == id }) copy(activa = id) else this

    /** Quita una cola (nunca la última). Si era la activa, pasa a la de al lado; lo dice `cambioDeCola`. */
    fun borrar(id: Long): VariasColas {
        if (colas.size <= 1 || colas.none { it.id == id }) return this
        val i = colas.indexOfFirst { it.id == id }
        val resto = colas.filterNot { it.id == id }
        val nuevaActiva = if (id == activa) resto[(i - 1).coerceAtLeast(0)].id else activa
        return copy(colas = resto, activa = nuevaActiva)
    }

    fun renombrar(id: Long, nombre: String) = copy(colas = colas.map { if (it.id == id && nombre.isNotBlank()) it.copy(nombre = nombre.trim().take(30)) else it })

    companion object {
        const val MAX = 10
        const val MAX_CANCIONES = 5000

        /** Las canciones de una cola guardada que siguen en la biblioteca (o son de YouTube Music), y dónde queda la que sonaba. */
        fun resolver(cola: ColaGuardada, biblioteca: Map<String, Cancion>): Pair<List<Cancion>, Int> {
            val deYouTube = cola.enLinea.associateBy { it.id }
            fun cancion(id: String) = biblioteca[id] ?: deYouTube[id]
            val cs = cola.ids.mapNotNull(::cancion)
            // Las que quedan antes de la que sonaba dicen su sitio, también si está repetida o ya no está.
            val i = cola.ids.take(cola.indice).count { cancion(it) != null }.coerceAtMost((cs.size - 1).coerceAtLeast(0))
            return cs to i
        }
    }
}
