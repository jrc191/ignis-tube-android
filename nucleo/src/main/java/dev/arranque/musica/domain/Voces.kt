package dev.arranque.musica.domain

import java.text.Normalizer
import java.util.Locale

/** Un verso cantado: cuándo empieza y acaba (ms) y qué dice. */
data class Verso(val desdeMs: Long, val hastaMs: Long, val texto: String)

/** Cuándo se canta en una canción, según su letra sincronizada. */
class Voces(val versos: List<Verso>) {
    companion object {
        /** Créditos que algunos servicios ponen como primeros «versos» («作词 : …», «Composer: …»). */
        private val credito = Regex("""^\s*(作词|作詞|作曲|编曲|編曲|制作人|製作人|lyrics by|composer|lyricist|producer|letra|compositor|productor)\s*[:：].*""", RegexOption.IGNORE_CASE)
        /** «[Estribillo]», «(Instrumental)»: dicen qué viene, no se cantan. */
        private val marca = Regex("""^\s*(\[[^\]]*]|\(\s*(instrumental|solo|música|music)[^)]*\))\s*$""", RegexOption.IGNORE_CASE)
        private const val MINIMO_MS = 900L

        /** Si tras el último verso queda más de esta parte de la canción, la letra está a medias. */
        private const val RESTO_MAXIMO = 0.4

        /**
         * La letra dice cuándo empieza cada verso, no cuándo acaba: se calcula con lo que tarda el cantante en decir los demás,
         * y como mucho llega al siguiente. null si no se sabe cuándo canta: la letra no
         * tiene tiempos ni versos o, con lo que dura la canción (`duracionMs`), se ve que está incompleta.
         */
        fun de(letra: Letra?, duracionMs: Long = 0L): Voces? {
            if (letra == null || !letra.sincronizada) return null
            val l = letra.lineas
            fun cantado(t: String) = t.any { it.isLetterOrDigit() } && !credito.matches(t) && !marca.matches(t)
            // Milisegundos por letra: lo habitual entre un verso y el siguiente, sin contar los que van seguidos de un hueco.
            val ritmos = (0 until l.size - 1).filter { cantado(l[it].texto) }
                .map { (l[it + 1].ms - l[it].ms).toDouble() / l[it].texto.length.coerceAtLeast(6) }.filter { it > 0 }.sorted()
            val porLetra = (if (ritmos.isEmpty()) 90.0 else ritmos[ritmos.size / 2]).coerceIn(45.0, 140.0)
            val versos = l.mapIndexedNotNull { i, v ->
                if (!cantado(v.texto)) return@mapIndexedNotNull null
                val dicho = v.palabras.lastOrNull()?.let { it.ms + 600 } ?: (v.ms + (v.texto.length * porLetra).toLong())
                val siguiente = l.getOrNull(i + 1)?.ms?.takeIf { it > v.ms } ?: Long.MAX_VALUE
                Verso(v.ms, minOf(maxOf(dicho, v.ms + MINIMO_MS), siguiente), v.texto)
            }
            if (versos.isEmpty() || duracionMs > 0 && versos.last().hastaMs < duracionMs * (1 - RESTO_MAXIMO)) return null
            return Voces(versos)
        }
    }
}

/** Si dos versos quedan bien cantados a la vez: son el mismo o riman (rima consonante, o la misma última palabra). */
object Rima {
    private const val VOCALES = "aeiou"

    fun pegan(a: String, b: String): Boolean {
        val pa = palabras(a); val pb = palabras(b)
        if (pa.isEmpty() || pb.isEmpty()) return false
        if (pa == pb || pa.last() == pb.last() && pa.last().length > 2) return true
        val ra = terminacion(pa.last()); val rb = terminacion(pb.last())
        // Una sola letra no es una rima («está» y «va» suenan parecido, pero no se confunden en un verso).
        return ra.length >= 2 && ra == rb
    }

    /** Las palabras, sin los coros entre paréntesis del final («te quiero (yeah)»). */
    private fun palabras(t: String): List<String> =
        t.replace(Regex("""\([^)]*\)"""), " ").lowercase(Locale.ROOT).split(Regex("""[^\p{L}\p{M}]+""")).filter { it.isNotBlank() }

    /** Desde la última vocal tónica hasta el final, sin tildes: «corazón» → «on», «cama» → «ama». */
    internal fun terminacion(palabra: String): String {
        val conTilde = Normalizer.normalize(palabra, Normalizer.Form.NFC)
        val sin = conTilde.map { c -> Normalizer.normalize(c.toString(), Normalizer.Form.NFD).first() }.joinToString("")
        val tilde = conTilde.indexOfLast { it in "áéíóú" }
        // Núcleo de cada sílaba: las vocales seguidas van juntas, salvo dos fuertes (a, e, o).
        val nucleos = ArrayList<Int>()
        var i = 0
        while (i < sin.length) {
            if (sin[i] !in VOCALES) { i++; continue }
            var tonica = i
            var j = i
            while (j + 1 < sin.length && sin[j + 1] in VOCALES && !(sin[j] in "aeo" && sin[j + 1] in "aeo")) {
                j++
                if (sin[j] in "aeo" || sin[tonica] !in "aeo") tonica = j
            }
            nucleos += tonica
            i = j + 1
        }
        val desde = when {
            tilde >= 0 -> tilde
            nucleos.isEmpty() -> return sin
            nucleos.size == 1 -> nucleos[0]
            sin.last() in VOCALES || sin.last() == 'n' || sin.last() == 's' -> nucleos[nucleos.size - 2]
            else -> nucleos.last()
        }
        return sin.substring(desde)
    }
}

