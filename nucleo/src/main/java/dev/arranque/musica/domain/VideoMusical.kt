package dev.arranque.musica.domain

/** Cuándo se pone el vídeo de la canción detrás del reproductor (estilo Escena). */
enum class ModoVideo(val etiqueta: String) {
    NUNCA("Nunca"),
    CON_WIFI("Solo con Wi-Fi"),
    SIEMPRE("Siempre"),
}

/** Un vídeo encontrado en el catálogo: su id, su título, sus artistas y su tipo («MUSIC_VIDEO_TYPE_OMV»…), si se sabe. */
data class CandidatoVideo(val id: String, val titulo: String, val artistas: List<String>, val tipo: String?)

/** Reglas del vídeo del reproductor: cuándo se puede pedir y qué vídeo es el de una canción. */
object ReglasVideo {
    /** Pistas de audio de YouTube Music: su «vídeo» es la portada quieta, así que no valen. */
    private const val SOLO_AUDIO = "MUSIC_VIDEO_TYPE_ATV"

    /**
     * Si ahora se puede poner el vídeo: no con «Nunca» ni con ahorro de datos, solo si YouTube Music está permitido y
     * hay red, y con «Solo con Wi-Fi» solo en una red que no sea de pago por uso.
     */
    fun permitido(modo: ModoVideo, ahorro: Boolean, permitida: Boolean, red: EstadoRed): Boolean =
        modo != ModoVideo.NUNCA && !ahorro && permitida && red.conectada && (modo == ModoVideo.SIEMPRE || !red.dePago)

    /**
     * El primer candidato que es el vídeo de la canción: su título (sin «(Video Oficial)» y demás) contiene el de la
     * canción como palabras enteras, y es de alguno de sus artistas (por los artistas del vídeo o porque su nombre sale
     * en el título). Las pistas solo de audio no cuentan. Null si ninguno encaja.
     */
    fun elegir(titulo: String, artistas: List<String>, candidatos: List<CandidatoVideo>): String? {
        val t = NombresMusica.tituloObra(titulo)
        if (t.isEmpty()) return null
        val nombres = artistas.map(NombresMusica::normalizar).filter { it.isNotEmpty() }
        return candidatos.firstOrNull { c ->
            if (c.tipo == SOLO_AUDIO) return@firstOrNull false
            val ct = " ${NombresMusica.tituloObra(c.titulo)} "
            if (!ct.contains(" $t ")) return@firstOrNull false
            nombres.isEmpty() || c.artistas.any { a -> artistas.any { NombresMusica.mismoArtista(it, a) } } ||
                nombres.any { ct.contains(" $it ") }
        }?.id
    }

    /**
     * Si el vídeo va al compás de la canción: solo cuando duran casi lo mismo (un videoclip con introducción va por su
     * cuenta, en bucle, como un fondo).
     */
    fun sincronizar(duracionCancionMs: Long, duracionVideoMs: Long): Boolean =
        duracionCancionMs > 0 && duracionVideoMs > 0 && kotlin.math.abs(duracionCancionMs - duracionVideoMs) <= 4_000
}

/** El vídeo musical de las canciones, para ponerlo detrás del reproductor. */
interface VideosEnLinea {
    /** El id del videoclip de la canción en el catálogo, o null si no tiene. */
    suspend fun videoMusical(titulo: String, artistas: List<String>): String?
    /** El enlace al vídeo (sin sonido) de `videoId`, en el mismo formato que el audio: se pide por trozos. */
    suspend fun resolverVideo(videoId: String, renovar: Boolean = false): AudioEnLinea
}
