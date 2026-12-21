package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeguidosTest {
    private fun c(t: String, artista: String) = Cancion(t, "content://m/$t", t, artista, "", 1000, 0, "mp3", "", null)
    private fun s(nombre: String, modo: ModoSeguir) = ArtistaSeguido("id-$nombre", nombre, null, modo, 0)
    private fun a(id: String) = AlbumEnLinea(id, "T$id", 2026, null)

    @Test fun pesoSegunModo() {
        val seguidos = listOf(s("Feid", ModoSeguir.FAN), s("Rosalía", ModoSeguir.SEGUIDOR))
        assertEquals(2, Seguidos.peso(c("a", "FEID, Karol G"), seguidos))
        assertEquals(1, Seguidos.peso(c("b", "Rosalia"), seguidos))
        assertEquals(0, Seguidos.peso(c("c", "Bad Bunny"), seguidos))
        assertEquals(2, Seguidos.peso(c("d", "Rosalía, Feid"), seguidos))
    }

    @Test fun priorizarEsEstable() {
        val seguidos = listOf(s("Feid", ModoSeguir.FAN), s("Rosalía", ModoSeguir.SEGUIDOR))
        val l = listOf(c("1", "Otro"), c("2", "Rosalía"), c("3", "Feid"), c("4", "Otro 2"), c("5", "Feid"))
        assertEquals(listOf("3", "5", "2", "1", "4"), Seguidos.priorizar(l, seguidos).map { it.id })
        assertEquals(l, Seguidos.priorizar(l, emptyList()))
    }

    @Test fun novedadesSoloConConocidos() {
        assertTrue(Seguidos.novedades(emptySet(), listOf(a("1"))).isEmpty())
        assertEquals(listOf("3"), Seguidos.novedades(setOf("1", "2"), listOf(a("1"), a("3"), a("3"))).map { it.id })
    }

    @Test fun recordarNoOlvida() {
        assertEquals(setOf("1", "2", "3"), Seguidos.recordar(setOf("1", "2"), listOf(a("3"))))
    }

    @Test fun aviso() {
        assertEquals("Nuevo de Feid: T1", Seguidos.aviso("Feid", listOf(a("1"))))
        assertEquals("Feid tiene 2 novedades: T1, T2", Seguidos.aviso("Feid", listOf(a("1"), a("2"))))
    }
}
