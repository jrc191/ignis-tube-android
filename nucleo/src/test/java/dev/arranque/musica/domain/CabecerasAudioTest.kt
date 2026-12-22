package dev.arranque.musica.domain

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

class CabecerasAudioTest {
    private class EnMemoria(private val b: ByteArray) : LectorSaltos {
        override val tamano = b.size.toLong()
        override fun leer(pos: Long, n: Int) = if (pos >= b.size) ByteArray(0) else b.copyOfRange(pos.toInt(), minOf(b.size, pos.toInt() + n))
    }

    private fun bloque(tipo: String, vararg dentro: ByteArray): ByteArray {
        val o = ByteArrayOutputStream(); val n = dentro.sumOf { it.size }
        DataOutputStream(o).apply { writeInt(n + 8); writeBytes(tipo); dentro.forEach { write(it) } }
        return o.toByteArray()
    }

    private fun pista(codec: String) = bloque("trak", bloque("mdia", bloque("minf", bloque("stbl", bloque("stsd", byteArrayOf(0, 0, 0, 0, 0, 0, 0, 1), bloque(codec, ByteArray(20)))))))
    private fun m4a(vararg pistas: ByteArray) = EnMemoria(bloque("ftyp", ByteArray(8)) + bloque("mdat", ByteArray(3000)) + bloque("moov", bloque("mvhd", ByteArray(100)), *pistas))

    @Test fun distingueAlacDeAac() {
        assertTrue(CabeceraM4a.esAlac(m4a(pista("alac"))))
        assertEquals("mp4a", CabeceraM4a.codec(m4a(pista("mp4a"))))
        assertTrue("con una pista de vídeo delante", CabeceraM4a.esAlac(m4a(pista("avc1"), pista("alac"))))
    }

    @Test fun conArchivosRotosNoFalla() {
        assertNull(CabeceraM4a.codec(EnMemoria(ByteArray(0))))
        assertNull(CabeceraM4a.codec(EnMemoria(ByteArray(500))))
        assertNull(CabeceraM4a.codec(EnMemoria("hola, esto no es un m4a ni nada".toByteArray())))
        assertNull(CabeceraAiff.leer(EnMemoria("FORM".toByteArray())))
    }

    private fun comm(frecuencia: ByteArray, bits: Int, tramas: Int, compresion: String? = null): ByteArray {
        val o = ByteArrayOutputStream()
        DataOutputStream(o).apply { writeShort(2); writeInt(tramas); writeShort(bits); write(frecuencia); compresion?.let { writeBytes(it) } }
        return o.toByteArray()
    }
    private val f44100 = byteArrayOf(0x40, 0x0E, 0xAC.toByte(), 0x44, 0, 0, 0, 0, 0, 0)
    private val f96000 = byteArrayOf(0x40, 0x0F, 0xBB.toByte(), 0x80.toByte(), 0, 0, 0, 0, 0, 0)

    @Test fun descripcionDeAiff() {
        val a = CabeceraAiff.comm(comm(f44100, 16, 88200))!!
        assertEquals(44100, a.frecuencia); assertEquals(2000L, a.duracionMs); assertTrue(a.seLee && a.enteroGrande)
        val b = CabeceraAiff.comm(comm(f96000, 24, 96000, "sowt"))!!
        assertEquals(96000, b.frecuencia); assertEquals(3, b.bytesMuestra); assertTrue(b.seLee && b.enteroPequeno)
        assertFalse(CabeceraAiff.comm(comm(f44100, 16, 1, "ima4"))!!.seLee)
    }

    @Test fun nombreYEtiquetaTrasLasMuestras() {
        fun t(tipo: String, b: ByteArray): ByteArray { val o = ByteArrayOutputStream(); DataOutputStream(o).apply { writeBytes(tipo); writeInt(b.size); write(b); if (b.size % 2 == 1) write(0) }; return o.toByteArray() }
        val cuerpo = "AIFF".toByteArray() + t("COMM", comm(f44100, 16, 441)) + t("NAME", "Faros".toByteArray()) + t("SSND", ByteArray(8 + 1764)) + t("ID3 ", ByteArray(40))
        val d = CabeceraAiff.leer(EnMemoria("FORM".toByteArray() + byteArrayOf(0, 0, 8, 0) + cuerpo))!!
        assertEquals("Faros", d.nombre); assertEquals(10L, d.audio.duracionMs); assertEquals(40, d.id3!!.second)
    }
}
