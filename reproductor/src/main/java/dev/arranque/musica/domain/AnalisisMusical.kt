package dev.arranque.musica.domain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lo que se sabe del sonido de una canción tras analizarla (una sola vez; se guarda). Cualquier dato puede faltar:
 * los formatos que solo abre FFmpeg (APE, DSD…) no se pueden decodificar fuera del reproductor.
 */
data class AnalisisCancion(
    /** Dónde deja de sonar de verdad (ms), antes del silencio final; null si no se sabe. */
    val finSonidoMs: Long? = null,
    /** Tempo en pulsos por minuto, entre 70 y 180; null si no tiene un pulso claro. */
    val bpm: Float? = null,
    val camelot: Camelot? = null,
)

/** Tonalidad en la rueda Camelot de los DJ: número del 1 al 12 y A (menor) o B (mayor). */
data class Camelot(val numero: Int, val menor: Boolean) {
    override fun toString() = "$numero${if (menor) 'A' else 'B'}"

    /** Pasos en la rueda: 0 la misma, 1 la vecina o la relativa, y a partir de 2 cada vez choca más. */
    fun distancia(otra: Camelot): Int {
        val d = Math.floorMod(numero - otra.numero, 12)
        return minOf(d, 12 - d) + if (menor == otra.menor) 0 else 1
    }

    companion object {
        /** `tonica` es la nota: 0 = Do, 1 = Do#… 11 = Si. */
        fun de(tonica: Int, menor: Boolean): Camelot {
            // La menor comparte número con su relativa mayor (La menor = Do mayor = 8).
            val mayor = Math.floorMod(if (menor) tonica + 3 else tonica, 12)
            return Camelot((mayor * 7 % 12 + 7) % 12 + 1, menor)
        }

        /** «8A» → Camelot(8, menor). */
        fun leer(t: String?): Camelot? {
            val s = t?.trim()?.uppercase() ?: return null
            val n = s.dropLast(1).toIntOrNull()?.takeIf { it in 1..12 } ?: return null
            return when (s.lastOrNull()) { 'A' -> Camelot(n, true); 'B' -> Camelot(n, false); else -> null }
        }
    }
}

/** Cálculos sobre muestras de audio mono en coma flotante (−1..1). Kotlin puro: no sabe de dónde salen las muestras. */
object AnalisisMusical {
    /** −60 dBFS: por debajo de esto se considera silencio. */
    private const val UMBRAL_SILENCIO = 0.001f

    /**
     * Dónde termina el sonido dentro de un tramo que empieza en `inicioMs`: el final del último bloque de 50 ms que
     * supera el umbral, más un pequeño margen para no cortar la cola de una nota. Si todo el tramo es silencio, su inicio.
     */
    fun finDelSonido(muestras: FloatArray, fs: Int, inicioMs: Long): Long {
        val bloque = (fs / 20).coerceAtLeast(1)
        var ultimo = -1
        var i = 0
        while (i < muestras.size) {
            val fin = minOf(i + bloque, muestras.size)
            var pico = 0f
            for (k in i until fin) pico = maxOf(pico, abs(muestras[k]))
            if (pico > UMBRAL_SILENCIO) ultimo = fin
            i = fin
        }
        if (ultimo < 0) return inicioMs
        return inicioMs + ultimo * 1000L / fs + 150
    }

    // ---------- Tempo ----------

    /**
     * Envolvente de ataques a 100 valores por segundo: cuánto sube la energía (ventanas de 40 ms cada 10 ms).
     * La compresión log(1 + 1000·E) hace que el ruido de los tramos flojos no parezca un golpe.
     */
    private fun ataques(m: FloatArray, fs: Int): DoubleArray {
        val salto = (fs / 100).coerceAtLeast(1)
        val ventanaE = 4 * salto
        val tramas = (m.size - ventanaE) / salto
        if (tramas < 3) return DoubleArray(0)
        val energia = DoubleArray(tramas) { t ->
            var e = 0.0
            for (k in t * salto until t * salto + ventanaE) e += m[k] * m[k].toDouble()
            ln(1.0 + 1000.0 * e / ventanaE)
        }
        val o = DoubleArray(tramas)
        for (t in 1 until tramas) o[t] = maxOf(0.0, energia[t] - energia[t - 1])
        return sinMediaLocal(o)
    }

