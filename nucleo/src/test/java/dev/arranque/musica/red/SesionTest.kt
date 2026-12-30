package dev.arranque.musica.red

import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.ReproductorControl
import dev.arranque.musica.domain.cancionEnLinea
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class SesionTest {
    private val yt = (0 until 5).map { cancionEnLinea("video%06d".format(it), "$it", listOf("A"), null, 200_000) }
    private val dePc = CancionMando("archivo", "Del PC", "B")
    private val ordenes = ArrayList<Pair<String, OrdenRed>>()
    private val s = Sesion(100, { a, o -> ordenes += a to o }) { c, _ -> c.videoId != null }
    private fun suena(i: Int = 0, ms: Long = 0, si: Boolean = true) = EstadoAparatoRed(si, ms, 200_000, yt.map(CancionMando::de), i, volumen = 50)
    private fun contar(id: String, e: EstadoAparatoRed, t: Long) = s.contar(id, id.uppercase(), id, e, t)
    private fun pausados() = ordenes.filter { it.second.tipo == "PAUSAR" }.map { it.first }

    @Test fun suenaEnUnoYLosDemasSeCallan() {
        contar("movil", EstadoAparatoRed(), 0); contar("tele", EstadoAparatoRed(), 0); contar("pc", EstadoAparatoRed(), 0)
        assertNull(s.foto(0).activo)
        contar("pc", suena(), 1_000)
        assertEquals("pc", s.foto(1_000).activo)
        contar("tele", suena(2), 2_000)   // se pone algo en la tele con su mando
        assertEquals("tele", s.foto(2_000).activo); assertEquals(listOf("pc"), pausados())
        contar("pc", suena(ms = 2_000), 3_000)   // un aviso del PC que ya iba de camino no se la quita
        assertEquals("tele", s.foto(3_000).activo)
        contar("pc", suena(si = false), 3_500); contar("movil", suena(), 4_000)
        assertEquals("movil", s.foto(4_000).activo); assertEquals(listOf("pc", "tele"), pausados())
    }

    @Test fun elQueSeConectaYaSonandoNoCortaANadie() {
        contar("movil", EstadoAparatoRed(), 0); contar("movil", suena(), 1)
        contar("pc", suena(), 2)
        assertEquals("movil", s.foto(2).activo); assertTrue(ordenes.isEmpty())
    }

    @Test fun pasarDelPcALaTelePorDondeIba() {
        contar("pc", EstadoAparatoRed(), 0); contar("tele", EstadoAparatoRed(volumen = null), 0)
        val e = suena(3, 30_000).copy(cola = listOf(dePc) + yt.map(CancionMando::de), aleatorio = true)
        contar("pc", e, 10_000)
        assertTrue(s.pasar("tele", 15_000))
        val (a, o) = ordenes.first()
        assertEquals("tele" to "REPRODUCIR", a to o.tipo)
        assertEquals(5, o.canciones.size); assertEquals(yt[2].id, o.canciones[o.indice].id); assertEquals(35_000, o.ms)
        assertEquals(listOf("pc"), pausados())
        val f = s.foto(16_000)
        assertEquals("tele", f.activo); assertEquals(yt[2].id, f.de("tele")!!.estado.cancion?.id); assertEquals(36_000, f.de("tele")!!.estado.posicionMs)
        assertFalse(f.de("pc")!!.estado.reproduciendo); assertEquals(1, f.de("pc")!!.estado.cola.size)
    }

    @Test fun losAvisosQueYaVenianDeCaminoNoDeshacenElPase() {
        contar("pc", EstadoAparatoRed(), 0); contar("tele", suena(4, si = false), 0); contar("pc", suena(1), 1_000)
        s.pasar("tele", 2_000)
        contar("pc", suena(1, 1_100), 2_100); contar("tele", suena(4, si = false), 2_150)   // aún no han hecho lo pedido
        val f = s.foto(2_200)
        assertEquals("tele", f.activo); assertEquals(yt[1].id, f.de("tele")!!.estado.cancion?.id); assertTrue(f.de("tele")!!.estado.reproduciendo)
        contar("tele", suena(1, 1_000), 2_900); contar("pc", suena(1, si = false), 3_000)
        assertEquals("tele", s.foto(3_000).activo); assertEquals(listOf("pc"), pausados())
        contar("pc", suena(3), 4_000)   // y esto ya es que alguien lo ha puesto en el PC
        assertEquals("pc", s.foto(4_000).activo); assertEquals(listOf("pc", "tele"), pausados())
    }

    @Test fun loQueSoloEstaEnElPcNoSePasa() {
        contar("pc", EstadoAparatoRed(), 0); contar("tele", EstadoAparatoRed(), 0)
        contar("pc", EstadoAparatoRed(true, 0, 1_000, listOf(dePc), 0), 1)
        assertFalse(s.pasar("tele", 2)); assertEquals("pc", s.foto(2).activo); assertTrue(ordenes.isEmpty())
        assertFalse(s.pasar("no-esta", 2))
    }

    @Test fun enPausaPasaEnPausa() {
        contar("pc", EstadoAparatoRed(), 0); contar("tele", EstadoAparatoRed(), 0)
        contar("pc", suena(1), 1); contar("pc", suena(1, 5_000, false), 5_001)
        s.pasar("tele", 6_000)
        assertEquals(listOf("tele"), pausados())
    }

    @Test fun elNumeroSoloCreceSiAlgoCambia() {
        contar("pc", EstadoAparatoRed(), 0); contar("pc", suena(), 1_000)
        val n = s.foto(1_000).seq
        assertFalse(contar("pc", suena(ms = 3_000), 4_000)); assertEquals(n, s.foto(4_000).seq)
        assertTrue(contar("pc", suena(ms = 90_000), 5_000))   // un salto
        assertTrue(contar("pc", suena(ms = 91_000).copy(volumen = 10), 6_000))
        assertTrue(n > 100)
    }

    @Test fun elActivoSeOlvidaSiSeVaOSiLlevaMuchoEnPausa() {
        contar("movil", EstadoAparatoRed(), 0); contar("pc", suena(), 0)
        assertTrue(s.revisar(13_000, "movil")); assertNull(s.foto(13_000).activo); assertEquals(listOf("movil"), s.foto(13_000).aparatos.map { it.id })
        contar("movil", suena(), 20_000); contar("movil", suena(si = false), 21_000)
        assertFalse(s.revisar(60_000, "movil"))
        assertTrue(s.revisar(21_000 + Sesion.OLVIDO_MS, "movil")); assertNull(s.foto(0).activo)
    }

    @Test fun alCambiarQuienLaLlevaSigueSiendoElActivoAunqueEsteEnPausa() {
        contar("tele", suena(1, si = false), 0)
        assertNull(s.foto(0).activo)
        s.contar("pc", "PC", "pc", suena(2, si = false), 100, eraActivo = true)
        assertEquals("pc", s.foto(100).activo)
        s.contar("tele", "TELE", "tele", suena(1, si = false), 200, eraActivo = true)
        assertEquals("pc", s.foto(200).activo)
    }

    @Test fun elEmpalmeEnsenaLoDeAntesHastaQueLlegaElQueSuena() {
        fun red(activo: String?) = SesionRed(1, activo, listOf(AparatoRed("pc", "PC", "pc", suena()), AparatoRed("movil", "M", "movil", suena())))
        val e = Empalme(red("pc"), 1_000)
        assertFalse(e.vale(red(null), 2_000)); assertTrue(e.vale(red("pc"), 2_000)); assertTrue(e.vale(red(null), 9_500))
        assertTrue(Empalme(red("movil"), 1_000).vale(red(null), 1_001)); assertTrue(Empalme(null, 1_000).vale(red(null), 1_001))
    }

    @Test fun elCentroReparteOrdenesYSueltaALosQueEsperanAlCerrarse() {
        val aqui = ArrayList<OrdenRed>()
        val c = CentroSesion("tele", "Salón", "tele", { aqui += it }, { _, _ -> true }) {}
        c.contarme(suena(si = false), eraActivo = true)
        assertEquals("tele", c.foto().activo)
        val desde = c.ordenesPara("pc", -1, 0)!!.ultima
        val espera = java.util.concurrent.CompletableFuture.supplyAsync { c.ordenesPara("pc", desde, 5_000) }
        Thread.sleep(50); c.ordenar("pc", OrdenRed(0, "SIGUIENTE")); c.ordenar("tele", OrdenRed(0, "ALTERNAR"))
        assertEquals(listOf("SIGUIENTE"), espera.get()!!.ordenes.map { it.tipo }); assertEquals(listOf("ALTERNAR"), aqui.map { it.tipo })
        // La cola solo llega cuando cambia.
        val t = EstadoTeleRed("pc", "PC", CancionMando.de(yt[1]), false, cola = yt.map(CancionMando::de), indiceCola = 1, firmaCola = 9, aparato = "pc")
        c.recibir(t); c.recibir(t.copy(cola = null, reproduciendo = true))
        assertEquals("pc" to 5, c.foto().let { it.activo to it.de("pc")!!.estado.cola.size })
        val sesion = java.util.concurrent.CompletableFuture.supplyAsync { val x = c.foto().seq; c.esperarCambio(x, 10_000) }
        Thread.sleep(50); c.cerrar(); assertNull(sesion.get(1, java.util.concurrent.TimeUnit.SECONDS))
    }

    /** Preguntar por la sesión mientras los aparatos se quitan la música unos a otros llegó a dejarla bloqueada. */
    @Test(timeout = 30_000) fun preguntarMientrasCambiaNoLaBloquea() {
        val c = CentroSesion("tele", "Salón", "tele", {}, { _, _ -> true }) {}
        val fin = System.currentTimeMillis() + 1_500
        val hilos = (0 until 8).map { n ->
            kotlin.concurrent.thread {
                var i = 0
                while (System.currentTimeMillis() < fin) {
                    i++
                    when (n) {
                        0 -> c.contarme(suena(si = i % 2 == 0)); 1, 2 -> c.recibir(EstadoTeleRed("a$n", "A", CancionMando.de(yt[1]), i % 3 != 0)); 3 -> c.pasar(if (i % 2 == 0) "a1" else "tele")
                        4 -> c.ordenesPara("a1", Long.MAX_VALUE, 1); 5 -> c.revisar(); else -> c.esperarCambio(c.foto().seq, 1)
                    }
                }
            }
        }
        hilos.forEach { it.join() }
    }

    // ---------- El reproductor que usan las pantallas ----------

    private val llamadas = ArrayList<String>()
    private val estadoLocal = MutableStateFlow(EstadoReproductor(cola = listOf(yt[0]), indice = 0))
    private val anterior = MutableStateFlow<dev.arranque.musica.domain.ColaAnterior?>(null)
    private val local = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(ReproductorControl::class.java)) { _, m, a ->
        when (m.name) { "getEstado" -> estadoLocal; "getColaAnterior" -> anterior; "saltarA" -> { estadoLocal.value = estadoLocal.value.copy(indice = a[0] as Int); null }; else -> { llamadas += m.name; null } }
    } as ReproductorControl
    private val vista = MutableStateFlow<SesionVista?>(null)
    private val rep = ReproductorConectado(local, object : EnlaceSesion {
        override val yo = "movil"
        override val vista = this@SesionTest.vista
        override fun ordenar(para: String, orden: OrdenRed) { ordenes += para to orden }
        override fun ver(c: CancionMando): Cancion = c.aDominio("http://x")!!
        override fun transferibles(canciones: List<Cancion>) = canciones.filter { it.titulo != "0" }
    }, CoroutineScope(Dispatchers.Unconfined)) { 10_000 }

    @Test fun sinOtroAparatoTodoEsLocalYAlMomento() {
        rep.siguiente(); rep.saltarA(7)
        assertEquals(listOf("siguiente"), llamadas); assertEquals(7, rep.estado.value.indice)
        vista.value = SesionVista(SesionRed(1, "movil", listOf(AparatoRed("movil", "M", "movil", suena()))), 0)
        rep.alternar(); assertEquals(listOf("siguiente", "alternar"), llamadas); assertTrue(ordenes.isEmpty())
    }

    @Test fun conOtroActivoSeVeYSeManeja() {
        vista.value = SesionVista(SesionRed(1, "pc", listOf(AparatoRed("pc", "PC", "pc", suena(2, 30_000).copy(desdeCola = 40)))), 8_000)
        assertEquals(yt[2].id, rep.estado.value.actual?.id); assertEquals(32_000, rep.estado.value.posicionMs)
        estadoLocal.value = EstadoReproductor(); assertEquals(yt[2].id, rep.estado.value.actual?.id)
        rep.alternar(); rep.saltarA(3); rep.moverEnCola(1, 4); rep.reproducir(yt, 0); assertTrue(rep.volumenDelOtro(130))
        assertEquals(listOf("ALTERNAR", "SALTAR", "MOVER", "REPRODUCIR", "VOLUMEN"), ordenes.map { it.second.tipo })
        assertEquals(43, ordenes[1].second.indice); assertEquals(yt[3].id, ordenes[1].second.cancionId)
        assertEquals(41 to 44, ordenes[2].second.let { it.indice to it.valor })
        assertEquals(yt[1].id, ordenes[3].second.let { it.canciones[it.indice].id })   // la 0 no se puede oír allí: la siguiente
        assertEquals(100, ordenes[4].second.valor); assertTrue(llamadas.isEmpty())
        vista.value = null   // se pierde la conexión: vuelve lo de aquí
        assertNull(rep.estado.value.actual); rep.alternar(); assertEquals(listOf("alternar"), llamadas)
    }
}
