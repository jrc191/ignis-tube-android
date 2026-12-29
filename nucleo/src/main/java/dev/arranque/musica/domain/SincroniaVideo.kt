package dev.arranque.musica.domain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Desde `desdeMs` de la canción, el videoclip va por esa misma posición más `desfaseMs`. */
data class TramoVideo(val desdeMs: Long, val desfaseMs: Long)

/**
 * Encaja un videoclip con su canción comparando el audio de los dos. Un videoclip suele llevar una introducción, diálogos en
 * medio o partes quitadas: por eso el resultado son tramos, cada uno con su desfase, y no uno solo.
 *
 * De cada audio se saca una huella: cómo cambia la energía de varias bandas, 50 veces por segundo. Cada ventana de 8 s de la
 * canción se compara con todos los sitios del vídeo, y entre todas las ventanas se busca el recorrido más coherente (cambiar
 * de desfase cuesta y el vídeo no puede retroceder), así un estribillo repetido no manda al vídeo a otra parte.
 */
object SincroniaVideo {
    /** Huella del sonido: `BANDAS` valores por trama. */
    class Huella(val tramas: Int, val datos: FloatArray)

    private const val BANDAS = 12
    private const val POR_SEGUNDO = 50
    private const val VENTANA_FFT = 512
    /** La primera búsqueda va a 10 tramas por segundo. */
    private const val GRUESO = 5
    private const val VENTANA = 80
    private const val PASO = 30
    /** Parecido (−1 a 1) desde el que una ventana cuenta a favor. */
    private const val UMBRAL = 0.33f
    /** Lo más que suma o resta una ventana: un trozo tapado por ruido o voces no compensa irse a otro sitio que suene limpio. */
    private const val MAX_GANA = 0.25f
    private const val MAX_PIERDE = 0.12f
    /** Lo que cuesta cambiar de desfase. */
    private const val CAMBIO = 1f
    /** Cada cuántas ventanas se mira si el desfase se ha corrido (24 s). */
    private const val DERIVA = 8
    private const val MINIMO_TRAMO_MS = 2_000L
    /** Parte de la canción que tiene que encajar para fiarse. */
    private const val MINIMO = 0.4f

    fun huella(m: FloatArray, fs: Int): Huella {
        val n = ((m.size.toLong() * POR_SEGUNDO) / fs).toInt()
        val e = FloatArray(n * BANDAS)
        if (n == 0) return Huella(0, e)
        // Límites de las bandas en hercios (no en posiciones): los dos audios pueden venir a frecuencias distintas.
        val limites = IntArray(BANDAS + 1) { ((120.0 * (4500.0 / 120.0).pow(it / BANDAS.toDouble())) * VENTANA_FFT / fs).roundToInt() }
        for (i in 1..BANDAS) if (limites[i] <= limites[i - 1]) limites[i] = limites[i - 1] + 1
        val hann = DoubleArray(VENTANA_FFT) { 0.5 - 0.5 * cos(2 * PI * it / (VENTANA_FFT - 1)) }
        val re = DoubleArray(VENTANA_FFT); val im = DoubleArray(VENTANA_FFT)
        for (t in 0 until n) {
            val desde = (t.toLong() * fs / POR_SEGUNDO).toInt() - VENTANA_FFT / 2
            for (k in 0 until VENTANA_FFT) { val j = desde + k; re[k] = if (j in m.indices) m[j] * hann[k] else 0.0; im[k] = 0.0 }
            AnalisisMusical.fft(re, im)
            for (b in 0 until BANDAS) {
                var s = 0.0
                for (k in limites[b] until minOf(limites[b + 1], VENTANA_FFT / 2)) s += re[k] * re[k] + im[k] * im[k]
                e[t * BANDAS + b] = ln(1e-3 + s).toFloat()
            }
        }
        // Se quita la media de cada segundo: quedan los cambios, y da igual a qué volumen o con qué ecualización esté cada uno.
        val r = FloatArray(e.size); val medio = POR_SEGUNDO / 2
        for (b in 0 until BANDAS) {
            var suma = 0.0; var a = 0; var z = 0
            for (t in 0 until n) {
                while (z < minOf(n, t + medio + 1)) suma += e[z++ * BANDAS + b]
                while (a < t - medio) suma -= e[a++ * BANDAS + b]
                r[t * BANDAS + b] = (e[t * BANDAS + b] - suma / (z - a)).toFloat()
            }
        }
        return Huella(n, r)
    }

    private fun gruesa(h: Huella): Huella {
        val n = h.tramas / GRUESO
        val r = FloatArray(n * BANDAS)
        for (t in 0 until n) for (b in 0 until BANDAS) { var s = 0f; for (k in 0 until GRUESO) s += h.datos[(t * GRUESO + k) * BANDAS + b]; r[t * BANDAS + b] = s / GRUESO }
        return Huella(n, r)
    }

    /** Energía acumulada hasta cada trama, para normalizar cualquier ventana de una resta. */
    private fun acumulada(h: Huella) = DoubleArray(h.tramas + 1).also { a -> for (t in 0 until h.tramas) { var s = 0.0; for (b in 0 until BANDAS) { val x = h.datos[t * BANDAS + b]; s += x * x }; a[t + 1] = a[t] + s } }

