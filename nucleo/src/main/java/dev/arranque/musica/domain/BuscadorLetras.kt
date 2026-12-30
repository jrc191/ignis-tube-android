package dev.arranque.musica.domain

import java.text.Normalizer

/** Una canción encontrada por su letra: el verso y, si la letra está sincronizada, cuándo se canta. */
class LetraEncontrada(val cancion: Cancion, val verso: String, val ms: Long?)

/**
 * Una letra preparada para buscar en ella: sin tildes, mayúsculas ni signos, y con lo justo para saber qué verso es. No guarda
 * los versos: puede haber miles de letras en memoria.
 */
class LetraBuscable(letra: Letra) {
    private val texto: String
    /** Dónde empieza cada verso en [texto]. */
    private val inicios: IntArray

    init {
        val b = StringBuilder(" ")
        inicios = IntArray(letra.lineas.size) { i ->
            val desde = b.length
            BuscadorLetras.normal(letra.lineas[i].texto).let { if (it.isNotEmpty()) b.append(it).append(' ') }
            desde
        }
        texto = b.toString()
    }

    /** El verso en que empieza la frase, ya pasada por [BuscadorLetras.normal]; -1 si no está. Puede seguir en los siguientes. */
    fun verso(frase: String): Int {
        if (frase.isEmpty()) return -1
        // Desde el principio de una palabra; la última puede estar a medio escribir.
        val en = texto.indexOf(" $frase")
        return if (en < 0) -1 else inicios.indexOfLast { it <= en + 1 }
    }
}

object BuscadorLetras {
    /** Con menos letras sale casi todo. */
    const val MINIMO = 4
    /** Como mucho, las que se enseñan. */
    const val MAX = 60
    private val marcas = Regex("\\p{M}+")
    private val apostrofos = Regex("[’'`´]")
    private val signos = Regex("[^\\p{L}\\p{N}]+")

    /** «¿Qué lo' qué?» y «que lo que» son lo mismo. */
    fun normal(t: String): String = Normalizer.normalize(t.lowercase(), Normalizer.Form.NFD).replace(marcas, "").replace(apostrofos, "").replace(signos, " ").trim()

    /** Qué parte de `verso` es la frase, para resaltarla; null si no se encuentra (o sigue en otro verso). */
    fun tramo(verso: String, frase: String): IntRange? {
        val q = normal(frase).split(' ').filter { it.isNotEmpty() }
        if (q.isEmpty()) return null
        // Palabra a palabra, con su sitio en el verso tal como está escrito.
        val palabras = Regex("[\\p{L}\\p{N}’'`´]+").findAll(verso).map { it.range to normal(it.value) }.filter { it.second.isNotEmpty() }.toList()
        for (i in 0..palabras.size - q.size) {
            if ((0 until q.lastIndex).all { palabras[i + it].second == q[it] } && palabras[i + q.lastIndex].second.startsWith(q.last())) return palabras[i].first.first..palabras[i + q.lastIndex].first.last
        }
        return null
    }

    /** El verso que se enseña: si la frase sigue en el siguiente, los dos. */
    fun mostrar(letra: Letra, verso: Int, frase: String): LetraEncontradaEn {
        val l = letra.lineas[verso]
        val sigue = frase !in normal(l.texto) && verso + 1 < letra.lineas.size
        return LetraEncontradaEn(if (sigue) "${l.texto} / ${letra.lineas[verso + 1].texto}" else l.texto, l.ms.takeIf { letra.sincronizada })
    }
}

/** El verso encontrado y su momento. */
class LetraEncontradaEn(val verso: String, val ms: Long?)
