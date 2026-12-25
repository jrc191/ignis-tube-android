package dev.arranque.musica.domain

import kotlin.random.Random

/** Lo escuchado de una canción: veces, tiempo, última vez y tiempo por cada hora del día (para «Tu mañana», «Tu noche»…). */
class Escucha(val veces: Int, val ms: Long, val ultima: Long, val msPorHora: LongArray)

/** Periodos de las estadísticas. «Todo» incluye también lo escuchado antes de que existiera el historial por días. */
enum class Periodo(val etiqueta: String, val dias: Int) {
    TODO("Todo", 0), SEMANA("7 días", 7), MES("30 días", 30), ANIO("1 año", 365),
}

/**
 * Listas que se arman solas con lo que escuchas y con tus favoritas. No salen de tu móvil ni usan internet. Las de lo que
 * escuchas cuentan también lo de YouTube Music que ha sonado (`enLinea`); las de tu biblioteca («Recién añadidas», «Sin
 * estrenar»), no.
 */
object ListasAutomaticas {
    private const val DIA_MS = 24L * 3600 * 1000

    fun generar(
        biblioteca: List<Cancion>, escuchas: Map<String, Escucha>, favoritos: Set<String>,
        horaActual: Int, ahoraMs: Long, semilla: Long, enLinea: List<Cancion> = emptyList(),
    ): List<Mix> {
        val todas = if (enLinea.isEmpty()) biblioteca else biblioteca + enLinea
        if (todas.isEmpty()) return emptyList()
        val azar = Random(semilla)
        val salida = ArrayList<Mix>()

        val favs = todas.filter { it.id in favoritos }
        if (favs.isNotEmpty()) salida += Mix("auto:favoritas", "Tus favoritas", "${favs.size} canciones", favs)

        val mas = todas.filter { (escuchas[it.id]?.veces ?: 0) > 0 }.sortedByDescending { escuchas.getValue(it.id).veces }.take(50)
        if (mas.size >= 3) salida += Mix("auto:mas", "Más escuchadas", "Tus de siempre", mas)

        val nuevas = biblioteca.sortedByDescending { it.anadida }.take(50)
        if (nuevas.size >= 3) salida += Mix("auto:nuevas", "Recién añadidas", "Lo último en tu biblioteca", nuevas)

        val momento = when (horaActual) { in 0..5 -> "madrugada"; in 6..11 -> "mañana"; in 12..14 -> "mediodía"; in 15..19 -> "tarde"; else -> "noche" }
        val deHora = todas.map { c ->
            val h = escuchas[c.id]?.msPorHora
            c to (if (h == null) 0L else h[(horaActual + 23) % 24] + h[horaActual] + h[(horaActual + 1) % 24])
        }.filter { it.second > 0 }.sortedByDescending { it.second }.take(40).map { it.first }
        if (deHora.size >= 5) salida += Mix("auto:hora", "Tu $momento", "Lo que sueles escuchar a esta hora", deHora)

        val olvidadas = todas.filter { c -> escuchas[c.id]?.let { it.veces >= 2 && ahoraMs - it.ultima > 45 * DIA_MS } == true }
            .sortedByDescending { escuchas.getValue(it.id).veces }.take(40)
        if (olvidadas.size >= 3) salida += Mix("auto:redescubre", "Redescubre", "Las que hace tiempo que no oyes", olvidadas.shuffled(azar))

        val sinEstrenar = biblioteca.filter { (escuchas[it.id]?.veces ?: 0) == 0 }
        if (sinEstrenar.size >= 5) salida += Mix("auto:estreno", "Sin estrenar", "Aún no las has escuchado", sinEstrenar.shuffled(azar).take(40))
        return salida
    }
}

/** Aleatorio que evita que suenen seguidas dos canciones del mismo artista (si hay alternativa cerca). */
object Mezcla {
    fun inteligente(canciones: List<Cancion>, azar: Random = Random.Default): List<Cancion> = separarArtistas(canciones.shuffled(azar))

    /** El mismo orden, adelantando otra canción cuando dos seguidas serían del mismo artista. `tras`: la que suena antes. */
    fun separarArtistas(canciones: List<Cancion>, tras: Cancion? = null): List<Cancion> {
        fun claves(c: Cancion) = c.artistas.mapTo(HashSet()) { Artistas.clave(it) }
        if (canciones.size < 3 && tras == null) return canciones
        val pool = canciones.toMutableList()
        val salida = ArrayList<Cancion>(pool.size)
        var ultimos: Set<String> = tras?.let(::claves).orEmpty()
        while (pool.isNotEmpty()) {
            val tope = minOf(pool.size, 40)
            val elegido = (0 until tope).firstOrNull { i -> claves(pool[i]).none { it in ultimos } } ?: 0
            val c = pool.removeAt(elegido)
            salida += c
            ultimos = claves(c)
        }
        return salida
    }
}
