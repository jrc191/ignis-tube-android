package dev.arranque.musica.domain

/** Reglas de la página de artista: último lanzamiento, cómo se describe un disco y las páginas de canciones. */
object Discografia {
    /** Canciones por página en «Populares» y «En tu biblioteca». */
    const val POR_PAGINA = 5

    /**
     * El lanzamiento más reciente: el de año más alto. Entre los del mismo año, el primero que aparece (el catálogo pone
     * cada sección de más nuevo a más viejo, y los sencillos suelen ir detrás de los álbumes).
     */
    fun ultimoLanzamiento(secciones: List<SeccionAlbumes>): AlbumEnLinea? {
        var mejor: AlbumEnLinea? = null
        for (a in secciones.flatMap { it.albumes }) {
            val m = mejor
            if (m == null || (a.anio ?: Int.MIN_VALUE) > (m.anio ?: Int.MIN_VALUE)) mejor = a
        }
        return mejor
    }

    /** El tipo como se enseña: «Sencillo», «EP», «Álbum»… (el catálogo puede darlo en inglés). Null si no se sabe. */
    fun tipo(crudo: String?): String? {
        val t = crudo?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return when (NombresMusica.normalizar(t)) {
            "single", "sencillo" -> "Sencillo"
            "ep" -> "EP"
            "album" -> "Álbum"
            else -> t
        }
    }

    /** «EP · 2026 · 5 pistas»: lo que se sepa, en ese orden. */
    fun detalle(tipo: String?, anio: Int?, pistas: Int?): String = listOfNotNull(
        tipo(tipo),
        anio?.toString(),
        pistas?.takeIf { it > 0 }?.let { if (it == 1) "1 pista" else "$it pistas" },
    ).joinToString(" · ")

    /** Lista en páginas de [POR_PAGINA]. */
    fun <T> paginas(lista: List<T>, tam: Int = POR_PAGINA): List<List<T>> = lista.chunked(tam.coerceAtLeast(1))
}

/** Seguir a un artista: como seguidor (sale antes en búsquedas y en Explorar) o como fan (además, avisos de novedades). */
enum class ModoSeguir { SEGUIDOR, FAN }

/** Un artista seguido. `conocidos`: ids de los discos que ya había al seguirlo o en la última comprobación. */
data class ArtistaSeguido(
    val id: String,
    val nombre: String,
    val foto: String?,
    val modo: ModoSeguir,
    val desde: Long,
    val conocidos: Set<String> = emptySet(),
)

/** Reglas de los artistas seguidos, sin Android. */
object Seguidos {
    /** Cuánto pesa una canción según sus artistas: 2 si alguno es de un fan, 1 si es de un seguido, 0 si no. */
    fun peso(c: Cancion, seguidos: Collection<ArtistaSeguido>): Int {
        if (seguidos.isEmpty()) return 0
        var p = 0
        for (s in seguidos) if (c.artistas.any { NombresMusica.mismoArtista(it, s.nombre) }) {
            p = maxOf(p, if (s.modo == ModoSeguir.FAN) 2 else 1)
            if (p == 2) break
        }
        return p
    }

    /** Primero lo de los fans, luego lo de los seguidos y luego lo demás; dentro de cada grupo, el orden de antes. */
    fun priorizar(canciones: List<Cancion>, seguidos: Collection<ArtistaSeguido>): List<Cancion> =
        if (seguidos.isEmpty()) canciones else canciones.sortedByDescending { peso(it, seguidos) }

    /** Discos que no se conocían. La primera vez (sin conocidos) no hay novedades: es lo que ya había. */
    fun novedades(conocidos: Set<String>, actuales: List<AlbumEnLinea>): List<AlbumEnLinea> =
        if (conocidos.isEmpty()) emptyList() else actuales.filter { it.id !in conocidos }.distinctBy { it.id }

    /** Los ids que se recuerdan tras comprobar: los de antes y los de ahora (un disco que desaparece no vuelve a avisar). */
    fun recordar(conocidos: Set<String>, actuales: List<AlbumEnLinea>): Set<String> = conocidos + actuales.map { it.id }

    /** Texto del aviso de novedades de un artista. */
    fun aviso(artista: String, nuevos: List<AlbumEnLinea>): String = when (nuevos.size) {
        0 -> ""
        1 -> "Nuevo de $artista: ${nuevos[0].titulo}"
        else -> "$artista tiene ${nuevos.size} novedades: ${nuevos.joinToString(", ") { it.titulo }}"
    }
}
