package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class InicioEnLineaTest {
    private fun r(id: String, nombre: String) = ArtistaResumen(id, nombre, null)

    @Test fun semillasSinRepetirYConLimite() {
        assertEquals(listOf("Feid", "Rosalía", "Bad Bunny"), InicioEnLinea.semillas(listOf("Feid", "Rosalía"), listOf("ROSALIA", "Bad Bunny", ""), max = 6))
        assertEquals(listOf("A", "B"), InicioEnLinea.semillas(listOf("A", "B", "C"), emptyList(), max = 2))
    }

    @Test fun parecidosPorTurnosSinSemillas() {
        val deFeid = listOf(r("1", "Ryan Castro"), r("2", "Blessd"), r("3", "Rosalía"))
        val deRosalia = listOf(r("4", "C. Tangana"), r("2", "Blessd"))
        assertEquals(
            listOf("Ryan Castro", "C. Tangana", "Blessd"),
            InicioEnLinea.parecidos(listOf("Feid", "Rosalía"), listOf(deFeid, deRosalia)).map { it.nombre },
        )
        assertEquals(1, InicioEnLinea.parecidos(listOf("Feid"), listOf(deFeid), max = 1).size)
    }

    @Test fun nombreLibre() {
        assertEquals("Radio de Feid", InicioEnLinea.nombreLibre("Radio de Feid", listOf("Favoritas")))
        assertEquals("Radio de Feid (2)", InicioEnLinea.nombreLibre("Radio de Feid", listOf("radio de feid")))
        assertEquals("Radio de Feid (3)", InicioEnLinea.nombreLibre("Radio de Feid", listOf("Radio de Feid", "Radio de Feid (2)")))
        assertEquals("Lista", InicioEnLinea.nombreLibre("  ", emptyList()))
    }
}
