package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EqPorSalidaTest {
    private val graves = PresetsEq.bandasBase().mapIndexed { i, b -> if (i < 3) b.copy(db = 6f) else b }

    @Test
    fun sinEqPorSalidaSoloCambiaLaSalida() {
        val a = AjustesAudio(activo = true, bandas = graves).cambiarSalida(TipoSalida.BLUETOOTH)
        assertEquals(TipoSalida.BLUETOOTH, a.salidaActual)
        assertEquals(graves, a.bandas)
        assertTrue(a.perfilesSalida.isEmpty())
    }

    @Test
    fun cadaSalidaRecuerdaSuEcualizador() {
        // En el altavoz, ecualizador apagado; al pasar a Bluetooth empieza igual y se ajusta con graves.
        var a = AjustesAudio(eqPorSalida = true, activo = false)
        a = a.cambiarSalida(TipoSalida.BLUETOOTH)
        assertFalse(a.activo)
        a = a.copy(activo = true, bandas = graves, preset = "Graves")
        // De vuelta al altavoz: vuelve el suyo (apagado y plano).
        a = a.cambiarSalida(TipoSalida.ALTAVOZ)
        assertFalse(a.activo)
        assertEquals(PresetsEq.bandasBase(), a.bandas)
        // Y al volver a Bluetooth, sus graves.
        a = a.cambiarSalida(TipoSalida.BLUETOOTH)
        assertTrue(a.activo)
        assertEquals(graves, a.bandas)
        assertEquals("Graves", a.preset)
    }

    @Test
    fun lamismaSalidaNoCambiaNada() {
        val a = AjustesAudio(eqPorSalida = true)
        assertTrue(a === a.cambiarSalida(TipoSalida.ALTAVOZ))
    }
}
