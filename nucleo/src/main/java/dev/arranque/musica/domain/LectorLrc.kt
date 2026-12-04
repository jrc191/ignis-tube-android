package dev.arranque.musica.domain

/** Lee letras en formato LRC (`[mm:ss.xx] texto`, con varias marcas por línea) o texto plano. */
object LectorLrc {
    private val marca = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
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
                val min = m.groupValues[1].toLong()
                val seg = m.groupValues[2].toLong()
                val frac = m.groupValues[3]
                val ms = when (frac.length) { 0 -> 0L; 1 -> frac.toLong() * 100; 2 -> frac.toLong() * 10; else -> frac.take(3).toLong() }
                sincronizadas += LineaLetra(min * 60_000 + seg * 1000 + ms, cuerpo)
            }
        }
        if (sincronizadas.isNotEmpty()) {
            val ord = sincronizadas.map { LineaLetra((it.ms + desfaseMs).coerceAtLeast(0), it.texto) }.sortedBy { it.ms }
            return Letra(ord, true)
        }
        return if (planas.isNotEmpty()) Letra(planas, false) else null
    }
}
