package dev.arranque.musica.red

import dev.arranque.musica.domain.AnalisisCancion
import dev.arranque.musica.domain.Camelot
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.EstiloTransicion
import dev.arranque.musica.domain.Letra
import dev.arranque.musica.domain.LineaLetra
import dev.arranque.musica.domain.Transicion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** El JSON que el móvil escribe es exactamente el que la tele lee. */
class ContratoRedTest {
    private val json = ContratoRed.json

    private val cancion = Cancion(
        id = "abc", uri = "content://com.android.externalstorage.documents/tree/primary%3AMusica/document/x.flac",
        titulo = "Sin Ti", artista = "Xiyo, Fernandezz", album = "Álbum", duracionMs = 206_000, pista = 3, formato = "flac",
        carpeta = "content://carpeta/privada", lrcUri = "content://carpeta/x.lrc", anadida = 1_700_000_000_000, anio = 2024, genero = "Trap",
    )

    @Test fun cancionDeIdaYVuelta() {
        val texto = json.encodeToString(BibliotecaRed.serializer(), BibliotecaRed("r1", canciones = listOf(CancionRed.de(cancion))))
        val leida = json.decodeFromString(BibliotecaRed.serializer(), texto).canciones.single().aDominio("http://192.168.1.20:47321/")
        assertEquals(cancion.copy(uri = "http://192.168.1.20:47321/v1/audio/abc", carpeta = "", lrcUri = null), leida)
    }

    @Test fun noViajanRutasDelMovil() {
        val texto = json.encodeToString(CancionRed.serializer(), CancionRed.de(cancion))
        assertFalse(texto.contains("content://"))
    }

    @Test fun camposDesconocidosSeIgnoran() {
        // Un móvil más nuevo puede mandar campos que esta tele no conoce: no debe romperse.
        val leida = json.decodeFromString(InfoServidor.serializer(), """{"nombre":"Pixel","id":"x","version":2,"canciones":5,"rev":"r","nuevo":true}""")
        assertEquals(5, leida.canciones)
    }

    @Test fun letraAnalisisYTransicion() {
        val letra = Letra(listOf(LineaLetra(1000, "Hola"), LineaLetra(2500, "adiós")), sincronizada = true)
        val l = json.decodeFromString(LetraRed.serializer(), json.encodeToString(LetraRed.serializer(), LetraRed.de(letra))).aDominio()
        assertEquals(letra.lineas, l.lineas)
        assertEquals(true, l.sincronizada)

        val a = AnalisisCancion(finSonidoMs = 200_000, bpm = 128f, camelot = Camelot(8, true))
        assertEquals(a, json.decodeFromString(AnalisisRed.serializer(), json.encodeToString(AnalisisRed.serializer(), AnalisisRed.de(a))).aDominio())

        val t = Transicion(EstiloTransicion.GRAVES, 10)
        assertEquals(t, TransicionRed.de("a", "b", t).aDominio())
        assertNull(TransicionRed("a", "b", "ESTILO_FUTURO", 8).aDominio())
        // Los puntos del editor de mezcla viajan; una tele antigua (sin ellos en el JSON) recibe la transición sin puntos.
        val conPuntos = Transicion(EstiloTransicion.FUNDIDO, 8, salidaMs = 150_000, entradaMs = 12_000)
        assertEquals(conPuntos, json.decodeFromString(TransicionRed.serializer(), json.encodeToString(TransicionRed.serializer(), TransicionRed.de("a", "b", conPuntos))).aDominio())
        assertEquals(Transicion(EstiloTransicion.CORTE, 4), json.decodeFromString(TransicionRed.serializer(), """{"de":"a","a":"b","estilo":"CORTE","segundos":4}""").aDominio())
    }

    @Test fun versionesElegidas() {
        for (v in listOf(VersionRed("yt-a", "b"), VersionRed("yt-a", null))) {
            assertEquals(v, json.decodeFromString(VersionRed.serializer(), json.encodeToString(VersionRed.serializer(), v)))
        }
    }

    @Test fun rutas() {
        assertEquals("/v1/audio/abc", ContratoRed.Rutas.audio("abc"))
        assertEquals("/v1/portada/abc?lado=256", ContratoRed.Rutas.portada("abc", 256))
        assertEquals("/v1/listas/7", ContratoRed.Rutas.lista(7))
    }
}
