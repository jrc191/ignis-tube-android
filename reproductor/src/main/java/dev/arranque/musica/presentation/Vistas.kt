package dev.arranque.musica.presentation

import dev.arranque.musica.domain.Artistas
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.agruparPorArtista
import java.util.Locale

/** Formas de ver la pestaña Canciones. */
enum class VistaCanciones(val etiqueta: String, val agrupada: Boolean = false) {
    LISTA("Lista"),
    COMPACTA("Compacta"),
    CUADRICULA("Cuadrícula"),
    ARTISTA("Por artista", true),
    ALBUM("Por álbum", true),
    GENERO("Por género", true),
    CARPETA("Por carpeta", true),
}

/** Mezcla para «Aleatorio»: inteligente (sin artistas seguidos) o completamente al azar, según el ajuste. */
fun mezclar(canciones: List<Cancion>): List<Cancion> =
    if (Ajustes.aleatorioInteligente) dev.arranque.musica.domain.Mezcla.inteligente(canciones) else canciones.shuffled()

/** Un bloque de canciones bajo un encabezado. `clave` es única y sirve para las claves de la lista. */
class GrupoVista(val clave: String, val titulo: String, val canciones: List<Cancion>, val portadaUri: String? = null, val subtitulo: String? = null)

/**
 * Agrupa las canciones según la vista. En «Por artista» una canción con varios artistas sale bajo cada uno
 * (sin importar mayúsculas). Dentro de cada grupo se respeta el orden que ya traen las canciones.
 */
fun agruparVista(canciones: List<Cancion>, vista: VistaCanciones): List<GrupoVista> = when (vista) {
    VistaCanciones.ARTISTA -> agruparPorArtista(canciones).map { GrupoVista("a:${it.clave}", it.nombre, it.canciones) }
    VistaCanciones.ALBUM -> canciones.groupBy { it.album }.entries.sortedBy { it.key.lowercase(Locale.ROOT) }
        .map { (k, v) ->
            val pistas = v.sortedWith(compareBy({ it.pista }, { it.titulo.lowercase(Locale.ROOT) }))
            val artistas = pistas.map { it.artista }.distinct()
            GrupoVista("l:$k", k, pistas, pistas.first().uri, if (artistas.size == 1) artistas[0] else "Varios artistas")
        }
    VistaCanciones.GENERO -> canciones.groupBy { Artistas.clave(it.genero.ifBlank { "Sin género" }) }.entries.sortedBy { it.key }
        .map { (k, v) -> GrupoVista("g:$k", v.first().genero.ifBlank { "Sin género" }, v) }
    // La carpeta donde está cada canción (no solo la carpeta elegida), con su ruta debajo del nombre.
    VistaCanciones.CARPETA -> canciones.groupBy { dev.arranque.musica.domain.ExploradorCarpetas.ruta(it) }.entries
        .sortedWith(compareBy({ it.key.nombre.lowercase(Locale.ROOT) }, { it.key.camino.lowercase(Locale.ROOT) }))
        .map { (r, v) -> GrupoVista("c:${r.raiz}|${r.partes.joinToString("/")}", r.nombre, v, subtitulo = r.camino) }
    else -> emptyList()
}
