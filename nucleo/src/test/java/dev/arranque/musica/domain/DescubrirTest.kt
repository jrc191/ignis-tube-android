package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/** «Descubrir»: qué canción sale en cada tarjeta según lo que tiene la lista y lo que se va añadiendo o descartando. */
class DescubrirTest {
    private fun cancion(id: String, artista: String, genero: String, anio: Int) =
        Cancion(id, "uri:$id", "Canción $id", artista, "Álbum de $artista", 180_000, 0, "flac", "", null, anio = anio, genero = genero)

    private val biblioteca = (1..6).map { cancion("x$it", "Xiyo", "Trap", 2021) } +
        (1..6).map { cancion("y$it", "Yarim", "Trap", 2020) } +
        (1..10).map { cancion("z$it", "Zeta Jazz Trio", "Jazz", 1965) } +
        (1..4).map { cancion("w$it", "Wanda", "Pop", 2010) } +
        cancion("q1", "Quinteto", "Jazz", 0)

    private fun <T> hay(x: T?): T { assertNotNull(x); return x!! }
    private fun de(id: String) = biblioteca.first { it.id == id }

    private fun descubridor(lista: List<String>, descartadas: Set<String> = emptySet(), semilla: String? = null, semillaAzar: Int = 7) =
        Descubridor(biblioteca, lista.map(::de), descartadas, semilla = semilla?.let(::de), azar = Random(semillaAzar), explorar = 0.0)

    @Test fun nuncaSugiereLoDeLaListaNiLoDescartado() {
        val d = descubridor(listOf("x1", "z1"), setOf("y1"))
        val vistas = ArrayList<String>()
        while (true) {
            val s = d.siguiente() ?: break
            vistas += s.cancion.id
            d.decidir(s, if (vistas.size % 2 == 0) Decision.ANADIDA else Decision.DESCARTADA)
        }
        assertEquals(biblioteca.size - 3, vistas.size)
        assertEquals(vistas.size, vistas.toSet().size)
        assertTrue(vistas.none { it in setOf("x1", "z1", "y1") })
        assertEquals(0, d.quedan())
    }

    @Test fun salenMasDelArtistaQueSeVaAnadiendo() {
        // Llega desde «Añadir a listas» con una de Xiyo: salen de Xiyo y, tras tres seguidas, otra de su mismo género.
        val d = descubridor(listOf("x1"), semilla = "x1")
        repeat(3) {
            val s = hay(d.siguiente())
            assertEquals("Xiyo", s.cancion.artista)
            assertTrue(s.motivo is Motivo.DelArtista)
            d.decidir(s, Decision.ANADIDA)
        }
        val cuarta = hay(d.siguiente())
        assertNotEquals("Xiyo", cuarta.cancion.artista)
        assertEquals("Trap", cuarta.cancion.genero)
        d.decidir(cuarta, Decision.DESCARTADA)
        // Pasada la racha, vuelve el artista que se ha ido añadiendo.
        assertEquals("Xiyo", d.siguiente()?.cancion?.artista)
        assertEquals(3, d.anadidas)
    }

    @Test fun losDescartesRestan() {
        val d = descubridor(listOf("x1", "y1"))
        d.decidir(Sugerencia(de("x2"), Motivo.Distinta), Decision.DESCARTADA)
        d.decidir(Sugerencia(de("x3"), Motivo.Distinta), Decision.DESCARTADA)
        repeat(3) {
            val s = hay(d.siguiente())
            assertEquals("Yarim", s.cancion.artista)
            d.decidir(s, Decision.ANADIDA)
        }
    }

    @Test fun elGeneroAtraeAOtrosArtistas() {
        val d = descubridor(listOf("q1"))
        val s = hay(d.siguiente())
        assertEquals("Jazz", s.cancion.genero)
        assertEquals("Porque te va el Jazz", s.motivo.texto)
    }

    @Test fun deshacerDevuelveLaTarjeta() {
        val d = descubridor(listOf("z1"))
        val antes = d.quedan()
        val s = hay(d.siguiente())
        d.decidir(s, Decision.ANADIDA)
        assertEquals(antes - 1, d.quedan())
        val (vuelta, decision) = hay(d.deshacer())
        assertEquals(s.cancion.id, vuelta.cancion.id)
        assertEquals(Decision.ANADIDA, decision)
        assertEquals(antes, d.quedan())
        assertEquals(0, d.anadidas)
        assertFalse(d.hayDeshacer)
        assertNull(d.deshacer())
    }

