package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoMusicalTest {
    @Test fun laResolucionAutomaticaMiraLaRedYLaPantalla() {
        val wifi = EstadoRed(conectada = true, dePago = false); val datos = EstadoRed(conectada = true, dePago = true)
        val auto = CalidadVideo.AUTOMATICA
        assertEquals(1080, auto.altura(wifi, 80_000, 1079))
        assertEquals(1080, auto.altura(wifi, 0, 1440))
        assertEquals(720, auto.altura(wifi, 80_000, 720))
        assertEquals(720, auto.altura(wifi, 8_000, 1080))
        assertEquals(480, auto.altura(wifi, 2_000, 1080))
        assertEquals(480, auto.altura(datos, 80_000, 1080))
        assertEquals(720, auto.altura(wifi, 80_000, 1080, tope = 720))
        // Elegida a mano, manda siempre.
        assertEquals(1080, CalidadVideo.P1080.altura(datos, 2_000, 720, tope = 480))
        assertEquals(listOf(720, 480, null), listOf(CalidadVideo.menor(1080), CalidadVideo.menor(720), CalidadVideo.menor(480)))
    }

    @Test fun bajaDeResolucionSoloSiLaDescargaVaParaLargo() {
        assertFalse(CalidadVideo.noLlega(esperaMs = 5_000, llegadoMs = 0, faltanMs = 60_000))
        assertTrue(CalidadVideo.noLlega(esperaMs = 10_000, llegadoMs = 0, faltanMs = 1_000))
        // En 10 s han llegado 60 s y faltan 30: en 5 s está. Si faltaran 120, aún quedan 20 s.
        assertFalse(CalidadVideo.noLlega(esperaMs = 10_000, llegadoMs = 60_000, faltanMs = 30_000))
        assertTrue(CalidadVideo.noLlega(esperaMs = 10_000, llegadoMs = 60_000, faltanMs = 120_000))
    }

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

    @Test fun soloOficialesYSinLetraEnPantalla() {
        val c = listOf(
            CandidatoVideo("fan", "Romansexx Del Ruido (Filtrada) - Feid x Alvaro Diaz", listOf("Fan"), "MUSIC_VIDEO_TYPE_UGC"),
            CandidatoVideo("letra", "Romansexx del Ruido (Lyric Video)", listOf("Feid"), "MUSIC_VIDEO_TYPE_OMV"),
            CandidatoVideo("visual", "Romansexx del Ruido (Visualizer)", listOf("Feid"), "MUSIC_VIDEO_TYPE_OMV"),
            CandidatoVideo("bueno", "Romansexx del Ruido", listOf("Feid", "Alvaro Diaz"), "MUSIC_VIDEO_TYPE_OMV"),
        )
        assertEquals("bueno", ReglasVideo.elegir("Romansexx del Ruido", listOf("Feid"), c))
        assertEquals("visual", ReglasVideo.elegir("Romansexx del Ruido", listOf("Feid"), c.dropLast(1)))
        assertNull(ReglasVideo.elegir("Romansexx del Ruido", listOf("Feid"), c.take(2)))
    }

    @Test fun elRemixSiLaCancionEsElRemix() {
        val c = listOf(CandidatoVideo("r", "Ron (Remix) (Video Oficial)", listOf("Dalex", "Feid"), "MUSIC_VIDEO_TYPE_OMV"))
        assertEquals("r", ReglasVideo.elegir("Ron (Remix)", listOf("Dalex"), c))
        assertNull(ReglasVideo.elegir("Ron", listOf("Dalex"), c))
    }

    @Test fun reconoceLaPortadaQuieta() {
        val quieta = List(3) { k -> IntArray(64) { it + k } }
        assertTrue(ReglasVideo.imagenFija(quieta))
        assertFalse(ReglasVideo.imagenFija(listOf(IntArray(64) { it }, IntArray(64) { 255 - it })))
        assertFalse(ReglasVideo.imagenFija(quieta.take(1)))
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
