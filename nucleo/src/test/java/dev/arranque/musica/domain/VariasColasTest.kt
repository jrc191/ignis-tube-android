package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class VariasColasTest {
    private fun c(id: String) = Cancion(id, "u$id", id, "A", "B", 1000, 0, "mp3", "", null)

    @Test fun nuevaGuardaLaAnteriorYEmpiezaOtra() {
        val v = VariasColas().guardarActual(listOf("a", "b"), 1, 3000).nueva()
        assertEquals(2, v.colas.size)
        assertEquals("Cola 2", v.actual.nombre)
        assertEquals(ColaGuardada(1, "Cola 1", listOf("a", "b"), 1, 3000), v.colas[0])
        assertEquals(1L, v.activar(1).actual.id)
    }

    @Test fun borrarLaActivaPasaALaDeAlLado() {
        val v = VariasColas().nueva().nueva()   // colas 1, 2, 3; activa la 3
        val b = v.borrar(3)
        assertEquals(listOf(1L, 2L), b.colas.map { it.id })
        assertEquals(2L, b.activa)
        assertEquals(3L, v.borrar(1).activa)
        val una = VariasColas()
        assertSame(una, una.borrar(1))
    }

    @Test fun nombresLibresYTope() {
        val v = VariasColas().nueva().nueva().borrar(2).nueva()
        assertEquals(listOf("Cola 1", "Cola 3", "Cola 2"), v.colas.map { it.nombre })
        var llena = VariasColas()
        repeat(20) { llena = llena.nueva() }
        assertEquals(VariasColas.MAX, llena.colas.size)
    }

    @Test fun resolverSaltaLasQueYaNoEstan() {
        val bib = listOf(c("a"), c("c"), c("d")).associateBy { it.id }
        val (cs, i) = VariasColas.resolver(ColaGuardada(1, "x", listOf("a", "b", "c", "d"), 2), bib)
        assertEquals(listOf("a", "c", "d"), cs.map { it.id })
        assertEquals(1, i)
        val (_, j) = VariasColas.resolver(ColaGuardada(1, "x", listOf("a", "b", "c"), 1), bib)
        assertEquals(1, j)
    }
}
