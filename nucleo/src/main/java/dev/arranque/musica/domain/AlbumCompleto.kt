package dev.arranque.musica.domain

/**
 * Un álbum de la biblioteca con todas sus pistas: las que tienes son tus archivos y las que faltan, de YouTube Music, en el
 * orden del disco. Kotlin puro.
 */
object AlbumCompleto {
    /** Lo que se añade al título en una reedición: «Thriller (40th Anniversary Edition)», «… Deluxe». */
    private val reedicion = Regex("""\b(?:deluxe|edition|edicion|expanded|extended|remaster(?:ed|izado)?|anniversary|aniversario|version|bonus|special|especial)\b""")

    /**
     * Los discos de una búsqueda que pueden ser este álbum: mismo título y algún artista en común. Si no hay ninguno, sus
     * reediciones: de algunos álbumes el catálogo ya solo tiene esas.
     */
    fun candidatos(album: String, locales: List<Cancion>, encontrados: List<AlbumEnLinea>): List<AlbumEnLinea> {
        val titulo = NombresMusica.normalizar(album)
        if (titulo.isEmpty()) return emptyList()
        val artistas = locales.flatMap { it.artistas }.mapTo(HashSet(), NombresMusica::normalizar)
        val suyos = encontrados.distinctBy { it.id }.filter { a -> Artistas.separar(a.artista).any { NombresMusica.normalizar(it) in artistas } }
        return suyos.filter { NombresMusica.normalizar(it.titulo) == titulo }.ifEmpty {
            suyos.filter { a -> NombresMusica.normalizar(a.titulo).let { it.startsWith("$titulo ") && reedicion.containsMatchIn(it.removePrefix(titulo)) } }
        }
    }

    /**
     * El disco que es: el que tiene más de tus canciones (al menos la mitad; un sencillo puede llamarse como el álbum). Si
     * empatan, el que las tiene en su número de pista y luego el más largo. Null si ninguno encaja.
     */
    fun elegir(locales: List<Cancion>, discos: List<List<Cancion>>): List<Cancion>? = discos
        .map { d -> d to emparejar(locales, d) }
        .filter { (_, tuyas) -> tuyas.isNotEmpty() && tuyas.size * 2 >= locales.size }
        .maxWithOrNull(compareBy({ it.second.size }, { p -> p.second.count { (i, c) -> c.pista == i + 1 } }, { it.first.size }))
        ?.first

    /**
     * Las pistas del disco en su orden, con tu archivo donde lo tienes. Las tuyas que no están en él (una pista extra) van
     * tras la que les toca por número, o al final. Las que faltan llevan el álbum y el número de las tuyas.
     */
    fun juntar(locales: List<Cancion>, disco: List<Cancion>): List<Cancion> {
        val tuyas = emparejar(locales, disco)
        if (tuyas.isEmpty()) return locales
        val album = locales.first().album
        val anio = locales.maxOf { it.anio }
        val salida = disco.mapIndexedTo(ArrayList()) { i, c -> tuyas[i] ?: c.copy(album = album, pista = i + 1, anio = anio) }
        val puestas = tuyas.values.mapTo(HashSet()) { it.id }
        for (c in locales) if (c.id !in puestas) salida.add(if (c.pista in 1..salida.size) c.pista - 1 else salida.size, c)
        return salida
    }

    /** Qué canción tuya es cada pista del disco (por su lugar en él). Cada una tuya, como mucho en una. */
    private fun emparejar(locales: List<Cancion>, disco: List<Cancion>): Map<Int, Cancion> {
        val quedan = locales.toMutableList()
        val tuyas = HashMap<Int, Cancion>()
        disco.forEachIndexed { i, d ->
            val c = VersionesLocales(quedan).de(d) ?: return@forEachIndexed
            tuyas[i] = c
            quedan.removeAll { it.id == c.id }
        }
        return tuyas
    }
}
