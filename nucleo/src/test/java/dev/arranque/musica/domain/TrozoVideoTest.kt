package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class TrozoVideoTest {
    @Test fun nuncaSeSaleDelVideo() {
        assertEquals(0L, TrozoVideo.inicio(-3_000, 200_000)); assertEquals(185_000L, TrozoVideo.inicio(199_000, 200_000)); assertEquals(60_000L, TrozoVideo.inicio(60_000, 200_000))
        assertEquals(30_000L, TrozoVideo.inicio(30_000, 0))
    }
    @Test fun alTocarQuedaCentrado() { assertEquals(92_500L, TrozoVideo.centrado(100_000, 200_000)); assertEquals(0L, TrozoVideo.centrado(2_000, 200_000)); assertEquals(185_000L, TrozoVideo.centrado(200_000, 200_000)) }
    @Test fun vaEnteroSiEsCorto() { assertEquals(8_000L, TrozoVideo.dura(8_000)); assertEquals(0L, TrozoVideo.inicio(30_000, 8_000)); assertEquals(15_000L, TrozoVideo.dura(0)) }
}
