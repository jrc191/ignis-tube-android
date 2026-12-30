package dev.arranque.musica.red

import dev.arranque.musica.domain.Artistas
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.CoincidenciasEnLinea
import dev.arranque.musica.domain.NombresMusica
import dev.arranque.musica.domain.VersionesLocales
import kotlinx.serialization.Serializable
import kotlin.math.abs

/**
 * La misma música guardada en el móvil y en el PC. Cada uno copia del otro los archivos que le faltan, por la red de casa, y los
 * guarda con el id que tienen allí: así las listas, que van por id, valen en los dos sin tocar nada. Lo lleva el PC, que baja lo del
 * móvil (con la ruta del audio de siempre) y le sube lo suyo. Borrar una canción en uno no la borra en el otro.
 */
object Copias {
    /** POST con [PlanCopias]: qué le falta al móvil. */
    const val PLAN = "/v1/copias/plan"
    /** PUT con el archivo y, en [CABECERA], su [CancionRed] en JSON y Base64. */
    fun ruta(id: String) = "/v1/copias/$id"
    const val RAIZ = "/v1/copias/"
    const val CABECERA = "X-Ignis-Cancion"

    /** «Carpeta» con que se guardan en la base las copiadas. */
    const val CARPETA = "copias:Copiadas"
    /** Las que ya estaban en los dos: el id de allí con el archivo de aquí. No se enseñan (ya sale la de aquí), pero valen en las listas. */
    const val GEMELA = "gemela:"

    /** Dónde van los archivos, dentro de la música de cada aparato. Al leer carpetas se saltan: ya están en la biblioteca. */
    const val EN_PC = "Ignis Tube (del móvil)"
    const val EN_MOVIL = "Ignis Tube (del PC)"
    fun esCopia(ruta: String) = ruta.replace('\\', '/').let { "/$EN_PC/" in it || "/$EN_MOVIL/" in it }

    /** De las `suyas`, las que ya están aquí con otro archivo: id de allí → la de aquí (la de duración más parecida). */
    fun gemelas(mias: List<Cancion>, suyas: List<Cancion>): Map<String, Cancion> {
        val porTitulo = HashMap<String, MutableList<Ficha>>()
        for (m in mias) for (f in fichas(m)) porTitulo.getOrPut(f.titulo) { ArrayList(1) } += f
        return suyas.mapNotNull { s ->
            fichas(s).flatMap { f -> porTitulo[f.titulo].orEmpty().filter { sonLaMisma(it, f) } }
                .minByOrNull { abs(it.cancion.duracionMs - s.duracionMs) }?.let { s.id to it.cancion }
        }.toMap()
    }

    /** Cómo se puede llamar una canción. `artistas` vacío: no se sabe de quién es. */
    private class Ficha(val cancion: Cancion, val titulo: String, val artistas: Set<String>)

    /** Con sus etiquetas y, si no trae artista, también leyendo «Artista - Título», que es como se llaman muchos archivos. */
    private fun fichas(c: Cancion): List<Ficha> {
        val artistas = c.artistas.map(NombresMusica::normalizar).filterTo(HashSet()) { it.isNotEmpty() && it != SIN_ARTISTA }
        val partes = if (artistas.isEmpty()) c.titulo.split(" - ", limit = 2) else emptyList()
        return listOfNotNull(
            Ficha(c, NombresMusica.tituloObra(c.titulo), artistas),
            if (partes.size == 2) Ficha(c, NombresMusica.tituloObra(partes[1]), Artistas.separar(partes[0]).map(NombresMusica::normalizar).filterTo(HashSet()) { it.isNotEmpty() }) else null,
        ).filter { it.titulo.isNotEmpty() }
    }

    private fun sonLaMisma(a: Ficha, b: Ficha): Boolean {
        val x = a.cancion; val y = b.cancion
        if (x.duracionMs <= 0 || y.duracionMs <= 0) return false
        val dif = abs(x.duracionMs - y.duracionMs)
        // Sin saber de quién es alguna de las dos, tienen que durar lo mismo.
        if (a.artistas.isEmpty() || b.artistas.isEmpty()) return dif <= EXACTO_MS
        if (a.artistas.none { it in b.artistas }) return false
        val mismoDisco = NombresMusica.normalizar(x.album) == NombresMusica.normalizar(y.album)
        // Cada disco tiene su «Intro», y un directo dura casi lo mismo que la de estudio.
        val enCualquierDisco = a.titulo !in COMUNES && VersionesLocales.mismaVersion(x, y)
        return dif <= if (mismoDisco || enCualquierDisco) CoincidenciasEnLinea.MARGEN_MS else EXACTO_MS
    }

    private const val EXACTO_MS = 700L
    private val SIN_ARTISTA = NombresMusica.normalizar("Artista desconocido")
    private val COMUNES = setOf("intro", "outro", "interlude", "interludio", "skit", "prologo", "epilogo", "preludio", "prelude", "bonus", "bonus track")

    private val prohibidos = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")
    private val reservados = Regex("(?i)(con|prn|aux|nul|com\\d|lpt\\d)(\\..*)?")

    /** Un nombre válido para una carpeta o un archivo en Windows y en Android. */
    fun nombre(texto: String): String {
        val t = texto.replace(prohibidos, "_").trim().trimEnd('.').take(80).trim().ifEmpty { "_" }
        return if (reservados.matches(t)) "_$t" else t
    }

    /** Artista, disco y archivo («03 Título.flac»). */
    fun lugar(c: CancionRed): Triple<String, String, String> = Triple(
        nombre(Cancion(c.id, "", c.titulo, c.artista, c.album, 0, 0, "", "", null).artistas.firstOrNull() ?: c.artista), nombre(c.album),
        nombre((if (c.pista > 0) "%02d ".format(c.pista % 1000) else "") + c.titulo) + "." + extension(c.formato),
    )

    fun extension(formato: String): String = when (val f = formato.lowercase()) { "alac" -> "m4a"; else -> f.takeIf { it.matches(Regex("[a-z0-9]{2,5}")) } ?: "mp3" }
}

/** Las canciones con archivo de quien pregunta. */
@Serializable
data class PlanCopias(val canciones: List<CancionRed>)

/** `faltan`: los ids que no tiene. `acepta`: si deja que se las manden. `libre`: bytes que le quedan. */
@Serializable
data class RespuestaCopias(val faltan: List<String>, val acepta: Boolean, val libre: Long)
