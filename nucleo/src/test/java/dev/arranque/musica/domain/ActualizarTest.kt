package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActualizarTest {
    private fun a(n: String) = ArchivoPublicado(n, "https://x/$n", 10)
    private fun p(etiqueta: String, vararg archivos: String) = Publicacion(etiqueta, etiqueta, "", true, false, "", archivos.map(::a))

    @Test fun origenDeUnaPrueba() {
        assertEquals("feat/mixes · 4426890", Versiones.origenPrueba("APK de prueba de Ignis Tube (x). Rama feat/mixes, commit 4426890, ejecución 123. Se sustituye en cada push."))
        assertNull(Versiones.origenPrueba("- Novedades de la 0.2.0"))
    }

    @Test fun numeroPrueba() {
        assertEquals(37, Versiones.numeroPrueba("IgnisTube-prueba-37.apk"))
        assertEquals(5, Versiones.numeroPrueba("IgnisTubeTV-prueba-5.apk"))
        assertNull(Versiones.numeroPrueba("IgnisTube-prueba.apk"))
        assertNull(Versiones.numeroPrueba("IgnisTube-v1.0.0-arm64.apk"))
    }

    @Test fun pruebaNuevaSoloSiEsMayor() {
        val l = listOf(p("movil-prueba", "IgnisTube-prueba-40.apk"), p("tele-prueba", "IgnisTubeTV-prueba-40.apk"))
        assertEquals("IgnisTube-prueba-40.apk", Versiones.pruebaNueva(37, l, "movil-prueba", tele = false)?.second?.nombre)
        assertEquals("IgnisTubeTV-prueba-40.apk", Versiones.pruebaNueva(1, l, "tele-prueba", tele = true)?.second?.nombre)
        assertNull(Versiones.pruebaNueva(40, l, "movil-prueba", tele = false))
        assertNull(Versiones.pruebaNueva(1, l, "otra", tele = false))
    }

    @Test fun pruebaNoMezclaMovilYTele() {
        val l = listOf(p("movil-prueba", "IgnisTubeTV-prueba-50.apk"))
        assertNull(Versiones.pruebaNueva(1, l, "movil-prueba", tele = false))
    }

    @Test fun apkParaCadaAparato() {
        val v = p(
            "v1.0.0", "IgnisTube-v1.0.0-arm64.apk", "IgnisTube-v1.0.0-armv7.apk", "IgnisTube-v1.0.0-universal.apk",
            "IgnisTubeTV-v1.0.0.apk", "IgnisTube-v1.0.0-arm64.apk.sha256",
        )
        assertEquals("IgnisTube-v1.0.0-arm64.apk", Versiones.apkPara(v, false, listOf("arm64-v8a", "armeabi-v7a"))?.nombre)
        assertEquals("IgnisTube-v1.0.0-armv7.apk", Versiones.apkPara(v, false, listOf("armeabi-v7a"))?.nombre)
        assertEquals("IgnisTube-v1.0.0-universal.apk", Versiones.apkPara(v, false, listOf("mips"))?.nombre)
        assertEquals("IgnisTubeTV-v1.0.0.apk", Versiones.apkPara(v, true, listOf("armeabi-v7a"))?.nombre)
    }
}
