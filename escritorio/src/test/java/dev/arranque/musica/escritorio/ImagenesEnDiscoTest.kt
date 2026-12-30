package dev.arranque.musica.escritorio

import android.content.Context
import dev.arranque.musica.tube.ImagenesEnDisco
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.file.Files

class ImagenesEnDiscoTest {
    @Test fun devuelveLoGuardadoYDistingueLoQueNoExisteDeLoQueNoSeHaPedido() {
        ImagenesEnDisco.iniciar(Context(Files.createTempDirectory("imagenes").toFile(), "prueba"))
        val url = "https://i.ytimg.com/vi/abc/hqdefault.jpg"
        assertNull(ImagenesEnDisco.leer(url))
        ImagenesEnDisco.guardar(url, byteArrayOf(1, 2, 3))
        assertArrayEquals(byteArrayOf(1, 2, 3), ImagenesEnDisco.leer(url))
        // Se puede cambiar por otra.
        ImagenesEnDisco.guardar(url, byteArrayOf(4))
        assertArrayEquals(byteArrayOf(4), ImagenesEnDisco.leer(url))
        ImagenesEnDisco.guardar("$url?no", ByteArray(0))
        assertEquals(0, ImagenesEnDisco.leer("$url?no")!!.size)
    }
}
