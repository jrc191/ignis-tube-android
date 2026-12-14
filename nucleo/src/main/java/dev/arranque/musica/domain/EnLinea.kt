package dev.arranque.musica.domain

/** De dónde sale una canción: un archivo del móvil o el catálogo de YouTube Music. */
enum class Origen { LOCAL, YOUTUBE }

/**
 * Uri de las canciones de YouTube Music: `yt://<videoId>`. Se guarda solo el id, nunca el enlace del audio, porque
 * caduca: el motor lo pide justo al reproducir.
 */
object UriEnLinea {
    const val ESQUEMA = "yt://"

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

/** Lo que devuelve una búsqueda en el catálogo en línea. */
data class ResultadosEnLinea(val canciones: List<Cancion>)

/** Un álbum o single del catálogo en línea. `id` es el de su página (browseId); `miniatura`, una URL https. */
data class AlbumEnLinea(val id: String, val titulo: String, val anio: Int?, val miniatura: String?)

/** Una fila de álbumes de la página de un artista, con el título que le da el catálogo («Álbumes», «Sencillos»…). */
data class SeccionAlbumes(val titulo: String, val albumes: List<AlbumEnLinea>)

/** Lo que el catálogo en línea sabe de un artista: su foto, sus canciones populares y sus discos. */
data class ArtistaEnLinea(
    val id: String,
    val nombre: String,
    val foto: String?,
    val populares: List<Cancion>,
    val secciones: List<SeccionAlbumes>,
)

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

/** Convierte una canción en línea en audio que se puede pedir. `renovar`: el enlace anterior falló, pide otro. */
interface ResolutorAudio {
    suspend fun resolver(videoId: String, renovar: Boolean = false): AudioEnLinea
}
