package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Compases (dónde cae el «1»), intro y outro, con señales sintéticas. */
class CompasesTest {
    private val fs = 11_025

    /** Clics a 120 BPM desde `desdeMs`; el primero de cada compás, más fuerte. */
    private fun clics(desdeMs: Int, segundos: Int = 30): FloatArray {
        val m = FloatArray(fs * segundos)
        var k = 0
        while (true) {
            val c = ((desdeMs / 1000.0 + k * 0.5) * fs).toInt()
            if (c + 200 >= m.size) break
            val amp = if (k % 4 == 0) 1.0 else 0.4
            for (n in 0 until 200) m[c + n] += (amp * sin(2 * PI * 1000 * n / fs) * exp(-n / 40.0)).toFloat()
            k++
        }
        val r = Random(1)
        for (i in m.indices) m[i] += (r.nextDouble(-0.005, 0.005)).toFloat()
        return m
    }

    /** Distancia de `ms` al «1» más cercano de una rejilla de compases de 2 s que empieza en `desdeMs`. */
    private fun distanciaAlUno(ms: Long, desdeMs: Int): Long {
        val d = Math.floorMod(ms - desdeMs, 2000L)
        return minOf(d, 2000L - d)
    }

    @Test fun encuentraElUnoDelCompas() {
        for (desde in listOf(230, 0, 410, 77, 1500)) {
            val c = AnalisisMusical.unCompas(clics(desde), fs, 120f)
            assertNotNull("desde $desde", c)
            assertTrue("desde $desde: $c", distanciaAlUno(c!!, desde) <= 40)
        }
        // Sin golpes no hay compás.
        assertNull(AnalisisMusical.unCompas(FloatArray(fs * 20), fs, 120f))
    }

    @Test fun primerCompasDesde() {
        assertEquals(2_230L, AnalisisMusical.primerCompasDesde(10_230, 2000.0, 1_500))
        assertEquals(230L, AnalisisMusical.primerCompasDesde(10_230, 2000.0, 0))
        assertEquals(2_230L, AnalisisMusical.primerCompasDesde(230, 2000.0, 2_230))
    }

    /** Seno de 440 Hz con la amplitud de cada tramo: (segundos, amplitud). */
    private fun tramos(vararg t: Pair<Int, Double>): FloatArray {
        val m = FloatArray(t.sumOf { it.first } * fs)
        var i = 0
        for ((seg, amp) in t) repeat(seg * fs) { m[i] = (amp * sin(2 * PI * 440 * i / fs)).toFloat(); i++ }
        return m
    }

    @Test fun introYOutro() {
        val fuerte = AnalisisMusical.nivel(tramos(10 to 0.5))
        assertEquals(8_000L, AnalisisMusical.finDelIntro(tramos(8 to 0.05, 20 to 0.5), fs, fuerte))
        assertNull(AnalisisMusical.finDelIntro(tramos(20 to 0.5), fs, fuerte))          // arranca ya fuerte
        assertNull(AnalisisMusical.finDelIntro(tramos(20 to 0.05), fs, fuerte))         // nunca suena fuerte
        assertEquals(20_000L, AnalisisMusical.inicioDelOutro(tramos(20 to 0.5, 6 to 0.05), fs, fuerte))
        assertNull(AnalisisMusical.inicioDelOutro(tramos(20 to 0.5, 1 to 0.05), fs, fuerte))  // casi hasta el final
        // Por bloques de 50 ms: el bloque donde empieza a sonar.
        val suena = AnalisisMusical.inicioDelSonido(tramos(1 to 0.0, 3 to 0.5), fs)
        assertTrue("$suena", suena in 950L..1000L)
    }
}