    /** Los tramos, en orden y desde el principio de la canción; vacío si el vídeo no lleva esta grabación. */
    fun alinear(cancion: Huella, video: Huella): List<TramoVideo> {
        val c = gruesa(cancion); val v = gruesa(video)
        val ventanas = (c.tramas - VENTANA) / PASO + 1
        val sitios = v.tramas - VENTANA + 1
        if (c.tramas < VENTANA || ventanas < 3 || sitios < 1) return emptyList()
        val ec = acumulada(c); val ev = acumulada(v)
        // Por cada sitio del vídeo, lo mejor que se puede llegar a sumar si la ventana va ahí (`va`) y si la última que encajó
        // acababa ahí y desde entonces nada encaja (`hueco`). Así el vídeo solo puede avanzar: nunca vuelve a un sitio anterior.
        var va = FloatArray(sitios) { NADA }; var hueco = FloatArray(sitios) { NADA }
        hueco[0] = 0f
        val deVa = Array(ventanas) { IntArray(sitios) }; val huecoViene = Array(ventanas) { BooleanArray(sitios) }
        val parecido = Array(ventanas) { FloatArray(sitios) }
        for (w in 0 until ventanas) {
            val s = w * PASO
            val energia = ec[s + VENTANA] - ec[s]
            val p = parecido[w]
            if (energia > 1.0) for (x in 0 until sitios) {
                val otra = ev[x + VENTANA] - ev[x]
                if (otra <= 1.0) continue
                var d = 0f; var i = s * BANDAS; var j = x * BANDAS; val fin = i + VENTANA * BANDAS
                while (i < fin) { d += c.datos[i] * v.datos[j]; i++; j++ }
                p[x] = (d / sqrt(energia * otra)).toFloat()
            }
            // El hueco se actualiza con lo que encajó en la ventana anterior.
            for (x in 0 until sitios) if (va[x] > hueco[x]) { hueco[x] = va[x]; huecoViene[w][x] = true }
            val nuevo = FloatArray(sitios)
            var mejorAntes = NADA; var dondeAntes = 0; var leido = 0
            for (x in 0 until sitios) {
                // Se permite un poco de solape: las ventanas pisan los dos lados de un corte.
                while (leido < sitios && leido <= x + VENTANA / 2) { if (hueco[leido] > mejorAntes) { mejorAntes = hueco[leido]; dondeAntes = leido }; leido++ }
                var valor = mejorAntes - if (w == 0) 0f else CAMBIO
                var origen = -1 - dondeAntes
                for (q in intArrayOf(x - PASO, x - PASO - 1, x - PASO + 1)) if (q in 0 until sitios && va[q] > valor) { valor = va[q]; origen = q }
                nuevo[x] = valor + (p[x] - UMBRAL).coerceIn(-MAX_PIERDE, MAX_GANA)
                deVa[w][x] = origen
            }
            va = nuevo
        }
        val camino = IntArray(ventanas) { SIN }
        var x = 0; var enHueco = true; var valor = NADA
        for (q in 0 until sitios) { if (va[q] > valor) { valor = va[q]; x = q; enHueco = false }; if (hueco[q] > valor) { valor = hueco[q]; x = q; enHueco = true } }
        var w = ventanas - 1
        while (w >= 0) {
            if (enHueco) { enHueco = !huecoViene[w][x]; w--; if (!enHueco && w < 0) break; continue }
            camino[w] = x
            val o = deVa[w][x]
            if (o >= 0) { x = o; w-- } else { x = -1 - o; enHueco = !huecoViene[w][x]; w-- }
        }

        // Ventanas seguidas con el mismo desfase = un tramo.
        class Grupo(val lag: Int, var desde: Int, var hasta: Int)
        val grupos = ArrayList<Grupo>()
        var encajan = 0
        for (w in 0 until ventanas) {
            if (camino[w] == SIN) continue
            val lag = camino[w] - w * PASO
            if (parecido[w][camino[w]] >= UMBRAL) encajan++
            val g = grupos.lastOrNull()
            if (g != null && abs(g.lag - lag) <= 1) g.hasta = w else grupos += Grupo(lag, w, w)
        }
        if (encajan < ventanas * MINIMO) return emptyList()

        val finos = grupos.map { g -> fino(cancion, video, g.lag, g.desde * PASO * GRUESO, (g.hasta * PASO + VENTANA) * GRUESO) }
        val tramos = ArrayList<TramoVideo>()
        for (i in grupos.indices) {
            // Dónde se cambia de un desfase a otro: el punto en que lo de antes y lo de después encajan mejor.
            val corte = if (i == 0) 0 else corte(cancion, video, finos[i - 1], finos[i], grupos[i - 1].hasta * PASO * GRUESO, (grupos[i].desde * PASO + VENTANA) * GRUESO)
            val t = TramoVideo(corte * 1000L / POR_SEGUNDO, finos[i] * 1000L / POR_SEGUNDO)
            // Un tramo de menos de un par de segundos no es un corte del vídeo, sino el borde de otro.
            while (tramos.isNotEmpty() && t.desdeMs < tramos.last().desdeMs + MINIMO_TRAMO_MS) tramos.removeAt(tramos.lastIndex)
            if (tramos.isEmpty()) tramos += t.copy(desdeMs = 0) else if (tramos.last().desfaseMs != t.desfaseMs) tramos += t
            // Hay vídeos que van una pizca más lentos o rápidos que la canción: el desfase se va corriendo y se corrige por el camino.
            var ultimo = finos[i]
            for (w in grupos[i].desde..grupos[i].hasta - DERIVA / 2 step DERIVA) {
                val desde = w * PASO * GRUESO
                val d = fino(cancion, video, grupos[i].lag, desde, minOf(w + DERIVA, grupos[i].hasta) * PASO * GRUESO + VENTANA * GRUESO)
                if (abs(d - ultimo) !in 2..5) continue
                ultimo = d
                val ms = desde * 1000L / POR_SEGUNDO; val nuevo = d * 1000L / POR_SEGUNDO
                if (ms < tramos.last().desdeMs + MINIMO_TRAMO_MS) tramos[tramos.lastIndex] = tramos.last().copy(desfaseMs = nuevo) else tramos += TramoVideo(ms, nuevo)
            }
        }
        return tramos
    }

