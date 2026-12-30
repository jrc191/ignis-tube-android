package dev.arranque.musica.escritorio

import dev.arranque.musica.domain.AjustesAudio
import dev.arranque.musica.domain.PresetsEq
import dev.arranque.musica.escritorio.motor.FiltrosMpv
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FiltrosMpvTest {
    @Test fun sinNadaActivadoNoSeTocaElSonido() {
        assertEquals("", FiltrosMpv.cadena(AjustesAudio()))
        assertEquals("", FiltrosMpv.cadena(AjustesAudio(bandas = PresetsEq.bandasDe("Rock"))))   // apagado
    }

    @Test fun elEspacioYElBalanceVanEnUnaSolaMezcla() {
        val f = FiltrosMpv.cadena(AjustesAudio(activo = true, balance = 1f, limitador = false))
        assertEquals("lavfi=[aformat=channel_layouts=stereo,pan=stereo|c0=0.0000*c0+0.0000*c1|c1=0.0000*c0+1.0000*c1]", f)
        assertTrue(FiltrosMpv.cadena(AjustesAudio(activo = true, mono = true)).contains("c0=0.5000*c0+0.5000*c1"))
        assertTrue(FiltrosMpv.cadena(AjustesAudio(espacio = 1f)).contains("*c1|c1=-"))
    }

    @Test fun elVolumenDeshaceElCuboDeMpv() {
        assertEquals("50.0000", FiltrosMpv.volumen(0.125))
        assertEquals("100.0000", FiltrosMpv.volumen(1.0))
    }
}
