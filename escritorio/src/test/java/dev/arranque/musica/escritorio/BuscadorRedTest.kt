package dev.arranque.musica.escritorio

import dev.arranque.musica.escritorio.red.BuscadorRed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

class BuscadorRedTest {
    private val servicio = "_ignismusica._tcp.local"
    private val instancia = "Ignis Música · Pixel 9.1"

    private fun DataOutputStream.nombre(partes: List<String>) { partes.forEach { val b = it.toByteArray(); writeByte(b.size); write(b) }; writeByte(0) }
    private fun DataOutputStream.registro(partes: List<String>, tipo: Int, datos: DataOutputStream.() -> Unit) {
        nombre(partes); writeShort(tipo); writeShort(1); writeInt(120)
        val d = ByteArrayOutputStream().also { DataOutputStream(it).datos() }.toByteArray()
        writeShort(d.size); write(d)
    }
    private fun paquete(n: Int, f: DataOutputStream.() -> Unit) = ByteArrayOutputStream().also { o ->
        DataOutputStream(o).apply { writeShort(0); writeShort(0x8400); writeShort(0); writeShort(n); writeShort(0); writeShort(0); f() }
    }.toByteArray()

    @Test fun juntaLosRegistrosDeUnMovil() {
        val s = servicio.split('.')
        val yo = listOf(instancia) + s
        val r = BuscadorRed.Registros()
        r.leer(paquete(1) { registro(s, BuscadorRed.PTR) { nombre(yo) } }, "192.168.1.20")
        assertEquals(1, r.incompletos().size)
        assertTrue(r.moviles().isEmpty())
        r.leer(paquete(3) {
            registro(yo, BuscadorRed.SRV) { writeShort(0); writeShort(0); writeShort(47321); nombre(listOf("Android", "local")) }
            registro(yo, BuscadorRed.TXT) { listOf("v=1", "id=abc", "nombre=Pixel 9").forEach { val b = it.toByteArray(); writeByte(b.size); write(b) } }
            registro(listOf("Android", "local"), BuscadorRed.A) { write(byteArrayOf(192.toByte(), 168.toByte(), 1, 33)) }
        }, "192.168.1.20")
        val m = r.moviles().single()
        assertEquals(listOf("abc", "Pixel 9", "192.168.1.33", "47321"), listOf(m.id, m.nombre, m.host, "${m.puerto}"))
    }

    @Test fun unPaqueteRotoNoRompeNada() {
        val r = BuscadorRed.Registros()
        r.leer(ByteArray(3), "x"); r.leer(ByteArray(40) { 0xC0.toByte() }, "x")
        r.leer(paquete(5) { writeByte(0xC0); writeByte(12) }, "x")
        assertTrue(r.moviles().isEmpty())
    }
}
