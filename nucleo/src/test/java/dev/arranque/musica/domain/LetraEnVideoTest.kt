package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LetraEnVideoTest {
    private fun letra(vararg l: Pair<Long, String>) = Letra(l.map { LineaLetra(it.first, it.second) }, true)
    private val cuatro = letra(10_000L to "uno", 14_000L to "dos", 18_000L to "", 22_000L to "tres", 26_000L to "cuatro")
    private fun ver(v: List<LetraEnVideo.Verso>) = v.map { Triple(it.texto, it.desdeMs, it.hastaMs) }

    @Test fun conIntroduccionEnElVideo() {
        // El vídeo lleva 20 s de introducción: lo que se canta en el 10 de la canción está en el 30 del vídeo.
        val v = LetraEnVideo.versos(cuatro, listOf(TramoVideo(0, 20_000)), 32_000, 47_000)
        assertEquals(listOf(Triple("uno", -2_000L, 2_000L), Triple("dos", 2_000L, 6_000L), Triple("tres", 10_000L, 14_000L), Triple("cuatro", 14_000L, 20_000L)), ver(v))
    }

    @Test fun conUnCorteEnMedio() {
        // En el 15 de la canción el vídeo mete 5 s de diálogo: «dos» se parte y no se ve mientras hablan.
        val v = LetraEnVideo.versos(cuatro, listOf(TramoVideo(0, 0), TramoVideo(15_000, 5_000)), 10_000, 25_000)
        assertEquals(listOf(Triple("uno", 0L, 4_000L), Triple("dos", 4_000L, 5_000L), Triple("dos", 10_000L, 13_000L)), ver(v))
    }

    @Test fun ajusteAManoYPalabras() {
        val l = Letra(listOf(LineaLetra(10_000, "hola mundo", listOf(PalabraLetra(10_000, "hola"), PalabraLetra(11_000, "mundo")))), true)
        val v = LetraEnVideo.versos(l, listOf(TramoVideo(0, 1_000)), 5_000, 20_000, desfaseMs = 500).single()
        assertEquals(5_500L, v.desdeMs)
        assertEquals(listOf(5_500L, 6_500L), v.palabras.map { it.ms })
        assertEquals(listOf(0, 1, 2), listOf(5_000L, 6_000L, 6_500L).map(v::palabrasSonadas))
        assertEquals(12_500L, v.hastaMs)
    }

    @Test fun sinTiemposOSinEncajar() {
        assertTrue(LetraEnVideo.versos(Letra(cuatro.lineas, false), listOf(TramoVideo(0, 0)), 0, 15_000).isEmpty())
        assertTrue(LetraEnVideo.versos(cuatro, emptyList(), 0, 15_000).isEmpty())
        assertTrue(LetraEnVideo.versos(cuatro, listOf(TramoVideo(0, 0)), 100_000, 115_000).isEmpty())
    }

    @Test fun queParteDeLaCancionEs() {
        val t = listOf(TramoVideo(0, 20_000), TramoVideo(15_000, 25_000))
        assertEquals(null, SincroniaVideo.enCancion(t, 10_000))      // la introducción
        assertEquals(12_000L, SincroniaVideo.enCancion(t, 32_000))
        assertEquals(null, SincroniaVideo.enCancion(t, 37_000))      // el diálogo de en medio
        assertEquals(20_000L, SincroniaVideo.enCancion(t, 45_000))
        assertEquals(null, SincroniaVideo.enCancion(emptyList(), 1_000))
    }
}
