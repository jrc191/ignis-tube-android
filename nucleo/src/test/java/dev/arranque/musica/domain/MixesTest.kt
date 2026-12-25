package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MixesTest {
    private val hoy = 20_000L
    private fun c(id: String, artista: String, genero: String = "", titulo: String = "T$id") =
        Cancion(id, "content://$id", titulo, artista, "A", 200_000, 1, "mp3", "content://", null, genero = genero)
    private fun yt(n: Int, artista: String, titulo: String = "Y$n") = cancionEnLinea("vid%08d".format(n), titulo, listOf(artista), null, 200_000)
    private fun oida(c: Cancion, veces: Int, dia: Long = hoy - 1, parte: Double = 1.0) =
        FilaHistorial(c.id, dia, 10, veces, (veces * c.duracionMs * parte).toLong())
    private fun gustos(canciones: List<Cancion>, filas: List<FilaHistorial>, favoritos: Set<String> = emptySet(), seguidos: List<ArtistaSeguido> = emptyList()) =
        GustosMusicales.calcular(filas, canciones.associateBy { it.id }, favoritos, seguidos, hoy)
    private fun List<Mix>.de(clave: String) = first { it.clave == clave }

    // ---------- Gustos ----------

    @Test fun gustaMasLoQueMasSeOyeYLoReciente() {
        val a = c("a", "Feid"); val b = c("b", "Rema"); val d = c("d", "Quevedo")
        val g = gustos(listOf(a, b, d), listOf(oida(a, 10), oida(b, 10, hoy - 200), oida(d, 2)))
        assertEquals("Feid", g.topArtistas.first())
        assertTrue(g.peso(a) > g.peso(b))
        assertTrue(g.peso(b) > g.peso(c("x", "Nadie")))
        assertTrue(g.peso(c("x", "Nadie")) > 0)
    }

    @Test fun loQueSeQuitaAMediasBajaSalvoSiEsFavorita() {
        val a = c("a", "Feid"); val b = c("b", "Feid")
        val filas = listOf(oida(a, 6, parte = 0.1), oida(b, 6))
        assertTrue(gustos(listOf(a, b), filas).let { it.peso(a) < it.peso(b) / 3 })
        val conFavorita = gustos(listOf(a, b), filas, setOf("a"))
        assertTrue(conFavorita.peso(a) > conFavorita.peso(b) / 2)
    }

    @Test fun loDeHoyNoCambiaLosGustosSiHayHistorial() {
        val a = c("a", "Feid"); val b = c("b", "Rema")
        val antes = gustos(listOf(a, b), listOf(oida(a, 3)))
        val despues = gustos(listOf(a, b), listOf(oida(a, 3), oida(b, 30, hoy)))
        assertEquals(antes.peso(b), despues.peso(b), 1e-9)
        // El primer día, con solo lo de hoy, sí cuenta.
        assertEquals(listOf("Rema"), gustos(listOf(a, b), listOf(oida(b, 3, hoy))).topArtistas)
    }

    @Test fun losSeguidosCuentanSinHaberlosOido() {
        val fan = ArtistaSeguido("1", "Rema", null, ModoSeguir.FAN, 0, emptySet())
        val g = gustos(emptyList(), emptyList(), seguidos = listOf(fan))
        assertFalse(g.vacio)
        assertEquals(listOf("Rema"), g.topArtistas)
    }

    // ---------- Mixes ----------

    private val biblioteca = (1..200).map { c("$it", "Artista ${it % 20}") }

    @Test fun igualesTodoElDiaYDistintosAlSiguiente() {
        fun ids(dia: Long) = GeneradorMixes.generar(biblioteca, dia).map { m -> m.clave to m.canciones.map { it.id } }
        assertEquals(ids(hoy), ids(hoy))
        assertNotEquals(ids(hoy), ids(hoy + 1))
    }

    @Test fun unaCancionNuevaNoRehaceElMix() {
        val antes = GeneradorMixes.generar(biblioteca, hoy).de("todo").canciones.map { it.id }.toSet()
        val despues = GeneradorMixes.generar(biblioteca + c("nueva", "Otro"), hoy).de("todo").canciones.map { it.id }.toSet()
        assertTrue((antes - despues).size <= 1)
    }

    @Test fun tuMixDaPrioridadALoQueMasEscuchas() {
        val oidas = biblioteca.filter { it.id.toInt() <= 15 }
        val g = gustos(biblioteca, oidas.map { oida(it, 8) })
        val salen = (0L until 30).map { d -> GeneradorMixes.generar(biblioteca, hoy + d, g).de("todo").canciones.count { it in oidas } }.average()
        // Al azar saldrían unas 4 de 15; con los gustos, la mayoría. Y queda sitio para lo demás.
        assertTrue("salen $salen", salen > 10)
        assertEquals(50, GeneradorMixes.generar(biblioteca, hoy, g).de("todo").canciones.size)
    }

    @Test fun losMixesDeArtistaVanPorLoEscuchadoNoPorCuantasTiene() {
        val muchas = (1..30).map { c("m$it", "Discografía") }
        val pocas = (1..4).map { c("p$it", "Favorito") }
        val g = gustos(muchas + pocas, pocas.map { oida(it, 5) })
        val artistas = GeneradorMixes.generar(muchas + pocas, hoy, g).filter { it.clave.startsWith("artista:") }
        assertEquals("artista:Favorito", artistas.first().clave)
        assertEquals("artista:Discografía", GeneradorMixes.generar(muchas + pocas, hoy).first { it.clave.startsWith("artista:") }.clave)
        assertTrue(artistas.first().canciones.first().tieneArtista("Favorito"))
    }

    @Test fun soloConYouTubeTambienHayMixDeArtistaSinRepetirObras() {
        val oida1 = yt(1, "Feid", "LUNA")
        val radio = listOf(yt(2, "Feid", "LUNA (Video Oficial)")) + (3..8).map { yt(it, "Feid") } + (10..30).map { yt(it, "Otro ${it % 7}") }
        val mix = GeneradorMixes.generar(listOf(oida1), hoy, gustos(listOf(oida1), listOf(oida(oida1, 5))), catalogo = CatalogoMixes(radios = mapOf("Feid" to radio))).de("artista:Feid")
        assertTrue(mix.canciones.first().tieneArtista("Feid"))
        assertEquals(1, mix.canciones.count { NombresMusica.tituloObra(it.titulo) == "luna" })
        assertTrue(mix.canciones.any { !it.tieneArtista("Feid") })
        assertTrue(mix.canciones.zipWithNext().count { (a, b) -> a.artista == b.artista } <= 1)
    }

    // ---------- Ánimos ----------

    @Test fun losMomentosDelCatalogoEnEspanolYEnIngles() {
        assertEquals(Animo.ENERGIA, Animo.deCatalogo("Energía"))
        assertEquals(Animo.CONCENTRACION, Animo.deCatalogo("Concentración"))
        assertEquals(Animo.BUEN_HUMOR, Animo.deCatalogo("Feel good"))
        assertEquals(null, Animo.deCatalogo("Navidad"))
        assertEquals(null, Animo.deCatalogo("Pop"))
    }

    @Test fun elAnimoSaleDelGeneroYSiNoDelSonido() {
        val rapida = AnalisisCancion(bpm = 150f, camelot = Camelot(8, true))
        assertEquals(1.0, Animo.ENERGIA.encaje(c("1", "A", "Heavy Metal"), rapida), 0.0)
        assertEquals(0.8, Animo.FIESTA.encaje(c("1", "A", "Pop; Reggaetón"), null), 0.0)
        assertEquals(0.0, Animo.CALMA.encaje(c("1", "A", "Heavy Metal"), AnalisisCancion(bpm = 80f, camelot = Camelot(8, false))), 0.0)
        assertEquals(0.5, Animo.ENERGIA.encaje(c("1", "A", "Pop"), rapida), 0.0)
        assertEquals(0.0, Animo.ENERGIA.encaje(c("1", "A"), null), 0.0)
        assertEquals(0.0, Animo.CONCENTRACION.encaje(c("1", "A", "Amapiano"), null), 0.0)
        assertEquals(0.0, Animo.TRISTE.encaje(c("1", "A", "Emotional Pop"), null), 0.0)
    }

    @Test fun elMixDeAnimoPrefiereTusArtistasYLosParecidos() {
        val catalogo = (1..100).map { yt(it, "Artista ${it % 25}") }
        val oida1 = yt(900, "Artista 3")
        val c = CatalogoMixes(parecidos = mapOf("Artista 3" to listOf("Artista 4")), animos = mapOf(Animo.FIESTA to catalogo))
        val g = gustos(listOf(oida1), listOf(oida(oida1, 9)))
        fun media(artista: String) = (0L until 30).map { d ->
            GeneradorMixes.generar(listOf(oida1), hoy + d, g, catalogo = c).de("animo:FIESTA").canciones.count { it.artista == artista }
        }.average()
        assertTrue(media("Artista 3") > media("Artista 4"))
        assertTrue(media("Artista 4") > media("Artista 9"))
        // Nadie lo acapara, y una canción tuya de un artista habitual de esas listas también entra.
        assertTrue(media("Artista 3") <= 4.0)
        assertTrue(GeneradorMixes.generar(listOf(oida1), hoy, g, catalogo = c).de("animo:FIESTA").canciones.any { it.id == oida1.id })
    }

    @Test fun sinBastantesCancionesNoHayMixDeAnimo() {
        assertTrue(GeneradorMixes.generar(biblioteca, hoy).none { it.clave.startsWith(Animo.PREFIJO) })
        val metal = (1..12).map { c("m$it", "Banda $it", "Metal") }
        assertEquals(12, GeneradorMixes.generar(metal, hoy).de("animo:ENERGIA").canciones.size)
    }

    @Test fun lasListasAutomaticasCuentanLoDeYouTube() {
        val sonadas = (1..5).map { yt(it, "Feid") }
        val esc = sonadas.associate { it.id to Escucha(3, 600_000, 0, LongArray(24)) }
        val claves = ListasAutomaticas.generar(emptyList(), esc, setOf(sonadas[0].id), 10, 0, hoy, sonadas).map { it.clave }
        assertEquals(listOf("auto:favoritas", "auto:mas"), claves)
    }

    // ---------- Listas del catálogo ----------

    @Test fun lasListasSePuntuanPorLosArtistasDelEntorno() {
        val lista = listOf(yt(1, "Feid"), yt(2, "Rema"), yt(3, "Otro"), yt(4, "Otro"))
        assertEquals(0.5, ListasDeAnimo.nota(lista, setOf("feid", "rema")), 0.0)
        assertEquals(0.0, ListasDeAnimo.nota(emptyList(), setOf("feid")), 0.0)
    }

    @Test fun seSigueProbandoPorLaSeccionQueVaBien() {
        val secciones = listOf(listOf("a1", "a2"), listOf("b1", "b2"), listOf("c1", "c2"))
        val azar = kotlin.random.Random(1)
        assertTrue(ListasDeAnimo.siguiente(secciones, mapOf("a1" to 0.0, "b1" to 0.0), azar)!!.startsWith("c"))
        assertEquals("b2", ListasDeAnimo.siguiente(secciones, mapOf("a1" to 0.0, "b1" to 0.2), azar))
        assertEquals(null, ListasDeAnimo.siguiente(listOf(listOf("a1")), mapOf("a1" to 0.0), azar))
        assertEquals(listOf("b1", "c1"), ListasDeAnimo.mejores(secciones, mapOf("a1" to 0.01, "b1" to 0.3, "c1" to 0.1), 3))
    }
}