    /**
     * Flujo espectral a 100 valores por segundo: cuánto sube cada banda de frecuencia respecto a hace 10 ms. Aguanta mucho
     * mejor que la energía los másteres muy comprimidos (trap, reggaetón), donde los golpes casi no cambian el volumen.
     */
    private fun flujoEspectral(m: FloatArray, fs: Int): DoubleArray {
        val salto = (fs / 100).coerceAtLeast(1)
        val n = 512
        val tramas = (m.size - n) / salto
        if (tramas < 3) return DoubleArray(0)
        val ventana = DoubleArray(n) { 0.5 - 0.5 * cos(2 * PI * it / (n - 1)) }
        val re = DoubleArray(n)
        val im = DoubleArray(n)
        var previa = DoubleArray(n / 2 + 1)
        var actual = DoubleArray(n / 2 + 1)
        val o = DoubleArray(tramas)
        for (t in 0 until tramas) {
            for (k in 0 until n) { re[k] = m[t * salto + k] * ventana[k]; im[k] = 0.0 }
            fft(re, im)
            var suma = 0.0
            for (k in 0..n / 2) {
                actual[k] = ln(1.0 + 200.0 * sqrt(re[k] * re[k] + im[k] * im[k]) / n)
                if (t > 0) suma += maxOf(0.0, actual[k] - previa[k])
            }
            o[t] = suma
            val cambio = previa; previa = actual; actual = cambio
        }
        return sinMediaLocal(o)
    }

    /** Quita la media del último medio segundo, para que cuenten los golpes y no los cambios lentos. */
    private fun sinMediaLocal(o: DoubleArray): DoubleArray {
        val ventana = 50
        val salida = DoubleArray(o.size)
        var suma = 0.0
        for (t in o.indices) {
            suma += o[t]
            if (t >= ventana) suma -= o[t - ventana]
            salida[t] = maxOf(0.0, o[t] - suma / minOf(t + 1, ventana))
        }
        return salida
    }

    /** Autocorrelación de una envolvente para los retardos 0..`hasta`. */
    private fun autocorrelacion(o: DoubleArray, hasta: Int) = DoubleArray(hasta + 1) { lag ->
        var s = 0.0
        for (t in lag until o.size) s += o[t] * o[t - lag]
        s / (o.size - lag)
    }

    /** Cuánto destaca el mejor periodo entre 60 y 200 BPM sobre la media: con pulso claro, 5 o más; sin pulso, menos de 4. */
    private fun claridadPulso(ac: DoubleArray, minLag: Int, maxLag: Int): Double {
        var maximo = 0.0
        var media = 0.0
        for (lag in minLag..maxLag) { maximo = maxOf(maximo, ac[lag]); media += ac[lag] }
        media /= (maxLag - minLag + 1)
        return if (media <= 0.0) 0.0 else maximo / media
    }

    /**
     * Tempo por autocorrelación de los ataques. Cada periodo suma también sus múltiplos (un pulso real se repite) y se
     * favorece la zona de 120 BPM, para no confundir el tempo con su doble o su mitad. Se deja entre 70 y 180.
     */
    fun bpm(m: FloatArray, fs: Int): Float? {
        val o = ataques(m, fs)
        if (o.size < 1000) return null
        val minLag = 6000 / 200
        val maxLag = 6000 / 60
        val ac = autocorrelacion(o, maxLag * 3 + 1)
        if (ac[0] <= 0.0) return null
        val puntos = DoubleArray(maxLag + 2)
        for (lag in minLag..maxLag) {
            val bpm = 6000.0 / lag
            val peso = exp(-0.5 * (log2(bpm / 120.0) / 0.9).let { it * it })
            puntos[lag] = peso * (ac[lag] + 0.5 * ac[2 * lag] + 0.25 * ac[3 * lag])
        }
        var mejor = minLag
        for (lag in minLag..maxLag) if (puntos[lag] > puntos[mejor]) mejor = lag
        // ¿Hay pulso? Se decide con el flujo espectral, que no se deja engañar por los másteres comprimidos (con la energía,
        // un trap bien masterizado parecía no tener pulso aunque el tempo saliera bien). Sin pulso, mejor no inventar un número.
        val flujo = flujoEspectral(m, fs)
        val claridad = maxOf(claridadPulso(ac, minLag, maxLag), if (flujo.size > maxLag) claridadPulso(autocorrelacion(flujo, maxLag), minLag, maxLag) else 0.0)
        if (claridad < 4.5) return null
        // Afinado entre los dos periodos vecinos (interpolación parabólica).
        val a = puntos[mejor - 1]; val b = puntos[mejor]; val c = puntos[mejor + 1]
        val den = a - 2 * b + c
        val ajuste = if (den != 0.0) (0.5 * (a - c) / den).coerceIn(-0.5, 0.5) else 0.0
        var bpm = 6000.0 / (mejor + ajuste)
        while (bpm < 70) bpm *= 2
        while (bpm > 180) bpm /= 2
        return (bpm * 10).roundToInt() / 10f
    }

