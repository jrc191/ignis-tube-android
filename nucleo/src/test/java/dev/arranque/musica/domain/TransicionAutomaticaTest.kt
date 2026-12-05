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
        val e = TransicionAutomatica.elegir(a(120f, "8A"), a(121f, "9A"), 200_000)!!
        assertEquals(EstiloTransicion.GRAVES, e.transicion.estilo)
        assertEquals(16_000L, e.transicion.solapeMs)   // 8 compases a 120 BPM
        assertNull(e.transicion.salidaMs)
        // Con algo más de diferencia de tempo, más corto: los golpes se separarían.
        assertEquals(8_000L, TransicionAutomatica.elegir(a(120f, "8A"), a(123f, "9A"), 200_000)!!.transicion.solapeMs)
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

    private fun conPulso(outro: Long?, compasIni: Long? = 500, compasFin: Long? = 180_500) =
        AnalisisCancion(null, 120f, Camelot.leer("8A"), outroInicioMs = outro, compasInicioMs = compasIni, compasFinMs = compasFin)

    @Test fun conPulsoEmpiezaEnElOutroYEnUnCompas() {
        val entra = AnalisisCancion(null, 120f, Camelot.leer("8A"), compasInicioMs = 1_200)
        val e = TransicionAutomatica.elegir(conPulso(outro = 170_300), entra, 200_000)!!
        assertEquals(170_500L, e.transicion.salidaMs)   // el compás más cercano al outro
        assertEquals(1_200L, e.transicion.entradaMs)    // la que entra, en su primer compás
        assertEquals(16_000L, e.transicion.solapeMs)
    }

    @Test fun conPulsoSinSitioEnElOutroLoMasTardePosible() {
        // El outro empieza tan tarde que no cabe la mezcla: el último compás que deja acabarla.
        val e = TransicionAutomatica.elegir(conPulso(outro = 190_000), a(120f, "8A"), 200_000)!!
        assertEquals(182_500L, e.transicion.salidaMs)
        assertEquals(182_500L, TransicionAutomatica.elegir(conPulso(outro = null), a(120f, "8A"), 200_000)!!.transicion.salidaMs)
    }

    @Test fun compasAfinadoYCercano() {
        val c = conPulso(outro = null)
        assertEquals(2000.0, c.compasMs!!, 1e-9)
        assertEquals(170_500L, c.compasCerca(170_300))
        assertEquals(168_500L, c.compasCerca(170_300, antes = true))
        // Si el segundo compás no cuadra con el tempo, se usa el del tempo.
        assertEquals(2000.0, conPulso(outro = null, compasFin = 180_900).compasMs!!, 1e-9)
        assertNull(AnalisisCancion(bpm = null).compasMs)
    }
}
