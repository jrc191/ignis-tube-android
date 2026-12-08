package dev.arranque.musica.domain

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mezcla guardada de las listas, puntos de salida y entrada de las transiciones y forma de onda del editor. */
class MezclaListaTest {
    private fun cancion(id: String) = Cancion(id, "uri:$id", id, "artista", "álbum", 180_000, 0, "flac", "", null)
    private val LISTA = ClaveMezcla.lista(1L)

    private class MezclasEnMemoria : MezclasRepositorio {
        val guardadas = HashMap<String, List<String>>()
        var escrituras = 0
        override suspend fun mezclaDe(clave: String) = guardadas[clave] ?: emptyList()
        override suspend fun guardarMezcla(clave: String, ids: List<String>) { guardadas[clave] = ids; escrituras++ }
        override suspend fun borrarMezcla(clave: String) { guardadas.remove(clave) }
    }

    private class AnalisisFijo(val datos: Map<String, AnalisisCancion>) : AnalisisRepositorio {
        val analizadas = ArrayList<String>()
        override suspend fun guardado(cancionId: String) = datos[cancionId]
        override suspend fun analizar(cancion: Cancion, actualizar: Boolean): AnalisisCancion { analizadas += cancion.id; return datos[cancion.id] ?: AnalisisCancion() }
        override suspend fun necesitaAnalisis(cancionId: String) = cancionId !in datos
        override suspend fun cuantasAnalizadas() = datos.size
        override suspend fun todosGuardados() = datos
        override suspend fun estribillo(cancion: Cancion, actualizar: Boolean): Long? = null
        override suspend fun necesitaEstribillo(cancionId: String) = false
    }

    private val datos = mapOf(
        "a" to AnalisisCancion(bpm = 128f, camelot = Camelot(8, true)),
        "b" to AnalisisCancion(bpm = 127f, camelot = Camelot(9, true)),
        "c" to AnalisisCancion(bpm = 126f, camelot = Camelot(10, true)),
        "d" to AnalisisCancion(bpm = 95f, camelot = Camelot(2, false)),
        "e" to AnalisisCancion(bpm = 96f, camelot = Camelot(3, false)),
    )

    @Test fun puntosDeLaTransicion() {
        val auto = Transicion(EstiloTransicion.FUNDIDO, 8)
        assertEquals(false, auto.conPuntos)
        assertEquals(172_000L, auto.inicioEn(180_000))   // sin punto: a tiempo de acabar con la canción
        assertEquals(0L, auto.entradaEn(200_000))
        val elegida = Transicion(EstiloTransicion.FUNDIDO, 8, salidaMs = 150_000, entradaMs = 12_000)
        assertEquals(true, elegida.conPuntos)
        assertEquals(150_000L, elegida.inicioEn(180_000))
        assertEquals(12_000L, elegida.entradaEn(200_000))
        // Un punto demasiado tarde no deja la mezcla a medias.
        assertEquals(172_000L, Transicion(EstiloTransicion.FUNDIDO, 8, salidaMs = 179_000).inicioEn(180_000))
        assertEquals(11_000L, Transicion(EstiloTransicion.FUNDIDO, 8, entradaMs = 50_000).entradaEn(20_000))
        // En el corte no hay solape: se corta justo en el punto.
        assertEquals(179_000L, Transicion(EstiloTransicion.CORTE, 8, salidaMs = 179_000).inicioEn(180_000))
    }

    @Test fun insertarSinMoverLasDemas() {
        // La nueva va al hueco donde menos encarece la mezcla, sin mover las demás.
        assertEquals(listOf("a", "b", "c"), OrdenMezcla.insertar(listOf("a", "c").map(::cancion), listOf(cancion("b")), datos).map { it.id })
        // También delante de todo o al final.
        assertEquals(listOf("a", "b", "c"), OrdenMezcla.insertar(listOf("b", "c").map(::cancion), listOf(cancion("a")), datos).map { it.id })
        assertEquals(listOf("a", "b", "c"), OrdenMezcla.insertar(listOf("a", "b").map(::cancion), listOf(cancion("c")), datos).map { it.id })
        // Un orden puesto a mano (d → a choca mucho) se respeta: la nueva rellena el peor salto.
        assertEquals(listOf("d", "b", "a", "c"), OrdenMezcla.insertar(listOf("d", "a", "c").map(::cancion), listOf(cancion("b")), datos).map { it.id })
        assertEquals(listOf("x"), OrdenMezcla.insertar(emptyList(), listOf(cancion("x")), datos).map { it.id })
    }

