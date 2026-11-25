package dev.arranque.musica.domain

import kotlin.random.Random

/**
 * Crea mixes con la biblioteca local: de un artista (sus canciones más otras de su mismo género) y de un género.
 * Con la misma `semilla` (por ejemplo el día) salen los mismos mixes, así no cambian cada vez que se abre la app.
 */
object GeneradorMixes {
    fun generar(biblioteca: List<Cancion>, semilla: Long, maxMixes: Int = 8): List<Mix> {
        if (biblioteca.size < 4) return emptyList()
        val azar = Random(semilla)
        val salida = ArrayList<Mix>()

        // Mix de la biblioteca entera.
        salida += Mix("todo", "Tu mix", "Un poco de todo", biblioteca.shuffled(azar).take(50))

        val porArtista = agruparPorArtista(biblioteca).filter { it.nombre.isNotBlank() && !it.nombre.startsWith("Artista desconocido") && it.canciones.size >= 3 }
        val porGenero = biblioteca.filter { it.genero.isNotBlank() }.groupBy { it.genero.lowercase() }

        // Mix por artista: los que más canciones tienen.
        for (g in porArtista.sortedByDescending { it.canciones.size }.take(maxMixes)) {
            val artista = g.nombre
            val canciones = g.canciones
            val propias = canciones.shuffled(azar).take(20)
            val generos = canciones.map { it.genero.lowercase() }.filter { it.isNotBlank() }.toSet()
            val parecidas = generos.flatMap { porGenero[it].orEmpty() }.filter { !it.tieneArtista(artista) }.distinct().shuffled(azar).take(30)
            val mezcla = (propias + parecidas).shuffled(azar)
            salida += Mix("artista:$artista", "Mix de $artista", if (parecidas.isEmpty()) "Solo $artista" else "$artista y otros parecidos", mezcla)
        }
        // Mix por género con varios artistas.
        for ((_, canciones) in porGenero.entries.filter { e -> e.value.flatMap { it.artistas.map(Artistas::clave) }.distinct().size >= 2 && e.value.size >= 8 }.sortedByDescending { it.value.size }.take(3)) {
            val nombre = canciones.first().genero.replaceFirstChar { it.uppercase() }
            salida += Mix("genero:$nombre", "Mix de $nombre", "${canciones.flatMap { it.artistas.map(Artistas::clave) }.distinct().size} artistas", canciones.shuffled(azar).take(40))
        }
        return salida
    }
}
