package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class BuscadorAjustesTest {
    private val ajustes = listOf(
        "Ahorro de datos" to "Audio de menor calidad y miniaturas pequeñas",
        "Vídeo en el reproductor" to "El videoclip de la canción, sin sonido",
        "Solo con Wi-Fi" to "Con datos móviles no suena nada de YouTube",
        "Animaciones" to "También las del reproductor",
        "Reproducción automática" to "Radio al acabar la cola",
    )
    private fun b(q: String) = BuscadorAjustes.buscar(q, ajustes, { it.first }, { it.second }).map { it.first }

    @Test fun sinTildesNiMayusculas() = assertEquals(listOf("Vídeo en el reproductor"), b("VIDEO"))
    @Test fun porDescripcion() = assertEquals(listOf("Ahorro de datos"), b("miniatura"))
    @Test fun todasLasPalabras() = assertEquals(listOf("Vídeo en el reproductor"), b("reproductor sonido"))
    @Test fun elTituloVaAntes() = assertEquals(listOf("Vídeo en el reproductor", "Animaciones"), b("reproductor"))
    @Test fun loQueEmpiezaIgualVaPrimero() = assertEquals("Reproducción automática", b("repro").first())
    @Test fun conGuionOSinEl() { assertEquals(listOf("Solo con Wi-Fi"), b("wifi")); assertEquals(listOf("Solo con Wi-Fi"), b("wi-fi")) }
    @Test fun vacia() = assertEquals(emptyList<String>(), b("  "))
}
