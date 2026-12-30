package dev.arranque.musica.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ColaAnteriorTest {
    private fun cola(vararg ids: String) = ids.map { Cancion(it, "u$it", it, "A", "B", 1000, 0, "mp3", "", null) }

    @Test fun seGuardaAlPonerOtraOAlLimpiarla() {
        assertTrue(ColaAnterior.merece(cola("a", "b"), cola("c", "d")))
        assertTrue(ColaAnterior.merece(cola("a", "b"), cola("a")))
        assertTrue(ColaAnterior.merece(cola("a", "b", "c"), cola("c", "b", "a")))
    }

    @Test fun noSeGuardaLaMismaListaNiUnaSuelta() {
        assertFalse(ColaAnterior.merece(cola("a", "b"), cola("a", "b")))
        assertFalse(ColaAnterior.merece(cola("a"), cola("b", "c")))
        assertFalse(ColaAnterior.merece(emptyList(), cola("b")))
    }
}
