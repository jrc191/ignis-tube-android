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
