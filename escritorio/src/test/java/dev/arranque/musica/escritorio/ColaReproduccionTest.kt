package dev.arranque.musica.escritorio

import dev.arranque.musica.domain.Repetir
import dev.arranque.musica.domain.cancionEnLinea
import dev.arranque.musica.escritorio.motor.ColaReproduccion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.random.Random

class ColaReproduccionTest {
    private fun c(n: Int) = cancionEnLinea("video%06d".format(n), "$n", listOf("A"), null, 1_000)
    private fun cola(n: Int, i: Int, aleatorio: Boolean = false) = ColaReproduccion.de((0 until n).map(::c), i, aleatorio, Random(1))
    private fun ColaReproduccion.titulos() = canciones.joinToString("") { it.titulo }

    /** Lo que suena de principio a fin. */
    private fun recorrido(q: ColaReproduccion): List<String> {
        var x = q
        val r = arrayListOf(q.actual!!.titulo)
        while (true) { x = x.en(x.siguiente(Repetir.NO) ?: return r); r += x.actual!!.titulo }
    }

    @Test fun siguienteYAnterior() {
        assertEquals(2, cola(3, 1).siguiente(Repetir.NO))
        assertNull(cola(3, 2).siguiente(Repetir.NO))
        assertEquals(0, cola(3, 2).siguiente(Repetir.TODO))
        assertNull(cola(3, 0).anterior(Repetir.NO))
        assertEquals(2, cola(3, 0).anterior(Repetir.TODO))
        assertNull(ColaReproduccion.VACIA.siguiente(Repetir.TODO))
    }

    @Test fun elAleatorioSuenaCadaUnaUnaVezEmpezandoPorLaElegida() {
        val r = recorrido(cola(10, 4, aleatorio = true))
        assertEquals("4", r.first())
        assertEquals((0..9).map { "$it" }, r.sorted())
        assertEquals("0123456789", cola(10, 4, aleatorio = true).titulos())
    }

    @Test fun anadirDetrasSuenaDetrasTambienEnAleatorio() {
        for (al in listOf(false, true)) {
            val q = cola(5, 2, al).insertar(3, listOf(c(7), c(8)), Random(3))
            assertEquals(listOf("2", "7", "8"), recorrido(q).take(3))
            assertEquals("0127834", q.titulos())
        }
    }

    @Test fun quitarMantieneLoQueSuena() {
        val q = cola(5, 3).quitar(1)
        assertEquals("3", q.actual!!.titulo); assertEquals("0234", q.titulos())
        assertEquals("4", cola(5, 3).quitar(3).actual!!.titulo)
        assertEquals("3", cola(5, 4).quitar(4).actual!!.titulo)
        assertNull(cola(1, 0).quitar(0).actual)
        for (i in 0..4) assertEquals(4, recorrido(cola(5, 0, true).quitar(i)).distinct().size)
    }

    @Test fun moverMantieneLoQueSuena() {
        for (al in listOf(false, true)) for (d in 0..4) for (h in 0..4) {
            val q = cola(5, 2, al).mover(d, h)
            assertEquals("2", q.actual!!.titulo)
            assertEquals("$d", q.canciones[h].titulo)
        }
        assertEquals(recorrido(cola(6, 1, true)), recorrido(cola(6, 1, true).mover(4, 0)))
    }
}
