package dev.arranque.musica.domain

/** De dónde sale una canción: un archivo del móvil o el catálogo de YouTube Music. */
enum class Origen { LOCAL, YOUTUBE }

/**
 * Uri de las canciones de YouTube Music: `yt://<videoId>`. Se guarda solo el id, nunca el enlace del audio, porque
 * caduca: el motor lo pide justo al reproducir.
 */
object UriEnLinea {
    const val ESQUEMA = "yt://"
    /**
     * Carpeta con que se guardan en la base las canciones de YouTube Music que se ponen en listas. No es una carpeta del
     * móvil: esas canciones no salen en la biblioteca, solo en sus listas.
     */
    const val CARPETA = "youtube:"

    /** Un id de vídeo de YouTube: 11 caracteres de base64 para URL. */
    private val idValido = Regex("[A-Za-z0-9_-]{11}")

    fun de(videoId: String): String {
        require(idValido.matches(videoId)) { "Id de vídeo no válido: «$videoId»" }
        return ESQUEMA + videoId
    }

    /** El id de vídeo de una uri `yt://…`, o null si no lo es o el id no es válido. */
    fun videoId(uri: String): String? =
        uri.takeIf { it.startsWith(ESQUEMA) }?.substring(ESQUEMA.length)?.takeIf(idValido::matches)

    fun origen(uri: String): Origen = if (uri.startsWith(ESQUEMA)) Origen.YOUTUBE else Origen.LOCAL
}

/** Una canción del catálogo de YouTube Music con los datos de la búsqueda. El id no choca con los de los archivos. */
fun cancionEnLinea(videoId: String, titulo: String, artistas: List<String>, album: String?, duracionMs: Long): Cancion =
    Cancion(
        id = "yt-$videoId",
        uri = UriEnLinea.de(videoId),
        titulo = titulo,
        artista = artistas.filter { it.isNotBlank() }.joinToString(", "),
        album = album.orEmpty(),
        duracionMs = duracionMs,
        pista = 0,
        formato = "yt",
        carpeta = "",
        lrcUri = null,
    )

/** El resultado que el catálogo pone primero en una búsqueda («resultado principal»): una canción, un artista o un disco. */
sealed interface ElementoEnLinea {
    data class DeCancion(val cancion: Cancion) : ElementoEnLinea
    data class DeArtista(val artista: ArtistaResumen) : ElementoEnLinea
    data class DeDisco(val disco: AlbumEnLinea) : ElementoEnLinea
}

/** Lo que devuelve una búsqueda en el catálogo en línea: el resultado principal, artistas, discos y canciones. */
data class ResultadosEnLinea(
    val canciones: List<Cancion>,
    val principal: ElementoEnLinea? = null,
    val artistas: List<ArtistaResumen> = emptyList(),
    val albumes: List<AlbumEnLinea> = emptyList(),
)

/** Un álbum o single del catálogo en línea. `id` es el de su página (browseId); `miniatura`, una URL https. */
data class AlbumEnLinea(val id: String, val titulo: String, val anio: Int?, val miniatura: String?, val artista: String = "")

/** Enlace opaco del catálogo a una página con más elementos («ver todo» de una sección). */
data class EnlaceEnLinea(val id: String, val params: String?)

/**
 * Una fila de álbumes de la página de un artista, con el título que le da el catálogo («Álbumes», «Sencillos»…).
 * `mas`: hay más de los que se ven y se pueden pedir con [CatalogoEnLinea.mas].
 */
data class SeccionAlbumes(val titulo: String, val albumes: List<AlbumEnLinea>, val mas: EnlaceEnLinea? = null)

/** Un artista en una lista (similares, seguidos): lo justo para enseñarlo y abrir su página. */
data class ArtistaResumen(val id: String, val nombre: String, val foto: String?)

/**
 * Lo que el catálogo en línea sabe de un artista: su foto (cuadrada), el banner de su cabecera (apaisado), sus oyentes
 * («37,4 M oyentes mensuales», como lo dé el catálogo), sus canciones populares, sus discos y artistas parecidos.
 * `todas`: la lista del catálogo con todas sus canciones populares (las de la página son solo las primeras cinco).
 */
data class ArtistaEnLinea(
    val id: String,
    val nombre: String,
    val foto: String?,
    val populares: List<Cancion>,
    val secciones: List<SeccionAlbumes>,
    val banner: String? = null,
    val oyentes: String? = null,
    val similares: List<ArtistaResumen> = emptyList(),
    val todas: String? = null,
)

/** Una lista de reproducción de YouTube Music (de su portada: las de actualidad, las del momento…). */
data class ListaEnLinea(val id: String, val titulo: String, val autor: String, val miniatura: String?)

