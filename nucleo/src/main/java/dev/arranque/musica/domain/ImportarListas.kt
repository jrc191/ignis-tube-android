package dev.arranque.musica.domain

import kotlin.math.abs

/** Una canción de una lista de otra app: lo que decía el archivo. `duracionMs` 0 si no lo decía. */
data class PistaImportada(val titulo: String, val artistas: List<String>, val album: String = "", val duracionMs: Long = 0)

class ListaImportada(val nombre: String, val pistas: List<PistaImportada>)

/**
 * Lee listas en CSV, como las que sacan de Spotify Exportify, TuneMyMusic o Soundiiz. Cada una llama a las columnas a su manera, así
 * que se reconocen por el nombre. Vale con coma, punto y coma o tabulador.
 */
object LectorCsvListas {
    private val TITULO = listOf("track name", "track title", "title", "name", "song", "song name", "titulo", "nombre", "cancion", "nombre de la cancion")
    private val ARTISTA = listOf("artist name s", "artist names", "artist name", "artists", "artist", "artista", "artistas", "nombre del artista", "nombre s del artista")
    private val ALBUM = listOf("album name", "album title", "album", "nombre del album")
    private val DURACION = listOf("track duration ms", "duration ms", "duracion ms", "duration", "duracion", "length")
    private val LISTA = listOf("playlist name", "playlist", "nombre de la lista", "lista")
    private const val MAX = 10_000

    /** Las listas del archivo (varias, si trae una columna con su nombre), o null si no es un CSV de canciones. */
    fun leer(texto: String, nombre: String): List<ListaImportada>? {
        val limpio = texto.removePrefix("\uFEFF")
        val primera = limpio.lineSequence().firstOrNull { it.isNotBlank() } ?: return null
        val separador = listOf(',', ';', '\t').maxByOrNull { s -> primera.count { it == s } }!!
        val filas = filas(limpio, separador)
        val cabecera = filas.firstOrNull()?.map(NombresMusica::normalizar) ?: return null
        fun columna(nombres: List<String>) = nombres.firstNotNullOfOrNull { n -> cabecera.indexOf(n).takeIf { it >= 0 } }
        val t = columna(TITULO) ?: return null
        val a = columna(ARTISTA) ?: return null
        val al = columna(ALBUM); val d = columna(DURACION); val l = columna(LISTA)
        val porLista = LinkedHashMap<String, MutableList<PistaImportada>>()
        for (f in filas.drop(1).take(MAX)) {
            val titulo = f.getOrNull(t)?.trim().orEmpty()
            if (titulo.isEmpty()) continue
            val lista = l?.let { f.getOrNull(it)?.trim() }?.ifEmpty { null } ?: nombre
            porLista.getOrPut(lista) { ArrayList() } += PistaImportada(titulo, artistas(f.getOrNull(a).orEmpty()), al?.let { f.getOrNull(it)?.trim() }.orEmpty(), d?.let { duracion(f.getOrNull(it).orEmpty()) } ?: 0)
        }
        return porLista.map { (n, p) -> ListaImportada(n, p) }.ifEmpty { null }
    }

    /** Exportify separa los artistas con comas o con punto y coma, y escapa las comas que llevan en el nombre. */
    private fun artistas(t: String): List<String> =
        if ("\\," in t) t.split(Regex("""(?<!\\),""")).map { it.replace("\\,", ",").trim() }.filter { it.isNotEmpty() } else Artistas.separar(t).filter { it.isNotBlank() }

    /** En milisegundos, en segundos o «3:45». */
    private fun duracion(t: String): Long {
        val s = t.trim()
        if (':' in s) return s.split(':').fold(0L) { suma, x -> suma * 60 + (x.trim().toLongOrNull() ?: return 0) } * 1_000
        val n = s.toDoubleOrNull()?.toLong() ?: return 0
        return if (n < 10_000) n * 1_000 else n
    }

