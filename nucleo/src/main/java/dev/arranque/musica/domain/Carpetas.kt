package dev.arranque.musica.domain

import java.io.ByteArrayOutputStream
import java.util.Locale

/** Una carpeta dentro de una de las carpetas elegidas: `raiz` es el árbol elegido y `partes`, las subcarpetas hasta ella. */
data class RutaCarpeta(val raiz: String, val partes: List<String> = emptyList()) {
    val nombre: String get() = partes.lastOrNull() ?: ExploradorCarpetas.nombreRaiz(raiz)
    /** «Música › Artista › Álbum». */
    val camino: String get() = (listOf(ExploradorCarpetas.nombreRaiz(raiz)) + partes).joinToString(" › ")
    fun hija(nombre: String) = RutaCarpeta(raiz, partes + nombre)
    /** true si `otra` es esta carpeta o está dentro de ella. */
    fun contiene(otra: RutaCarpeta) = raiz == otra.raiz && otra.partes.size >= partes.size && otra.partes.subList(0, partes.size) == partes
}

/** Una subcarpeta con todas las canciones que hay dentro, también en sus subcarpetas. */
class Subcarpeta(val ruta: RutaCarpeta, val canciones: List<Cancion>)

/** Lo que se ve al abrir una carpeta: sus subcarpetas y las canciones que están directamente en ella. */
class ContenidoCarpeta(val subcarpetas: List<Subcarpeta>, val canciones: List<Cancion>)

/**
 * Explorar la biblioteca por carpetas, como en el almacenamiento. La ruta se saca del URI de cada canción
 * (`…/tree/<árbol>/document/<árbol>/Artista/Álbum/pista.flac`), así que no hace falta volver a leer el disco.
 * Si el proveedor usa identificadores sin ruta, la canción se queda en la carpeta elegida.
 */
object ExploradorCarpetas {
    private val porNombre = compareBy<String> { it.lowercase(Locale.ROOT) }
    private val porPista = compareBy<Cancion>({ it.pista <= 0 }, { it.pista }, { it.titulo.lowercase(Locale.ROOT) })

    /** Subcarpetas desde la carpeta elegida hasta la canción (sin el nombre del fichero). */
    fun partes(uri: String): List<String> {
        val arbol = decodificar(uri.substringAfter("/tree/", "").substringBefore('/'))
        val doc = decodificar(uri.substringAfter("/document/", ""))
        if (arbol.isEmpty() || doc.isEmpty()) return emptyList()
        val prefijo = if (arbol.endsWith(':') || arbol.endsWith('/')) arbol else "$arbol/"
        if (!doc.startsWith(prefijo)) return emptyList()
        return doc.removePrefix(prefijo).split('/').dropLast(1).filter { it.isNotBlank() }
    }

    fun ruta(c: Cancion) = RutaCarpeta(c.carpeta, partes(c.uri))

    /** Nombre corto de una carpeta elegida: la última parte de su ruta. */
    fun nombreRaiz(raiz: String): String {
        val d = decodificar(raiz.substringAfter("/tree/", raiz).substringBefore('/'))
        return d.substringAfterLast(':').substringAfterLast('/').ifBlank { "Almacenamiento" }
    }

    /** Las carpetas elegidas que tienen canciones. */
    fun raices(canciones: List<Cancion>): List<Subcarpeta> =
        canciones.groupBy { it.carpeta }.map { (r, cs) -> Subcarpeta(RutaCarpeta(r), cs) }.sortedWith(compareBy(porNombre) { it.ruta.nombre })

    /** Contenido de `carpeta`. `rutas` es la ruta de cada canción por id (se calcula una vez para toda la biblioteca). */
    fun contenido(canciones: List<Cancion>, carpeta: RutaCarpeta, rutas: (Cancion) -> RutaCarpeta = ::ruta): ContenidoCarpeta {
        val directas = ArrayList<Cancion>()
        val hijas = LinkedHashMap<String, MutableList<Cancion>>()
        val n = carpeta.partes.size
        for (c in canciones) {
            val r = rutas(c)
            if (!carpeta.contiene(r)) continue
            if (r.partes.size == n) directas += c else hijas.getOrPut(r.partes[n]) { ArrayList() } += c
        }
        val subcarpetas = hijas.entries.sortedWith(compareBy(porNombre) { it.key })
            .map { (nombre, cs) -> Subcarpeta(carpeta.hija(nombre), cs.sortedWith(compareBy<Cancion> { rutas(it).partes.joinToString("/").lowercase(Locale.ROOT) }.then(porPista))) }
        return ContenidoCarpeta(subcarpetas, directas.sortedWith(porPista))
    }

    /** Deshace el `%XX` de los URI (UTF-8). No convierte «+» en espacio: en los URI de documentos «+» es literal. */
    fun decodificar(s: String): String {
        if ('%' !in s) return s
        val bytes = ByteArrayOutputStream(s.length)
        var i = 0
        while (i < s.length) {
            val esHex = s[i] == '%' && i + 2 <= s.lastIndex && s[i + 1].digitToIntOrNull(16) != null && s[i + 2].digitToIntOrNull(16) != null
            if (esHex) { bytes.write(s.substring(i + 1, i + 3).toInt(16)); i += 3; continue }
            val cp = s.codePointAt(i)
            bytes.write(String(Character.toChars(cp)).toByteArray(Charsets.UTF_8))
            i += Character.charCount(cp)
        }
        return bytes.toString(Charsets.UTF_8.name())
    }
}
