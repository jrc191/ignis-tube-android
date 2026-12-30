package dev.arranque.musica.domain

/**
 * Los estados de ánimo con mix propio. `enCatalogo`: cómo se llama el suyo en «Géneros y momentos» de YouTube Music, en
 * español y en inglés. `generos`: comienzos de palabra que lo delatan en la etiqueta de género de los archivos del móvil. Con la canción
 * analizada cuentan además el tempo (`tempo`) y si es menor o mayor (`menor`; null = da igual).
 */
enum class Animo(
    val titulo: String, val detalle: String, val enCatalogo: Set<String>,
    internal val generos: List<String>, internal val tempo: ClosedFloatingPointRange<Float>?, internal val menor: Boolean?,
) {
    ENERGIA(
        "Mix con energía", "Para venirte arriba", setOf("energia", "energize", "ejercicio", "workout"),
        listOf("metal", "punk", "hard rock", "drum", "hardstyle", "hardcore", "techno", "edm", "electro", "trance", "dubstep"), 122f..180f, null,
    ),
    FIESTA(
        "Mix de fiesta", "Para no parar de bailar", setOf("fiesta", "party"),
        listOf("reggaeton", "dembow", "dance", "house", "disco", "salsa", "merengue", "cumbia", "perreo", "urbano", "latin urban"), null, null,
    ),
    BUEN_HUMOR(
        "Mix de buen humor", "Para alegrarte el día", setOf("sentirse bien", "feel good"),
        listOf("funk", "ska", "reggae", "rumba", "motown", "k-pop", "afrobeat"), 100f..135f, false,
    ),
    CALMA(
        "Mix para relajarte", "Baja el ritmo", setOf("calma", "chill"),
        listOf("chill", "lo-fi", "lofi", "ambient", "acoustic", "acustic", "downtempo", "bossa", "new age", "soul", "r&b"), 70f..95f, false,
    ),
    CONCENTRACION(
        "Mix para concentrarte", "De fondo, sin distraerte", setOf("concentracion", "focus"),
        listOf("classical", "clasic", "instrumental", "soundtrack", "banda sonora", "score", "piano", "ambient", "lo-fi", "lofi", "jazz"), null, null,
    ),
    ROMANCE(
        "Mix romántico", "Para dos", setOf("romance"),
        listOf("balad", "ballad", "bolero", "bachata", "romant"), null, null,
    ),
    TRISTE(
        "Mix para días grises", "Cuando toca ponerse melancólico", setOf("triste", "sad"),
        listOf("sad", "emo", "blues", "slowcore", "singer songwriter", "cantautor", "flamenco"), 70f..100f, true,
    );

    /** Música de fondo, casi siempre instrumental: da igual que no sea de tus artistas. */
    val deFondo: Boolean get() = this == CONCENTRACION

    /** La clave de su [Mix]. */
    val clave: String get() = "$PREFIJO$name"

    /**
     * Cuánto encaja una canción del móvil, de 0 a 1. Manda el género; si no dice nada de ningún ánimo («Pop», vacío), el
     * sonido, y solo si coinciden tempo y tono: el tempo solo no distingue una balada de un tema de trap.
     */
    fun encaje(c: Cancion, analisis: AnalisisCancion?): Double {
        val etiquetas = Descubridor.generosDe(c.genero)
        val porTempo = tempo != null && analisis?.bpm?.let { it in tempo } == true
        val porTono = menor == null || analisis?.camelot?.menor == menor
        if (etiquetas.any(::delata)) return if (porTempo && porTono) 1.0 else 0.8
        if (entries.any { otro -> otro !== this && etiquetas.any(otro::delata) }) return 0.0
        return if (porTempo && porTono) 0.5 else 0.0
    }

    /** Si el título de una lista del catálogo («Lofi Loft», «Piano clásico») dice que es de este ánimo. */
    fun nombra(titulo: String): Boolean = delata(titulo)

    private val buscados = generos.map(NombresMusica::normalizar)

    /** Desde el comienzo de una palabra («piano» no está en «amapiano») y los cortos, enteros («emo» no es «emotional»). */
    private fun delata(etiqueta: String): Boolean {
        val e = " ${NombresMusica.normalizar(etiqueta)} "
        return buscados.any { g -> (if (g.length > 4) " $g" else " $g ") in e }
    }

    companion object {
        const val PREFIJO = "animo:"

        /** El ánimo al que corresponde un momento de YouTube Music, o null si no es de ninguno («Navidad», «Pop»…). */
        fun deCatalogo(titulo: String): Animo? = NombresMusica.normalizar(titulo).let { t -> entries.firstOrNull { t in it.enCatalogo } }
    }
}
