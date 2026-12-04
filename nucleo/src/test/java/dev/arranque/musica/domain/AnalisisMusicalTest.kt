package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/** Análisis con audio sintético: un bombo a tempo conocido, acordes de una tonalidad conocida y silencio al final. */
class AnalisisMusicalTest {
    private val fs = 11025

    private fun hz(midi: Int) = 440.0 * 2.0.pow((midi - 69) / 12.0)

    /** `segundos` de música: bombo a `bpm` y los acordes (notas MIDI) repartidos a partes iguales, con algo de ruido. */
    private fun pista(bpm: Double, acordes: List<List<Int>>, segundos: Int = 40, master: Double = 0.0): FloatArray {
        val n = fs * segundos
        val m = DoubleArray(n)
        val azar = Random(7)
        val pulso = 60.0 / bpm
        var k = 0
        while (k * pulso < segundos) {
            val inicio = (k * pulso * fs).toInt()
            for (i in 0 until (0.2 * fs).toInt()) {
                if (inicio + i >= n) break
                val t = i.toDouble() / fs
                m[inicio + i] += 0.8 * sin(2 * PI * (50 + 100 * exp(-t * 30)) * t) * exp(-t * 12)
            }
            k++
        }
        val tramo = n / acordes.size
        acordes.forEachIndexed { j, acorde ->
            for (i in j * tramo until (j + 1) * tramo) for (nota in acorde) m[i] += 0.08 * sin(2 * PI * hz(nota) * i / fs)
        }
        return FloatArray(n) {
            val x = m[it] + 0.003 * (azar.nextDouble() * 2 - 1)
            (if (master > 0) tanh(master * x) / tanh(master) else x).toFloat()
        }
    }

    private fun assertBpm(esperado: Double, medido: Float?) {
        assertNotNull("debería encontrar el pulso", medido)
        // Vale el tempo, su doble o su mitad (los DJ los tratan igual), con un 2 % de margen.
        val m = medido!!.toDouble()
        val ok = listOf(esperado, esperado * 2, esperado / 2).any { abs(m - it) / it < 0.02 }
        assertEquals("tempo $m para $esperado", true, ok)
    }

    @Test fun tempoDeUnBombo() {
        for (bpm in listOf(85.0, 95.0, 100.0, 124.0, 128.0, 140.0)) assertBpm(bpm, AnalisisMusical.bpm(pista(bpm, listOf(listOf(57, 60, 64))), fs))
    }

    @Test fun tempoConMasterComprimido() {
        // Como un trap o reggaetón muy masterizado: los golpes casi no cambian el volumen.
        for (bpm in listOf(92.0, 140.0)) assertBpm(bpm, AnalisisMusical.bpm(pista(bpm, listOf(listOf(57, 60, 64)), master = 15.0), fs))
    }

    @Test fun sinPulsoNoSeInventaUnTempo() {
        val n = fs * 40
        val pad = FloatArray(n) { i ->
            val t = i.toDouble() / fs
            listOf(220.0, 277.0, 330.0, 440.0).withIndex().sumOf { (k, f) -> 0.05 * sin(2 * PI * f * t) * (1 + 0.5 * sin(2 * PI * 0.1 * t * (k + 1))) }.toFloat()
        }
        assertNull(AnalisisMusical.bpm(pad, fs))
    }

    @Test fun tonalidadesInequivocas() {
        // Progresiones con la sensible, para que no se confundan con su relativa.
        assertEquals("8A", AnalisisMusical.tonalidad(pista(120.0, listOf(listOf(57, 60, 64), listOf(50, 53, 57), listOf(52, 56, 59), listOf(57, 60, 64))), fs).toString())
        assertEquals("9A", AnalisisMusical.tonalidad(pista(120.0, listOf(listOf(52, 55, 59), listOf(57, 60, 64), listOf(47, 51, 54), listOf(52, 55, 59))), fs).toString())
        assertEquals("5A", AnalisisMusical.tonalidad(pista(120.0, listOf(listOf(48, 51, 55), listOf(53, 56, 60), listOf(55, 59, 62), listOf(48, 51, 55))), fs).toString())
        assertEquals("9B", AnalisisMusical.tonalidad(pista(120.0, listOf(listOf(55, 59, 62), listOf(60, 64, 67), listOf(50, 54, 57), listOf(55, 59, 62))), fs).toString())
    }

    @Test fun finDelSonidoAntesDelSilencio() {
        // 12 s con sonido y 8 s de silencio (con un ruido de fondo por debajo de -60 dBFS).
        val sonido = pista(120.0, listOf(listOf(57, 60, 64)), segundos = 12)
        val m = FloatArray(fs * 20) { if (it < sonido.size) sonido[it] else 0.0004f * (it % 3 - 1) }
        val fin = AnalisisMusical.finDelSonido(m, fs, inicioMs = 100_000)
        assertEquals(112_000.0, fin.toDouble(), 300.0)
    }

    @Test fun todoSilencioDevuelveElInicio() {
        assertEquals(5_000L, AnalisisMusical.finDelSonido(FloatArray(fs * 5), fs, 5_000))
    }
}
