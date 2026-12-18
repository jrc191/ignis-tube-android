package dev.arranque.musica.domain

/** Cómo se componen los resultados de una búsqueda en línea, sin Android. */
object ReglasBusqueda {
    /** Como mucho, los artistas y discos que se enseñan en sus filas. */
    const val MAX_FILA = 10

    /**
     * Junta lo de la búsqueda general (resultado principal, artistas, discos) con la de canciones. Si el catálogo no da
     * resultado principal, lo es el artista que se llama justo como lo buscado. Lo que es el principal no se repite en
     * las filas ni en la lista de canciones.
     */
    fun componer(
        consulta: String,
        canciones: List<Cancion>,
        principal: ElementoEnLinea?,
        artistas: List<ArtistaResumen>,
        albumes: List<AlbumEnLinea>,
    ): ResultadosEnLinea {
        val p = principal ?: artistas.firstOrNull { NombresMusica.mismoArtista(it.nombre, consulta) }?.let { ElementoEnLinea.DeArtista(it) }
        val idArtista = (p as? ElementoEnLinea.DeArtista)?.artista?.id
        val idDisco = (p as? ElementoEnLinea.DeDisco)?.disco?.id
        val idCancion = (p as? ElementoEnLinea.DeCancion)?.cancion?.id
        return ResultadosEnLinea(
            canciones = canciones.filter { it.id != idCancion }.distinctBy { it.id },
            principal = p,
            artistas = artistas.filter { it.id != idArtista }.distinctBy { it.id }.take(MAX_FILA),
            albumes = albumes.filter { it.id != idDisco }.distinctBy { it.id }.take(MAX_FILA),
        )
    }
}
