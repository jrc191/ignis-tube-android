package dev.arranque.musica.domain

import kotlin.math.abs

/**
 * La copia que ya tienes de una canción de YouTube Music: se oye tu archivo, que suele tener más calidad y no gasta datos.
 * Las tuyas van por título, así que preguntar por una es rápido con miles en la biblioteca. Kotlin puro.
 *
 * `elegidas` es lo que has corregido a mano, por el id de la de YouTube Music: el id de tu archivo, o null si quieres que
 * suene siempre la de YouTube. Manda sobre lo automático, salvo que ese archivo ya no esté.
 */
class VersionesLocales private constructor(private val indice: Indice, val elegidas: Map<String, String?>) {
    constructor(locales: List<Cancion> = emptyList(), elegidas: Map<String, String?> = emptyMap()) : this(Indice(locales), elegidas)

    /** Las mismas canciones con otras elecciones (sin volver a leer la biblioteca). */
    fun con(elegidas: Map<String, String?>) = VersionesLocales(indice, elegidas)

    private class Copia(val cancion: Cancion, val artistas: Set<String>)

    private class Indice(canciones: List<Cancion>) {
        val locales = canciones.filter { it.origen == Origen.LOCAL }
        val porId = locales.associateBy { it.id }
        val porTitulo = HashMap<String, MutableList<Copia>>()

        init {
            for (c in locales) {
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
    }

    /** La tuya que suena en lugar de `enLinea`: la que elegiste o, si no has elegido, la [automatica]. Null = la de YouTube. */
    fun de(enLinea: Cancion): Cancion? {
        if (enLinea.id in elegidas) {
            val id = elegidas[enLinea.id] ?: return null
            indice.porId[id]?.let { return it }
        }
        return automatica(enLinea)
    }

    /** El vídeo de YouTube Music al que asignaste tu archivo `localId`, o null. */
    fun videoElegido(localId: String): String? =
        elegidas.entries.firstOrNull { it.value == localId }?.let { UriEnLinea.videoId(UriEnLinea.ESQUEMA + it.key.removePrefix("yt-")) }

    /**
     * Las tuyas que podrían ser `enLinea`, para elegir a mano, sin exigir la misma versión ni la misma duración: primero las
     * del mismo título y artista, luego las de un título que contiene al otro y luego las del mismo título de otro artista.
     */
    fun candidatas(enLinea: Cancion, cuantas: Int = 8): List<Cancion> {
        val titulo = NombresMusica.tituloObra(enLinea.titulo)
        if (titulo.isEmpty()) return emptyList()
        val artistas = claves(enLinea.artistas)
        return indice.locales.mapNotNull { c ->
            val t = NombresMusica.tituloObra(c.titulo)
            val suyo = claves(c.artistas).any { it in artistas } || artistas.any { " $it " in " $t " }
            val puesto = when {
                t == titulo && suyo -> 0
                suyo && t.isNotEmpty() && (" $titulo " in " $t " || " $t " in " $titulo ") -> 1
                t == titulo -> 2
                else -> return@mapNotNull null
            }
            Triple(c, puesto, diferencia(c, enLinea))
        }.sortedWith(compareBy({ it.second }, { it.third })).take(cuantas).map { it.first }
    }

    /** Las tuyas que llevan todas las palabras de `texto` en el título, el artista o el álbum. */
    fun buscar(texto: String, cuantas: Int = 30): List<Cancion> {
        val palabras = NombresMusica.normalizar(texto).split(' ').filter { it.isNotEmpty() }
        if (palabras.isEmpty()) return emptyList()
        return indice.locales.asSequence().filter { c ->
            val donde = NombresMusica.normalizar("${c.titulo} ${c.album}") + " " + NombresMusica.normalizar(c.artista.replace(',', ' '))
            palabras.all { it in donde }
        }.take(cuantas).toList()
    }

    /**
     * Tu copia de `enLinea`, o null si no la tienes: mismo título (el videoclip y el audio son la misma canción; un remix o
     * un directo, no), algún artista en común y una duración parecida ([MARGEN_MS]). Si tienes varias, primero las de la
     * misma grabación, luego las que no tienen pérdida y luego la de duración más cercana.
     */
    fun automatica(enLinea: Cancion): Cancion? {
        if (enLinea.origen != Origen.YOUTUBE) return null
        val copias = indice.porTitulo[NombresMusica.tituloObra(enLinea.titulo)] ?: return null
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

    companion object {
        /** Un videoclip dura más que la canción por la intro o el final; con más diferencia, ya es otra cosa. */
        const val MARGEN_MS = 60_000L

        /** Un disco en directo o de remezclas trae otra versión aunque el título no lo diga. Sin álbum conocido no se sabe. */
        internal fun mismaVersion(a: Cancion, b: Cancion): Boolean {
            val albumA = a.albumConocido ?: return true
            val albumB = b.albumConocido ?: return true
            return otraVersion.containsMatchIn(NombresMusica.normalizar(albumA)) == otraVersion.containsMatchIn(NombresMusica.normalizar(albumB))
        }

        private val otraVersion = Regex("""\b(?:en vivo|live|en directo|concierto|concert|unplugged|acustic[oa]s?|acoustic|remix(?:es)?|instrumentals?|karaoke)\b""")

        /** Lo elegido aquí (`mias`) con lo del móvil: se sigue al móvil (`delMovil`) en lo que aquí sigue como él lo dejó la última vez (`antes`). */
        fun juntarElegidas(mias: Map<String, String?>, antes: Map<String, String?>, delMovil: Map<String, String?>): Map<String, String?> {
            val salida = HashMap(mias)
            for (id in antes.keys + delMovil.keys) {
                val tocada = (id in mias) != (id in antes) || mias[id] != antes[id]
                if (!tocada) { if (id in delMovil) salida[id] = delMovil[id] else salida.remove(id) }
            }
            return salida
        }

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
