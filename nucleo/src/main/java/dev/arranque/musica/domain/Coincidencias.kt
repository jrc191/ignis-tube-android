package dev.arranque.musica.domain

import java.text.Normalizer
import kotlin.math.abs

/**
 * Nombres de artistas y títulos comparables entre la biblioteca y el catálogo en línea, que los escriben distinto:
 * «Rosalía» y «ROSALIA», «Despechá (feat. X)» y «Despechá».
 */
object NombresMusica {
    private val marcas = Regex("\\p{M}+")
    /** «feat.», «ft.» o «featuring» como palabra suelta, y todo lo que va detrás. */
    private val colaboracion = Regex("""\s(?:feat\.?|ft\.?|featuring)\s.*$""")
    /** Un paréntesis o corchete que empieza por «feat.»/«ft.»/«with»: «(feat. X)», «[ft. X]». */
    private val parentesisColaboracion = Regex("""[(\[]\s*(?:feat\.?|ft\.?|featuring|with)\s[^)\]]*[)\]]""")
    private val signos = Regex("[^\\p{L}\\p{N}]+")

    /** Minúsculas, sin acentos ni signos, sin colaboraciones («feat. …») y con un solo espacio entre palabras. */
    fun normalizar(texto: String): String {
        var t = Normalizer.normalize(texto.lowercase(), Normalizer.Form.NFD).replace(marcas, "")
        t = t.replace(parentesisColaboracion, " ")
        t = " $t ".replace(colaboracion, " ")
        return t.replace(signos, " ").trim()
    }

    /** Un paréntesis o corchete de vídeo: «(Video Oficial)», «(Official Music Video)», «[Lyric Video]», «(Audio)». */
    private val parentesisVideo = Regex("""[(\[][^)\]]*\b(?:video|vídeo|videoclip|audio|lyrics?|letra|visuali[sz]er|visualizador)\b[^)\]]*[)\]]""")
    /** Lo mismo tras un guion o una barra al final: «LUNA - Video Oficial», «Normal | Official Audio». */
    private val sufijoVideo = Regex("""\s[-|–]\s*(?:official|oficial)?\s*(?:music\s)?(?:video|vídeo|videoclip|audio|lyric video)(?:\s(?:official|oficial))?\s*$""")

    /**
     * El título de la canción sin lo que la marca como vídeo o audio, normalizado: «LUNA (Video Oficial)» y «LUNA» son
     * la misma obra. Un remix o un directo («(Remix)», «(En Vivo)») siguen siendo otra.
     */
    fun tituloObra(texto: String): String = normalizar(texto.lowercase().replace(parentesisVideo, " ").replace(sufijoVideo, ""))

    /** ¿Es el mismo artista? Compara los nombres normalizados (un nombre vacío no coincide con nada). */
    fun mismoArtista(a: String, b: String): Boolean {
        val na = normalizar(a)
        return na.isNotEmpty() && na == normalizar(b)
    }
}

/** Canciones del catálogo en línea que ya están en la biblioteca, para no enseñarlas dos veces. */
object CoincidenciasEnLinea {
    /** Diferencia de duración que aún cuenta como la misma grabación (los catálogos redondean distinto). */
    const val MARGEN_MS = 3_000L

    /**
     * Misma canción: mismo título normalizado, algún artista en común y duración a ±[MARGEN_MS]. Si una de las dos no
     * tiene duración (0), basta con título y artista.
     */
    fun mismaCancion(local: Cancion, enLinea: Cancion): Boolean {
        val titulo = NombresMusica.normalizar(local.titulo)
        if (titulo.isEmpty() || titulo != NombresMusica.normalizar(enLinea.titulo)) return false
        val artistasLocal = local.artistas.map(NombresMusica::normalizar).filter { it.isNotEmpty() }.toSet()
        if (enLinea.artistas.none { NombresMusica.normalizar(it) in artistasLocal }) return false
        if (local.duracionMs <= 0 || enLinea.duracionMs <= 0) return true
        return abs(local.duracionMs - enLinea.duracionMs) <= MARGEN_MS
    }

    /** Diferencia de duración que se acepta al buscar la misma canción en el catálogo para oírla en su lugar. */
    const val MARGEN_RESPALDO_MS = 12_000L

    /**
     * La versión de `local` en el catálogo, entre los resultados de buscarla (en su orden), para oírla cuando el archivo no
     * se puede: la misma ([mismaCancion]) o, si no hay, una con el mismo título y algún artista en común a ±
     * [MARGEN_RESPALDO_MS] (el vídeo oficial dura un poco más o menos). Si ninguna encaja, null: mejor saltar la canción
     * que poner otra.
     */
    fun equivalente(local: Cancion, candidatas: List<Cancion>): Cancion? {
        candidatas.firstOrNull { mismaCancion(local, it) }?.let { return it }
        val titulo = NombresMusica.normalizar(local.titulo)
        if (titulo.isEmpty()) return null
        val artistasLocal = local.artistas.map(NombresMusica::normalizar).filter { it.isNotEmpty() }.toSet()
        return candidatas.firstOrNull { c ->
            NombresMusica.normalizar(c.titulo) == titulo &&
                c.artistas.any { NombresMusica.normalizar(it) in artistasLocal } &&
                (local.duracionMs <= 0 || c.duracionMs <= 0 || abs(local.duracionMs - c.duracionMs) <= MARGEN_RESPALDO_MS)
        }
    }

    /** Las de `enLinea` que no están ya en `locales`, en el mismo orden. */
    fun sinDuplicados(locales: List<Cancion>, enLinea: List<Cancion>): List<Cancion> =
        enLinea.filter { e -> locales.none { mismaCancion(it, e) } }

    /**
     * La misma canción aunque sea otra grabación o tenga otro id (el videoclip y el audio de YouTube, tu copia y la del
     * catálogo): mismo título normalizado y algún artista en común, sin mirar la duración. Para no repetirla en una
     * cola; un remix o un directo llevan otro título y cuentan como otra.
     */
    fun mismaObra(a: Cancion, b: Cancion): Boolean {
        val t = NombresMusica.tituloObra(a.titulo)
        if (t.isEmpty() || t != NombresMusica.tituloObra(b.titulo)) return false
        val artistasA = a.artistas.map(NombresMusica::normalizar).filter { it.isNotEmpty() }.toSet()
        return b.artistas.any { NombresMusica.normalizar(it) in artistasA }
    }

    /** La lista sin las que repiten una canción anterior según [mismaObra] (se queda la primera), en el mismo orden. */
    fun sinRepetir(canciones: List<Cancion>): List<Cancion> {
        val vistas = ObrasVistas()
        return canciones.filter { vistas.anotar(it) }
    }
}

/** Canciones ya vistas según [CoincidenciasEnLinea.mismaObra], por título: comprobar una es rápido aunque haya cientos. */
class ObrasVistas {
    private val porTitulo = HashMap<String, MutableList<Set<String>>>()

    /** Apunta la canción; false si ya había otra versión de ella (un título vacío nunca repite). */
    fun anotar(c: Cancion): Boolean {
        val t = NombresMusica.tituloObra(c.titulo)
        if (t.isEmpty()) return true
        val artistas = c.artistas.map(NombresMusica::normalizar).filter { it.isNotEmpty() }.toSet()
        val mismas = porTitulo.getOrPut(t) { ArrayList() }
        if (mismas.any { vistos -> artistas.any { it in vistos } }) return false
        mismas += artistas
        return true
    }
}