/**
 * Coloca una mezcla para que no se pisen las voces: que mientras se entienda lo que canta una, la otra no cante. Primero la
 * retrasa; si no cabe, la acorta; y si las dos cantan hasta el borde, deja acabar a la primera y la otra entra después.
 */
object MezclaSinPisar {
    /** Por debajo de este volumen, una voz ya no estorba a la otra. */
    private const val AUDIBLE = 0.2f
    /** Lo que se perdona: los tiempos de las letras no son exactos. */
    private const val TOLERANCIA_MS = 250L
    /** Lo más que pueden cantar a la vez aunque rimen: más de un verso ya es un lío. */
    private const val MAXIMO_RIMANDO_MS = 5_000L

    enum class Cambio { NINGUNO, RIMAN, RETRASADA, ACORTADA, SIN_MEZCLA }
    class Resultado(val transicion: Transicion, val cambio: Cambio)

    /**
     * `finMs`: donde acaba la que se va. `compasCerca` lleva un momento de ella a un compás (el de antes), si se conoce su
     * pulso, y `compasMs` es lo que dura. `puedenRimar`: si encajan en tono y tempo; si no, dos voces a la vez suenan mal
     * aunque rimen.
     */
    fun ajustar(
        t: Transicion, de: Voces, a: Voces, finMs: Long, puedenRimar: Boolean = false,
        compasMs: Double? = null, compasCerca: (Long) -> Long? = { null },
    ): Resultado {
        val pedido = t.solapeMs
        if (pedido <= 0 || finMs <= pedido) return Resultado(t, Cambio.NINGUNO)
        val inicio = t.inicioEn(finMs)
        val entrada = t.entradaMs ?: 0L
        val curvas = t.curvasEfectivas().volumen
        // Hasta dónde se oye la que se va y desde dónde la que entra, en partes de la mezcla.
        val hastaSale = (100 downTo 0).firstOrNull { curvas.saleEn(it / 100f) >= AUDIBLE }?.div(100.0) ?: 0.0
        val desdeEntra = (0..100).firstOrNull { curvas.entraEn(it / 100f) >= AUDIBLE }?.div(100.0) ?: 1.0

        /** Cuánto se pisan (ms) y cuánto cantan a la vez rimando, si la mezcla empieza en `s` y dura `n`. */
        fun choque(s: Long, n: Long): Pair<Long, Long> {
            val desde = s + (n * desdeEntra).toLong()
            val hasta = s + (n * hastaSale).toLong()
            var pisan = 0L; var riman = 0L
            for (x in de.versos) {
                if (x.hastaMs <= desde || x.desdeMs >= hasta) continue
                for (y in a.versos) {
                    val y0 = y.desdeMs - entrada + s
                    val juntos = minOf(x.hastaMs, y.hastaMs - entrada + s, hasta) - maxOf(x.desdeMs, y0, desde)
                    if (y0 >= hasta) break
                    if (juntos <= 0) continue
                    if (puedenRimar && Rima.pegan(x.texto, y.texto)) riman += juntos else pisan += juntos
                }
            }
            return pisan to riman
        }
        fun vale(s: Long, n: Long): Boolean {
            val (pisan, riman) = choque(s, n)
            // Al acortar no se puede perder un verso que antes se oía.
            val perdido = de.versos.sumOf { (minOf(it.hastaMs, inicio + pedido) - maxOf(it.desdeMs, s + n)).coerceAtLeast(0) }
            return pisan <= TOLERANCIA_MS && riman <= MAXIMO_RIMANDO_MS && perdido <= TOLERANCIA_MS
        }

        if (vale(inicio, pedido)) return Resultado(t, if (choque(inicio, pedido).second > TOLERANCIA_MS) Cambio.RIMAN else Cambio.NINGUNO)
        val minimo = Transicion.MIN_SEG * 1000L
        val duraciones = buildList {
            add(pedido)
            if (compasMs != null) for (k in intArrayOf(8, 4, 2, 1)) (k * compasMs).toLong().let { if (it in minimo until pedido) add(it) }
            else { var n = pedido - 1000; while (n > minimo) { add(n); n -= 1000 }; if (pedido > minimo) add(minimo) }
        }
        for (n in duraciones) {
            val ultimo = finMs - n
            // Los comienzos posibles, en un compás si se sabe; el último es el que acaba con la canción.
            val sitios = LinkedHashSet<Long>()
            var s = maxOf(inicio, 0L)
            while (s <= ultimo) { sitios += (compasCerca(s) ?: s).coerceAtLeast(inicio); s += compasMs?.toLong()?.coerceAtLeast(250L) ?: 250L }
            sitios += (compasCerca(ultimo) ?: ultimo).coerceIn(minOf(inicio, ultimo), ultimo)
            // Si la salida estaba elegida (el outro), lo más cerca de ella; si no, lo más tarde posible, para acabar con la canción.
            val orden = sitios.filter { it <= ultimo }.sorted().let { if (t.salidaMs != null) it else it.reversed() }
            val sitio = orden.firstOrNull { vale(it, n) } ?: continue
            return Resultado(
                t.copy(segundos = (n / 1000).toInt().coerceIn(Transicion.MIN_SEG, Transicion.MAX_SEG), salidaMs = sitio, duracionMs = n),
                if (n == pedido) Cambio.RETRASADA else Cambio.ACORTADA,
            )
        }
        return Resultado(Transicion(EstiloTransicion.CORTE, t.segundos, entradaMs = t.entradaMs), Cambio.SIN_MEZCLA)
    }
}
