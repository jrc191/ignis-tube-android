package dev.arranque.musica.escritorio

import android.graphics.Bitmap
import dev.arranque.musica.compartir.CapaLetra
import dev.arranque.musica.compartir.LetraTarjeta
import dev.arranque.musica.compartir.TarjetaCancion
import dev.arranque.musica.compartir.VideoTarjeta
import dev.arranque.musica.domain.LetraEnVideo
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
        withTimeout(80_000) { VideoTarjeta.montar(dir, bruto, 1_000, 5_000, Bitmap.createBitmap(TarjetaCancion.ANCHO, TarjetaCancion.ALTO, Bitmap.Config.ARGB_8888), null, salida) { avance = it } }
        assertTrue(avance > 0)
        Mpv(mapOf("vo" to "null", "ao" to "null", "pause" to "yes", "idle" to "yes")) {}.use { m ->
            m.orden("loadfile", salida.path)
            withTimeout(8_000) { while (m.leer("video-params/w") == null) delay(30) }
            assertEquals("${TarjetaCancion.ANCHO}x${TarjetaCancion.ALTO}", "${m.leer("video-params/w")}x${m.leer("video-params/h")}")
            assertEquals(4_000.0, (m.ms("duration") ?: 0).toDouble(), 200.0)
        }
    }

    /** La letra sale en su sitio y a su tiempo, y con las palabras cantadas más claras. */
    @Test fun laLetraVaEnElVideo() = runBlocking {
        Assume.assumeTrue(try { LibMpv.lib; true } catch (_: Throwable) { false })
        val dir = tmp.newFolder("José's vídeo"); val bruto = File(dir, "bruto.mp4"); val salida = File(dir, "cancion.mp4")
        val hecho = CompletableDeferred<String?>()
        Mpv(mapOf("o" to bruto.path, "of" to "mp4", "ovc" to "libx264", "aid" to "no", "idle" to "yes")) { if (it is EventoMpv.Fin) hecho.complete(it.error) }.use {
            it.orden("loadfile", "av://lavfi:testsrc=size=320x180:rate=15:duration=8"); assertNull(withTimeout(30_000) { hecho.await() })
        }
        val versos = listOf(
            LetraEnVideo.Verso(1_000, 3_000, "Una noche sin dormir y otra más esperando a que me llames"),
            LetraEnVideo.Verso(3_000, 3_900, "Corto 日本語 🎵"),
        )
        val capa = CapaLetra(LetraTarjeta(android.content.Context(dir, "prueba"), versos), 1_200f)
        withTimeout(80_000) { VideoTarjeta.montar(dir, bruto, 2_000, 6_000, Bitmap.createBitmap(TarjetaCancion.ANCHO, TarjetaCancion.ALTO, Bitmap.Config.ARGB_8888), capa, salida) {} }
        /** Cuántos puntos claros hay en la banda de la letra a los `ms`. */
        suspend fun claros(ms: Long): Int {
            val foto = File(dir, "foto-$ms.png")
            Mpv(mapOf("vo" to "null", "ao" to "null", "pause" to "yes", "idle" to "yes", "start" to "${ms / 1000.0}", "hr-seek" to "yes")) {}.use { m ->
                m.orden("loadfile", salida.path)
                withTimeout(8_000) { while (m.leer("video-params/w") == null || m.leer("time-pos") == null) delay(30) }
                delay(300); m.orden("screenshot-to-file", foto.path, "video")
                withTimeout(8_000) { while (foto.length() == 0L) delay(30) }; delay(200)
            }
            val b = android.graphics.BitmapFactory.decodeFile(foto.path)!!
            val px = IntArray(b.width * LetraTarjeta.ALTO); b.getPixels(px, 0, b.width, 0, 1_200, b.width, LetraTarjeta.ALTO)
            return px.count { (it and 255) > 200 }
        }
        val antes = claros(200); val primero = claros(2_000); val segundo = claros(3_600)
        assertTrue("$antes $primero $segundo", antes < 200 && primero > 5_000 && segundo in 1_000 until primero)
    }
}
