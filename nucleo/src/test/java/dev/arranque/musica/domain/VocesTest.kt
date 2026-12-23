package dev.arranque.musica.domain

import dev.arranque.musica.domain.MezclaSinPisar.Cambio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VocesTest {
    private fun letra(vararg v: Pair<Int, String>) = Letra(v.map { LineaLetra(it.first * 1000L, it.second) }, true)
    /** Canta sin parar, un verso cada 4 s, de `desde` a `hasta` (s). */
    private fun canta(desde: Int, hasta: Int, texto: String = "un verso cualquiera de la canción") =
        Voces((desde until hasta step 4).map { Verso(it * 1000L, minOf(it + 4, hasta) * 1000L, texto) })
    private val fundido = Transicion(EstiloTransicion.FUNDIDO, 10, duracionMs = 10_000)

    /** Lo que cantan a la vez (ms) con la transición puesta, sin contar volúmenes. */
    private fun juntas(t: Transicion, de: Voces, a: Voces, fin: Long): Long {
        val s = t.inicioEn(fin); val e = t.entradaMs ?: 0
        return (s until s + t.solapeMs step 10).count { ms -> de.versos.any { ms in it.desdeMs until it.hastaMs } && a.versos.any { ms - s + e in it.desdeMs until it.hastaMs } } * 10L
    }

    @Test fun elFinalDelVersoSeCalcula() {
        val v = Voces.de(letra(0 to "作词 : Alguien", 10 to "[Estribillo]", 12 to "veinte letras justas", 14 to "veinte letras justas", 16 to "veinte letras justas", 40 to "", 60 to "veinte letras justas"))!!
        assertEquals(listOf(12_000L, 14_000L, 16_000L, 60_000L), v.versos.map { it.desdeMs })
        assertEquals(14_000L, v.versos[0].hastaMs)
        assertTrue("no llega al siguiente", v.versos[2].hastaMs in 17_500..19_000)
        assertNull(Voces.de(Letra(listOf(LineaLetra(0, "sin tiempos")), false))); assertNull(Voces.de(null)); assertNull(Voces.de(letra(5 to "♪")))
        val aMedias = letra(5 to "un verso", 70 to "otro verso")
        assertNull(Voces.de(aMedias, 190_000)); assertEquals(2, Voces.de(aMedias, 100_000)!!.versos.size)
    }

    @Test fun siNoSePisanNoSeToca() {
        // Una acaba de cantar 12 s antes del final; la otra canta desde el principio.
        val r = MezclaSinPisar.ajustar(fundido, canta(20, 188), canta(0, 100), 200_000)
        assertEquals(Cambio.NINGUNO, r.cambio)
    }

    @Test fun seAcortaHastaLoQueDuraElIntro() {
        // La primera canta hasta el final y la otra tiene 5 s de intro.
        val de = canta(20, 200); val a = canta(5, 100)
        val r = MezclaSinPisar.ajustar(fundido, de, a, 200_000)
        assertEquals(Cambio.ACORTADA, r.cambio)
        assertTrue(r.transicion.solapeMs in 5_000..6_000); assertEquals(200_000L - r.transicion.solapeMs, r.transicion.salidaMs)
        assertTrue(juntas(r.transicion, de, a, 200_000) <= 1_000)
    }

    @Test fun esperaAQueAcabeLaVoz() {
        // Salida en el outro (170 s), pero canta hasta 180: la mezcla de 10 s empieza cuando ya no se pisan.
        val r = MezclaSinPisar.ajustar(fundido.copy(salidaMs = 170_000), canta(20, 180), canta(0, 100), 200_000)
        assertEquals(Cambio.RETRASADA, r.cambio)
        assertEquals(10_000L, r.transicion.solapeMs); assertTrue(r.transicion.salidaMs!! in 176_000..180_250)
    }

    @Test fun sinHuecoEntraAlAcabar() {
        val r = MezclaSinPisar.ajustar(fundido, canta(20, 200), canta(0, 100), 200_000)
        assertEquals(Cambio.SIN_MEZCLA, r.cambio); assertEquals(EstiloTransicion.CORTE, r.transicion.estilo); assertFalse(r.transicion.conPuntos)
    }

    @Test fun noSePierdeUnVersoAlAcortar() {
        val de = Voces(listOf(Verso(100_000, 185_000, "uno"), Verso(194_000, 197_000, "el último")))
        val r = MezclaSinPisar.ajustar(fundido.copy(salidaMs = 186_000), de, canta(0, 100), 200_000)
        assertTrue(r.transicion.inicioEn(200_000) + r.transicion.solapeMs >= 196_700 || r.cambio == Cambio.SIN_MEZCLA)
    }

    @Test fun soloCantanJuntasSiRimanYEncajan() {
        val de = Voces(listOf(Verso(100_000, 188_000, "nada"), Verso(192_000, 195_000, "te llevo en el corazón")))
        val a = Voces(listOf(Verso(2_000, 5_000, "esta es nuestra canción"), Verso(12_000, 90_000, "nada")))
        assertEquals(Cambio.RIMAN, MezclaSinPisar.ajustar(fundido, de, a, 200_000, puedenRimar = true).cambio)
        assertTrue(MezclaSinPisar.ajustar(fundido, de, a, 200_000, puedenRimar = false).cambio !in listOf(Cambio.RIMAN, Cambio.NINGUNO))
        val otra = Voces(listOf(Verso(2_000, 5_000, "me voy de aquí"), Verso(12_000, 90_000, "nada")))
        assertTrue(MezclaSinPisar.ajustar(fundido, de, otra, 200_000, puedenRimar = true).cambio != Cambio.RIMAN)
    }

    @Test fun rimas() {
        for ((a, b) in listOf("en mi cama" to "ella me llama", "mi corazón" to "otra canción", "Tonight (yeah)" to "in the light", "te vi bailando" to "sigo esperando", "¡Dímelo!" to "dímelo"))
            assertTrue("$a / $b", Rima.pegan(a, b))
        for ((a, b) in listOf("en mi casa" to "ella me llama", "no lo sé" to "otra canción", "" to "canción", "en la calle" to "por la noche"))
            assertFalse("$a / $b", Rima.pegan(a, b))
        assertEquals("on", Rima.terminacion("corazón")); assertEquals("ego", Rima.terminacion("fuego"))
    }

    @Test fun laAutomaticaTambienLoMira() {
        val x = AnalisisCancion(null, 120f, Camelot.leer("8A"), outroInicioMs = 170_300, compasInicioMs = 500, compasFinMs = 180_500)
        val de = canta(20, 178); val a = canta(0, 100, "otra cosa que no pega")
        val sin = TransicionAutomatica.elegir(x, x, 200_000)!!.transicion
        val con = TransicionAutomatica.elegir(x, x, 200_000, vozDe = de, vozA = a)!!
        assertTrue(juntas(sin, de, a, 200_000) > 5_000)
        assertTrue(con.motivo, juntas(con.transicion, de, a, 200_000) <= 2_500)
        assertEquals("en un compás", 500L, con.transicion.salidaMs!! % 2000)
    }
}
