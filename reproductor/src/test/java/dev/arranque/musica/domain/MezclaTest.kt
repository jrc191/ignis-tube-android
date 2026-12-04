package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Curvas del fundido, rueda Camelot y orden para mezclar. */
class MezclaTest {
    private fun cancion(id: String) = Cancion(id, "uri:$id", id, "artista", "álbum", 180_000, 0, "flac", "", null)

    @Test fun curvasDePotenciaConstante() {
        assertEquals(0f, CurvaFundido.entrada(0f), 1e-6f)
        assertEquals(1f, CurvaFundido.entrada(1f), 1e-6f)
        assertEquals(1f, CurvaFundido.salida(0f), 1e-6f)
        assertEquals(0f, CurvaFundido.salida(1f), 1e-6f)
        // En todo el fundido la potencia total se mantiene (entrada² + salida² = 1).
        for (i in 0..10) {
            val t = i / 10f
            val e = CurvaFundido.entrada(t); val s = CurvaFundido.salida(t)
            assertEquals(1f, e * e + s * s, 1e-5f)
        }
        assertEquals(1f, CurvaFundido.entrada(3f), 1e-6f)   // fuera de rango, se recorta
    }

    @Test fun cambioDeGraves() {
        // Al principio solo suena la que se va; a mitad, las dos enteras; al final, solo la que entra.
        assertEquals(0f, CurvaFundido.volumenes(EstiloTransicion.GRAVES, 0f).first, 1e-6f)
        assertEquals(1f, CurvaFundido.volumenes(EstiloTransicion.GRAVES, 0f).second, 1e-6f)
        assertEquals(1f, CurvaFundido.volumenes(EstiloTransicion.GRAVES, 0.5f).first, 1e-6f)
        assertEquals(1f, CurvaFundido.volumenes(EstiloTransicion.GRAVES, 0.5f).second, 1e-6f)
        assertEquals(0f, CurvaFundido.volumenes(EstiloTransicion.GRAVES, 1f).second, 1e-6f)
        assertEquals(false, CurvaFundido.gravesEnLaQueEntra(0.49f))
        assertEquals(true, CurvaFundido.gravesEnLaQueEntra(0.5f))
        // El fundido normal usa las curvas de potencia constante.
        assertEquals(CurvaFundido.entrada(0.3f), CurvaFundido.volumenes(EstiloTransicion.FUNDIDO, 0.3f).first, 1e-6f)
    }

    @Test fun solapeDeLasTransiciones() {
        assertEquals(0L, Transicion(EstiloTransicion.CORTE, 10).solapeMs)
        assertEquals(8000L, Transicion(EstiloTransicion.FUNDIDO, 8).solapeMs)
        assertEquals(16_000L, Transicion(EstiloTransicion.GRAVES, 60).solapeMs)   // se limita a 16 s
        assertEquals(2000L, Transicion(EstiloTransicion.FUNDIDO, 0).solapeMs)
    }

    @Test fun camelotDeCadaTonalidad() {
        assertEquals("8B", Camelot.de(0, false).toString())    // Do mayor
        assertEquals("8A", Camelot.de(9, true).toString())     // La menor
        assertEquals("9B", Camelot.de(7, false).toString())    // Sol mayor
        assertEquals("7B", Camelot.de(5, false).toString())    // Fa mayor
        assertEquals("1B", Camelot.de(11, false).toString())   // Si mayor
        assertEquals("5A", Camelot.de(0, true).toString())     // Do menor
        assertEquals("2B", Camelot.de(6, false).toString())    // Fa# mayor
        // Las 24 tonalidades caen en 24 casillas distintas.
        val todas = (0 until 12).flatMap { t -> listOf(Camelot.de(t, false), Camelot.de(t, true)) }.toSet()
        assertEquals(24, todas.size)
    }

    @Test fun distanciaEnLaRueda() {
        val c8a = Camelot(8, true)
        assertEquals(0, c8a.distancia(Camelot(8, true)))
        assertEquals(1, c8a.distancia(Camelot(9, true)))
        assertEquals(1, c8a.distancia(Camelot(7, true)))
        assertEquals(1, c8a.distancia(Camelot(8, false)))     // relativa mayor
        assertEquals(1, Camelot(12, false).distancia(Camelot(1, false)))   // la rueda da la vuelta
        assertEquals(6, Camelot(1, true).distancia(Camelot(7, true)))
    }

    @Test fun leerCamelot() {
        assertEquals(Camelot(12, true), Camelot.leer("12A"))
        assertEquals(Camelot(3, false), Camelot.leer(" 3b "))
        assertEquals(null, Camelot.leer("13A"))
        assertEquals(null, Camelot.leer("8C"))
        assertEquals(null, Camelot.leer(null))
    }

    @Test fun tempoAlDobleOLaMitadEncaja() {
        assertEquals(0.0, OrdenMezcla.diferenciaTempo(87f, 174f), 1e-6)
        assertEquals(0.0, OrdenMezcla.diferenciaTempo(140f, 70f), 1e-6)
        assertEquals(OrdenMezcla.diferenciaTempo(128f, 125f), OrdenMezcla.diferenciaTempo(125f, 128f), 1e-9)
        assertTrue(OrdenMezcla.diferenciaTempo(128f, 125f) in 2.0..2.5)
    }

    @Test fun ordenaPorCompatibilidad() {
        val datos = mapOf(
            "actual" to AnalisisCancion(bpm = 128f, camelot = Camelot(8, true)),
            "lejos" to AnalisisCancion(bpm = 95f, camelot = Camelot(2, false)),
            "vecina" to AnalisisCancion(bpm = 127f, camelot = Camelot(9, true)),
            "siguiente" to AnalisisCancion(bpm = 126f, camelot = Camelot(10, true)),
            "lejos2" to AnalisisCancion(bpm = 96f, camelot = Camelot(3, false)),
        )
        val orden = OrdenMezcla.ordenar(cancion("actual"), listOf("lejos", "lejos2", "siguiente", "vecina").map(::cancion), datos)
        assertEquals(listOf("vecina", "siguiente", "lejos", "lejos2"), orden.map { it.id })
    }

    @Test fun ordenarNoPierdeNiRepiteCanciones() {
        val ids = (1..60).map { "c$it" }
        val datos = ids.mapIndexed { i, id -> id to AnalisisCancion(bpm = 80f + (i * 37 % 90), camelot = Camelot(i * 5 % 12 + 1, i % 2 == 0)) }.toMap()
        val sinDatos = (1..5).map { "x$it" }   // canciones que no se pudieron analizar
        val entrada = (ids + sinDatos).map(::cancion)
        val orden = OrdenMezcla.ordenar(null, entrada, datos)
        assertEquals(entrada.map { it.id }.sorted(), orden.map { it.id }.sorted())
    }
}
