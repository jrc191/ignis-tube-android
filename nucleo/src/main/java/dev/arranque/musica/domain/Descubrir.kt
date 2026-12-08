package dev.arranque.musica.domain

import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.random.Random

/** Por qué sale una canción en «Descubrir»: se enseña en la tarjeta. */
sealed interface Motivo {
    val texto: String
    data class DelArtista(val nombre: String) : Motivo { override val texto get() = "Más de $nombre" }
    data class DelGenero(val nombre: String) : Motivo { override val texto get() = "Porque te va el $nombre" }
    data class DelAlbum(val nombre: String) : Motivo { override val texto get() = "Del álbum $nombre" }
    data object DeLaEpoca : Motivo { override val texto get() = "De la misma época" }
    data object DeRitmo : Motivo { override val texto get() = "Ritmo y tono parecidos" }
    data object Distinta : Motivo { override val texto get() = "Algo distinto" }
    data object ParaEmpezar : Motivo { override val texto get() = "Para empezar" }
}

class Sugerencia(val cancion: Cancion, val motivo: Motivo)

/** Lo que el usuario hizo con una tarjeta: a la derecha la añade, a la izquierda la descarta y arriba la salta. */
enum class Decision { ANADIDA, DESCARTADA, SALTADA }

/**
 * Elige la siguiente canción de la biblioteca para una lista, tarjeta a tarjeta («Descubrir»). Parte de lo que ya tiene
 * la lista (y de la canción `semilla`, si se llega desde «Añadir a listas») y aprende de cada decisión: lo añadido pesa
 * más que lo que ya estaba y lo último añadido aún más, así que si se van añadiendo canciones de un artista o un género
 * salen más de ese artista o ese género; lo descartado resta. Se mira el artista, el género, el álbum, el año y, si la
 * canción está analizada, el tempo y la tonalidad. Kotlin puro.
 *
 * Nunca sugiere lo que ya está en la lista ni lo descartado. Lo saltado vuelve a salir más tarde.
 */
