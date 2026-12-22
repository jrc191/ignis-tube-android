package dev.arranque.musica.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class HistorialPorDiasTest {
    private fun c(id: String) = Cancion(id, "u$id", id, "A", "B", 1000, 0, "mp3", "", null)
    private val hoy = LocalDate.of(2026, 12, 17)   // jueves
    private val d = hoy.toEpochDay()

    @Test fun agrupaPorDiasDeLaMasRecienteALaMasAntigua() {
        val porId = listOf("a", "b", "c", "e", "f").associateBy({ it }, ::c)
        val filas = listOf(
            FilaHistorial("a", d, 9, 1, 1), FilaHistorial("b", d, 20, 2, 1), FilaHistorial("c", d - 1, 23, 1, 1),
            FilaHistorial("e", d - 3, 10, 1, 1), FilaHistorial("f", d - 10, 10, 1, 1), FilaHistorial("borrada", d, 21, 1, 1),
            FilaHistorial("a", d - 40, 8, 1, 1),
        )
        val g = HistorialPorDias.agrupar(filas, porId, hoy)
        assertEquals(listOf("Hoy", "Ayer", "Esta semana", "Este mes", "Antes"), g.map { it.titulo })
        assertEquals(listOf("b", "a"), g[0].entradas.map { it.cancion.id })
        assertEquals(listOf("f"), g[3].entradas.map { it.cancion.id })
    }

    @Test fun enLaMismaHoraPrimeroLaUltimaQueSono() {
        val ids = mapOf("a" to c("a"), "b" to c("b"))
        val filas = listOf(FilaHistorial("a", d, 20, 1, 1, ultima = 100), FilaHistorial("b", d, 20, 1, 1, ultima = 200))
        assertEquals(listOf("b", "a"), HistorialPorDias.agrupar(filas, ids, hoy).single().entradas.map { it.cancion.id })
    }

    @Test fun textoDeCuando() {
        val x = c("x")
        assertEquals("14 h", HistorialPorDias.cuando(EntradaHistorial(x, d, 14, 1), hoy))
        assertEquals("lun · 9 h", HistorialPorDias.cuando(EntradaHistorial(x, d - 3, 9, 1), hoy))
        assertEquals("9 dic · 9 h", HistorialPorDias.cuando(EntradaHistorial(x, d - 8, 9, 1), hoy))
    }
}
