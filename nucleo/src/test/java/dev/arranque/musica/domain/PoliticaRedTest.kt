package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PoliticaRedTest {
    private val wifi = EstadoRed(conectada = true, dePago = false)
    private val datos = EstadoRed(conectada = true, dePago = true)
    private val sinRed = EstadoRed(conectada = false, dePago = false)

    private fun local(id: String) = Cancion(id, "content://m/$id", id, "A", "", 1000, 0, "mp3", "", null)
    private fun yt(id: String) = cancionEnLinea(id, id, listOf("A"), null, 1000)

    @Test fun sinSoloWifiSiempreSePuede() {
        for (r in listOf(wifi, datos, sinRed)) assertTrue(ReglasRed.permitida(false, r))
    }

    @Test fun soloWifiPideRedQueNoSeaDePago() {
        assertTrue(ReglasRed.permitida(true, wifi))
        assertFalse(ReglasRed.permitida(true, datos))
        assertFalse(ReglasRed.permitida(true, sinRed))
    }

    @Test fun disponibleNecesitaRedYPermiso() {
        assertTrue(ReglasRed.disponible(false, wifi))
        assertTrue(ReglasRed.disponible(false, datos))
        assertFalse(ReglasRed.disponible(false, sinRed))
        assertFalse(ReglasRed.disponible(true, datos))
        assertTrue(ReglasRed.disponible(true, wifi))
    }

    @Test fun motivo() {
        assertEquals("Sin conexión", ReglasRed.motivo(sinRed))
        assertEquals("Sin Wi-Fi", ReglasRed.motivo(datos))
    }

    @Test fun politicaLeeLosAjustesEnCadaConsulta() {
        var solo = false
        var red = datos
        val p = PoliticaRedAjustes({ solo }, { true }, { red })
        assertTrue(p.permitida())
        solo = true
        assertFalse(p.permitida())
        red = wifi
        assertTrue(p.permitida())
        assertTrue(p.ahorro)
    }

    @Test fun miniaturaSegunAhorro() {
        val url = "https://lh3.googleusercontent.com/abc=w120-h120-l90-rj"
        assertEquals("https://lh3.googleusercontent.com/abc=w226-h226-l90-rj", ReglasRed.miniatura(url, true))
        assertEquals("https://lh3.googleusercontent.com/abc=w544-h544-l90-rj", ReglasRed.miniatura(url, false))
        assertEquals("https://i.ytimg.com/vi/x/hqdefault.jpg", ReglasRed.miniatura("https://i.ytimg.com/vi/x/hqdefault.jpg", true))
    }

    @Test fun alFallarPausaSiYaSonaba() {
        assertEquals(AlFallarRed.SALTAR, ReglasRed.alFallar(0))
        assertEquals(AlFallarRed.SALTAR, ReglasRed.alFallar(1_000))
        assertEquals(AlFallarRed.PAUSAR, ReglasRed.alFallar(1_001))
    }

    @Test fun localesSuenanSiempre() {
        assertTrue(ReglasRed.puedeSonar(local("a"), false))
        assertFalse(ReglasRed.puedeSonar(yt("dQw4w9WgXcQ"), false))
        assertTrue(ReglasRed.puedeSonar(yt("dQw4w9WgXcQ"), true))
    }

    @Test fun preescuchaSinYouTubeConAhorro() {
        assertTrue(ReglasRed.preescuchaPermitida(true, listOf(local("a"), local("b"))))
        assertFalse(ReglasRed.preescuchaPermitida(true, listOf(local("a"), yt("dQw4w9WgXcQ"))))
        assertTrue(ReglasRed.preescuchaPermitida(false, listOf(yt("dQw4w9WgXcQ"))))
    }

    @Test fun siguientePosibleSaltaLasQueNoValen() {
        val vale = listOf(true, false, false, true, false)
        val enOrden: (Int) -> Int? = { i -> (i + 1).takeIf { it < vale.size } }
        assertEquals(3, ReglasRed.siguientePosible(0, enOrden) { vale[it] })
        assertNull(ReglasRed.siguientePosible(3, enOrden) { vale[it] })
    }

    @Test fun siguientePosibleDaComoMuchoUnaVuelta() {
        val vale = listOf(false, false, true)
        val enBucle: (Int) -> Int? = { i -> (i + 1) % vale.size }
        assertEquals(2, ReglasRed.siguientePosible(0, enBucle) { vale[it] })
        // Solo vale la actual: no cuenta como siguiente.
        assertNull(ReglasRed.siguientePosible(2, enBucle) { vale[it] })
        assertNull(ReglasRed.siguientePosible(0, enBucle) { false })
    }
}
