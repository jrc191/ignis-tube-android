package dev.arranque.musica.domain

import dev.arranque.musica.red.ContratoRed
import dev.arranque.musica.red.CurvasRed
import dev.arranque.musica.red.TransicionRed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

/** Curvas por carril del editor de transiciones (volumen, graves, filtro), sus filtros y la onda por bandas. */
class CurvasMezclaTest {
    @Test fun curvaPorPuntosConEscalon() {
        val escalon = PresetCarril.GRAVES_CENTRO.sale
        assertEquals(1f, Curva.valor(escalon, 0.2f, 1f), 1e-6f)
        assertEquals(1f, Curva.valor(escalon, 0.49f, 1f), 1e-6f)
        assertEquals(0f, Curva.valor(escalon, 0.5f, 1f), 1e-6f)   // en el escalón ya vale lo de después
        assertEquals(0f, Curva.valor(escalon, 0.9f, 1f), 1e-6f)
        val recta = listOf(PuntoCurva(0f, 0f), PuntoCurva(1f, 1f))
        assertEquals(0.25f, Curva.valor(recta, 0.25f, 0f), 1e-6f)
        assertEquals(0f, Curva.valor(recta, -1f, 0f), 1e-6f)
        assertEquals(0.7f, Curva.valor(emptyList(), 0.3f, 0.7f), 1e-6f)
    }

    @Test fun presetsEmpiezanYAcabanBien() {
        for (p in PresetCarril.entries) {
            assertEquals(0f, p.sale.first().t, 0f); assertEquals(1f, p.sale.last().t, 0f)
            assertEquals(0f, p.entra.first().t, 0f); assertEquals(1f, p.entra.last().t, 0f)
        }
        // Al acabar la mezcla, la que entra suena entera y sin efectos.
        for (p in PresetCarril.entries) assertEquals(p.name, p.carril.neutro, p.entra.last().v, 1e-6f)
        // El fundido suave es el de potencia constante.
        val suave = PresetCarril.VOL_SUAVE.carril()
        assertEquals(CurvaFundido.salida(0.5f), suave.saleEn(0.5f), 1e-3f)
        assertEquals(CurvaFundido.entrada(0.5f), suave.entraEn(0.5f), 1e-3f)
    }

    @Test fun estilosYCarriles() {
        val graves = EstiloTransicion.GRAVES.curvas()
        assertEquals(PresetCarril.GRAVES_CENTRO, graves.graves.preset)
        assertTrue(graves.graves.usado)
        assertEquals(false, EstiloTransicion.FUNDIDO.curvas().filtro.usado)
        assertEquals(PresetCarril.FILTRO_PASO_ALTO_SALE, EstiloTransicion.SUBIDA.curvas().filtro.preset)
        // Tocar una curva la vuelve personalizada.
        val tocado = graves.volumen.conCurva(deLaQueSale = true, listOf(PuntoCurva(1f, 0f), PuntoCurva(0f, 1f), PuntoCurva(0.3f, 0.9f)))
        assertNull(tocado.preset)
        assertEquals(listOf(0f, 0.3f, 1f), tocado.sale.map { it.t })
        assertEquals(tocado, graves.con(tocado).volumen)
        assertEquals(0f, CurvasMezcla.gravesDb(1f), 1e-6f)
        assertEquals(CurvasMezcla.GRAVES_MIN_DB, CurvasMezcla.gravesDb(0f), 1e-6f)
    }

    @Test fun duracionEnCompases() {
        assertEquals(2000L, Transicion.compasMs(120f))
        val ocho = Transicion(EstiloTransicion.FUNDIDO, 8, duracionMs = 8 * Transicion.compasMs(105f))
        assertEquals(18_285L, ocho.solapeMs)
        assertEquals(EstiloTransicion.FUNDIDO.curvas(), ocho.curvasEfectivas())
    }

    @Test fun filtroDeLaMezcla() {
        val fs = 44_100.0
        // Centro: sin filtro.
        assertEquals(0.0, Dsp.filtroMezcla(0.5f, fs).magnitudDb(1000.0, fs), 1e-6)
        // Abajo del todo, paso bajo: los agudos caen mucho y los graves no.
        val bajo = Dsp.filtroMezcla(0f, fs)
        assertTrue(bajo.magnitudDb(3000.0, fs) < -20.0)
        assertTrue(bajo.magnitudDb(50.0, fs) > -1.0)
        // Arriba del todo, paso alto: al revés.
        val alto = Dsp.filtroMezcla(1f, fs)
        assertTrue(alto.magnitudDb(100.0, fs) < -20.0)
        assertTrue(alto.magnitudDb(12_000.0, fs) > -1.0)
    }

    @Test fun ondaPorBandas() {
        val fs = 11_025
        val graves = FloatArray(fs) { i -> sin(2 * PI * 60 * i / fs).toFloat() }
        val agudos = FloatArray(fs) { i -> sin(2 * PI * 4000 * i / fs).toFloat() }
        val bg = FormaDeOnda.bandas(graves, fs, 10)
        val ba = FormaDeOnda.bandas(agudos, fs, 10)
        assertEquals(10, bg.size)
        assertTrue(bg.graves[5] > bg.agudos[5] * 3)
        assertTrue(ba.agudos[5] > ba.graves[5] * 3)
        assertEquals(0, FormaDeOnda.bandas(FloatArray(0), fs, 0).size)
    }

    @Test fun curvasViajanYSeGuardan() {
        val curvas = EstiloTransicion.GRAVES.curvas().let { c -> c.con(c.filtro.conCurva(false, listOf(PuntoCurva(0f, 0.1f), PuntoCurva(1f, 0.5f)))) }
        assertEquals(curvas, CurvasRed.leer(CurvasRed.escribir(curvas)))
        assertNull(CurvasRed.leer("esto no es json"))
        assertNull(CurvasRed.leer(null))
        val t = Transicion(EstiloTransicion.PERSONALIZADA, 8, salidaMs = 100_000, duracionMs = 18_000, curvas = curvas)
        val json = ContratoRed.json
        assertEquals(t, json.decodeFromString(TransicionRed.serializer(), json.encodeToString(TransicionRed.serializer(), TransicionRed.de("a", "b", t))).aDominio())
    }
}
