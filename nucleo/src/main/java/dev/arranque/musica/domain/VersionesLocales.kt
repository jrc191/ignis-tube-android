package dev.arranque.musica.domain

import kotlin.math.abs

/**
 * La copia que ya tienes de una canción de YouTube Music: se oye tu archivo, que suele tener más calidad y no gasta datos.
 * Las tuyas van por título, así que preguntar por una es rápido con miles en la biblioteca. Kotlin puro.
 */
class VersionesLocales(locales: List<Cancion> = emptyList()) {
    private class Copia(val cancion: Cancion, val artistas: Set<String>)

    private val porTitulo = HashMap<String, MutableList<Copia>>()

    init {
        for (c in locales) {
            if (c.origen != Origen.LOCAL) continue
            apuntar(c.titulo, Copia(c, claves(c.artistas)))
            // Archivos sin etiquetas: el título es el nombre del archivo, «Artista - Título».
            val partes = c.titulo.split(" - ", limit = 2)
            if (partes.size == 2) apuntar(partes[1], Copia(c, claves(Artistas.separar(partes[0]))))
        }
    }

    private fun apuntar(titulo: String, copia: Copia) {
        val t = NombresMusica.tituloObra(titulo)
        if (t.isNotEmpty() && copia.artistas.isNotEmpty()) porTitulo.getOrPut(t) { ArrayList(1) } += copia
    }

    /**
     * Tu copia de `enLinea`, o null si no la tienes: mismo título (el videoclip y el audio son la misma canción; un remix o
     * un directo, no), algún artista en común y una duración parecida ([MARGEN_MS]). Si tienes varias, primero las de la
     * misma grabación, luego las que no tienen pérdida y luego la de duración más cercana.
     */
    fun de(enLinea: Cancion): Cancion? {
        if (enLinea.origen != Origen.YOUTUBE || porTitulo.isEmpty()) return null
        val copias = porTitulo[NombresMusica.tituloObra(enLinea.titulo)] ?: return null
        val artistas = claves(enLinea.artistas)
        return copias
            .filter { k -> k.artistas.any { it in artistas } && mismaVersion(k.cancion, enLinea) && diferencia(k.cancion, enLinea) <= MARGEN_MS }
            .minWithOrNull(
                compareBy(
                    { diferencia(it.cancion, enLinea) > CoincidenciasEnLinea.MARGEN_MS },
                    { !it.cancion.sinPerdida },
                    { diferencia(it.cancion, enLinea) },
                ),
            )?.cancion
    }

    /** ¿Suena `c`? También si lo que suena (`actual`) es tu copia de ella. */
    fun suena(c: Cancion, actual: String?): Boolean =
        actual != null && (c.id == actual || (c.origen == Origen.YOUTUBE && de(c)?.id == actual))

    /** Un disco en directo o de remezclas trae otra versión aunque el título no lo diga. Sin álbum conocido no se sabe. */
    private fun mismaVersion(a: Cancion, b: Cancion): Boolean {
        val albumA = a.albumConocido ?: return true
        val albumB = b.albumConocido ?: return true
        return otraVersion.containsMatchIn(NombresMusica.normalizar(albumA)) == otraVersion.containsMatchIn(NombresMusica.normalizar(albumB))
    }

    companion object {
        /** Un videoclip dura más que la canción por la intro o el final; con más diferencia, ya es otra cosa. */
        const val MARGEN_MS = 60_000L

        private val otraVersion = Regex("""\b(?:en vivo|live|en directo|concierto|concert|unplugged|acustic[oa]s?|acoustic|remix(?:es)?|instrumentals?|karaoke)\b""")

        private fun claves(artistas: List<String>): Set<String> =
            artistas.mapNotNullTo(HashSet()) { a -> NombresMusica.normalizar(a).takeIf { it.isNotEmpty() } }

        /** 0 si alguna no dice cuánto dura: entonces bastan el título y el artista. */
        private fun diferencia(a: Cancion, b: Cancion): Long =
            if (a.duracionMs <= 0 || b.duracionMs <= 0) 0 else abs(a.duracionMs - b.duracionMs)

        /**
         * La lista con `version` de cada canción, y dónde queda la de `indice`. Si al cambiarlas una sale dos veces (el
         * audio y el videoclip en una búsqueda, o tu copia y la de YouTube en un mix), se queda una: la que se pulsó o, si
         * no, la primera. Las repetidas a propósito no se tocan.
         */
        fun cambiar(lista: List<Cancion>, indice: Int, version: (Cancion) -> Cancion): Pair<List<Cancion>, Int> {
            if (lista.isEmpty()) return lista to indice
            val elegida = indice.coerceIn(0, lista.lastIndex)
            val nuevas = lista.map(version)
            val cambiadas = nuevas.indices.filterTo(HashSet()) { nuevas[it].id != lista[it].id }
            if (cambiadas.isEmpty()) return lista to indice
            val idsCambiados = cambiadas.mapTo(HashSet()) { nuevas[it].id }
            val vistas = HashSet<String>()
            if (nuevas[elegida].id in idsCambiados) vistas += nuevas[elegida].id
            val salida = ArrayList<Cancion>(nuevas.size)
            var donde = 0
            nuevas.forEachIndexed { i, c ->
                if (i == elegida) donde = salida.size
                else if (c.id in idsCambiados && !vistas.add(c.id)) return@forEachIndexed
                salida += c
            }
            return salida to donde
        }
    }
}
