package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class AlineacionRelevoTest {
    private fun ruido(n: Int, semilla: Int = 1) = Random(semilla).let { r -> FloatArray(n) { r.nextFloat() * 0.4f - 0.2f } }

    @Test fun encajaElMismoSonido() {
        val r = ruido(8_000)
        assertEquals(2_345, AlineacionRelevo.encajar(r, r.copyOfRange(2_345, 4_345), 2_000))
        // El volumen no cuenta.
        assertEquals(2_345, AlineacionRelevo.encajar(r, FloatArray(2_000) { r[2_345 + it] * 0.5f }, 0))
    }

    @Test fun otroSonidoOSilencioNoEncaja() {
        assertNull(AlineacionRelevo.encajar(ruido(8_000), ruido(2_000, 2), 1_000))
        assertNull(AlineacionRelevo.encajar(FloatArray(8_000), FloatArray(2_000), 1_000))
        assertNull(AlineacionRelevo.encajar(ruido(100), ruido(200), 0))
    }

    @Test fun enUnBucleGanaElMasCercanoALoEsperado() {
        val vuelta = ruido(1_000)
        val bucle = FloatArray(8_000) { vuelta[it % 1_000] }
        assertEquals(3_200, AlineacionRelevo.encajar(bucle, bucle.copyOfRange(200, 2_200), 3_150))
    }

    /** Un segundo reproductor de mentira que tarda en arrancar, cada vez un poco distinto. */
    private fun simular(tarda: Long, azar: Random, adelantoInicial: Long): Pair<Long, Int> {
        var adelanto = adelantoInicial
        fun arrancar() = tarda + azar.nextLong(-20, 21) - adelanto
        var retraso = arrancar()
        var pasos = 0
        while (pasos < 5) {
            when (val p = AlineacionRelevo.paso(retraso, adelanto)) {
                AlineacionRelevo.Listo -> return retraso to pasos
                is AlineacionRelevo.Saltar -> { adelanto = p.adelantoMs; retraso = arrancar() }
                is AlineacionRelevo.Ajustar -> retraso -= Math.round((p.velocidad - 1f) * p.duranteMs)
            }
            pasos++
        }
        return retraso to pasos
    }

    @Test fun quedaClavadoTardeLoQueTarde() {
        val azar = Random(7)
        for (tarda in listOf(0L, 40L, 120L, 300L, 600L, 1_000L)) repeat(200) {
            val (retraso, pasos) = simular(tarda, azar, 60)
            assertTrue("tarda $tarda → $retraso en $pasos", abs(retraso) <= AlineacionRelevo.CLAVADO_MS && pasos <= 3)
        }
    }
}
