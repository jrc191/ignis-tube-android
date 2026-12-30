package dev.arranque.musica.domain

import kotlin.math.ln

/**
 * Lo que YouTube Music aporta a los mixes, además de lo propio: la radio y los parecidos de cada artista (por nombre) y las
 * canciones de cada ánimo. Vacío sin red permitida: los mixes salen solo con la biblioteca y lo ya escuchado.
 */
class CatalogoMixes(
    val radios: Map<String, List<Cancion>> = emptyMap(),
    val parecidos: Map<String, List<String>> = emptyMap(),
    val animos: Map<Animo, List<Cancion>> = emptyMap(),
)

/**
 * Crea los mixes automáticos: «Tu mix», de un artista (lo suyo y lo de otros parecidos), de un estado de ánimo y de un género.
 * Lo que más se escucha y los artistas preferidos ([GustosMusicales]) salen más y primero, sin dejar fuera lo demás.
 * Con la misma `semilla` (el día) salen los mismos mixes, así no cambian cada vez que se abre la app.
 */
object GeneradorMixes {
    private const val MAX_ARTISTAS = 8
    private const val MAX_GENEROS = 3
    private const val MIN_ANIMO = 12
    private const val MAX_ANIMO = 40

    /** `propias`: la biblioteca y lo de YouTube Music que ya ha sonado. */
    fun generar(
        propias: List<Cancion>, semilla: Long, gustos: GustosMusicales = GustosMusicales.NINGUNO,
        analisis: Map<String, AnalisisCancion> = emptyMap(), catalogo: CatalogoMixes = CatalogoMixes(),
    ): List<Mix> {
        val g = gustos.conParecidos(catalogo.parecidos)
        val salida = ArrayList<Mix>()
        if (propias.size >= 4) {
            val todo = Mezcla.separarArtistas(elegir(propias, 50, g, "todo", semilla, maxPorArtista = 8))
            salida += Mix("todo", "Tu mix", if (gustos.vacio) "Un poco de todo" else "Lo que más escuchas y algo más", todo)
        }
        salida += deArtistas(propias, semilla, g, catalogo)
        salida += deAnimos(propias, semilla, g, analisis, catalogo)
        salida += deGeneros(propias, semilla, g)
        return salida
    }

    private fun deArtistas(propias: List<Cancion>, semilla: Long, g: GustosMusicales, catalogo: CatalogoMixes): List<Mix> {
        val grupos = agruparPorArtista(propias).filter { it.nombre.isNotBlank() && !it.nombre.startsWith("Artista desconocido") }.associateBy { it.clave }
        val porGenero = HashMap<String, MutableList<Cancion>>()
        for (c in propias) for (gen in Descubridor.generosDe(c.genero)) porGenero.getOrPut(gen) { ArrayList() } += c
        val radios = catalogo.radios.mapKeys { Artistas.clave(it.key) }
        val parecidos = catalogo.parecidos.mapKeys { Artistas.clave(it.key) }

        // Los que más se escuchan; a igual afinidad (o sin saber nada aún), los que más canciones tienen.
        val nombres = (g.topArtistas + grupos.values.map { it.nombre }).distinctBy(Artistas::clave)
            .sortedWith(compareByDescending<String> { g.artista(it) }.thenByDescending { grupos[Artistas.clave(it)]?.canciones?.size ?: 0 })
        val salida = ArrayList<Mix>()
        for (artista in nombres) {
            if (salida.size >= MAX_ARTISTAS) break
            val k = Artistas.clave(artista)
            val deRadio = radios[k].orEmpty()
            val suyas = grupos[k]?.canciones.orEmpty() + deRadio.filter { it.tieneArtista(artista) }
            if (suyas.size < 3 && deRadio.size < 10) continue
            val clave = "artista:$artista"
            val elegidas = elegir(suyas, 20, g, clave, semilla)
            val afines = parecidos[k].orEmpty().flatMap { grupos[Artistas.clave(it)]?.canciones.orEmpty() }
            val delGenero = suyas.flatMap { Descubridor.generosDe(it.genero) }.distinct().flatMap { porGenero[it].orEmpty() }
            val otras = elegir((afines + delGenero + deRadio).filter { !it.tieneArtista(artista) }, 30, g, clave, semilla, maxPorArtista = 5)
            if (elegidas.isEmpty()) continue
            // Abre una suya: es la portada del mix.
            val primera = elegidas.first()
            val resto = Mezcla.separarArtistas(sortear(elegidas.drop(1) + otras, "$clave|orden", semilla) { g.peso(it) }, primera)
            salida += Mix(clave, "Mix de $artista", if (otras.isEmpty()) "Solo $artista" else "$artista y otros parecidos", listOf(primera) + resto)
        }
        return salida
    }

