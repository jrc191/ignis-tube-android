package dev.arranque.musica.domain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Igualar el volumen de las canciones con el ReplayGain que traiga cada archivo. */
enum class Normalizacion(val etiqueta: String) { NO("Apagada"), PISTA("Por canción"), ALBUM("Por álbum") }

enum class TipoBanda(val etiqueta: String) { PICO("Pico"), ESTANTE_GRAVE("Estante grave"), ESTANTE_AGUDO("Estante agudo") }

/** Una banda del ecualizador paramétrico: frecuencia central, ganancia, factor Q y forma del filtro. */
data class BandaParam(val hz: Int, val db: Float = 0f, val q: Float = 1.41f, val tipo: TipoBanda = TipoBanda.PICO)

class PresetUsuario(val nombre: String, val bandas: List<BandaParam>, val preampDb: Float)

/** Por dónde sale el sonido, para el ecualizador por salida. */
enum class TipoSalida(val etiqueta: String) {
    ALTAVOZ("Altavoz del móvil"), CABLE("Auriculares con cable"), BLUETOOTH("Bluetooth"), USB("USB"),
}

/** La parte del sonido que cambia con la salida: ecualizador, preamplificación, balance, mono y efectos. */
data class PerfilEq(
    val activo: Boolean, val bandas: List<BandaParam>, val preampDb: Float, val preampAuto: Boolean,
    val balance: Float, val mono: Boolean, val preset: String,
    val graves: Float = 0f, val espacio: Float = 0f, val crossfeed: Boolean = false,
)

/**
 * Todo lo que se puede ajustar del sonido: ecualizador paramétrico (hasta 12 bandas), preamplificación,
 * balance, mono y limitador. Se aplica en el propio reproductor, así que funciona igual en cualquier móvil.
 */
data class AjustesAudio(
    val activo: Boolean = false,
    val bandas: List<BandaParam> = PresetsEq.bandasBase(),
    val preampDb: Float = 0f,
    /** Baja sola el volumen lo que suban las bandas, para que el sonido no sature. */
    val preampAuto: Boolean = true,
    /** -1 = solo izquierda, 0 = centro, 1 = solo derecha. */
    val balance: Float = 0f,
    val mono: Boolean = false,
    val limitador: Boolean = true,
    val preset: String = PresetsEq.PLANO,
    val presetsUsuario: List<PresetUsuario> = emptyList(),
    val normalizacion: Normalizacion = Normalizacion.NO,
    /** Segundos que se solapan dos canciones al mezclarlas (0 = sin fundido, gapless). */
    val fundidoSeg: Int = 0,
    val saltarSilencios: Boolean = false,
    /** Android 14+: audio sin tocar hasta un DAC USB (experimental). */
    val bitPerfectUsb: Boolean = false,
    /** Los archivos de más de 16 bits se procesan y salen sin bajarlos a 16 (el aparato puede hacerlo después). */
    val altaResolucion: Boolean = true,
    /** El temporizador de apagado baja el volumen el último medio minuto. */
    val apagadoSuave: Boolean = true,
    /** Pistas de 20 min o más: se retoman por donde se dejaron. */
    val recordarPosicion: Boolean = true,
    /** Pasa a la siguiente canción (o empieza la mezcla) donde deja de sonar, sin esperar al silencio del final. */
    val quitarSilencioFinal: Boolean = false,
    /** En las mezclas, iguala el tempo de las dos canciones mientras suenan juntas (ver [IgualarTempo]). */
    val igualarTempo: Boolean = true,
    /** Cada salida (altavoz, cable, Bluetooth, USB) recuerda su propio ecualizador y cambia sola al conectar otra. */
    val eqPorSalida: Boolean = false,
    /** Ecualizador guardado de cada salida (el de la actual es el que está arriba, en uso). */
    val perfilesSalida: Map<TipoSalida, PerfilEq> = emptyMap(),
    /** Salida por la que suena ahora. */
    val salidaActual: TipoSalida = TipoSalida.ALTAVOZ,
    /** Refuerzo de graves (dB, 0 a [Efectos.MAX_GRAVES]): estante bajo en ~100 Hz, independiente del ecualizador. */
    val graves: Float = 0f,
    /** Espacializador: ensanchado estéreo (0 = como viene, 1 = lo más abierto). */
    val espacio: Float = 0f,
    /** Cruce de canales para auriculares: algo de cada lado pasa al otro, como al escuchar con altavoces. */
    val crossfeed: Boolean = false,
) {
    /** El ecualizador en uso, para guardarlo con su salida. */
    fun perfil(): PerfilEq = PerfilEq(activo, bandas, preampDb, preampAuto, balance, mono, preset, graves, espacio, crossfeed)

    fun conPerfil(p: PerfilEq): AjustesAudio =
        copy(activo = p.activo, bandas = p.bandas, preampDb = p.preampDb, preampAuto = p.preampAuto, balance = p.balance, mono = p.mono, preset = p.preset,
            graves = p.graves, espacio = p.espacio, crossfeed = p.crossfeed)

    /**
     * El sonido pasa a salir por `nueva`. Con el ecualizador por salida, el de la salida anterior se guarda con ella y
     * se pone el de la nueva; si la nueva aún no tiene uno propio, empieza con el que había.
     */
    fun cambiarSalida(nueva: TipoSalida): AjustesAudio {
        if (nueva == salidaActual) return this
        if (!eqPorSalida) return copy(salidaActual = nueva)
        val guardados = perfilesSalida + (salidaActual to perfil())
        return conPerfil(guardados[nueva] ?: perfil()).copy(perfilesSalida = guardados, salidaActual = nueva)
    }

    /** Preamplificación realmente aplicada (la elegida menos el margen que pide el ecualizador, si es automática). */
    val preampEfectivoDb: Float get() = preampDb - if (preampAuto) max(0.0, Dsp.picoDb(bandas)).toFloat() else 0f
}

