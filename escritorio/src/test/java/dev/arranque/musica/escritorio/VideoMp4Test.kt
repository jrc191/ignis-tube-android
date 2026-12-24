package dev.arranque.musica.escritorio

import dev.arranque.musica.domain.VideoEnDisco
import dev.arranque.musica.escritorio.motor.PantallaMpv
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.ByteBuffer

/** Sin el tamaño, mpv espera al archivo entero para empezar y el vídeo no llega a verse. */
class VideoMp4Test {
    @get:Rule val tmp = TemporaryFolder()
    private fun caja(tipo: String, datos: ByteArray = ByteArray(0)) = ByteBuffer.allocate(8 + datos.size).putInt(8 + datos.size).put(tipo.toByteArray()).put(datos).array()
    private fun tamano(vararg cajas: ByteArray): Long = VideoEnDisco(tmp.newFile()).use { v -> cajas.forEach { v.escribir(it, 1_000) }; v.terminar(entero = false); PantallaMpv.tamanoMp4(v) }

    @Test fun elIndiceDiceCuantoMedira() {
        val indice = ByteBuffer.allocate(24 + 2 * 12).putInt(0).putInt(1).putInt(1000).putInt(0).putInt(100).putShort(0).putShort(2)
            .putInt(5_000).putInt(1).putInt(0).putInt(7_000).putInt(1).putInt(0).array()
        val (a, b, c) = Triple(caja("ftyp", ByteArray(12)), caja("moov", ByteArray(300)), caja("sidx", indice))
        assertEquals(a.size + b.size + c.size + 100L + 12_000, tamano(a, b, c, caja("moof", ByteArray(40))))
    }

    @Test fun sinIndiceNoSeSabe() {
        assertEquals(-1, tamano(caja("ftyp", ByteArray(12)), caja("moov", ByteArray(300)), caja("moof", ByteArray(40))))
        assertEquals(-1, tamano(ByteArray(64) { 0x1A })); assertEquals(-1, tamano(ByteArray(3)))
    }
}
