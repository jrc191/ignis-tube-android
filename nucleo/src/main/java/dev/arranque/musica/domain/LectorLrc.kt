package dev.arranque.musica.domain

/**
 * Lee letras en formato LRC (`[mm:ss.xx] texto`, con varias marcas por línea) o texto plano. También el LRC mejorado,
 * con tiempos por palabra (`[00:12.00] <00:12.00> Hola <00:12.50> mundo`): el texto se limpia de esas marcas y las
 * palabras se guardan aparte para resaltarlas una a una.
 */
object LectorLrc {
    private val marca = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val marcaPalabra = Regex("""<(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?>""")

    private fun aMs(min: String, seg: String, frac: String): Long {
        val ms = when (frac.length) { 0 -> 0L; 1 -> frac.toLong() * 100; 2 -> frac.toLong() * 10; else -> frac.take(3).toLong() }
        return min.toLong() * 60_000 + seg.toLong() * 1000 + ms
    }

    /** Separa el cuerpo de un verso en texto limpio y palabras con tiempo (vacías si no hay marcas `<…>`). */
    internal fun palabras(cuerpo: String, msVerso: Long): Pair<String, List<PalabraLetra>> {
        val marcas = marcaPalabra.findAll(cuerpo).toList()
        if (marcas.isEmpty()) return cuerpo to emptyList()
        val palabras = ArrayList<PalabraLetra>()
        // Texto antes de la primera marca: entra con el verso.
        val inicio = cuerpo.substring(0, marcas.first().range.first)
        if (inicio.isNotBlank()) palabras += PalabraLetra(msVerso, inicio)
        for ((i, m) in marcas.withIndex()) {
            val fin = if (i + 1 < marcas.size) marcas[i + 1].range.first else cuerpo.length
            val trozo = cuerpo.substring(m.range.last + 1, fin)
            // Una marca sin texto detrás (la del final del verso) no es una palabra.
            if (trozo.isNotBlank()) palabras += PalabraLetra(aMs(m.groupValues[1], m.groupValues[2], m.groupValues[3]), trozo)
        }
        // Espacios normalizados: uno entre palabras (aunque vengan a los dos lados de la marca), ninguno al principio ni
        // al final del verso.
        val limpias = ArrayList<PalabraLetra>()
        var finConEspacio = true
        for (p in palabras) {
            var t = p.texto.replace(Regex("\\s+"), " ")
            if (finConEspacio) t = t.trimStart()
            if (t.isEmpty()) continue
            limpias += p.copy(texto = t)
            finConEspacio = t.endsWith(' ')
        }
        if (limpias.isNotEmpty()) limpias[limpias.lastIndex] = limpias.last().let { it.copy(texto = it.texto.trimEnd()) }
        return limpias.joinToString("") { it.texto } to limpias.filter { it.texto.isNotEmpty() }
    }
    private const val MAX_LINEAS = 5000

    fun leer(texto: String): Letra? {
        val limpio = texto.removePrefix("﻿")
        if (limpio.isBlank()) return null
        val sincronizadas = ArrayList<LineaLetra>()
        val planas = ArrayList<LineaLetra>()
        var desfaseMs = 0L
        for (linea in limpio.lineSequence()) {
            if (sincronizadas.size >= MAX_LINEAS || planas.size >= MAX_LINEAS) break
            val t = linea.trim()
            if (t.isEmpty()) continue
            if (t.startsWith("[offset:", true) && t.endsWith("]")) {
                desfaseMs = t.substring(8, t.length - 1).trim().toLongOrNull() ?: 0L
                continue
            }
            val marcas = marca.findAll(t).toList()
            if (marcas.isEmpty()) {
                // Metadatos tipo [ar:Artista] no son letra.
                if (!(t.startsWith("[") && t.contains(':') && t.endsWith("]"))) planas += LineaLetra(0, t)
                continue
            }
            val cuerpo = t.substring(marcas.last().range.last + 1).trim()
            for (m in marcas) {
                val ms = aMs(m.groupValues[1], m.groupValues[2], m.groupValues[3])
                val (texto, palabras) = palabras(cuerpo, ms)
                sincronizadas += LineaLetra(ms, texto, palabras)
            }
        }
        if (sincronizadas.isNotEmpty()) {
            val ord = sincronizadas.map { l ->
                LineaLetra((l.ms + desfaseMs).coerceAtLeast(0), l.texto, l.palabras.map { it.copy(ms = (it.ms + desfaseMs).coerceAtLeast(0)) })
            }.sortedBy { it.ms }
            return Letra(ord, true)
        }
        return if (planas.isNotEmpty()) Letra(planas, false) else null
    }
}
