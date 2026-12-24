package dev.arranque.musica.escritorio

import dev.arranque.musica.domain.AjustesAudio
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.EstiloTransicion
import dev.arranque.musica.domain.PresetsEq
import dev.arranque.musica.domain.Repetir
import dev.arranque.musica.domain.Transicion
import dev.arranque.musica.domain.TransicionesRepositorio
import dev.arranque.musica.escritorio.motor.CacheAudio
import dev.arranque.musica.escritorio.motor.EntornoMotor
import dev.arranque.musica.escritorio.motor.FiltrosMpv
import dev.arranque.musica.escritorio.motor.Flujos
import dev.arranque.musica.escritorio.motor.LibMpv
import dev.arranque.musica.escritorio.motor.MotorEscritorio
import dev.arranque.musica.escritorio.motor.Mpv
import dev.arranque.musica.escritorio.motor.OrigenRemoto
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.sound.sampled.AudioFileFormat
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import kotlin.math.sin

/** El motor con libmpv de verdad y sin tarjeta de sonido (`ao=null`, que va a tiempo real). */
class MotorEscritorioTest {
    @get:Rule val tmp = TemporaryFolder()
    private val guardado = ConcurrentHashMap<String, String>()
    private lateinit var motor: MotorEscritorio

    private fun tono(n: Int, seg: Double): Cancion {
        val f = File(tmp.root, "t$n.wav")
        val m = (44_100 * seg).toInt()
        val b = ByteArray(m * 4) { i -> val v = (sin(i / 4 * 0.05 * (n + 1)) * 8_000).toInt(); if (i % 2 == 0) v.toByte() else (v shr 8).toByte() }
        AudioSystem.write(AudioInputStream(ByteArrayInputStream(b), AudioFormat(44_100f, 16, 2, true, false), m.toLong()), AudioFileFormat.Type.WAVE, f)
        return Cancion("t$n", f.path, "Tono $n", "Prueba", "", (seg * 1000).toLong(), n, "wav", "", null)
    }

    private fun crear(a: AjustesAudio = AjustesAudio()) = MotorEscritorio(object : EntornoMotor {
        override fun leer(clave: String) = guardado[clave]
        override fun guardar(clave: String, valor: String) { guardado[clave] = valor }
        override fun direccion(c: Cancion) = c.uri
        override suspend fun radio(semilla: Cancion) = emptyList<Cancion>()
        override fun escuchado(c: Cancion, ms: Long, nueva: Boolean) {}
    }, a, { "" }, mapOf("ao" to "null")).also { motor = it }

    private suspend fun esperar(ms: Long = 8_000, cond: (EstadoReproductor) -> Boolean) = try {
        withTimeout(ms) { motor.estado.first(cond) }
    } catch (e: kotlinx.coroutines.TimeoutCancellationException) { throw AssertionError("No llegó: ${motor.estado.value.copy(cola = emptyList())}") }

    @Before fun conMpv() { Assume.assumeTrue(try { LibMpv.lib; true } catch (_: Throwable) { false }) }
    @After fun cerrar() { if (::motor.isInitialized) motor.cerrar() }

    @Test fun suenaYPasaSolaALaSiguienteHastaElFinal() = runBlocking {
        crear().reproducir(listOf(tono(0, 1.5), tono(1, 1.5)), 0)
        esperar { it.indice == 0 && it.reproduciendo && it.duracionMs == 1500L && it.infoAudio?.contains("44,1 kHz") == true }
        val t = System.currentTimeMillis()
        esperar { it.indice == 1 && it.reproduciendo }
        assertTrue(System.currentTimeMillis() - t < 2_500)
        esperar { !it.reproduciendo }
        assertNull(motor.estado.value.error)
    }

    @Test fun ordenesSeguidas() = runBlocking {
        val m = crear()
        m.reproducir((0..3).map { tono(it, 30.0) }, 1)
        esperar { it.reproduciendo && it.duracionMs == 30_000L }
        m.buscar(20_000); delay(500); m.refrescarPosicion()
        esperar { it.posicionMs in 20_100..22_000 }
        m.anterior(); delay(500); m.refrescarPosicion()   // pasados 3 s, al principio de la misma
        assertEquals(1, esperar { it.posicionMs < 3_000 }.indice)
        m.anterior(); esperar { it.indice == 0 }
        m.siguiente(); m.siguiente(); esperar { it.indice == 2 }
        m.moverEnCola(2, 0); esperar { it.indice == 0 && it.actual?.id == "t2" }
        m.quitarDeCola(0); esperar { it.cola.size == 3 && it.actual?.id == "t0" && it.reproduciendo }
        m.alternar(); esperar { !it.reproduciendo }
        m.alternar(); esperar { it.reproduciendo }
        Unit
    }

