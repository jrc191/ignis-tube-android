package dev.arranque.musica.domain

import java.util.Locale

/** Lo que ponen el escáner y Android cuando el archivo no trae la etiqueta de álbum. */
private val SIN_ALBUM = setOf("álbum desconocido", "album desconocido", "unknown album", "<unknown>", "unknown", "desconocido")

/** El álbum de la canción, o null si no consta (sin etiqueta, vacío o «Álbum desconocido»): entonces no se enseña. */
val Cancion.albumConocido: String?
    get() = album.trim().takeIf { it.isNotEmpty() && it.lowercase(Locale.ROOT) !in SIN_ALBUM }

/** De dónde sale lo que suena, con el rótulo que se enseña arriba en el reproductor. */
enum class TipoOrigen(val rotulo: String) {
    ALBUM("Reproduciendo desde el álbum"),
    SENCILLO("Reproduciendo el sencillo"),
    LISTA("Reproduciendo desde la lista"),
    MIX("Reproduciendo desde el mix"),
    RADIO("Reproduciendo la radio"),
    ARTISTA("Reproduciendo canciones de"),
    COLA("Reproduciendo desde la cola"),
}

data class OrigenCola(val tipo: TipoOrigen, val nombre: String) {
    companion object {
        /**
         * El origen de la canción `indice` de `cola`. Manda lo que se eligió para reproducir (`elegido`: una lista, un
         * mix, un disco…) si la canción es de ahí. Si no, se deduce: un álbum solo cuando la canción de al lado es del
         * mismo; un sencillo si el álbum se llama como la canción; un artista si las de al lado son suyas; y si no, la
         * cola, por su nombre. Nunca sale un álbum que no consta.
         */
        fun de(cola: List<Cancion>, indice: Int, nombreCola: String, elegido: OrigenElegido? = null): OrigenCola {
            val c = cola.getOrNull(indice) ?: return OrigenCola(TipoOrigen.COLA, nombreCola)
            if (elegido != null && c.id in elegido.ids) return elegido.origen
            val vecinas = listOfNotNull(cola.getOrNull(indice - 1), cola.getOrNull(indice + 1))
            val album = c.albumConocido
            if (album != null) {
                if (vecinas.any { it.albumConocido.equals(album, ignoreCase = true) }) return OrigenCola(TipoOrigen.ALBUM, album)
                if (vecinas.isEmpty()) {
                    val sencillo = NombresMusica.tituloObra(album) == NombresMusica.tituloObra(c.titulo)
                    return OrigenCola(if (sencillo) TipoOrigen.SENCILLO else TipoOrigen.ALBUM, album)
                }
            }
            val artista = c.artistas.firstOrNull()
            if (artista != null && vecinas.isNotEmpty() && vecinas.all { v -> v.artistas.any { NombresMusica.mismoArtista(it, artista) } }) {
                return OrigenCola(TipoOrigen.ARTISTA, artista)
            }
            return OrigenCola(TipoOrigen.COLA, nombreCola)
        }
    }
}

/** Lo que el usuario puso a sonar: su origen y las canciones que tenía. */
class OrigenElegido(val origen: OrigenCola, canciones: List<Cancion>) {
    val ids: Set<String> = canciones.mapTo(HashSet()) { it.id }
}
