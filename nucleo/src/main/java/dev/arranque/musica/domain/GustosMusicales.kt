package dev.arranque.musica.domain

import kotlin.math.ln
import kotlin.math.pow

/**
 * Lo que más le gusta a quien usa la app, sacado de lo que escucha: cada canción, artista y género de 0 (nada) a 1 (lo que
 * más). Cuenta cuánto se ha oído de cada canción (no solo las veces que se puso), pesa más lo de las últimas semanas, y
 * suman las favoritas y los artistas seguidos. Lo que se suele quitar a medias baja. No sale del móvil. Kotlin puro.
 */
class GustosMusicales private constructor(
    private val canciones: Map<String, Double>,
    private val artistas: Map<String, Double>,
    private val generos: Map<String, Double>,
    private val saltadas: Set<String>,
    /** Los artistas de más a menos afín, con el nombre que se enseña. */
    val topArtistas: List<String>,
) {
    /** Aún no se sabe nada: ni escuchas, ni favoritas, ni seguidos. */
    val vacio: Boolean get() = canciones.isEmpty() && artistas.isEmpty()

    fun cancion(id: String): Double = canciones[id] ?: 0.0
    fun artista(nombre: String): Double = artistas[Artistas.clave(nombre)] ?: 0.0

    /** Cuánto pega una canción con los gustos: siempre más de 0, para que también salga algo nuevo. */
    fun peso(c: Cancion): Double {
        val deArtista = c.artistas.maxOfOrNull { artista(it) } ?: 0.0
        val deGenero = Descubridor.generosDe(c.genero).maxOfOrNull { generos[it] ?: 0.0 } ?: 0.0
        val p = NOVEDAD + 3.0 * cancion(c.id) + 1.0 * deArtista + 0.3 * deGenero
        return if (c.id in saltadas) p * CASTIGO_SALTADA else p
    }

    /** Los mismos gustos, con algo de afinidad por los artistas `parecidos` a los de siempre (nombre → parecidos). */
    fun conParecidos(parecidos: Map<String, List<String>>): GustosMusicales {
        if (vacio || parecidos.isEmpty()) return this
        val nuevos = HashMap(artistas)
        for ((de, otros) in parecidos) {
            val afinidad = artista(de) * PARECIDO
            if (afinidad > 0) for (o in otros) nuevos.merge(Artistas.clave(o), afinidad, ::maxOf)
        }
        return GustosMusicales(canciones, nuevos, generos, saltadas, topArtistas)
    }

    companion object {
        val NINGUNO = GustosMusicales(emptyMap(), emptyMap(), emptyMap(), emptySet(), emptyList())

        /** Peso de una canción de la que no se sabe nada. */
        private const val NOVEDAD = 0.15
        private const val CASTIGO_SALTADA = 0.25
        private const val PARECIDO = 0.4
        /** Días en que lo escuchado pasa a contar la mitad, y lo mínimo que cuenta lo antiguo: los de siempre no se olvidan. */
        private const val MITAD_DIAS = 30.0
        private const val MINIMO_ANTIGUO = 0.2
        private const val FAVORITA = 5.0
        private const val DURACION_NORMAL = 210_000L

        /**
         * `canciones`: todas las que pueden salir en el historial, por id. Lo de `hoy` no cuenta (si hay algo de antes):
         * así los mixes no cambian mientras se escuchan, sino de un día para otro.
         */
        fun calcular(
            historial: List<FilaHistorial>, canciones: Map<String, Cancion>, favoritos: Set<String>,
            seguidos: List<ArtistaSeguido>, hoy: Long,
        ): GustosMusicales {
            val filas = historial.filter { it.dia < hoy }.ifEmpty { historial }
            // Escuchas enteras de cada canción (oír la mitad cuenta media), con lo antiguo rebajado.
            val puntos = HashMap<String, Double>()
            val veces = HashMap<String, Int>()
            val enteras = HashMap<String, Double>()
            for (f in filas) {
                val c = canciones[f.cancionId] ?: continue
                val oida = f.ms.toDouble() / (c.duracionMs.takeIf { it > 0 } ?: DURACION_NORMAL)
                val edad = (hoy - f.dia).coerceAtLeast(0)
                puntos.merge(c.id, oida * (MINIMO_ANTIGUO + (1 - MINIMO_ANTIGUO) * 0.5.pow(edad / MITAD_DIAS)), Double::plus)
                veces.merge(c.id, f.veces, Int::plus)
                enteras.merge(c.id, oida, Double::plus)
            }
            for (id in favoritos) if (id in canciones) puntos.merge(id, FAVORITA, Double::plus)
            // Puesta varias veces y casi nunca oída más de un tercio: se suele quitar.
            val saltadas = veces.filter { (id, n) -> n >= 3 && id !in favoritos && enteras.getValue(id) / n < 1 / 3.0 }.keys.toSet()

            val porArtista = HashMap<String, Double>()
            val porGenero = HashMap<String, Double>()
            val formas = HashMap<String, HashMap<String, Int>>()
            for ((id, p) in puntos) {
                val c = canciones.getValue(id)
                for (a in c.artistas) {
                    val k = Artistas.clave(a)
                    if (k.isEmpty() || k.startsWith("artista desconocido")) continue
                    porArtista.merge(k, p, Double::plus)
                    formas.getOrPut(k) { HashMap() }.merge(a, 1, Int::plus)
                }
                for (g in Descubridor.generosDe(c.genero)) porGenero.merge(g, p, Double::plus)
            }
            val artistas = HashMap(escala(porArtista))
            for (s in seguidos) {
                val k = Artistas.clave(s.nombre)
                artistas.merge(k, if (s.modo == ModoSeguir.FAN) 0.7 else 0.5, ::maxOf)
                formas.getOrPut(k) { HashMap() }.merge(s.nombre, 1, Int::plus)
            }
            val top = artistas.entries.sortedWith(compareByDescending<Map.Entry<String, Double>> { it.value }.thenBy { it.key })
                .map { Artistas.elegirNombre(formas.getValue(it.key)) }
            return GustosMusicales(escala(puntos), artistas, escala(porGenero), saltadas, top)
        }

        /** De 0 a 1, en logaritmo: oír algo cien veces no tapa lo que se oye diez. */
        private fun escala(m: Map<String, Double>): Map<String, Double> {
            val max = m.values.maxOrNull() ?: return emptyMap()
            if (max <= 0) return emptyMap()
            return m.mapValues { ln(1 + it.value) / ln(1 + max) }
        }
    }
}
