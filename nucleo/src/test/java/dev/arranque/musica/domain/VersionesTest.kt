package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionesTest {
    private fun v(t: String) = VersionSemantica.leer(t)!!
    private fun pub(etiqueta: String, previa: Boolean = false, borrador: Boolean = false, archivos: List<ArchivoPublicado> = emptyList()) =
        Publicacion(etiqueta, etiqueta, "", previa, borrador, "https://ejemplo/$etiqueta", archivos)

    @Test
    fun ordenaComoSemver() {
        val orden = listOf("0.4.0-alpha", "0.4.0-alpha.1", "0.4.0-beta", "0.4.0-beta.2", "0.4.0-beta.11", "0.4.0-rc.1", "0.4.0", "0.4.1", "0.10.0", "1.0.0")
        val leidas = orden.map { v(it) }
        assertEquals(leidas, leidas.shuffled(java.util.Random(3)).sorted())
    }

    @Test
    fun leeEtiquetasConVYSufijos() {
        assertEquals(v("0.4.0-beta.1"), v("v0.4.0-beta.1-prueba"))
        assertEquals(0, v("v1.2").compareTo(v("1.2.0")))
        assertNull(VersionSemantica.leer("nada"))
    }

    @Test
    fun soloOfrecePreviasAQuienUsaUnaPrevia() {
        val publicadas = listOf(pub("v0.4.0"), pub("v0.5.0-beta.1", previa = true))
        assertNull(Versiones.novedad("0.4.0", publicadas))
        assertEquals("v0.5.0-beta.1", Versiones.novedad("0.4.0-beta.1", publicadas)?.etiqueta)
    }

    @Test
    fun ignoraBorradoresYLaVersionOmitida() {
        val publicadas = listOf(pub("v0.5.0", borrador = true), pub("v0.4.1"), pub("v0.4.2"))
        assertEquals("v0.4.2", Versiones.novedad("0.4.0", publicadas)?.etiqueta)
        assertEquals("v0.4.1", Versiones.novedad("0.4.0", publicadas, omitida = "0.4.2")?.etiqueta)
        assertNull(Versiones.novedad("0.4.2", publicadas))
    }

    @Test
    fun eligeElApkQueNoEsDeDepuracion() {
        val p = pub("v1.0.0", archivos = listOf(
            ArchivoPublicado("ignis-prueba.apk", "a", 1), ArchivoPublicado("notas.txt", "b", 1), ArchivoPublicado("ignis-1.0.0.apk", "c", 12_300_000),
        ))
        assertEquals("c", Versiones.apk(p)?.url)
        assertEquals("12,3 MB", Versiones.tamano(12_300_000))
    }

    @Test
    fun cadaSistemaDelPcTieneSuInstalador() {
        val p = pub("v1.0.0", archivos = listOf("IgnisTube-v1.0.0-linux.tar.gz.sha256", "IgnisTube-v1.0.0-windows.msi", "IgnisTube-v1.0.0-linux.tar.gz", "ignis-1.0.0.apk").map { ArchivoPublicado(it, it, 1) })
        assertEquals("IgnisTube-v1.0.0-windows.msi", Versiones.instalador(p, linux = false)?.nombre)
        assertEquals("IgnisTube-v1.0.0-linux.tar.gz", Versiones.instalador(p, linux = true)?.nombre)
        assertEquals(41, Versiones.numeroPrueba("IgnisTube-linux-prueba-41.tar.gz"))
        assertEquals(41, Versiones.numeroPrueba("IgnisTube-windows-prueba-41.msi"))
    }

    @Test
    fun limpiaElMarkdownDeLasNotas() {
        val md = "## Añadido\r\n\r\n\r\n- **Historial** por días\n* Ver [el wiki](https://x)\n"
        val t = Versiones.notasLegibles(md)
        assertEquals("Añadido\n\n• Historial por días\n• Ver el wiki", t)
        assertTrue(Versiones.notasLegibles("").isEmpty())
    }
}
