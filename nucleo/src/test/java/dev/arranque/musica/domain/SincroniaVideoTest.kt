package dev.arranque.musica.domain

import org.junit.Assert.*
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

class SincroniaVideoTest {
    /** Música inventada: acordes, melodía y percusión sin repetir compás; la misma `semilla` da la misma parte. */
    private fun parte(semilla: Int, seg: Int, fs: Int): FloatArray {
        val r = Random(semilla.toLong()); val m = FloatArray(seg * fs)
        fun nota(t: Double, hz: Double, dur: Double, vol: Double) { val a = (t * fs).toInt(); for (i in 0 until (dur * fs).toInt()) { if (a + i >= m.size) break; val x = i / fs.toDouble(); m[a + i] += (vol * exp(-3 * x / dur) * (sin(2 * PI * hz * x) + 0.4 * sin(4 * PI * hz * x))).toFloat() } }
        var t = 0.0
        while (t < seg) {
            if (r.nextInt(3) > 0) nota(t, 220 * 2.0.pow(r.nextInt(24) / 12.0), 0.2 + r.nextDouble() * 0.5, 0.25)
            if (r.nextInt(4) == 0) nota(t, 110 * 2.0.pow(r.nextInt(12) / 12.0), 1.2, 0.3)
            if (r.nextInt(2) == 0) { val a = (t * fs).toInt(); val g = Random(1L + r.nextInt(3)); for (i in 0 until fs / 20) if (a + i < m.size) m[a + i] += (g.nextGaussian() * 0.15 * exp(-i / (fs * 0.012))).toFloat() }
            t += 0.25
        }
        return m
    }
    private fun ruido(seg: Double, fs: Int, semilla: Int) = Random(semilla.toLong()).let { r -> var x = 0.0; FloatArray((seg * fs).toInt()) { i -> x = 0.9 * x + r.nextGaussian() * 0.02; (x * (1 + sin(i / (fs * 0.3)))).toFloat() } }
    private fun cancion(fs: Int) = parte(1, 30, fs) + parte(2, 25, fs) + parte(3, 30, fs) + parte(2, 25, fs) + parte(4, 30, fs)
    private fun FloatArray.sucio(k: Float) = Random(9).let { r -> FloatArray(size) { this[it] * k + (r.nextGaussian() * 0.01).toFloat() } }
    private fun tramos(c: FloatArray, fc: Int, v: FloatArray, fv: Int) = SincroniaVideo.alinear(SincroniaVideo.huella(c, fc), SincroniaVideo.huella(v, fv))
    private fun cerca(esperado: Long, real: Long, margen: Long) = assertTrue("esperado $esperado y es $real", abs(esperado - real) <= margen)

    @Test fun conIntroduccion() {
        // A otra frecuencia y a otro volumen, como suelen venir.
        val t = tramos(cancion(11025), 11025, ruido(23.4, 12000, 5) + cancion(12000).sucio(0.4f), 12000)
        assertEquals(1, t.size); assertEquals(0L, t[0].desdeMs); cerca(23_400, t[0].desfaseMs, 40)
    }

    @Test fun conDialogoEnMedio() {
        val fs = 11025; val c = cancion(fs); val corte = 70 * fs
        val t = tramos(c, fs, ruido(8.0, fs, 6) + c.copyOfRange(0, corte).sucio(1f) + ruido(12.0, fs, 7) + c.copyOfRange(corte, c.size).sucio(1f), fs)
        assertEquals(t.toString(), 2, t.size)
        cerca(8_000, t[0].desfaseMs, 40); cerca(20_000, t[1].desfaseMs, 40); cerca(70_000, t[1].desdeMs, 400)
        assertEquals(30_000L + t[0].desfaseMs, SincroniaVideo.posicion(t, 30_000, 200_000)); assertEquals(90_000L + t[1].desfaseMs, SincroniaVideo.posicion(t, 90_000, 200_000))
    }

    @Test fun conUnaParteQuitada() {
        val fs = 11025; val c = cancion(fs)
        val t = tramos(c, fs, c.copyOfRange(0, 40 * fs).sucio(1f) + c.copyOfRange(75 * fs, c.size).sucio(1f), fs)
        cerca(0, t.first().desfaseMs, 40); cerca(-35_000, t.last().desfaseMs, 40)
    }

    /** El estribillo sale dos veces igual: el vídeo no debe irse al otro. */
    @Test fun elEstribilloRepetidoNoConfunde() = assertEquals(1, tramos(cancion(11025), 11025, ruido(5.0, 11025, 3) + cancion(11025).sucio(0.8f), 11025).size)

    @Test fun otraGrabacionNoEncaja() {
        val fs = 11025
        assertEquals(emptyList<TramoVideo>(), tramos(cancion(fs), fs, parte(50, 60, fs) + parte(51, 80, fs), fs))
        assertEquals(emptyList<TramoVideo>(), tramos(cancion(fs), fs, ruido(140.0, fs, 8), fs))
        assertEquals(emptyList<TramoVideo>(), tramos(cancion(fs), fs, FloatArray(140 * fs), fs))
        assertEquals(emptyList<TramoVideo>(), tramos(FloatArray(3 * fs), fs, cancion(fs), fs))
    }

    @Test fun seguirSinSaltos() {
        assertEquals(1f, SincroniaVideo.velocidad(20)!!, 0f)
        assertTrue(SincroniaVideo.velocidad(300)!! > 1.1f); assertTrue(SincroniaVideo.velocidad(-300)!! < 0.9f)
        assertNull(SincroniaVideo.velocidad(5_000)); assertNull(SincroniaVideo.velocidad(-5_000))
        assertNull("acabado el vídeo", SincroniaVideo.posicion(listOf(TramoVideo(0, 0)), 100_000, 90_000))
        assertEquals("aún no ha empezado", -4_000L, SincroniaVideo.posicion(listOf(TramoVideo(0, -5_000)), 1_000, 90_000))
        val t = listOf(TramoVideo(0, 23_400), TramoVideo(70_000, -1_200)); assertEquals(t, SincroniaVideo.leer(SincroniaVideo.escribir(t))); assertEquals(emptyList<TramoVideo>(), SincroniaVideo.leer(""))
    }

    @Test fun esperaSiElVideoEmpiezaMasTarde() {
        val t = listOf(TramoVideo(0, -10_000))
        assertEquals(-7_000L, SincroniaVideo.posicion(t, 3_000, 100_000)); assertEquals(5_000L, SincroniaVideo.posicion(t, 15_000, 100_000))
    }
}
