package dev.arranque.musica.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BuscadorLetrasTest {
    private val letra = LectorLrc.leer("[00:10.00]¿Qué lo' qué, mi amor?\n[00:14.00]Ya no quiero volver\n[00:15.00]\n[00:18.00]a esa calle sin salida")!!
    private fun en(frase: String): LetraEncontradaEn? {
        val q = BuscadorLetras.normal(frase)
        val i = LetraBuscable(letra).verso(q)
        return if (i < 0) null else BuscadorLetras.mostrar(letra, i, q)
    }

    @Test fun sinTildesNiSignosYConLaUltimaAMedias() {
        assertEquals("¿Qué lo' qué, mi amor?", en("QUE LO QUE")?.verso)
        assertEquals(14_000L, en("no quiero vol")?.ms)
        assertEquals("Ya no quiero volver", en("no quiero vol")?.verso)
        assertNull(en("uiero volver"))   // no a mitad de palabra
        assertNull(en("quiero amor"))
        assertNull(en(""))
    }

    @Test fun laFraseSigueEnElVersoSiguiente() {
        assertEquals(10_000L, en("mi amor ya no")?.ms)
        assertEquals("¿Qué lo' qué, mi amor? / Ya no quiero volver", en("mi amor ya no")?.verso)
        assertEquals("a esa calle sin salida", en("esa calle")?.verso)
    }

    @Test fun seResaltaLoBuscado() {
        val v = "¿Qué lo' qué, mi amor? / Ya no"
        assertEquals("lo' qué, mi", v.substring(BuscadorLetras.tramo(v, "lo que mi")!!))
        assertEquals("amor? / Ya", v.substring(BuscadorLetras.tramo(v, "AMOR y")!!))
        assertNull(BuscadorLetras.tramo(v, "otra cosa")); assertNull(BuscadorLetras.tramo("a", "una frase larga"))
    }

    @Test fun sinTiemposNoHayMomento() {
        val plana = LectorLrc.leer("Uno dos tres\ncuatro cinco")!!
        assertNull(BuscadorLetras.mostrar(plana, LetraBuscable(plana).verso("dos tres cuatro"), "dos tres cuatro").ms)
    }
}
