package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class TrozoVideoTest {
    private val total = 200_000L

    @Test fun empiezaJustoDondeSuena() {
        assertEquals(Trozo(96_000, 111_000), TrozoVideo.desde(96_000, total))
        assertEquals(Trozo(96_000, 111_000), TrozoVideo.desde(96_000, 0))      // aún no se sabe cuánto dura
        assertEquals(Trozo(192_000, 200_000), TrozoVideo.desde(192_000, total)) // cerca del final, más corto
        assertEquals(Trozo(197_000, 200_000), TrozoVideo.desde(230_000, total))
        assertEquals(Trozo(0, 15_000), TrozoVideo.desde(-3_000, total))
        assertEquals(Trozo(0, 2_000), TrozoVideo.desde(30_000, 2_000))
    }

    @Test fun seRecortaYSeAlargaDeTresATreintaSegundos() {
        val t = Trozo(96_000, 111_000)
        assertEquals(Trozo(96_000, 126_000), TrozoVideo.conFin(t, 150_000, total)); assertEquals(Trozo(96_000, 99_000), TrozoVideo.conFin(t, 90_000, total))
        assertEquals(Trozo(81_000, 111_000), TrozoVideo.conInicio(t, 10_000)); assertEquals(Trozo(108_000, 111_000), TrozoVideo.conInicio(t, 150_000))
        assertEquals(Trozo(190_000, 200_000), TrozoVideo.conFin(Trozo(190_000, 195_000), 230_000, total))
        assertEquals(Trozo(0, 10_000), TrozoVideo.conInicio(Trozo(5_000, 10_000), -4_000))
    }

    @Test fun alMoverloDuraLoMismo() {
        val t = Trozo(96_000, 116_000)
        assertEquals(Trozo(180_000, 200_000), TrozoVideo.mover(t, 199_000, total)); assertEquals(Trozo(0, 20_000), TrozoVideo.mover(t, -5, total))
        assertEquals(Trozo(90_000, 110_000), TrozoVideo.centrado(t, 100_000, total))
        assertEquals(Trozo(96_000, 100_000), TrozoVideo.dentro(t, 100_000))
    }

    @Test fun laVistaDeCercaSigueAlTrozo() {
        val t = Trozo(96_000, 111_000)
        assertEquals(80_000L, TrozoVideo.vista(80_000, t, 60_000, total))         // ya cabe: no se mueve
        assertEquals(55_000L, TrozoVideo.vista(0, t, 60_000, total)); assertEquals(92_000L, TrozoVideo.vista(120_000, t, 60_000, total))
        assertEquals(140_000L, TrozoVideo.vista(0, Trozo(185_000, 200_000), 60_000, total)); assertEquals(0L, TrozoVideo.vista(5_000, Trozo(0, 15_000), 60_000, total))
    }
}
