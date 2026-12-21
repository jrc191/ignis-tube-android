package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoMusicalTest {
    private val wifi = EstadoRed(conectada = true, dePago = false)
    private val datos = EstadoRed(conectada = true, dePago = true)
    private val sinRed = EstadoRed(conectada = false, dePago = false)

    @Test fun nuncaNiConAhorro() {
        assertFalse(ReglasVideo.permitido(ModoVideo.NUNCA, false, true, wifi))
        assertFalse(ReglasVideo.permitido(ModoVideo.SIEMPRE, true, true, wifi))
    }

    @Test fun conWifiSoloEnRedSinCoste() {
        assertTrue(ReglasVideo.permitido(ModoVideo.CON_WIFI, false, true, wifi))
        assertFalse(ReglasVideo.permitido(ModoVideo.CON_WIFI, false, true, datos))
        assertTrue(ReglasVideo.permitido(ModoVideo.SIEMPRE, false, true, datos))
    }

    @Test fun sinRedOSinPermisoNada() {
        assertFalse(ReglasVideo.permitido(ModoVideo.SIEMPRE, false, true, sinRed))
        assertFalse(ReglasVideo.permitido(ModoVideo.SIEMPRE, false, false, wifi))
    }

    @Test fun eligeElVideoclipDeLaCancion() {
        val c = listOf(
            CandidatoVideo("a", "Otra canción", listOf("Feid"), "MUSIC_VIDEO_TYPE_OMV"),
            CandidatoVideo("b", "Feid, Alvaro Diaz - Romansexx del Ruido (Video Oficial)", listOf("Feid"), "MUSIC_VIDEO_TYPE_OMV"),
        )
        assertEquals("b", ReglasVideo.elegir("Romansexx del Ruido", listOf("Feid", "Alvaro Diaz"), c))
    }

    @Test fun elArtistaPuedeSalirSoloEnElTitulo() {
        val c = listOf(CandidatoVideo("v", "Alvaro Diaz - Dualingo", listOf("Canal Cualquiera"), null))
        assertEquals("v", ReglasVideo.elegir("Dualingo", listOf("Alvaro Diaz"), c))
    }

    @Test fun noValenPistasDeAudioNiOtrosArtistas() {
        val c = listOf(
            CandidatoVideo("atv", "Lagrimita", listOf("Feid"), "MUSIC_VIDEO_TYPE_ATV"),
            CandidatoVideo("otro", "Lagrimita (Cover)", listOf("Fulano"), "MUSIC_VIDEO_TYPE_UGC"),
        )
        assertNull(ReglasVideo.elegir("Lagrimita", listOf("Feid"), c))
    }

    @Test fun palabrasEnterasNoTrozos() {
        val c = listOf(CandidatoVideo("x", "Lunares - Feid", listOf("Feid"), null))
        assertNull(ReglasVideo.elegir("Luna", listOf("Feid"), c))
    }

    @Test fun sincronizaSoloSiDuranCasiLoMismo() {
        assertTrue(ReglasVideo.sincronizar(163_000, 165_500))
        assertFalse(ReglasVideo.sincronizar(163_000, 210_000))
        assertFalse(ReglasVideo.sincronizar(0, 165_000))
    }
}
