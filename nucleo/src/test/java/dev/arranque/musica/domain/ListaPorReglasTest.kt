package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListaPorReglasTest {
    private val dia = 24L * 3600 * 1000
    private val ahora = 1000 * dia
    private fun c(id: String, artista: String = "X", genero: String = "", anio: Int = 0, min: Double = 3.0, haceDias: Long = 100, formato: String = "mp3", uri: String = "file:/m/$id", carpeta: String = "") =
        Cancion(id, uri, "Título $id", artista, "", (min * 60_000).toLong(), 0, formato, carpeta, null, ahora - haceDias * dia, anio, genero)

    private val musica = listOf(
        c("a", "Rosalía", "Flamenco pop", 2022), c("b", "ROSALIA, Ozuna", "Reggaetón", 2019, min = 5.5), c("d", "Otro", "Rock", 1999, haceDias = 3, formato = "flac"),
        c("y", "Otro", uri = "yt://y"), c("e", "Otra", carpeta = "content://x/primary%3AM%C3%BAsica%2FVerano 100%"),
    )
    private val escuchas = mapOf("a" to Escucha(10, 0, ahora - 2 * dia, LongArray(24)), "b" to Escucha(3, 0, ahora - 90 * dia, LongArray(24)))
    private fun ids(vararg r: Regla, todas: Boolean = true, orden: OrdenReglas = OrdenReglas.TITULO, limite: Int = 0) =
        ListaPorReglas("1", "P", r.toList(), todas, orden, limite).canciones(musica, escuchas, setOf("d"), ahora, 5).map { it.id }.joinToString("")

    @Test fun cadaCondicion() {
        assertEquals("ab", ids(Regla(CampoRegla.ARTISTA, valor = " rosalia")))
        assertEquals("dey", ids(Regla(CampoRegla.ARTISTA, false, "rosalía")))
        assertEquals("b", ids(Regla(CampoRegla.GENERO, valor = "reggaeton")))
        assertEquals("e", ids(Regla(CampoRegla.CARPETA, valor = "musica/verano 100%")))
        assertEquals("ab", ids(Regla(CampoRegla.ANIO, valor = "2019"))); assertEquals("bd", ids(Regla(CampoRegla.ANIO, false, "2019")))
        assertEquals("b", ids(Regla(CampoRegla.DURACION, valor = "5")))
        assertEquals("d", ids(Regla(CampoRegla.ANADIDA, valor = "7")))
        assertEquals("a", ids(Regla(CampoRegla.ESCUCHAS, valor = "3"))); assertEquals("dey", ids(Regla(CampoRegla.ESCUCHAS, false, "1")))
        assertEquals("a", ids(Regla(CampoRegla.ULTIMA, valor = "30"))); assertEquals("bdey", ids(Regla(CampoRegla.ULTIMA, false, "30")))
        assertEquals("d", ids(Regla(CampoRegla.FAVORITA))); assertEquals("d", ids(Regla(CampoRegla.SIN_PERDIDA))); assertEquals("y", ids(Regla(CampoRegla.YOUTUBE)))
    }

    @Test fun todasOAlgunaOrdenYLimite() {
        val r = arrayOf(Regla(CampoRegla.ARTISTA, valor = "rosalia"), Regla(CampoRegla.FAVORITA))
        assertEquals("", ids(*r)); assertEquals("abd", ids(*r, todas = false))
        assertEquals("ab", ids(*r, todas = false, orden = OrdenReglas.MAS_ESCUCHADAS, limite = 2))
        assertEquals("d", ids(*r, todas = false, orden = OrdenReglas.OLVIDADAS, limite = 1))
        val azar = ids(*r, todas = false, orden = OrdenReglas.AZAR); assertEquals(azar, ids(*r, todas = false, orden = OrdenReglas.AZAR))
    }

    @Test fun lasIncompletasNoCuentan() {
        assertEquals("", ids(Regla(CampoRegla.ARTISTA), Regla(CampoRegla.ANIO, valor = "x")))
        assertEquals("d", ids(Regla(CampoRegla.ARTISTA), Regla(CampoRegla.FAVORITA)))
    }

    @Test fun seGuardaYSeExplica() {
        val l = ListaPorReglas("1", "P", listOf(Regla(CampoRegla.ANIO, valor = "2010"), Regla(CampoRegla.YOUTUBE, false), Regla(CampoRegla.GENERO, valor = "rock"), Regla(CampoRegla.TITULO)))
        assertEquals(l, ListaPorReglas.leer(ListaPorReglas.escribir(l)))
        assertEquals("Año desde 2010 · No de YouTube Music · Género con «rock»", l.resumen)
        assertNull(ListaPorReglas.leer("{\"id\":\"1\",\"nombre\":\"P\",\"reglas\":[{\"campo\":\"OTRO\"}]}")); assertNull(ListaPorReglas.leer("nada"))
        assertTrue(l.clave.startsWith(ListaPorReglas.CLAVE))
    }
}