/** Límites y cálculos de los efectos rápidos (graves, espacio y crossfeed). */
object Efectos {
    const val MAX_GRAVES = 12f
    const val GRAVES_HZ = 100
    /** Cuánto se abre la parte lateral (S) del estéreo con el espacio al máximo. */
    const val ANCHO_MAX = 1.5
    /** Nivel con el que el crossfeed pasa cada canal al otro (≈ -10 dB) y su corte (Hz). */
    const val CRUCE = 0.32
    const val CRUCE_HZ = 700.0

    /** Margen que se resta para que el refuerzo de graves no sature: la mitad de lo que sube. */
    fun margenGravesDb(graves: Float): Float = -graves.coerceIn(0f, MAX_GRAVES) / 2f

    /**
     * Ensanchado estéreo por medio/lateral: el lateral se multiplica y el total se compensa para no subir el nivel.
     * Devuelve el par (izquierda, derecha).
     */
    fun ensanchar(l: Double, r: Double, espacio: Float): Pair<Double, Double> {
        val m = (l + r) * 0.5
        val s = (l - r) * 0.5 * (1.0 + espacio.coerceIn(0f, 1f) * ANCHO_MAX)
        val k = 1.0 / (1.0 + espacio.coerceIn(0f, 1f) * 0.35)
        return (m + s) * k to (m - s) * k
    }
}

object PresetsEq {
    const val PERSONALIZADO = "Personalizado"
    const val PLANO = "Plano"
    const val MAX_BANDAS = 12
    const val MAX_DB = 15f
    val frecuenciasBase = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)

    /** Curvas de ecualizador por frecuencia (Hz → dB), válidas para cualquier número de bandas. */
    val curvas: Map<String, List<Pair<Int, Float>>> = linkedMapOf(
        PLANO to listOf(60 to 0f, 16000 to 0f),
        "Graves" to listOf(60 to 6f, 250 to 4f, 1000 to 0f, 16000 to 0f),
        "Agudos" to listOf(60 to 0f, 2000 to 0f, 8000 to 4f, 16000 to 6f),
        "Voz" to listOf(60 to -3f, 300 to 0f, 1000 to 3f, 3000 to 4f, 8000 to 0f, 16000 to -2f),
        "Rock" to listOf(60 to 5f, 250 to 3f, 1000 to -2f, 4000 to 3f, 16000 to 5f),
        "Pop" to listOf(60 to -1f, 250 to 2f, 1000 to 4f, 4000 to 2f, 16000 to -1f),
        "Jazz" to listOf(60 to 3f, 250 to 2f, 1000 to -2f, 4000 to 2f, 16000 to 4f),
        "Clásica" to listOf(60 to 4f, 250 to 3f, 1000 to -1f, 4000 to 3f, 16000 to 4f),
        "Electrónica" to listOf(60 to 6f, 250 to 3f, 1000 to 0f, 4000 to 2f, 16000 to 5f),
    )
    val nombres: List<String> get() = curvas.keys.toList()

    fun bandasBase(): List<BandaParam> = frecuenciasBase.map { BandaParam(it) }

    /** Bandas del preset elegido, sobre las frecuencias estándar. */
    fun bandasDe(nombre: String): List<BandaParam> = frecuenciasBase.map { BandaParam(it, dbEn(nombre, it)) }

    /** Ganancia en dB de la curva en `hz`, interpolando en escala logarítmica. */
    fun dbEn(nombre: String, hz: Int): Float {
        val c = curvas[nombre] ?: return 0f
        if (hz <= c.first().first) return c.first().second
        if (hz >= c.last().first) return c.last().second
        for (i in 0 until c.size - 1) {
            val (f0, g0) = c[i]
            val (f1, g1) = c[i + 1]
            if (hz in f0..f1) {
                val t = (Math.log(hz.toDouble() / f0) / Math.log(f1.toDouble() / f0)).toFloat()
                return g0 + (g1 - g0) * t
            }
        }
        return 0f
    }
}

/** Filtro biquad normalizado (a0 = 1). */
class CoefBiquad(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double) {
    /** Ganancia en dB a la frecuencia `hz`. */
    fun magnitudDb(hz: Double, fs: Double): Double {
        val w = 2 * PI * hz / fs
        val c1 = cos(w); val s1 = sin(w); val c2 = cos(2 * w); val s2 = sin(2 * w)
        val nr = b0 + b1 * c1 + b2 * c2; val ni = -(b1 * s1 + b2 * s2)
        val dr = 1 + a1 * c1 + a2 * c2; val di = -(a1 * s1 + a2 * s2)
        val num = nr * nr + ni * ni
        val den = dr * dr + di * di
        return 10 * log10(num / den.coerceAtLeast(1e-30))
    }
}

