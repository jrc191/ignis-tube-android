package dev.arranque.musica.escritorio

import dev.arranque.musica.domain.Periodo
import dev.arranque.musica.domain.cancionEnLinea
import dev.arranque.musica.escritorio.datos.Base
import dev.arranque.musica.escritorio.datos.Biblioteca
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BibliotecaTest {
    @get:Rule val tmp = TemporaryFolder()
    private fun c(n: Int) = cancionEnLinea("video%06d".format(n), "Canción $n", listOf("Artista ${n % 2}"), "Disco", 100_000)

    @Test fun listasFavoritasEHistorialSobreviven() = runBlocking {
        val f = File(tmp.root, "b.db")
        Base(f).use { base ->
            val b = Biblioteca(base).also { it.cargar() }
            val id = b.crearLista("  Mía ", listOf(c(1), c(2)))!!
            assertEquals(1, b.anadirALista(id, listOf(c(2), c(3))))
            b.fijarLista(id, b.cancionesDe(id).reversed())
            b.alternarFavorita(c(1)); b.alternarFavorita(c(2)); b.alternarFavorita(c(1))
            b.registrar(c(1), 5_000, false); b.registrar(c(1), 5_000, true)
            assertEquals(null, b.crearLista("  "))
        }
        Base(f).use { base ->
            val b = Biblioteca(base).also { it.cargar() }
            val l = b.listas.value.single()
            assertEquals("Mía", l.nombre); assertEquals(3, l.canciones)
            assertEquals(listOf("Canción 3", "Canción 2", "Canción 1"), b.cancionesDe(l.id).map { it.titulo })
            assertEquals(listOf("Canción 2"), b.favoritas.value.map { it.titulo })
            val r = b.resumen(Periodo.SEMANA)
            assertEquals(10_000, r.totalMs); assertEquals(1, r.reproducciones); assertEquals("Artista 1", r.topArtistas.single().first)
        }
    }

    @Test fun laCarpetaSePoneAlDia() = runBlocking {
        val m = tmp.newFolder("musica")
        File(m, "Vera Solmar - Faro.mp3").writeText("no es un mp3 de verdad")
        File(m, "notas.txt").writeText("x")
        val dentro = File(m, "disco").apply { mkdir() }
        val b = Biblioteca(Base(File(tmp.root, "b.db"))).also { it.cargar() }
        b.anadirCarpeta(m.path)
        assertEquals("Faro" to "Vera Solmar", b.canciones.value.single().let { it.titulo to it.artista })
        File(dentro, "Otra.flac").writeText("x")
        b.anadirCarpeta(dentro.path)   // ya está dentro de la primera
        assertEquals(1, b.carpetas.value.size); assertEquals(2, b.canciones.value.size)
        File(m, "Vera Solmar - Faro.mp3").delete()
        b.sincronizar()
        assertEquals("Otra", b.canciones.value.single().titulo)
    }
}
