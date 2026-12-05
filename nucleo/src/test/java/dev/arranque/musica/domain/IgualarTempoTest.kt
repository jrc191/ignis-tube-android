package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Igualar el tempo en las mezclas. */
class IgualarTempoTest {
    @Test fun factorDeVelocidad() {
        assertEquals(124.0 / 120.0, IgualarTempo.factor(124f, 120f)!!, 1e-9)
        assertEquals(0.96, IgualarTempo.factor(120f, 125f)!!, 1e-9)
        // Al doble o a la mitad también encaja: 62 BPM con 128 es como 124 con 128.
        assertEquals(124.0 / 128.0, IgualarTempo.factor(62f, 128f)!!, 1e-9)
        assertNull(IgualarTempo.factor(120f, 120.2f))   // ya coinciden
        assertNull(IgualarTempo.factor(100f, 120f))     // demasiada diferencia
        assertNull(IgualarTempo.factor(null, 120f))
    }

    @Test fun siempreAlMismoTempo() {
        val a = 124f; val b = 120f
        val r = IgualarTempo.factor(a, b)!!
        for (i in 0..10) {
            val (sale, entra) = IgualarTempo.velocidades(r, i / 10f)
            assertEquals(a * sale, b * entra, 1e-3f)
        }
        // Al empezar, la que se va a su velocidad; al acabar, la que entra a la suya.
        assertEquals(1f, IgualarTempo.velocidades(r, 0f).first, 1e-6f)
        assertEquals(r.toFloat(), IgualarTempo.velocidades(r, 0f).second, 1e-6f)
        assertEquals(1f, IgualarTempo.velocidades(r, 1f).second, 1e-6f)
    }

    @Test fun conTempoIgualadoLasMezclasLargasAguantanMas() {
        val de = AnalisisCancion(bpm = 120f, camelot = Camelot.leer("8A"))
        val a = AnalisisCancion(bpm = 125f, camelot = Camelot.leer("9A"))   // un 4 % más rápida
        assertEquals(8_000L, TransicionAutomatica.elegir(de, a, 200_000)!!.transicion.solapeMs)
        val igualado = TransicionAutomatica.elegir(de, a, 200_000, igualarTempo = true)!!
        assertEquals(EstiloTransicion.GRAVES, igualado.transicion.estilo)
        assertEquals(16_000L, igualado.transicion.solapeMs)
    }
}
