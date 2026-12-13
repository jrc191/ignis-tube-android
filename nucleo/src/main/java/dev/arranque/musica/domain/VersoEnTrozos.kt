package dev.arranque.musica.domain

/**
 * Versos largos para sitios de una sola línea (notificación, pantalla de bloqueo, coche, widget): el verso se parte en
 * trozos que caben y se enseña el que se está cantando, en vez de cortarlo con «…» a la mitad.
 */

/**
 * Parte `texto` en trozos de como mucho `max` caracteres, siempre entre palabras (una palabra más larga que `max` va
 * sola). Usa el menor número de trozos posible y, con ese número, los hace lo más parejos que puede, para que el
 * último no se quede en una palabra suelta.
 */
fun trozosDeVerso(texto: String, max: Int): List<String> {
    val t = texto.trim().replace(Regex("\\s+"), " ")
    if (t.length <= max || max <= 0) return listOf(t)
    var partes = (t.length + max - 1) / max
    while (partes < t.length) {
        // El ancho más estrecho con el que caben en `partes` trozos.
        for (ancho in (t.length + partes - 1) / partes..max) {
            val r = repartir(t, ancho)
            if (r.size <= partes) return r
        }
        partes++
    }
    return repartir(t, max)
}

/** Llena cada trozo con palabras mientras quepan en `ancho`. */
private fun repartir(t: String, ancho: Int): List<String> {
    val trozos = ArrayList<String>()
    val actual = StringBuilder()
    for (p in t.split(' ')) {
        if (actual.isNotEmpty() && actual.length + 1 + p.length > ancho) {
            trozos += actual.toString()
            actual.clear()
        }
        if (actual.isNotEmpty()) actual.append(' ')
        actual.append(p)
    }
    if (actual.isNotEmpty()) trozos += actual.toString()
    return trozos
}

/**
 * El trozo del verso `indice` que suena en `posicionMs`, con «…» donde sigue o donde viene de antes. Si el LRC trae el
 * tiempo de cada palabra, manda la palabra que suena; si no, se reparte el tiempo del verso según las letras de cada
 * trozo (la voz va más o menos a ritmo constante y suele acabar algo antes de que empiece el verso siguiente).
 */
fun Letra.trozoQueSuena(indice: Int, posicionMs: Long, max: Int): String? {
    val linea = lineas.getOrNull(indice) ?: return null
    if (linea.texto.isBlank()) return null
    val trozos = trozosDeVerso(linea.texto, max)
    if (trozos.size == 1) return trozos[0]
    val total = trozos.sumOf { it.length } + trozos.size - 1
    val caracter = if (linea.palabras.isNotEmpty()) {
        val sonadas = palabrasSonadas(linea, posicionMs)
        (linea.palabras.take(sonadas).sumOf { it.texto.length } - 1).coerceAtLeast(0)
    } else {
        val fin = lineas.getOrNull(indice + 1)?.ms ?: (linea.ms + 6000)
        val cantado = (fin - linea.ms).coerceAtLeast(1) * 0.85
        ((posicionMs - linea.ms) / cantado * total).toInt()
    }.coerceIn(0, total - 1)
    var acumulado = 0
    var k = trozos.lastIndex
    for ((i, tr) in trozos.withIndex()) {
        acumulado += tr.length + 1
        if (caracter < acumulado) { k = i; break }
    }
    return (if (k > 0) "… " else "") + trozos[k] + (if (k < trozos.lastIndex) " …" else "")
}
