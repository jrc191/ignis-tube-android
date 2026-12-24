package dev.arranque.musica.escritorio

import android.graphics.Bitmap
import dev.arranque.musica.compartir.TarjetaCancion
import dev.arranque.musica.compartir.VideoTarjeta
import dev.arranque.musica.escritorio.motor.EventoMpv
import dev.arranque.musica.escritorio.motor.LibMpv
import dev.arranque.musica.escritorio.motor.Mpv
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** La tarjeta en vídeo se monta con la libmpv del instalador, también en carpetas con espacios, comillas o tildes. */
class VideoTarjetaTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun elTrozoQuedaDentroDeLaTarjeta() = runBlocking {
        Assume.assumeTrue(try { LibMpv.lib; true } catch (_: Throwable) { false })
        val dir = tmp.newFolder("José's [mús] y espacios" + if (File.separatorChar == '/') " C:x" else "")
        val bruto = File(dir, "bruto.mp4"); val salida = File(dir, "cancion.mp4")
        val hecho = CompletableDeferred<String?>()
        Mpv(mapOf("o" to bruto.path, "of" to "mp4", "ovc" to "libx264", "aid" to "no", "idle" to "yes")) { if (it is EventoMpv.Fin) hecho.complete(it.error) }.use {
            it.orden("loadfile", "av://lavfi:testsrc=size=320x180:rate=15:duration=6"); assertNull(withTimeout(30_000) { hecho.await() })
        }
        var avance = 0f
        withTimeout(80_000) { VideoTarjeta.montar(dir, bruto, 1_000, 5_000, Bitmap.createBitmap(TarjetaCancion.ANCHO, TarjetaCancion.ALTO, Bitmap.Config.ARGB_8888), salida) { avance = it } }
        assertTrue(avance > 0)
        Mpv(mapOf("vo" to "null", "ao" to "null", "pause" to "yes", "idle" to "yes")) {}.use { m ->
            m.orden("loadfile", salida.path)
            withTimeout(8_000) { while (m.leer("video-params/w") == null) delay(30) }
            assertEquals("${TarjetaCancion.ANCHO}x${TarjetaCancion.ALTO}", "${m.leer("video-params/w")}x${m.leer("video-params/h")}")
            assertEquals(4_000.0, (m.ms("duration") ?: 0).toDouble(), 200.0)
        }
    }
}