/** Matemática de los filtros (fórmulas del «Audio EQ Cookbook» de Robert Bristow-Johnson). */
object Dsp {
    val IDENTIDAD = CoefBiquad(1.0, 0.0, 0.0, 0.0, 0.0)

    fun coeficientes(b: BandaParam, fs: Double): CoefBiquad {
        if (abs(b.db) < 0.01f) return IDENTIDAD
        val f = b.hz.toDouble().coerceIn(10.0, fs * 0.45)
        val a = 10.0.pow(b.db / 40.0)
        val w0 = 2 * PI * f / fs
        val cs = cos(w0); val sn = sin(w0)
        val q = b.q.toDouble().coerceIn(0.1, 20.0)
        val alfa = sn / (2 * q)
        val b0: Double; val b1: Double; val b2: Double; val a0: Double; val a1: Double; val a2: Double
        when (b.tipo) {
            TipoBanda.PICO -> {
                b0 = 1 + alfa * a; b1 = -2 * cs; b2 = 1 - alfa * a
                a0 = 1 + alfa / a; a1 = -2 * cs; a2 = 1 - alfa / a
            }
            TipoBanda.ESTANTE_GRAVE -> {
                val r = 2 * sqrt(a) * alfa
                b0 = a * ((a + 1) - (a - 1) * cs + r); b1 = 2 * a * ((a - 1) - (a + 1) * cs); b2 = a * ((a + 1) - (a - 1) * cs - r)
                a0 = (a + 1) + (a - 1) * cs + r; a1 = -2 * ((a - 1) + (a + 1) * cs); a2 = (a + 1) + (a - 1) * cs - r
            }
            TipoBanda.ESTANTE_AGUDO -> {
                val r = 2 * sqrt(a) * alfa
                b0 = a * ((a + 1) + (a - 1) * cs + r); b1 = -2 * a * ((a - 1) + (a + 1) * cs); b2 = a * ((a + 1) + (a - 1) * cs - r)
                a0 = (a + 1) - (a - 1) * cs + r; a1 = 2 * ((a - 1) - (a + 1) * cs); a2 = (a + 1) - (a - 1) * cs - r
            }
        }
        return CoefBiquad(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }

    /**
     * Filtro del carril «Filtro» de la mezcla para un valor de 0 a 1: 0,5 = ninguno; hacia 0, paso bajo que baja hasta
     * 150 Hz; hacia 1, paso alto que sube hasta 3 kHz. Algo resonante (Q 0,9), como los filtros de los mezcladores.
     */
    fun filtroMezcla(v: Float, fs: Double): CoefBiquad {
        val d = (v.coerceIn(0f, 1f) - 0.5f) / 0.5f
        if (abs(d) < 0.02f) return IDENTIDAD
        return if (d < 0f) pasoBajo(20_000.0 * (150.0 / 20_000.0).pow(-d.toDouble()), fs)
        else pasoAlto(20.0 * (3000.0 / 20.0).pow(d.toDouble()), fs)
    }

    fun pasoBajo(hz: Double, fs: Double, q: Double = 0.9): CoefBiquad {
        val w0 = 2 * PI * hz.coerceIn(10.0, fs * 0.45) / fs
        val cs = cos(w0); val alfa = sin(w0) / (2 * q)
        val a0 = 1 + alfa
        return CoefBiquad((1 - cs) / 2 / a0, (1 - cs) / a0, (1 - cs) / 2 / a0, -2 * cs / a0, (1 - alfa) / a0)
    }

    fun pasoAlto(hz: Double, fs: Double, q: Double = 0.9): CoefBiquad {
        val w0 = 2 * PI * hz.coerceIn(10.0, fs * 0.45) / fs
        val cs = cos(w0); val alfa = sin(w0) / (2 * q)
        val a0 = 1 + alfa
        return CoefBiquad((1 + cs) / 2 / a0, -(1 + cs) / a0, (1 + cs) / 2 / a0, -2 * cs / a0, (1 - alfa) / a0)
    }

    /** Respuesta total (suma en dB de todas las bandas) a `hz`. */
    fun respuestaDb(bandas: List<BandaParam>, hz: Double, fs: Double = 48000.0): Double =
        bandas.sumOf { coeficientes(it, fs).magnitudDb(hz, fs) }

    /** Punto más alto de la curva en dB (para calcular el margen del preamplificador). */
    fun picoDb(bandas: List<BandaParam>): Double {
        if (bandas.none { abs(it.db) >= 0.01f }) return 0.0
        val coefs = bandas.map { coeficientes(it, 48000.0) }
        var pico = -100.0
        var f = 20.0
        while (f <= 20000.0) { pico = max(pico, coefs.sumOf { it.magnitudDb(f, 48000.0) }); f *= 1.06 }
        return pico
    }
}