    private fun deAnimos(propias: List<Cancion>, semilla: Long, g: GustosMusicales, analisis: Map<String, AnalisisCancion>, catalogo: CatalogoMixes): List<Mix> =
        Animo.entries.mapNotNull { animo ->
            val delCatalogo = catalogo.animos[animo].orEmpty()
            val ids = delCatalogo.mapTo(HashSet()) { it.id }
            // Los artistas que se repiten en sus listas: lo que ya escuchas de ellos también pega.
            val habituales = delCatalogo.flatMap { it.artistas.map(Artistas::clave) }.groupingBy { it }.eachCount().filterValues { it >= 2 }.keys
            val encajes = HashMap<String, Double>()
            for (c in propias) {
                val e = when {
                    c.id in ids -> 1.0
                    c.origen == Origen.YOUTUBE -> if (c.artistas.any { Artistas.clave(it) in habituales }) 0.5 else 0.0
                    else -> animo.encaje(c, analisis[c.id])
                }
                if (e > 0) encajes[c.id] = e
            }
            val candidatas = propias.filter { it.id in encajes } + delCatalogo
            val elegidas = elegir(candidatas, MAX_ANIMO, g, animo.clave, semilla, maxPorArtista = 4) { encajes[it.id] ?: 1.0 }
            if (elegidas.size < MIN_ANIMO) null else Mix(animo.clave, animo.titulo, animo.detalle, Mezcla.separarArtistas(elegidas)) to elegidas.sumOf(g::peso) / elegidas.size
        }.sortedByDescending { it.second }.map { it.first }

    private fun deGeneros(propias: List<Cancion>, semilla: Long, g: GustosMusicales): List<Mix> =
        propias.filter { it.genero.isNotBlank() }.groupBy { it.genero.lowercase() }.values
            .map { cs -> cs to cs.flatMap { it.artistas.map(Artistas::clave) }.distinct().size }
            .filter { (cs, artistas) -> artistas >= 2 && cs.size >= 8 }
            .sortedByDescending { (cs, _) -> cs.sumOf(g::peso) }.take(MAX_GENEROS)
            .map { (cs, artistas) ->
                val nombre = cs.first().genero.replaceFirstChar { it.uppercase() }
                Mix("genero:$nombre", "Mix de $nombre", "$artistas artistas", Mezcla.separarArtistas(elegir(cs, 40, g, "genero:$nombre", semilla)))
            }

    /**
     * `n` canciones sorteadas sin repetir obra (la misma en el móvil y en YouTube, o el audio y su videoclip), con más
     * papeletas para las que más gustan: lo que más se escucha tiende a salir y a ir antes.
     */
    private fun elegir(
        canciones: List<Cancion>, n: Int, g: GustosMusicales, mix: String, semilla: Long, maxPorArtista: Int = Int.MAX_VALUE,
        encaje: (Cancion) -> Double = { 1.0 },
    ): List<Cancion> {
        val obras = ObrasVistas()
        val deCada = HashMap<String, Int>()
        val salida = ArrayList<Cancion>(n)
        for (c in sortear(canciones, mix, semilla) { g.peso(it) * encaje(it) }) {
            if (salida.size >= n) break
            val artista = c.artistas.firstOrNull()?.let(Artistas::clave).orEmpty()
            if (artista.isNotEmpty() && (deCada[artista] ?: 0) >= maxPorArtista) continue
            if (!obras.anotar(c)) continue
            deCada.merge(artista, 1, Int::plus)
            salida += c
        }
        return salida
    }

    /**
     * Sorteo con pesos (Efraimidis-Spirakis: el mayor de u^(1/peso), aquí en logaritmo), de más a menos afortunada. Cada
     * canción lleva su propio número de la suerte, que sale del día, del mix y de su id: si cambia una canción de la
     * biblioteca, las demás siguen como estaban.
     */
    private fun sortear(canciones: List<Cancion>, mix: String, semilla: Long, peso: (Cancion) -> Double): List<Cancion> =
        canciones.distinctBy { it.id }.map { it to ln(suerte(semilla, mix, it.id)) / peso(it) }.sortedByDescending { it.second }.map { it.first }

    /** Un número entre 0 y 1 (sin tocarlos) siempre igual para los mismos datos. */
    private fun suerte(semilla: Long, mix: String, id: String): Double {
        var h = semilla * -7046029254386353131L
        for (ch in mix) h = (h xor ch.code.toLong()) * 1099511628211L
        for (ch in id) h = (h xor ch.code.toLong()) * 1099511628211L
        h = (h xor (h ushr 30)) * -4658895280553007687L
        h = (h xor (h ushr 27)) * -7723592293110705685L
        h = h xor (h ushr 31)
        return ((h ushr 11) + 0.5) / (1L shl 53).toDouble()
    }
}