class Descubridor(
    biblioteca: List<Cancion>,
    enLista: List<Cancion>,
    descartadas: Set<String>,
    private val analisis: Map<String, AnalisisCancion> = emptyMap(),
    escuchas: Map<String, Int> = emptyMap(),
    private val semilla: Cancion? = null,
    private val azar: Random = Random.Default,
    /** Probabilidad de enseñar algo distinto a lo de la lista (0 en las pruebas). */
    private val explorar: Double = EXPLORAR,
) {
    private class Rasgos(val c: Cancion) {
        val artistas = c.artistas.map(Artistas::clave).filter { it.isNotEmpty() && !it.startsWith("artista desconocido") }
        val generos = generosDe(c.genero)
        val album = c.album.trim().lowercase(Locale.ROOT).takeIf { it.isNotEmpty() && it != "álbum desconocido" && it != "unknown album" }
            ?.let { "$it|${artistas.firstOrNull() ?: c.carpeta}" }
    }

    private val rasgos = biblioteca.distinctBy { it.id }.associate { it.id to Rasgos(it) }
    private val idsEnLista = enLista.map { it.id }.toHashSet()
    private val idsDescartadas = descartadas.toHashSet()
    private val base = enLista.map { rasgos[it.id] ?: Rasgos(it) }
    private val popularidad: Map<String, Double> = run {
        val max = escuchas.values.maxOrNull() ?: 0
        if (max <= 0) emptyMap() else escuchas.mapValues { ln(1.0 + it.value) / ln(1.0 + max) }
    }

    private class Paso(val sugerencia: Sugerencia, val decision: Decision)
    private val historial = ArrayList<Paso>()
    /** Saltadas: id → cuántas decisiones había al saltarla. Vuelven tras [ESPERA_SALTADA] decisiones más. */
    private val saltadas = HashMap<String, Int>()

    /** Cuántas canciones añadidas en esta sesión. */
    val anadidas: Int get() = historial.count { it.decision == Decision.ANADIDA }
    val hayDeshacer: Boolean get() = historial.isNotEmpty()

    /** Lo que queda por enseñar (sin contar `excluir`). */
    fun quedan(excluir: Set<String> = emptySet()): Int {
        val decididas = decididas()
        return rasgos.keys.count { disponible(it, decididas) && it !in excluir }
    }

    /** Las ya añadidas o descartadas en esta sesión (las saltadas no: vuelven). */
    private fun decididas() = historial.filter { it.decision != Decision.SALTADA }.mapTo(HashSet()) { it.sugerencia.cancion.id }
    private fun disponible(id: String, decididas: Set<String>) = id !in idsEnLista && id !in idsDescartadas && id !in decididas

    fun decidir(s: Sugerencia, d: Decision) {
        historial += Paso(s, d)
        if (d == Decision.SALTADA) saltadas[s.cancion.id] = historial.size
    }

    /** Deshace la última decisión: devuelve la tarjeta y lo que se hizo con ella (para devolver la lista a como estaba). */
    fun deshacer(): Pair<Sugerencia, Decision>? {
        val p = historial.removeLastOrNull() ?: return null
        if (p.decision == Decision.SALTADA) saltadas.remove(p.sugerencia.cancion.id)
        return p.sugerencia to p.decision
    }

    /** La siguiente tarjeta; null si no queda nada. `excluir`: las que ya se enseñan (la de detrás). */
    fun siguiente(excluir: Set<String> = emptySet()): Sugerencia? {
        val n = historial.size
        val decididas = decididas()
        val libres = rasgos.values.filter { disponible(it.c.id, decididas) && it.c.id !in excluir }
        if (libres.isEmpty()) return null
        // Lo saltado espera su turno; si solo queda eso, vuelve ya.
        val candidatas = libres.filter { s -> saltadas[s.c.id]?.let { n - it >= ESPERA_SALTADA } ?: true }.ifEmpty { libres }
        val perfil = perfil()
        if (perfil.vacio) return candidatas.maxBy { popularidad[it.c.id].orZero() + azar.nextDouble() * 0.5 }.let { Sugerencia(it.c, Motivo.ParaEmpezar) }

        // Tras tres seguidas de un artista, toca otro (aunque se vayan añadiendo), si queda alguno.
        val recientes = historial.takeLast(3).map { rasgos[it.sugerencia.cancion.id]?.artistas.orEmpty() } + excluir.map { rasgos[it]?.artistas.orEmpty() }
        val repetido = recientes.takeLast(3).takeIf { it.size == 3 }?.map { it.toSet() }?.reduce { a, b -> a intersect b }.orEmpty()
        val variadas = if (repetido.isEmpty()) candidatas else candidatas.filter { r -> r.artistas.none { it in repetido } }.ifEmpty { candidatas }

        // De vez en cuando, algo distinto que no choque con lo descartado: si no, todo acaba siendo del mismo artista.
        if (azar.nextDouble() < explorar) {
            val distintas = variadas.filter { r -> r.artistas.none { perfil.artistas[it].orZero() != 0.0 } && r.generos.none { perfil.generos[it].orZero() < 0 } }
            if (distintas.isNotEmpty()) return Sugerencia(distintas[azar.nextInt(distintas.size)].c, Motivo.Distinta)
        }

        var mejor: Rasgos? = null
        var mejorNota = Double.NEGATIVE_INFINITY
        var mejorPartes: Partes? = null
        for (r in variadas) {
            val p = partes(r, perfil)
            val nota = p.total + popularidad[r.c.id].orZero() * 0.4 + azar.nextDouble() * RUIDO
            if (nota > mejorNota) { mejorNota = nota; mejor = r; mejorPartes = p }
        }
        val r = mejor ?: return null
        return Sugerencia(r.c, motivo(r, mejorPartes ?: return null))
    }

    // ---------- Perfil de gustos de la lista ----------

    private class Perfil(
        val artistas: Map<String, Double>, val generos: Map<String, Double>, val albumes: Map<String, Double>,
        val anios: Map<Int, Double>, val tempos: Map<Int, Double>, val tonos: Map<Camelot, Double>,
    ) {
        val vacio get() = artistas.isEmpty() && generos.isEmpty() && albumes.isEmpty() && anios.isEmpty()
    }

    private fun perfil(): Perfil {
        val art = HashMap<String, Double>(); val gen = HashMap<String, Double>(); val alb = HashMap<String, Double>()
        val anios = HashMap<Int, Double>(); val tempos = HashMap<Int, Double>(); val tonos = HashMap<Camelot, Double>()
        fun sumar(r: Rasgos, peso: Double) {
            r.artistas.forEach { art.merge(it, peso, Double::plus) }
            // Un descarte dice poco del género (puede ser esa canción); de su artista, más.
            val g = if (peso < 0) peso * 0.4 else peso
            r.generos.forEach { gen.merge(it, g, Double::plus) }
            r.album?.let { alb.merge(it, peso, Double::plus) }
            if (peso <= 0) return
            if (r.c.anio > 0) anios.merge(r.c.anio, peso, Double::plus)
            analisis[r.c.id]?.let { a ->
                a.bpm?.let { tempos.merge(Math.round(it), peso, Double::plus) }
                a.camelot?.let { tonos.merge(it, peso, Double::plus) }
            }
        }
        base.forEach { sumar(it, PESO_LISTA) }
        semilla?.let { s -> sumar(rasgos[s.id] ?: Rasgos(s), PESO_SEMILLA) }
        val anadidas = historial.filter { it.decision == Decision.ANADIDA }
        anadidas.forEachIndexed { i, p ->
            val reciente = i >= anadidas.size - 3
            rasgos[p.sugerencia.cancion.id]?.let { sumar(it, PESO_ANADIDA * if (reciente) 1.5 else 1.0) }
        }
        historial.filter { it.decision == Decision.DESCARTADA }.forEach { p -> rasgos[p.sugerencia.cancion.id]?.let { sumar(it, PESO_DESCARTE) } }
        return Perfil(art, gen, alb, anios, tempos, tonos)
    }

    private class Partes(val artista: Double, val artistaClave: String?, val genero: Double, val generoClave: String?, val album: Double, val epoca: Double, val ritmo: Double) {
        val total get() = artista + genero + album + epoca + ritmo
    }

    private fun partes(r: Rasgos, p: Perfil): Partes {
        val a = r.artistas.maxByOrNull { p.artistas[it].orZero() }
        val g = r.generos.maxByOrNull { p.generos[it].orZero() }
        val epoca = if (r.c.anio > 0 && p.anios.isNotEmpty()) media(p.anios) { exp(-abs(it - r.c.anio) / 4.0) } else 0.0
        val an = analisis[r.c.id]
        val tempo = an?.bpm?.takeIf { p.tempos.isNotEmpty() }?.let { b -> media(p.tempos) { exp(-diferenciaTempo(b.toDouble(), it.toDouble()) / 6.0) } } ?: 0.0
        val tono = an?.camelot?.takeIf { p.tonos.isNotEmpty() }?.let { k -> media(p.tonos) { (1.0 - it.distancia(k) / 3.0).coerceAtLeast(0.0) } } ?: 0.0
        return Partes(
            artista = 3.0 * afinidad(a?.let { p.artistas[it] }.orZero()), artistaClave = a,
            genero = 2.0 * afinidad(g?.let { p.generos[it] }.orZero()), generoClave = g,
            album = 0.8 * afinidad(r.album?.let { p.albumes[it] }.orZero()),
            epoca = 0.8 * epoca,
            ritmo = 0.6 * tempo + 0.4 * tono,
        )
    }

    private fun motivo(r: Rasgos, p: Partes): Motivo {
        val opciones = listOf(
            p.artista to { Motivo.DelArtista(r.c.artistas.firstOrNull { Artistas.clave(it) == p.artistaClave } ?: r.c.artista) },
            p.genero to { Motivo.DelGenero(generoVisible(r.c.genero, p.generoClave)) },
            p.album to { Motivo.DelAlbum(r.c.album) },
            p.epoca to { Motivo.DeLaEpoca },
            p.ritmo to { Motivo.DeRitmo },
        )
        val (valor, crear) = opciones.maxBy { it.first }
        return if (valor < 0.3) Motivo.Distinta else crear()
    }

    companion object {
        private const val PESO_LISTA = 1.0
        private const val PESO_SEMILLA = 3.0
        private const val PESO_ANADIDA = 2.5
        private const val PESO_DESCARTE = -1.2
        private const val RUIDO = 0.5
        private const val EXPLORAR = 0.12
        const val ESPERA_SALTADA = 10

        /** De 0 (no se sabe) a casi ±1, sin que una lista enorme de un artista pese infinito. */
        private fun afinidad(x: Double) = x / (abs(x) + 2.0)
        private fun Double?.orZero() = this ?: 0.0
        private inline fun <K> media(m: Map<K, Double>, f: (K) -> Double): Double {
            var s = 0.0; var w = 0.0
            for ((k, peso) in m) { s += peso * f(k); w += peso }
            return if (w > 0) s / w else 0.0
        }

        /** Diferencia de tempo en %, contando el doble y la mitad como el mismo pulso. */
        fun diferenciaTempo(a: Double, b: Double): Double =
            listOf(b, b * 2, b / 2).minOf { abs(a - it) / it * 100 }

        /** «Pop/Rock; Indie» → pop/rock, indie… sin mayúsculas. */
        fun generosDe(etiqueta: String): List<String> =
            etiqueta.split('/', ';', ',', '|').map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }.distinct()

        private fun generoVisible(etiqueta: String, clave: String?): String =
            etiqueta.split('/', ';', ',', '|').map { it.trim() }.firstOrNull { it.lowercase(Locale.ROOT) == clave } ?: etiqueta.trim()
    }
}
