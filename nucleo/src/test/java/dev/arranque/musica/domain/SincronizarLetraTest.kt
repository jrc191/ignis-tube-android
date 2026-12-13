package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class SincronizarLetraTest {
    private val base = SincronizacionLetra(listOf("uno", "dos", "tres", "cuatro"), List(4) { null })

    @Test fun marcaYGeneraLrcQueSeVuelveALeer() {
        val s = base.marcar(0, 1000).marcar(1, 2500).marcar(2, 4000).marcar(3, 61_230)
        assertEquals("[00:01.00] uno\n[00:02.50] dos\n[00:04.00] tres\n[01:01.23] cuatro", s.lrc())
        val leida = LectorLrc.leer(s.lrc())!!
        assertEquals(true, leida.sincronizada)
        assertEquals(listOf(1000L, 2500L, 4000L, 61_230L), leida.lineas.map { it.ms })
    }

    @Test fun rellenaLosQueFaltan() {
        val s = base.marcar(0, 1000).marcar(3, 4000)
        assertEquals(listOf(1000L, 2000L, 3000L, 4000L), s.tiemposCompletos())
        assertEquals(listOf(1000L, 3000L, 5000L, 7000L), base.marcar(0, 1000).tiemposCompletos())
        assertEquals(2, base.marcar(0, 1).marcar(1, 2).siguiente)
    }

    @Test fun nuncaVaHaciaAtras() {
        val s = base.marcar(0, 5000).marcar(1, 3000)
        assertEquals(5000L, s.tiemposCompletos()[1])
    }

    @Test fun partiendoDeUnaLetraSincronizadaConservaLosTiempos() {
        val letra = LectorLrc.leer("[00:01.00] hola\n[00:03.00] adiós")!!
        assertEquals(listOf(1000L, 3000L), SincronizacionLetra.desde(letra).tiempos)
        val plana = LectorLrc.leer("hola\n\nadiós")!!
        assertEquals(listOf(null, null), SincronizacionLetra.desde(plana).tiempos)
    }

    @Test fun detectaLosVersosDeUnTextoPegado() {
        val pegado = "[Intro]\n\n  Hola, ¿qué tal?  \n(Coro)\nYo no me voy\n\n[Verso 1: Xiyo]\n(oh-oh-oh)\nFin\n"
        val s = SincronizacionLetra.desdeTexto(pegado)
        assertEquals(listOf("Hola, ¿qué tal?", "Yo no me voy", "(oh-oh-oh)", "Fin"), s.versos)
        assertEquals(listOf<Long?>(null, null, null, null), s.tiempos)
        val lrc = SincronizacionLetra.desdeTexto("[00:01.00] uno\n[00:02.50] dos")
        assertEquals(listOf<Long?>(1000L, 2500L), lrc.tiempos)
        assertEquals(0, SincronizacionLetra.desdeTexto("   \n").versos.size)
    }
}
