package dev.arranque.musica.domain

import kotlin.random.Random

/**
 * Qué listas del catálogo sirven para el mix de un ánimo. Cada momento tiene más de cien, de todos los países y estilos: se
 * prueban unas pocas y se puntúan según cuántas de sus canciones son de artistas del entorno del usuario (los suyos, los
 * parecidos y los de sus radios). Se empieza por una de cada sección y se sigue por las secciones que van bien.
 */
object ListasDeAnimo {
    /** Desde esta nota la lista pega con el usuario: con una de cada doce canciones de su entorno ya se nota. */
    const val BUENA = 0.08
    /** Lo que se espera de una sección sin probar: menos que una que va bien y más que una que no pega. */
    private const val SIN_PROBAR = 0.05

    /** De 0 a 1, qué parte de las canciones es de artistas del `entorno` (claves de [Artistas.clave]). */
    fun nota(canciones: List<Cancion>, entorno: Set<String>): Double =
        if (canciones.isEmpty()) 0.0 else canciones.count { c -> c.artistas.any { Artistas.clave(it) in entorno } }.toDouble() / canciones.size

    /** La siguiente lista que probar (de `secciones` de ids), o null si ya están todas en `notas`. */
    fun siguiente(secciones: List<List<String>>, notas: Map<String, Double>, azar: Random): String? =
        secciones.shuffled(azar).mapNotNull { ids ->
            val quedan = ids.filter { it !in notas }
            if (quedan.isEmpty()) null else quedan to (ids.mapNotNull { notas[it] }.maxOrNull() ?: SIN_PROBAR)
        }.maxByOrNull { it.second }?.first?.random(azar)

    /** Las que pegan, de mejor a peor, como mucho `max`. */
    fun mejores(secciones: List<List<String>>, notas: Map<String, Double>, max: Int): List<String> =
        secciones.flatten().distinct().filter { (notas[it] ?: 0.0) >= BUENA }.sortedByDescending { notas.getValue(it) }.take(max)
}
