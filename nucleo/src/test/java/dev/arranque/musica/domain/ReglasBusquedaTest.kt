package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReglasBusquedaTest {
    private fun c(id: String) = cancionEnLinea(id, "T$id", listOf("Feid"), null, 1000)
    private fun ar(id: String, nombre: String) = ArtistaResumen(id, nombre, null)
    private fun al(id: String) = AlbumEnLinea(id, "A$id", 2026, null)

    @Test fun principalNoSeRepite() {
        val r = ReglasBusqueda.componer(
            "feid", listOf(c("aaaaaaaaaaa"), c("bbbbbbbbbbb")), ElementoEnLinea.DeCancion(c("aaaaaaaaaaa")),
            listOf(ar("1", "Feid")), listOf(al("x")),
        )
        assertEquals(listOf("yt-bbbbbbbbbbb"), r.canciones.map { it.id })
        assertEquals(listOf("1"), r.artistas.map { it.id })
    }

    @Test fun sinPrincipalElArtistaQueSeLlamaIgual() {
        val r = ReglasBusqueda.componer("FEID", emptyList(), null, listOf(ar("1", "Feid Fan"), ar("2", "Feid")), emptyList())
        assertEquals(ElementoEnLinea.DeArtista(ar("2", "Feid")), r.principal)
        assertEquals(listOf("1"), r.artistas.map { it.id })
    }

    @Test fun sinPrincipalNiCoincidencia() {
        assertNull(ReglasBusqueda.componer("luna", emptyList(), null, listOf(ar("1", "Feid")), emptyList()).principal)
    }

    @Test fun discoPrincipalFueraDeLaFilaYComoMuchoDiez() {
        val r = ReglasBusqueda.componer("x", emptyList(), ElementoEnLinea.DeDisco(al("0")), emptyList(), (0..14).map { al("$it") } + al("3"))
        assertEquals((1..10).map { "$it" }, r.albumes.map { it.id })
    }
}