    // ---------- Tonalidad ----------

    /** Perfiles de Krumhansl-Kessler: lo que pesa cada nota en una tonalidad mayor y en una menor, empezando por la tónica. */
    private val perfilMayor = doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88)
    private val perfilMenor = doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17)

    /** Cuánto suena cada una de las 12 notas en todo el tramo (cromagrama), con FFT de 4096 muestras. */
    private fun croma(m: FloatArray, fs: Int): DoubleArray {
        val n = 4096
        val salto = n / 2
        val croma = DoubleArray(12)
        if (m.size < n) return croma
        val ventana = DoubleArray(n) { 0.5 - 0.5 * cos(2 * PI * it / (n - 1)) }
        // Nota de cada banda de frecuencia entre 65 Hz (Do2) y 2,1 kHz; las demás no cuentan.
        val nota = IntArray(n / 2) { k ->
            val f = k.toDouble() * fs / n
            if (f < 65 || f > 2100) -1 else Math.floorMod((69 + 12 * log2(f / 440.0)).roundToInt(), 12)
        }
        val re = DoubleArray(n)
        val im = DoubleArray(n)
        val mag = DoubleArray(n / 2)
        var inicio = 0
        while (inicio + n <= m.size) {
            for (k in 0 until n) { re[k] = m[inicio + k] * ventana[k]; im[k] = 0.0 }
            fft(re, im)
            // Solo cuentan los picos del espectro claramente por encima de la media: así el ruido de fondo no decide.
            var media = 0.0
            var validas = 0
            for (k in 0 until n / 2) {
                mag[k] = sqrt(re[k] * re[k] + im[k] * im[k]) / n
                if (nota[k] >= 0) { media += mag[k]; validas++ }
            }
            media /= validas.coerceAtLeast(1)
            for (k in 2 until n / 2 - 1) {
                val p = nota[k]
                if (p >= 0 && mag[k] > mag[k - 1] && mag[k] >= mag[k + 1] && mag[k] > 4 * media) croma[p] += sqrt(mag[k])
            }
            inicio += salto
        }
        return croma
    }

    /** Tonalidad con más parecido (correlación) entre el cromagrama y los 24 perfiles mayores y menores. */
    fun tonalidad(m: FloatArray, fs: Int): Camelot? {
        val c = croma(m, fs)
        if (c.sum() <= 0.0) return null
        var mejor = -2.0
        var resultado: Camelot? = null
        for (tonica in 0 until 12) {
            for (menor in listOf(false, true)) {
                val perfil = if (menor) perfilMenor else perfilMayor
                val r = correlacion(c) { perfil[Math.floorMod(it - tonica, 12)] }
                if (r > mejor) { mejor = r; resultado = Camelot.de(tonica, menor) }
            }
        }
        return resultado
    }

    private inline fun correlacion(x: DoubleArray, y: (Int) -> Double): Double {
        val mx = x.average()
        var my = 0.0
        for (i in 0 until 12) my += y(i)
        my /= 12
        var sxy = 0.0; var sxx = 0.0; var syy = 0.0
        for (i in 0 until 12) {
            val dx = x[i] - mx
            val dy = y(i) - my
            sxy += dx * dy; sxx += dx * dx; syy += dy * dy
        }
        return if (sxx <= 0 || syy <= 0) 0.0 else sxy / sqrt(sxx * syy)
    }

    /** FFT iterativa (radix 2) en el sitio. `re.size` debe ser potencia de 2. */
    private fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var largo = 2
        while (largo <= n) {
            val ang = -2 * PI / largo
            val wr = cos(ang); val wi = sin(ang)
            var i = 0
            while (i < n) {
                var cr = 1.0; var ci = 0.0
                for (k in 0 until largo / 2) {
                    val ar = re[i + k + largo / 2] * cr - im[i + k + largo / 2] * ci
                    val ai = re[i + k + largo / 2] * ci + im[i + k + largo / 2] * cr
                    re[i + k + largo / 2] = re[i + k] - ar; im[i + k + largo / 2] = im[i + k] - ai
                    re[i + k] += ar; im[i + k] += ai
                    val nr = cr * wr - ci * wi
                    ci = cr * wi + ci * wr; cr = nr
                }
                i += largo
            }
            largo = largo shl 1
        }
    }
}
