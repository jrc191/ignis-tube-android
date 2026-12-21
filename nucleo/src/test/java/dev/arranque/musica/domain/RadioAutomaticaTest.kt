package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioAutomaticaTest {
    private fun local(id: String) = Cancion(id, "content://m/$id", id, "A", "", 1000, 0, "mp3", "", null)
    private fun yt(id: String) = cancionEnLinea(id, id, listOf("A"), null, 1000)

    @Test fun tocaSoloAlFinalSinRepetir() {
        assertTrue(RadioAutomatica.toca(activa = true, haySiguiente = false, repetir = false))
        assertFalse(RadioAutomatica.toca(activa = false, haySiguiente = false, repetir = false))
        assertFalse(RadioAutomatica.toca(activa = true, haySiguiente = true, repetir = false))
        assertFalse(RadioAutomatica.toca(activa = true, haySiguiente = false, repetir = true))
    }

    @Test fun semillaEsLaUltimaDeYouTubeHastaLaActual() {
        val cola = listOf(yt("aaaaaaaaaaa"), local("l1"), yt("bbbbbbbbbbb"), local("l2"), yt("ccccccccccc"))
        assertEquals("yt-bbbbbbbbbbb", RadioAutomatica.semilla(cola, 3)?.id)
        assertEquals("yt-ccccccccccc", RadioAutomatica.semilla(cola, 4)?.id)
        assertEquals("yt-aaaaaaaaaaa", RadioAutomatica.semilla(cola, 1)?.id)
    }

    @Test fun sinYouTubeNoHaySemilla() {
        assertNull(RadioAutomatica.semilla(listOf(local("l1"), local("l2")), 1))
        assertNull(RadioAutomatica.semilla(emptyList(), 0))
        assertNull(RadioAutomatica.semilla(listOf(yt("aaaaaaaaaaa")), 5))
    }

    @Test fun nuevasSinLasDeLaColaNiRepetidas() {
        val cola = listOf(yt("aaaaaaaaaaa"), local("l1"))
        val propuestas = listOf(yt("aaaaaaaaaaa"), yt("bbbbbbbbbbb"), yt("bbbbbbbbbbb"), yt("ccccccccccc"))
        assertEquals(listOf("yt-bbbbbbbbbbb", "yt-ccccccccccc"), RadioAutomatica.nuevas(cola, propuestas).map { it.id })
    }

    @Test fun nuevasSinOtraVersionDeLoQueYaEsta() {
        // El videoclip de una que ya sonó como audio (otro id) no vuelve a entrar; otra canción del mismo artista, sí.
        val cola = listOf(cancionEnLinea("aaaaaaaaaaa", "LUNA", listOf("Feid", "ATL Jacob"), null, 196_000))
        val propuestas = listOf(
            cancionEnLinea("bbbbbbbbbbb", "Luna (Video Oficial)", listOf("Feid"), null, 230_000),
            cancionEnLinea("ccccccccccc", "LUNA", listOf("Feid"), null, 230_000),
            cancionEnLinea("ddddddddddd", "Normal", listOf("Feid"), null, 180_000),
            cancionEnLinea("eeeeeeeeeee", "Normal", listOf("Feid"), null, 182_000),
        )
        assertEquals(listOf("yt-ddddddddddd"), RadioAutomatica.nuevas(cola, propuestas).map { it.id })
    }

    @Test fun nuevasComoMuchoMax() {
        val propuestas = (0 until 30).map { yt("v" + it.toString().padStart(10, '0')) }
        assertEquals(RadioAutomatica.MAX, RadioAutomatica.nuevas(emptyList(), propuestas).size)
    }
}
