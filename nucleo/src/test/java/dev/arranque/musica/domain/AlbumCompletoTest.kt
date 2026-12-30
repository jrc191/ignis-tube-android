package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AlbumCompletoTest {
    private fun mia(id: String, titulo: String, pista: Int, artista: String = "Omar Courtz") =
        Cancion(id, "content://$id", titulo, artista, "POR SI MAÑANA NO ESTOY", 200_000, pista, "flac", "", null, anio = 2026)

    private fun yt(id: String, titulo: String) = cancionEnLinea(id.padEnd(11, '0'), titulo, listOf("Omar Courtz"), null, 200_000)

    private val disco = listOf(yt("a", "SUSU"), yt("b", "FOREVER TU GANTEL"), yt("c", "SIRENA"), yt("d", "KOKO"))

    @Test fun saleTodoElDiscoConTusArchivosEnSuSitio() {
        val mias = listOf(mia("1", "Forever tu Gantel (feat. Ñengo Flow)", 2), mia("2", "KOKO", 4))
        val r = AlbumCompleto.juntar(mias, disco)
        assertEquals(listOf("SUSU", "Forever tu Gantel (feat. Ñengo Flow)", "SIRENA", "KOKO"), r.map { it.titulo })
        assertEquals(listOf(Origen.YOUTUBE, Origen.LOCAL, Origen.YOUTUBE, Origen.LOCAL), r.map { it.origen })
        assertEquals(listOf(1, 2, 3, 4), r.map { it.pista })
        assertEquals(setOf("POR SI MAÑANA NO ESTOY"), r.map { it.album }.toSet())
        // Lo tuyo no se toca.
        assertEquals(mias[1], r[3])
    }

    @Test fun lasTuyasQueNoEstanEnElDiscoNoSePierden() {
        val extra = mia("9", "Pista extra", 0)
        val conNumero = mia("8", "Intro", 1)
        val r = AlbumCompleto.juntar(listOf(conNumero, mia("2", "KOKO", 4), extra), disco)
        assertEquals(listOf("Intro", "SUSU", "FOREVER TU GANTEL", "SIRENA", "KOKO", "Pista extra"), r.map { it.titulo })
    }

    @Test fun sinNadaEnComunSeQuedaComoEstaba() {
        val mias = listOf(mia("1", "Otra cosa", 1))
        assertEquals(mias, AlbumCompleto.juntar(mias, disco))
        assertNull(AlbumCompleto.elegir(mias, listOf(disco)))
        assertNull(AlbumCompleto.elegir(mias, emptyList()))
    }

    @Test fun entreElSencilloYElAlbumElQueTieneMasDeLoTuyo() {
        val sencillo = listOf(yt("z", "KOKO"))
        assertEquals(disco, AlbumCompleto.elegir(listOf(mia("1", "SUSU", 1), mia("2", "KOKO", 4)), listOf(sencillo, disco)))
        // Con una sola, manda su número de pista.
        assertEquals(disco, AlbumCompleto.elegir(listOf(mia("2", "KOKO", 4)), listOf(sencillo, disco)))
        assertEquals(sencillo, AlbumCompleto.elegir(listOf(mia("2", "KOKO", 1)), listOf(disco, sencillo)))
    }

    @Test fun candidatosPorTituloYArtista() {
        fun album(id: String, titulo: String, artista: String) = AlbumEnLinea(id, titulo, 2026, null, artista)
        val r = AlbumCompleto.candidatos(
            "Por si mañana no estoy", listOf(mia("1", "SUSU", 1, "Omar Courtz, Ñengo Flow")),
            listOf(album("1", "POR SI MAÑANA NO ESTOY", "Omar Courtz"), album("2", "Por si mañana no estoy", "Otro"), album("3", "PRIMERA MUSA", "Omar Courtz")),
        )
        assertEquals(listOf("1"), r.map { it.id })
        // Sin el original, vale una reedición; otro disco que empieza igual, no.
        val otros = listOf(album("4", "Por si mañana no estoy (Deluxe Edition)", "Omar Courtz"), album("5", "Por si mañana no estoy en directo", "Omar Courtz"))
        assertEquals(listOf("4"), AlbumCompleto.candidatos("Por si mañana no estoy", listOf(mia("1", "SUSU", 1)), otros).map { it.id })
    }
}
