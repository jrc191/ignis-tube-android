package dev.arranque.musica.red

import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.Repetir
import dev.arranque.musica.domain.ReproductorControl
import dev.arranque.musica.domain.cancionEnLinea
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class MandoReproductorTest {
    private fun c(n: Int) = cancionEnLinea("video%06d".format(n), "Canción $n", listOf("Artista"), null, 200_000)
    private val cola = (0 until 5).map(::c)
    private val llamadas = ArrayList<String>()

    /** Un reproductor que solo apunta lo que se le pide. */
    private fun motor(e: EstadoReproductor): ReproductorControl {
        val flujo = MutableStateFlow(e)
        return Proxy.newProxyInstance(javaClass.classLoader, arrayOf(ReproductorControl::class.java)) { _, m, args ->
            if (m.name == "getEstado") return@newProxyInstance flujo
            llamadas += m.name + args.orEmpty().joinToString(",", "(", ")") { a ->
                when (a) { is Cancion -> a.titulo; is List<*> -> a.joinToString("+") { (it as Cancion).titulo }; else -> a.toString() }
            }
            null
        } as ReproductorControl
    }

    private fun hacer(o: OrdenRed, e: EstadoReproductor = EstadoReproductor(cola = cola, indice = 1, reproduciendo = true), resolver: (CancionMando) -> Cancion? = { it.aDominio(null) }): List<String> {
        llamadas.clear()
        MandoReproductor.aplicar(o, motor(e), resolver) { llamadas += "volumen($it)" }
        return llamadas.toList()
    }

    @Test fun saltaALaCancionAunqueLaColaSeHayaMovido() {
        val o = OrdenRed(1, TipoOrden.SALTAR.name, indice = 3, cancionId = cola[4].id)
        assertEquals(listOf("saltarA(4)"), hacer(o))
        assertEquals(emptyList<String>(), hacer(o.copy(cancionId = "ya-no-esta")))
        assertEquals(listOf("saltarA(3)"), hacer(o.copy(cancionId = null)))
    }

    @Test fun conRepetidasEligeLaMasCercana() {
        val e = EstadoReproductor(cola = listOf(c(1), c(2), c(3), c(1), c(4)), indice = 0)
        assertEquals(listOf("quitarDeCola(3)"), hacer(OrdenRed(1, TipoOrden.QUITAR.name, indice = 4, cancionId = c(1).id), e))
    }

    @Test fun reproducirSinLasQueNoSePuedenOirMantieneLaElegida() {
        val o = OrdenRed(1, TipoOrden.REPRODUCIR.name, cola.map(CancionMando::de), indice = 2, ms = 9_000)
        val r = hacer(o) { m -> m.takeIf { it.id != cola[0].id }?.aDominio(null) }
        assertEquals(listOf("reproducir(Canción 1+Canción 2+Canción 3+Canción 4,1)", "buscar(9000)"), r)
    }

    @Test fun anadirDetrasConservaElOrden() {
        val o = OrdenRed(1, TipoOrden.ANADIR.name, listOf(c(7), c(8)).map(CancionMando::de), valor = 1)
        assertEquals(listOf("anadirALaCola(Canción 8,true)", "anadirALaCola(Canción 7,true)"), hacer(o))
    }

    @Test fun lasDemasOrdenes() {
        assertEquals(listOf("moverEnCola(0,4)"), hacer(OrdenRed(1, TipoOrden.MOVER.name, indice = 0, valor = 99)))
        assertEquals(listOf("aleatorio(true)"), hacer(OrdenRed(1, TipoOrden.ALEATORIO.name, valor = 1)))
        assertEquals(listOf("repetir(UNA)"), hacer(OrdenRed(1, TipoOrden.REPETIR.name, texto = "UNA")))
        assertEquals(listOf("volumen(100)"), hacer(OrdenRed(1, TipoOrden.VOLUMEN.name, valor = 250)))
        assertEquals(emptyList<String>(), hacer(OrdenRed(1, "DE_OTRA_VERSION")))
    }

    @Test fun elEstadoDiceDondeEmpiezaElTrozo() {
        val larga = (0 until 100).map(::c)
        val e = MandoReproductor.estado(EstadoReproductor(cola = larga, indice = 60, repetir = Repetir.TODO), 40)
        assertEquals(larga[60].id, e.cancion?.id)
        assertEquals(60, e.desdeCola + e.indiceCola)
        assertEquals(Repetir.TODO, MandoReproductor.repetirDe(e.repetir))
        assertEquals(e, ContratoRed.json.decodeFromString(EstadoAparatoRed.serializer(), ContratoRed.json.encodeToString(EstadoAparatoRed.serializer(), e)))
    }

    @Test fun elAvanceNormalNoEsUnCambioPeroUnSaltoSi() {
        val cambios = CambiosReproductor()
        val e = EstadoReproductor(cola = cola, indice = 0, reproduciendo = true, posicionMs = 1_000)
        assertTrue(cambios.hay(e, 10_000))
        assertFalse(cambios.hay(e.copy(posicionMs = 6_100), 15_000))
        assertTrue(cambios.hay(e.copy(posicionMs = 90_000), 16_000))
        assertTrue(cambios.hay(e.copy(posicionMs = 91_000, reproduciendo = false), 17_000))
        assertFalse(cambios.hay(e.copy(posicionMs = 91_000, reproduciendo = false), 60_000))
        assertTrue(cambios.hay(e.copy(posicionMs = 91_000, reproduciendo = false), 61_000, extra = 30))
    }

    @Test fun unaTeleSinActualizarEntiendeLasOrdenesDeSiempre() {
        val o = ContratoRed.json.decodeFromString(OrdenRed.serializer(), """{"seq":3,"tipo":"BUSCAR","ms":5000}""")
        assertEquals(TipoOrden.BUSCAR, o.tipoOrden)
        assertEquals(0, o.valor)
    }
}