    @Test fun laSaltadaVuelveMasTarde() {
        val d = descubridor(listOf("z1"))
        val s = hay(d.siguiente())
        d.decidir(s, Decision.SALTADA)
        // Mientras quedan otras, espera su turno.
        repeat(Descubridor.ESPERA_SALTADA - 1) {
            val otra = hay(d.siguiente())
            assertNotEquals(s.cancion.id, otra.cancion.id)
            d.decidir(otra, Decision.DESCARTADA)
        }
        // Si solo queda ella, sale ya.
        val pocas = Descubridor(listOf(de("w1"), de("w2")), emptyList(), emptySet(), azar = Random(1), explorar = 0.0)
        val p = hay(pocas.siguiente())
        pocas.decidir(p, Decision.SALTADA)
        val q = hay(pocas.siguiente())
        assertNotEquals(p.cancion.id, q.cancion.id)
        pocas.decidir(q, Decision.ANADIDA)
        assertEquals(p.cancion.id, pocas.siguiente()?.cancion?.id)
    }

    @Test fun sinNadaEnLaListaEmpiezaPorLoMasEscuchado() {
        val d = Descubridor(biblioteca, emptyList(), emptySet(), escuchas = mapOf("w3" to 400, "z2" to 3), azar = Random(3), explorar = 0.0)
        val s = hay(d.siguiente())
        assertEquals("w3", s.cancion.id)
        assertEquals(Motivo.ParaEmpezar, s.motivo)
    }

    @Test fun excluyeLaTarjetaDeDetras() {
        val d = descubridor(listOf("x1"), semilla = "x1")
        val primera = hay(d.siguiente())
        val detras = hay(d.siguiente(setOf(primera.cancion.id)))
        assertNotEquals(primera.cancion.id, detras.cancion.id)
    }

    @Test fun tempoYGeneros() {
        assertEquals(0.0, Descubridor.diferenciaTempo(140.0, 70.0), 1e-9)
        assertEquals(0.0, Descubridor.diferenciaTempo(70.0, 140.0), 1e-9)
        assertEquals(listOf("pop", "rock", "indie"), Descubridor.generosDe("Pop/Rock; Indie"))
        assertEquals(emptyList<String>(), Descubridor.generosDe(""))
    }

    // ---------- Estribillo ----------

    private val fs = 11_025

    private fun tramos(vararg t: Pair<Double, Int>): FloatArray {
        val m = FloatArray(t.sumOf { it.second } * fs)
        var i = 0
        for ((amp, seg) in t) repeat(seg * fs) { m[i] = (amp * sin(2 * PI * 220 * i / fs)).toFloat(); i++ }
        return m
    }

    @Test fun estribilloEsLaPrimeraParteFuerte() {
        // El último estribillo suena algo más fuerte que el primero: se prefiere el primero.
        val m = tramos(0.2 to 60, 0.8 to 20, 0.2 to 40, 0.9 to 30, 0.2 to 30)
        val e = hay(AnalisisMusical.estribillo(m, fs))
        assertTrue("estribillo en $e", abs(e - 60_000) <= 500)
    }

    @Test fun estribilloAlEntrarConFuerza() {
        val m = tramos(0.3 to 45, 0.8 to 25, 0.3 to 30)
        val e = hay(AnalisisMusical.estribillo(m, fs))
        assertTrue("estribillo en $e", abs(e - 45_000) <= 500)
    }

    @Test fun estribilloDeUnaCancionMuyCorta() {
        assertNull(AnalisisMusical.estribillo(tramos(0.5 to 20), fs))
    }

    // ---------- Estribillo en la letra ----------

    private fun letra(vararg l: Pair<Long, String>) = Letra(l.map { LineaLetra(it.first, it.second) }, true)

    @Test fun estribilloMarcadoEnLaLetra() {
        val l = letra(10_000L to "Primera estrofa", 20_000L to "[Estribillo]", 21_000L to "Lo que se canta", 40_000L to "[Coro]")
        assertEquals(20_000L, EstribilloLetra.buscar(l))
    }

    @Test fun estribilloEsElBloqueQueMasSeRepite() {
        val estribillo = listOf("Muchacha ven conmigo", "que la noche es nuestra", "¡Oh, oh, oh!")
        val versos = ArrayList<Pair<Long, String>>()
        var t = 12_000L
        fun cantar(lineas: List<String>) { for (x in lineas) { versos += t to x; t += 4_000 } }
        cantar(listOf("Llegué tarde a la fiesta", "y te vi en la esquina", "con tu gente de siempre"))
        val primero = t
        cantar(estribillo)
        cantar(listOf("Te pedí tu nombre", "me dijiste que no", "pero luego volviste"))
        cantar(estribillo.map { it.uppercase() })   // misma letra aunque cambie cómo está escrita
        cantar(listOf("Oh oh oh"))
        cantar(estribillo)
        assertEquals(primero, EstribilloLetra.buscar(letra(*versos.toTypedArray())))
    }

    @Test fun sinRepeticionNiLetraSincronizada() {
        assertNull(EstribilloLetra.buscar(letra(1_000L to "Una", 2_000L to "dos", 3_000L to "tres")))
        assertNull(EstribilloLetra.buscar(Letra(listOf(LineaLetra(0, "[Chorus]"), LineaLetra(0, "hola")), false)))
    }
}
