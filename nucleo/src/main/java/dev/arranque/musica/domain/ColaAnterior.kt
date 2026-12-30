package dev.arranque.musica.domain

/**
 * La cola que había antes de poner otra o de limpiarla, para poder recuperarla: sus canciones, la que sonaba y por dónde
 * iba. Solo se guarda una, y al recuperarla se cambia por la que suena: así tampoco se pierde lo añadido después.
 */
class ColaAnterior(
    val canciones: List<Cancion>,
    val indice: Int,
    val posicionMs: Long,
    /** Era una mezcla («Mezclar» o «Reproducir mezclada»). */
    val mezcla: Boolean,
    /** Se había preparado a mano (añadir, quitar o mover canciones): si se sustituye, se avisa. */
    val tocada: Boolean,
) {
    companion object {
        /**
         * Si merece la pena guardar `cola` al poner `nueva`: no si tenía una sola canción, ni si es la misma lista en
         * el mismo orden (solo se eligió otra canción de ella).
         */
        fun merece(cola: List<Cancion>, nueva: List<Cancion>): Boolean =
            cola.size > 1 && (cola.size != nueva.size || cola.indices.any { cola[it].id != nueva[it].id })
    }
}
