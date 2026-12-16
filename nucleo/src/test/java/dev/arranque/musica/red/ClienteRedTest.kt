package dev.arranque.musica.red

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ClienteRedTest {
    @Test fun baseIpv4EIpv6() {
        assertEquals("http://192.168.1.20:47321", ClienteRed.base("192.168.1.20", 47321))
        assertEquals("http://[fe80::1%25wlan0]:47321", ClienteRed.base("fe80::1%wlan0", 47321))
        assertEquals("http://[fe80::1]:80", ClienteRed.base("[fe80::1]", 80))
    }

    @Test fun leerDireccionConYSinPuerto() {
        assertEquals("192.168.1.20" to ContratoRed.PUERTO_PREFERIDO, ClienteRed.leerDireccion("192.168.1.20"))
        assertEquals("192.168.1.20" to 5000, ClienteRed.leerDireccion(" http://192.168.1.20:5000/ "))
        assertEquals("movil.local" to ContratoRed.PUERTO_PREFERIDO, ClienteRed.leerDireccion("movil.local"))
        assertEquals("fe80::1" to 47321, ClienteRed.leerDireccion("[fe80::1]:47321"))
        assertEquals("fe80::1" to ContratoRed.PUERTO_PREFERIDO, ClienteRed.leerDireccion("fe80::1"))
    }

    @Test fun leerDireccionRechazaLoQueNoLoEs() {
        assertNull(ClienteRed.leerDireccion(""))
        assertNull(ClienteRed.leerDireccion("192.168.1.20:abc"))
        assertNull(ClienteRed.leerDireccion("192.168.1.20:70000"))
        assertNull(ClienteRed.leerDireccion("mi movil"))
        assertNull(ClienteRed.leerDireccion("[fe80::1"))
        assertNull(ClienteRed.leerDireccion("a/b"))
    }

    @Test fun codigo() {
        assertEquals("123456", ClienteRed.limpiarCodigo("123 456"))
        assertEquals("123456", ClienteRed.limpiarCodigo("1234567"))
        assertTrue(ClienteRed.codigoCompleto("12-34-56"))
        assertFalse(ClienteRed.codigoCompleto("12345"))
    }

    @Test fun compatibleSoloConLaMismaVersion() {
        assertTrue(ClienteRed.compatible(ContratoRed.VERSION))
        assertFalse(ClienteRed.compatible(ContratoRed.VERSION + 1))
    }

    private fun c(id: String) = CancionRed(id, id, "A", "B", 1000, 1, "mp3")

    @Test fun aplicarSinCambiosConservaLaAnterior() {
        val anterior = BibliotecaRed("r1", canciones = listOf(c("a")))
        assertSame(anterior, ClienteRed.aplicar(anterior, BibliotecaRed("r1", sinCambios = true)))
    }

    @Test fun aplicarConCambiosUsaLaNueva() {
        val anterior = BibliotecaRed("r1", canciones = listOf(c("a")))
        val nueva = BibliotecaRed("r2", canciones = listOf(c("a"), c("b")))
        assertSame(nueva, ClienteRed.aplicar(anterior, nueva))
        assertSame(nueva, ClienteRed.aplicar(null, nueva))
        // «Sin cambios» de otra revisión (el móvil se equivocó): se usa la respuesta, no lo viejo.
        val rara = BibliotecaRed("r9", sinCambios = true)
        assertSame(rara, ClienteRed.aplicar(anterior, rara))
    }

    @Test fun desdeSoloConBibliotecaGuardada() {
        assertNull(ClienteRed.desde(null))
        assertNull(ClienteRed.desde(BibliotecaRed("r1")))
        assertEquals("r1", ClienteRed.desde(BibliotecaRed("r1", canciones = listOf(c("a")))))
    }
}