    @Test fun mezclaDeListaSeCalculaUnaVezYSeGuarda() = runBlocking {
        val mezclas = MezclasEnMemoria()
        val analisis = AnalisisFijo(datos)
        val mezcla = MezclaDeLista(mezclas, analisis)
        val lista = listOf("a", "d", "b", "e", "c").map(::cancion)
        val primera = mezcla(LISTA, lista)
        assertEquals(lista.map { it.id }.sorted(), primera.map { it.id }.sorted())
        assertEquals(primera.map { it.id }, mezclas.guardadas[LISTA])
        // La segunda vez se usa lo guardado: no se analiza ni se escribe nada.
        analisis.analizadas.clear()
        val segunda = mezcla(LISTA, lista)
        assertEquals(primera, segunda)
        assertTrue(analisis.analizadas.isEmpty())
        assertEquals(1, mezclas.escrituras)
    }

    @Test fun mezclaDeListaRespetaElOrdenManualYAnadeLasNuevas() = runBlocking {
        val mezclas = MezclasEnMemoria()
        mezclas.guardadas[LISTA] = listOf("d", "a", "c", "borrada")
        val mezcla = MezclaDeLista(mezclas, AnalisisFijo(datos))
        val r = mezcla(LISTA, listOf("a", "b", "c", "d").map(::cancion))
        // La que ya no está en la lista se va; la nueva entra sin mover las demás.
        assertEquals(listOf("d", "b", "a", "c"), r.map { it.id })
        assertEquals(listOf("d", "b", "a", "c"), mezclas.guardadas[LISTA])
        // Rehacer descarta el orden manual.
        val rehecha = mezcla(LISTA, listOf("a", "b", "c", "d").map(::cancion), rehacer = true)
        assertEquals(listOf("a", "b", "c", "d").sorted(), rehecha.map { it.id }.sorted())
    }

    @Test fun mixAutomaticoQueCambiaCasiEnteroSeOrdenaDeCero() = runBlocking {
        val mezclas = MezclasEnMemoria()
        val clave = ClaveMezcla.mix("todo")
        mezclas.guardadas[clave] = listOf("x1", "x2", "x3", "a")   // el mix de ayer: casi nada sigue hoy
        val hoy = listOf("d", "a", "e", "b", "c").map(::cancion)
        val r = MezclaDeLista(mezclas, AnalisisFijo(datos))(clave, hoy)
        // Igual que sin nada guardado: ordenada entera, no metida canción a canción detrás de «a».
        assertEquals(OrdenMezcla.ordenar(null, hoy, datos).map { it.id }, r.map { it.id })
    }

    @Test fun clavesDeMezcla() {
        assertEquals(3L, ClaveMezcla.listaId(ClaveMezcla.lista(3L)))
        assertEquals(null, ClaveMezcla.mixClave(ClaveMezcla.lista(3L)))
        assertEquals("auto:favoritas", ClaveMezcla.mixClave(ClaveMezcla.mix("auto:favoritas")))
        assertEquals(null, ClaveMezcla.listaId(ClaveMezcla.mix("auto:favoritas")))
    }

    @Test fun formaDeOnda() {
        val muestras = FloatArray(1000) { i -> if (i < 500) 0.25f else -1f }
        val barras = FormaDeOnda.envolvente(muestras, 10)
        assertEquals(10, barras.size)
        assertEquals(0.5f, barras[0], 1e-6f)   // raíz de 0,25 respecto al pico
        assertEquals(1f, barras[9], 1e-6f)
        assertEquals(0, FormaDeOnda.envolvente(muestras, 0).size)
        assertEquals(0f, FormaDeOnda.envolvente(FloatArray(0), 4).sum(), 0f)
    }
}
