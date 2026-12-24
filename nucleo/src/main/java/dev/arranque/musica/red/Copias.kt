package dev.arranque.musica.red

import dev.arranque.musica.domain.Artistas
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.CoincidenciasEnLinea
import dev.arranque.musica.domain.NombresMusica
import kotlinx.serialization.Serializable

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

    /** De las `suyas`, las que ya están aquí con otro archivo: id de allí → la de aquí. */
    fun gemelas(mias: List<Cancion>, suyas: List<Cancion>): Map<String, Cancion> {
        val porTitulo = mias.groupBy { NombresMusica.normalizar(it.titulo) }
        return suyas.mapNotNull { s -> porTitulo[NombresMusica.normalizar(s.titulo)]?.firstOrNull { sonLaMisma(it, s) }?.let { s.id to it } }.toMap()
    }

    private fun sonLaMisma(a: Cancion, b: Cancion): Boolean {
        if (a.duracionMs <= 0 || b.duracionMs <= 0 || !CoincidenciasEnLinea.mismaCancion(a, b)) return false
        // Sin artista o en otro disco (una «Intro», un directo) se pide que duren lo mismo.
        val seguro = a.artistas.none { Artistas.clave(it) == Artistas.clave("Artista desconocido") } && NombresMusica.normalizar(a.album) == NombresMusica.normalizar(b.album)
        return seguro || kotlin.math.abs(a.duracionMs - b.duracionMs) <= 700
    }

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