    /** El desfase en tramas finas (20 ms) alrededor del que dio la primera búsqueda. */
    private fun fino(c: Huella, v: Huella, lag: Int, desde: Int, hasta: Int): Int {
        var mejor = lag * GRUESO; var valor = -Double.MAX_VALUE
        for (d in lag * GRUESO - 2 * GRUESO..lag * GRUESO + 2 * GRUESO) {
            var s = 0.0
            for (t in maxOf(desde, -d) until minOf(hasta, c.tramas, v.tramas - d)) s += producto(c, v, t, d)
            if (s > valor) { valor = s; mejor = d }
        }
        return mejor
    }

    private fun corte(c: Huella, v: Huella, antes: Int, despues: Int, desde: Int, hasta: Int): Int {
        var suma = 0.0; var valor = 0.0; var mejor = desde
        for (t in desde until minOf(hasta, c.tramas)) {
            suma += igualdad(c, v, t, antes) - igualdad(c, v, t, despues)
            if (suma > valor) { valor = suma; mejor = t + 1 }
        }
        return mejor
    }

    private fun producto(c: Huella, v: Huella, t: Int, d: Int): Double {
        if (t + d !in 0 until v.tramas) return 0.0
        var s = 0f; val i = t * BANDAS; val j = (t + d) * BANDAS
        for (b in 0 until BANDAS) s += c.datos[i + b] * v.datos[j + b]
        return s.toDouble()
    }

    private fun igualdad(c: Huella, v: Huella, t: Int, d: Int): Double {
        val a = producto(c, c, t, 0); val b = if (t + d in 0 until v.tramas) producto(v, v, t + d, 0) else 0.0
        return if (a < 1e-3 || b < 1e-3) 0.0 else producto(c, v, t, d) / sqrt(a * b)
    }

    private const val SIN = -1
    private const val NADA = -1e9f

    /**
     * Dónde tiene que ir el vídeo con la canción en `posicionMs`; null si ahí ya no hay vídeo (entonces va por libre) y negativo
     * si aún no ha empezado (la canción tiene un principio que el vídeo no lleva).
     */
    fun posicion(tramos: List<TramoVideo>, posicionMs: Long, duracionVideoMs: Long): Long? {
        val t = tramos.lastOrNull { it.desdeMs <= posicionMs } ?: return null
        val p = posicionMs + t.desfaseMs
        return p.takeIf { duracionVideoMs <= 0 || it < duracionVideoMs - 300 }
    }

    /** Al revés: qué parte de la canción se oye en `videoMs` del vídeo; null si ahí no va con ella (introducción, diálogos…). */
    fun enCancion(tramos: List<TramoVideo>, videoMs: Long): Long? {
        tramos.forEachIndexed { i, t ->
            val p = videoMs - t.desfaseMs
            if (p >= maxOf(t.desdeMs, 0) && p < (tramos.getOrNull(i + 1)?.desdeMs ?: Long.MAX_VALUE)) return p
        }
        return null
    }

    /**
     * Cómo acercar el vídeo a su sitio sin que se note: la velocidad a la que debe ir, o null si está tan lejos que hay que
     * saltar. `errorMs`: cuánto le falta (positivo, va atrasado).
     */
    fun velocidad(errorMs: Long): Float? = when {
        abs(errorMs) > 600 -> null
        abs(errorMs) < 25 -> 1f
        else -> 1f + (errorMs / 1_000f).coerceIn(-0.25f, 0.25f)
    }

    fun escribir(t: List<TramoVideo>): String = t.joinToString(",") { "${it.desdeMs}:${it.desfaseMs}" }
    fun leer(t: String): List<TramoVideo> = t.split(',').mapNotNull { p -> p.split(':').mapNotNull { it.toLongOrNull() }.takeIf { it.size == 2 }?.let { TramoVideo(it[0], it[1]) } }
}