    /** Un campo entre comillas puede llevar separadores, saltos de línea y comillas dobladas. */
    private fun filas(t: String, separador: Char): List<List<String>> {
        val salida = ArrayList<List<String>>()
        var fila = ArrayList<String>()
        val campo = StringBuilder()
        var dentro = false
        var i = 0
        fun cerrarFila() { fila += campo.toString(); campo.clear(); if (fila.size > 1 || fila[0].isNotBlank()) salida += fila; fila = ArrayList() }
        while (i < t.length) {
            val c = t[i]
            when {
                dentro && c == '"' && t.getOrNull(i + 1) == '"' -> { campo.append('"'); i++ }
                c == '"' && (dentro || campo.isEmpty()) -> dentro = !dentro
                dentro -> campo.append(c)
                c == separador -> { fila += campo.toString(); campo.clear() }
                c == '\n' -> cerrarFila()
                c != '\r' -> campo.append(c)
            }
            i++
        }
        if (campo.isNotEmpty() || fila.isNotEmpty()) cerrarFila()
        return salida
    }
}

/** Encontrar aquí las canciones de una lista de otra app. Mejor dejar una sin encontrar que poner otra: esas se eligen a mano. */
object EmparejarPistas {
    /** «- Remastered 2011», «(2009 Remaster)»: la misma canción, aunque en otro sitio no lo diga. */
    private val remaster = Regex("""[-–(\[]?\s*(?:\d{4}\s+)?(?:digital\s+)?remaster(?:ed|izad[oa])?(?:\s+version)?(?:\s+\d{4})?\s*[)\]]?""", RegexOption.IGNORE_CASE)
    private const val MARGEN_MS = 15_000L
    private val otraVersion = Regex("""\b(?:en vivo|live|en directo|unplugged|acustic[oa]|acoustic|remix|instrumental|karaoke|cover|tribute|sped up|slowed|demo|edit|mix|version)\b""")

    fun sinRemaster(titulo: String): String = titulo.replace(remaster, " ").trim().ifEmpty { titulo }

    /** Lo que se busca en YouTube Music. */
    fun consulta(p: PistaImportada): String = "${sinRemaster(p.titulo)} ${p.artistas.take(2).joinToString(" ")}".trim()

    private fun comoCancion(p: PistaImportada, titulo: String) = cancionEnLinea("importada00", titulo, p.artistas, p.album, p.duracionMs)

    /** La tuya, si la tienes en la biblioteca. */
    fun local(p: PistaImportada, tuyas: VersionesLocales): Cancion? =
        listOf(p.titulo, sinRemaster(p.titulo)).distinct().firstNotNullOfOrNull { tuyas.automatica(comoCancion(p, it)) }

    /** La misma canción entre lo que da la búsqueda, o null si ninguna lo es con seguridad. */
    fun elegir(p: PistaImportada, candidatas: List<Cancion>): Cancion? {
        CoincidenciasEnLinea.equivalente(comoCancion(p, p.titulo), candidatas)?.let { return it }
        val titulo = NombresMusica.tituloObra(sinRemaster(p.titulo))
        val artistas = p.artistas.map(NombresMusica::normalizar).filter { it.isNotEmpty() }.toSet()
        return candidatas.firstOrNull { c ->
            NombresMusica.tituloObra(sinRemaster(c.titulo)) == titulo && c.artistas.any { NombresMusica.normalizar(it) in artistas } &&
                (p.duracionMs <= 0 || c.duracionMs <= 0 || abs(p.duracionMs - c.duracionMs) <= MARGEN_MS)
        }
            // Un título más largo («Shakira: Bzrp Music Sessions, Vol. 53») solo vale con los mismos artistas y lo mismo de duración.
            ?: candidatas.firstOrNull { c ->
                val suyo = NombresMusica.tituloObra(sinRemaster(c.titulo))
                val suyos = c.artistas.map(NombresMusica::normalizar).toSet()
                titulo.isNotEmpty() && suyo.isNotEmpty() && p.duracionMs > 0 && c.duracionMs > 0 && abs(p.duracionMs - c.duracionMs) <= CoincidenciasEnLinea.MARGEN_MS &&
                    suyos == artistas && (" $titulo " in " $suyo " || " $suyo " in " $titulo ") && otraVersion.containsMatchIn(suyo) == otraVersion.containsMatchIn(titulo)
            }
    }
}
