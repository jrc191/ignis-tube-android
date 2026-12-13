package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class CarpetasTest {
    private val raiz = "content://com.android.externalstorage.documents/tree/primary%3AMusic"

    private fun cancion(id: String, ruta: String, pista: Int = 0) = Cancion(
        id = id, uri = "$raiz/document/primary%3AMusic%2F" + ruta.replace("/", "%2F").replace(" ", "%20"),
        titulo = id, artista = "A", album = "B", duracionMs = 1000, pista = pista, formato = "flac", carpeta = raiz, lrcUri = null,
    )

    @Test fun sacaLasSubcarpetasDelUri() {
        assertEquals(listOf("Rosalía", "Motomami"), ExploradorCarpetas.partes(cancion("x", "Rosal%C3%ADa/Motomami/01 Saoko.flac").uri))
        assertEquals(emptyList<String>(), ExploradorCarpetas.partes(cancion("x", "suelta.mp3").uri))
        assertEquals("Music", ExploradorCarpetas.nombreRaiz(raiz))
    }

    @Test fun sinRutaSeQuedaEnLaRaiz() {
        val uri = "content://com.android.providers.downloads.documents/tree/msf%3A12/document/msf%3A99"
        assertEquals(emptyList<String>(), ExploradorCarpetas.partes(uri))
    }

    @Test fun contenidoSeparaSubcarpetasYCanciones() {
        val cs = listOf(
            cancion("s1", "suelta.mp3"),
            cancion("b2", "Bad Bunny/YHLQMDLG/2.flac", 2),
            cancion("b1", "Bad Bunny/YHLQMDLG/1.flac", 1),
            cancion("a1", "abba/Gold/1.flac", 1),
            cancion("b0", "Bad Bunny/single.flac"),
        )
        val arriba = ExploradorCarpetas.contenido(cs, RutaCarpeta(raiz))
        assertEquals(listOf("abba", "Bad Bunny"), arriba.subcarpetas.map { it.ruta.nombre })
        assertEquals(listOf("s1"), arriba.canciones.map { it.id })
        assertEquals(3, arriba.subcarpetas[1].canciones.size)

        val bunny = ExploradorCarpetas.contenido(cs, RutaCarpeta(raiz, listOf("Bad Bunny")))
        assertEquals(listOf("YHLQMDLG"), bunny.subcarpetas.map { it.ruta.nombre })
        assertEquals(listOf("b0"), bunny.canciones.map { it.id })
        val album = ExploradorCarpetas.contenido(cs, RutaCarpeta(raiz, listOf("Bad Bunny", "YHLQMDLG")))
        assertEquals(listOf("b1", "b2"), album.canciones.map { it.id })
        assertEquals("Music › Bad Bunny › YHLQMDLG", album.let { RutaCarpeta(raiz, listOf("Bad Bunny", "YHLQMDLG")).camino })
    }

    @Test fun decodificaSinTocarLosMas() {
        assertEquals("AC+DC ñ", ExploradorCarpetas.decodificar("AC+DC%20%C3%B1"))
        assertEquals("100%", ExploradorCarpetas.decodificar("100%"))
    }
}