    @Test fun laColaCambiadaEnElUltimoMomentoManda() = runBlocking {
        val m = crear()
        m.reproducir(listOf(tono(0, 2.0), tono(1, 5.0)), 0)
        esperar { it.reproduciendo && it.duracionMs == 2000L }
        delay(500)
        m.anadirALaCola(tono(2, 5.0), tras = true)
        assertEquals("t2", esperar { it.indice == 1 && it.reproduciendo }.actual?.id)
    }

    @Test fun repetirUnaYAlAcabarLaPista() = runBlocking {
        val m = crear()
        m.repetir(Repetir.UNA)
        m.reproducir(listOf(tono(0, 1.0), tono(1, 5.0)), 0)
        delay(2_500)
        assertEquals(0, motor.estado.value.indice); assertTrue(motor.estado.value.reproduciendo)
        m.repetir(Repetir.NO); m.temporizador(-1)
        esperar { !it.reproduciendo && it.indice == 1 && !it.temporizadorFinPista }
        Unit
    }

    @Test fun conFundidoEntraLaSiguienteAntesDelFinal() = runBlocking {
        val m = crear(AjustesAudio(fundidoSeg = 1))
        m.reproducir(listOf(tono(0, 4.0), tono(1, 4.0), tono(2, 4.0)), 0)
        esperar { it.reproduciendo && it.duracionMs == 4000L }
        val t = System.currentTimeMillis()
        esperar { it.indice == 1 }
        assertTrue("tardó ${System.currentTimeMillis() - t}", System.currentTimeMillis() - t in 1_500..3_600)
        esperar { it.indice == 2 && it.reproduciendo }
        esperar { !it.reproduciendo }
        Unit
    }

    private class Fijas(private val t: Map<String, Transicion>) : TransicionesRepositorio {
        override suspend fun entre(deId: String, aId: String) = t[deId]
        override suspend fun guardar(deId: String, aId: String, transicion: Transicion?) {}
        override suspend fun todas() = emptyMap<Pair<String, String>, Transicion>()
    }

    @Test fun laTransicionElegidaEmpiezaYEntraEnSuPunto() = runBlocking {
        val m = crear()
        m.transiciones = Fijas(mapOf("t0" to Transicion(EstiloTransicion.GRAVES, 1, salidaMs = 1_500, entradaMs = 10_000, duracionMs = 1_000), "t1" to Transicion(EstiloTransicion.CORTE, 0, salidaMs = 13_000, entradaMs = 5_000)))
        m.reproducir(listOf(tono(0, 20.0), tono(1, 30.0), tono(2, 20.0)), 0)
        esperar { it.reproduciendo && it.duracionMs == 20_000L }
        val t = System.currentTimeMillis()
        esperar { it.indice == 1 }
        assertTrue("tardó ${System.currentTimeMillis() - t}", System.currentTimeMillis() - t in 900..2_600)
        delay(300); m.refrescarPosicion(); delay(50)
        assertTrue("va por ${motor.estado.value.posicionMs}", motor.estado.value.posicionMs in 10_100..11_500)
        esperar { it.indice == 2 }
        delay(300); m.refrescarPosicion(); delay(50)
        assertTrue("va por ${motor.estado.value.posicionMs}", motor.estado.value.posicionMs in 5_100..6_500)
    }

    @Test fun losCarrilesDeLaMezclaSeOyen() = runBlocking {
        // Un tono grave y uno agudo, medidos después de los filtros mientras se mueven.
        suspend fun medir(hz: Int, carril: String, valor: Double): Pair<Double, Double> = Mpv(mapOf("ao" to "null", "af" to FiltrosMpv.CARRILES + ",@nivel:lavfi=[astats=metadata=1:reset=10]")) {}.use { mpv ->
            mpv.orden("loadfile", "av://lavfi:sine=frequency=$hz:duration=60", "replace")
            fun db() = Regex("Overall\\.RMS_level\":\"(-?[0-9.]+)").find(mpv.leer("af-metadata/nivel").orEmpty())?.groupValues?.get(1)?.toDouble()
            withTimeout(8_000) { while (db() == null) delay(50) }; delay(600)
            val antes = db()!!
            assertTrue(carril, FiltrosMpv.mover(mpv, carril, valor))
            delay(1_200); antes to db()!!
        }
        val (a, b) = medir(50, "graves", -30.0); assertTrue("graves $a -> $b", a - b > 15)
        val (c, d) = medir(8_000, "bajo", 300.0); assertTrue("bajo $c -> $d", c - d > 20)
        val (e, f) = medir(100, "alto", 2000.0); assertTrue("alto $e -> $f", e - f > 20)
        val (g, h) = medir(1_000, "graves", -30.0); assertTrue("los medios no se tocan: $g -> $h", g - h < 2)
    }