/**
 * Un género o un momento de YouTube Music («Pop latino», «Para entrenar»): lo que abre su página (`id` y `params`), su
 * nombre, su color (ARGB, si el catálogo lo da) y el grupo en el que sale («Géneros», «Estados de ánimo y momentos»).
 */
data class GeneroEnLinea(val id: String, val params: String?, val titulo: String, val color: Long?, val grupo: String?)

/** Una fila de la página de un género: su título y sus listas. */
data class SeccionListas(val titulo: String, val listas: List<ListaEnLinea>)

/** Un disco con sus canciones. `tipo` es el que da el catálogo («Álbum», «EP», «Sencillo»…), si lo da. */
data class DiscoEnLinea(val album: AlbumEnLinea, val tipo: String?, val artista: String, val canciones: List<Cancion>)

/** Catálogo en línea (YouTube Music). Lanza excepción si no hay red o el servicio falla. */
interface CatalogoEnLinea {
    suspend fun buscar(consulta: String): ResultadosEnLinea
    /** Lo que el catálogo propone mientras se escribe `texto` (como mucho unas pocas búsquedas). */
    suspend fun sugerencias(texto: String): List<String>
    /** Canciones parecidas a la del vídeo `videoId` (su radio), sin ella misma. */
    suspend fun radio(videoId: String): List<Cancion>
    /**
     * El artista cuyo nombre coincide con `nombre` (ver [NombresMusica.mismoArtista]), o null si el catálogo no tiene
     * ninguno que coincida.
     */
    suspend fun artista(nombre: String): ArtistaEnLinea?
    /** Solo álbumes, EP y sencillos. En [buscar], el que mejor encaja va aparte y salen pocos más. */
    suspend fun buscarAlbumes(consulta: String): List<AlbumEnLinea>
    /** Un disco (por el id de [AlbumEnLinea]) con sus canciones, o null si no existe. */
    suspend fun disco(id: String): DiscoEnLinea?
    /** Todos los discos de una sección que tiene más de los que se ven. */
    suspend fun mas(enlace: EnlaceEnLinea): List<AlbumEnLinea>
    /** Las listas que destaca ahora el catálogo en su portada. */
    suspend fun listasActuales(): List<ListaEnLinea>
    /** Las canciones de una lista del catálogo. */
    suspend fun cancionesDeLista(id: String): List<Cancion>
    /** Los géneros y momentos del catálogo, en su orden. */
    suspend fun generos(): List<GeneroEnLinea>
    /** Las filas de listas de la página de un género. */
    suspend fun paginaGenero(id: String, params: String?): List<SeccionListas>
    /** Miniatura de la canción (URL https), si se conoce. */
    fun miniatura(videoId: String): String?
}

/**
 * Audio de una canción en línea, listo para pedir por HTTP. `url` caduca (`caducaMs`, hora del sistema) y YouTube
 * corta las descargas largas, así que se pide por trozos de `trozo` bytes como mucho.
 */
class AudioEnLinea(
    val videoId: String,
    val url: String,
    val cabeceras: Map<String, String>,
    val tamano: Long?,
    val trozo: Long,
    val caducaMs: Long?,
    val mime: String?,
) {
    /** Si aún vale, dejando `margenMs` para que no caduque a mitad de una petición. */
    fun vigente(ahoraMs: Long, margenMs: Long = 60_000): Boolean = caducaMs == null || ahoraMs + margenMs < caducaMs

    /**
     * Último byte (incluido) de la petición que empieza en `posicion`: hasta el final del trozo, sin pasar del final
     * del archivo ni de `pedidos` bytes si se pide menos.
     */
    fun finTrozo(posicion: Long, pedidos: Long? = null): Long {
        require(posicion >= 0)
        var fin = posicion + trozo - 1
        if (pedidos != null) fin = minOf(fin, posicion + pedidos - 1)
        if (tamano != null) fin = minOf(fin, tamano - 1)
        return fin
    }

    override fun toString() = "AudioEnLinea(videoId=$videoId, tamano=$tamano, trozo=$trozo)"
}

/** YouTube Music no da el audio de esta canción, ni pidiéndolo varias veces: se pasa a la siguiente. */
class AudioNoDisponible(videoId: String, causa: Throwable? = null) : java.io.IOException("YouTube Music no da el audio de $videoId", causa)

/** Convierte una canción en línea en audio que se puede pedir. `renovar`: el enlace anterior falló, pide otro. */
interface ResolutorAudio {
    suspend fun resolver(videoId: String, renovar: Boolean = false): AudioEnLinea
}
