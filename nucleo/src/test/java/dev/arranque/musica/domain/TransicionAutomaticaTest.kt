package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Reglas de la transición automática de las mezclas. */
class TransicionAutomaticaTest {
    private fun a(bpm: Float?, camelot: String?, fin: Long? = null) = AnalisisCancion(fin, bpm, Camelot.leer(camelot))

    @Test fun sinDatosSeUsaLaDeAjustes() {
        assertNull(TransicionAutomatica.elegir(null, a(120f, "8A"), 200_000))
        assertNull(TransicionAutomatica.elegir(a(null, null), a(120f, "8A"), 200_000))
    }

    @Test fun encajanCambioDeGravesDeOchoCompases() {
        val e = TransicionAutomatica.elegir(a(120f, "8A"), a(122f, "9A"), 200_000)!!
        assertEquals(EstiloTransicion.GRAVES, e.transicion.estilo)
        assertEquals(16_000L, e.transicion.solapeMs)   // 8 compases a 120 BPM
        assertNull(e.transicion.salidaMs)
    }

    @Test fun encajanBastanteFundidoMedio() {
        val e = TransicionAutomatica.elegir(a(120f, "8A"), a(126f, "10A"), 200_000)!!
        assertEquals(EstiloTransicion.FUNDIDO, e.transicion.estilo)
        assertEquals(8_000L, e.transicion.solapeMs)    // 4 compases
    }

    @Test fun chocanCorte() {
        val e = TransicionAutomatica.elegir(a(90f, "8A"), a(128f, "2B"), 200_000)!!
        assertEquals(EstiloTransicion.CORTE, e.transicion.estilo)
        assertEquals(0L, e.transicion.solapeMs)
    }

    @Test fun noEncajanDelTodoFundidoCorto() {
        val e = TransicionAutomatica.elegir(a(100f, "8A"), a(112f, "11A"), 200_000)!!
        assertEquals(EstiloTransicion.FUNDIDO, e.transicion.estilo)
        assertEquals(4_800L, e.transicion.solapeMs)   // 2 compases a 100 BPM
    }

    @Test fun soloConTonalidadUsaSegundos() {
        val e = TransicionAutomatica.elegir(a(null, "8A"), a(null, "8A"), 200_000)!!
        // Sin tempo cuenta como «a medias»: fundido medio de 8 s.
        assertEquals(EstiloTransicion.FUNDIDO, e.transicion.estilo)
        assertEquals(8_000L, e.transicion.solapeMs)
    }

    @Test fun antesDelSilencioDelFinal() {
        val e = TransicionAutomatica.elegir(a(120f, "8A", fin = 190_000), a(120f, "8A"), 200_000)!!
        assertEquals(190_000L - 16_000L, e.transicion.salidaMs)
        // Un silencio de menos de un segundo, o antes de la mitad (pista oculta), no cuenta.
        assertNull(TransicionAutomatica.elegir(a(120f, "8A", fin = 199_500), a(120f, "8A"), 200_000)!!.transicion.salidaMs)
        assertNull(TransicionAutomatica.elegir(a(120f, "8A", fin = 60_000), a(120f, "8A"), 200_000)!!.transicion.salidaMs)
    }
}
