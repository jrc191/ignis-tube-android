package dev.arranque.musica.domain

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.InterruptedIOException
import kotlin.concurrent.thread

class VideoEnDiscoTest {
    private val archivo = File.createTempFile("video", ".tmp")
    private val v = VideoEnDisco(archivo)

    private fun VideoEnDisco.todo(desde: Long = 0): ByteArray {
        val salida = java.io.ByteArrayOutputStream()
        val b = ByteArray(3)
        var p = desde
        while (true) { val n = leer(p, b, 0, b.size); if (n < 0) break; salida.write(b, 0, n); p += n }
        return salida.toByteArray()
    }

    @Test fun leeLoQueVaLlegando() {
        val t = thread { for (k in 0 until 5) { Thread.sleep(20); v.escribir(byteArrayOf(k.toByte(), k.toByte()), (k + 1) * 1000L) }; v.terminar(true) }
        assertArrayEquals(byteArrayOf(0, 0, 1, 1, 2, 2, 3, 3, 4, 4), v.todo())
        t.join()
        assertArrayEquals(byteArrayOf(3, 3, 4, 4), v.todo(6))
        assertEquals(5000L, v.hastaMs)
        assertNull(v.cortadoEnMs)
    }

    @Test fun cortadoSabeDondeAcaba() {
        v.escribir(byteArrayOf(1, 2), 90_000)
        v.terminar(false)
        assertEquals(90_000L, v.cortadoEnMs)
        assertEquals(-1, v.leer(2, ByteArray(4), 0, 4))
    }

    @Test fun cerrarSueltaAQuienEsperaYBorra() {
        var n = 0
        val t = thread { n = v.leer(0, ByteArray(4), 0, 4) }
        Thread.sleep(50)
        v.close()
        t.join(1000)
        assertFalse(t.isAlive)
        assertEquals(-1, n)
        assertFalse(archivo.exists())
        v.escribir(byteArrayOf(1), 1)
    }

    @Test fun interrumpirCortaLaEspera() {
        var e: Throwable? = null
        val t = thread { try { v.leer(0, ByteArray(4), 0, 4) } catch (x: Throwable) { e = x } }
        Thread.sleep(50)
        t.interrupt()
        t.join(1000)
        assertTrue(e is InterruptedIOException)
    }
}
