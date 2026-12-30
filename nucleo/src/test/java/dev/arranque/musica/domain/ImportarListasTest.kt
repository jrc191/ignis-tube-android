package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ImportarListasTest {
    @Test fun exportify() {
        val csv = "\uFEFFTrack URI,Track Name,Artist URI(s),Artist Name(s),Album Name,Track Duration (ms)\r\n" +
            "spotify:track:1,\"Hola, \"\"mundo\"\"\",x,\"Tyler\\, The Creator, Otra\",Disco,215000\r\n\r\nspotify:track:2,Dos,x,Uno;Dos,,61000"
        val l = LectorCsvListas.leer(csv, "Mi lista")!!.single()
        assertEquals("Mi lista", l.nombre)
        assertEquals(PistaImportada("Hola, \"mundo\"", listOf("Tyler, The Creator", "Otra"), "Disco", 215_000), l.pistas[0])
        assertEquals(PistaImportada("Dos", listOf("Uno", "Dos"), "", 61_000), l.pistas[1])
    }

    @Test fun variasListasYOtrosSeparadores() {
        val l = LectorCsvListas.leer("Título;Artista;Duración;Playlist name\nA;X;3:05;Uno\nB;Y;200;Dos\nC;Z;;Uno\n", "f")!!
        assertEquals(listOf("Uno", "Dos"), l.map { it.nombre }); assertEquals(listOf("A", "C"), l[0].pistas.map { it.titulo })
        assertEquals(185_000L, l[0].pistas[0].duracionMs); assertEquals(200_000L, l[1].pistas[0].duracionMs)
    }

    @Test fun loQueNoEsUnaListaDeCanciones() {
        assertNull(LectorCsvListas.leer("#EXTM3U\n#EXTINF:123,X - Y\n/a/b.mp3", "f")); assertNull(LectorCsvListas.leer("", "f"))
        assertNull(LectorCsvListas.leer("fecha,importe\n1,2", "f")); assertNull(LectorCsvListas.leer("title,artist\n", "f"))
    }

    private fun yt(id: String, t: String, a: String, ms: Long) = cancionEnLinea(id.repeat(11), t, listOf(a), null, ms)

    @Test fun soloLaMisma() {
        val p = PistaImportada("Bohemian Rhapsody - Remastered 2011", listOf("Queen"), "", 354_000)
        assertEquals("Bohemian Rhapsody Queen", EmparejarPistas.consulta(p))
        val otras = listOf(yt("a", "Bohemian Rhapsody (Live)", "Queen", 354_000), yt("b", "Bohemian Rhapsody", "Otro", 354_000), yt("c", "Bohemian Rhapsody", "Queen", 500_000))
        assertNull(EmparejarPistas.elegir(p, otras))
        assertEquals("yt-ddddddddddd", EmparejarPistas.elegir(p, otras + yt("d", "Bohemian Rhapsody (2011 Remaster)", "Queen", 358_000))?.id)
        assertEquals("yt-eeeeeeeeeee", EmparejarPistas.elegir(p, otras + yt("e", "Bohemian Rhapsody", "Queen", 355_000))?.id)
    }

    @Test fun tituloMasLargo() {
        fun sesion(id: String, t: String, a: List<String>, ms: Long) = cancionEnLinea(id.repeat(11), t, a, null, ms)
        val p = PistaImportada("Bzrp Music Sessions, Vol. 53", listOf("Bizarrap", "Shakira"), "", 218_289)
        val no = listOf(sesion("a", "Bzrp Music Sessions, Vol. 53 (Shakira Tribute)", listOf("Extra"), 218_000), sesion("b", "Shakira: Bzrp Music Sessions, Vol. 53 (Remix)", listOf("Shakira", "Bizarrap"), 218_000), sesion("c", "Shakira: Bzrp Music Sessions, Vol. 53", listOf("Shakira", "Bizarrap"), 240_000))
        assertNull(EmparejarPistas.elegir(p, no))
        assertEquals("yt-ddddddddddd", EmparejarPistas.elegir(p, no + sesion("d", "Shakira: Bzrp Music Sessions, Vol. 53", listOf("Shakira", "Bizarrap"), 219_000))?.id)
    }

    @Test fun laTuyaPrimero() {
        val tuyas = VersionesLocales(listOf(Cancion("t", "file:/a.flac", "Bohemian Rhapsody", "Queen", "", 355_000, 0, "flac", "", null)))
        assertEquals("t", EmparejarPistas.local(PistaImportada("Bohemian Rhapsody - 2011 Remaster", listOf("Queen"), "", 354_000), tuyas)?.id)
        assertNull(EmparejarPistas.local(PistaImportada("Otra", listOf("Queen")), tuyas))
    }
}
