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
    /** Los que sube el artista o su sello. Los demás son pistas de audio (la portada quieta) o de aficionados. */
    private val OFICIALES = setOf("MUSIC_VIDEO_TYPE_OMV", "MUSIC_VIDEO_TYPE_OFFICIAL_SOURCE_MUSIC")
    /** Palabras de un vídeo que no es el de la canción (o que llenaría la pantalla de texto), si su título no las trae. */
    private val AJENAS = setOf("lyric", "lyrics", "letra", "letras", "instrumental", "karaoke", "cover", "remix", "live", "directo", "vivo", "reaction", "behind", "making")
    /** Valen, pero antes el videoclip de verdad. */
    private val MENORES = setOf("visualizer", "visualiser", "visualizador", "audio")

    /**
     * Si ahora se puede poner el vídeo: no con «Nunca» ni con ahorro de datos, solo si YouTube Music está permitido y
     * hay red, y con «Solo con Wi-Fi» solo en una red que no sea de pago por uso.
     */
    fun permitido(modo: ModoVideo, ahorro: Boolean, permitida: Boolean, red: EstadoRed): Boolean =
        modo != ModoVideo.NUNCA && !ahorro && permitida && red.conectada && (modo == ModoVideo.SIEMPRE || !red.dePago)

    /**
     * El candidato que es el vídeo de la canción: oficial (los de aficionados suelen ser la letra o la portada quieta), con
     * el título de la canción como palabras enteras y de alguno de sus artistas (por los del vídeo o porque su nombre sale
     * en el título). Antes el videoclip que el «visualizer». Null si ninguno encaja.
     */
    fun elegir(titulo: String, artistas: List<String>, candidatos: List<CandidatoVideo>): String? {
        val t = NombresMusica.tituloObra(titulo)
        if (t.isEmpty()) return null
        val propias = t.split(' ').toSet()
        val nombres = artistas.map(NombresMusica::normalizar).filter { it.isNotEmpty() }
        val buenos = candidatos.filter { c ->
            if (c.tipo != null && c.tipo !in OFICIALES) return@filter false
            val ct = " ${NombresMusica.tituloObra(c.titulo)} "
            if (!ct.contains(" $t ") || palabras(c.titulo).any { it in AJENAS && it !in propias }) return@filter false
            nombres.isEmpty() || c.artistas.any { a -> artistas.any { NombresMusica.mismoArtista(it, a) } } || nombres.any { ct.contains(" $it ") }
        }
        return (buenos.firstOrNull { c -> palabras(c.titulo).none { it in MENORES && it !in propias } } ?: buenos.firstOrNull())?.id
    }

    /** Las del título entero: `tituloObra` ya ha quitado «(Lyric Video)», y aquí hace falta verlo. */
    private fun palabras(titulo: String) = NombresMusica.normalizar(titulo).split(' ')

    /**
     * Si los fotogramas de un vídeo (cada uno reducido a pocos puntos de brillo, 0–255) son siempre la misma imagen: la
     * portada quieta con el audio, que no merece ponerse de fondo.
     */
    fun imagenFija(fotogramas: List<IntArray>): Boolean {
        if (fotogramas.size < 2) return false
        val a = fotogramas.first()
        return fotogramas.drop(1).all { b -> b.size == a.size && a.indices.sumOf { kotlin.math.abs(a[it] - b[it]) } <= 6 * a.size }
    }

    /** La miniatura del vídeo, en HD (para la tarjeta de compartir). */
    fun miniatura(videoId: String): String = "https://i.ytimg.com/vi/$videoId/maxresdefault.jpg"

    /** Tres fotogramas del vídeo, para saber si se mueve ([imagenFija]). */
    fun fotogramas(videoId: String): List<String> = (1..3).map { "https://i.ytimg.com/vi/$videoId/maxres$it.jpg" }

    /**
     * Si el vídeo va al compás de la canción sin haber podido comparar su audio ([SincroniaVideo]): solo cuando duran casi lo
     * mismo. Si no, va por su cuenta, en bucle, como un fondo.
     */
    fun sincronizar(duracionCancionMs: Long, duracionVideoMs: Long): Boolean =
        duracionCancionMs > 0 && duracionVideoMs > 0 && kotlin.math.abs(duracionCancionMs - duracionVideoMs) <= 4_000
}

/** El vídeo musical de las canciones, para ponerlo detrás del reproductor. */
interface VideosEnLinea {
    /** El id del videoclip de la canción en el catálogo, o null si no tiene. */
    suspend fun videoMusical(titulo: String, artistas: List<String>): String?
    /**
     * Descarga el vídeo (sin sonido) de `videoId` en `destino`, según se va viendo: `posicion` dice por dónde va. Como mucho
     * de `altura` puntos ([CalidadVideo]); si no lo hay tan grande, el mayor que haya. Acaba cuando está entero; si el catálogo lo corta antes, lanza una excepción y lo guardado sigue valiendo.
     */
    suspend fun descargarVideo(videoId: String, destino: VideoEnDisco, altura: Int, posicion: () -> Long)
    /** Descarga entero el audio de `videoId` para compararlo, no para oírlo: en la calidad más baja o, con `alta`, en la normal. */
    suspend fun descargarAudio(videoId: String, destino: java.io.File, alta: Boolean = false)
}

/**
 * A qué resolución se pide el videoclip. En automático la decide [altura] según la pantalla y la red, y baja un escalón si
 * el móvil o la conexión no pueden con ella.
 */
enum class CalidadVideo(val etiqueta: String, val puntos: Int?) {
    AUTOMATICA("Automática", null), P480("480p", 480), P720("720p", 720), P1080("1080p", 1080);

    /**
     * La altura que se pide. `ladoCorto`: puntos del lado corto de la pantalla (un vídeo apaisado a pantalla completa no
     * enseña más). `kbps`: la velocidad que calcula el sistema (0 = no se sabe). `tope`: lo más con lo que ha podido el móvil.
     */
    fun altura(red: EstadoRed, kbps: Int, ladoCorto: Int, tope: Int = MAXIMA): Int = puntos ?: when {
        // Con datos móviles, lo justo: 1080p gasta varias veces más.
        red.dePago || kbps in 1 until KBPS_720 -> BASE
        ladoCorto < PANTALLA_1080 || kbps in 1 until KBPS_1080 -> 720
        else -> MAXIMA
    }.coerceAtMost(tope)

    companion object {
        const val BASE = 480
        const val MAXIMA = 1080
        /** Con margen: el sistema da la pantalla en dp y al pasarla a puntos se pierde alguno (1079 en vez de 1080). */
        private const val PANTALLA_1080 = 1000
        private const val KBPS_720 = 6_000
        private const val KBPS_1080 = 12_000

        /** El escalón siguiente hacia abajo, o null si ya es el último. */
        fun menor(altura: Int): Int? = entries.mapNotNull { it.puntos }.filter { it < altura }.maxOrNull()

        /** Lo que se espera a la parte que toca antes de pensar en bajar de resolución. */
        private const val ESPERA_MS = 10_000L

        /**
         * Si la descarga no da para esta resolución: lleva `esperaMs` esperando a la parte que toca y, al ritmo con que han
         * llegado `llegadoMs` de vídeo, para los `faltanMs` que quedan hasta ella aún hay para rato.
         */
        fun noLlega(esperaMs: Long, llegadoMs: Long, faltanMs: Long): Boolean =
            esperaMs >= ESPERA_MS && (llegadoMs <= 0 || faltanMs.toDouble() * esperaMs / llegadoMs > ESPERA_MS)
    }
}