    @Test fun laPreescuchaPausaLoQueSuenaYLoDevuelve() = runBlocking {
        val m = crear()
        m.reproducir(listOf(tono(0, 30.0), tono(1, 30.0)), 0)
        esperar { it.reproduciendo && it.duracionMs == 30_000L }
        m.preescuchar(tono(2, 20.0), tono(3, 20.0), Transicion(EstiloTransicion.SUBIDA, 1, salidaMs = 500))
        esperar { !it.reproduciendo }
        withTimeout(5_000) { m.preescucha.first { it != null && it > 0.2f } }
        withTimeout(12_000) { m.preescucha.first { it == null } }
        assertEquals(0, esperar { it.reproduciendo }.indice)
    }

    @Test fun loQueNoSeAbreSeSaltaConAviso() = runBlocking {
        val m = crear()
        val mala = tono(9, 0.1).copy(uri = File(tmp.root, "no-existe.flac").path)
        m.reproducir(listOf(mala, tono(1, 5.0)), 0)
        assertEquals("t1", esperar { it.indice == 1 && it.reproduciendo && it.duracionMs == 5000L }.actual?.id)
        m.reproducir(listOf(mala), 0)
        esperar { it.error != null && !it.reproduciendo }
        Unit
    }

    @Test fun elEcualizadorSeAplicaSinCortar() = runBlocking {
        val m = crear()
        m.reproducir(listOf(tono(0, 20.0)), 0)
        esperar { it.reproduciendo && it.duracionMs > 0 }
        m.actualizarAudio { it.copy(activo = true, bandas = PresetsEq.bandasDe("Rock"), graves = 6f, espacio = 0.5f, crossfeed = true, balance = 0.2f) }
        delay(700); m.refrescarPosicion(); val a = motor.estado.value.posicionMs
        delay(700); m.refrescarPosicion(); delay(50)
        assertTrue(motor.estado.value.posicionMs > a); assertTrue(motor.estado.value.reproduciendo)
    }

    @Test fun porLaRedSeDescargaPorTrozosYSeGuarda() = runBlocking {
        val datos = File(tono(0, 6.0).uri).readBytes()
        var pedidos = 0
        val dir = tmp.newFolder("cache")
        val cache = CacheAudio(dir) { 50_000_000 }
        Flujos.abridor = { uri ->
            cache.abrir(uri.substringAfterLast('/')) {
                object : OrigenRemoto {
                    override fun pedir(desde: Long, hasta: Long): Pair<ByteArray, Long?> {
                        if (++pedidos == 2) throw java.io.IOException("un corte")
                        return datos.copyOfRange(desde.toInt(), minOf(hasta + 1, datos.size.toLong()).toInt()) to datos.size.toLong()
                    }
                    override fun cancelar() {}
                }
            }
        }
        val c = tono(0, 6.0).copy(uri = "${Flujos.PROTOCOLO}://prueba/uno")
        val m = crear()
        m.reproducir(listOf(c), 0)
        esperar { it.reproduciendo && it.duracionMs == 6000L }
        withTimeout(3_000) { while (pedidos < 6) delay(20) }   // sus 5 trozos y el que falló
        m.buscar(5_000)
        esperar(6_000) { !it.reproduciendo && it.error == null }
        val antes = pedidos
        m.reproducir(listOf(tono(1, 1.0)), 0)   // al soltar la primera, se guarda si está entera
        esperar { it.reproduciendo && it.duracionMs == 1000L }
        delay(200)
        assertEquals(listOf("uno.audio"), dir.list()!!.toList())
        assertTrue(datos.contentEquals(File(dir, "uno.audio").readBytes()))
        m.reproducir(listOf(c), 0)
        esperar { it.reproduciendo && it.duracionMs == 6000L }
        assertEquals(antes, pedidos)
    }
}
