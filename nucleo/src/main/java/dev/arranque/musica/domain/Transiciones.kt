package dev.arranque.musica.domain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Estilos de paso de una canción a otra, como los «presets» del editor de Spotify. Cada uno es una combinación de
 * curvas de volumen, graves y filtro; al tocar un carril a mano el estilo pasa a ser PERSONALIZADA.
 */
enum class EstiloTransicion(val etiqueta: String, val descripcion: String) {
    FUNDIDO("Fundido", "La siguiente entra mientras la anterior se apaga"),
    GRAVES("Cambio de graves", "La siguiente entra sin graves y a mitad de la mezcla se cambian de una a otra, como hacen los DJ"),
    SUBIDA("Subida", "La que se va pierde los graves poco a poco (paso alto) mientras entra la otra"),
    CORTE("Corte", "Sin mezcla: pasa directamente a la siguiente"),
    PERSONALIZADA("Personalizada", "Ajustada carril a carril");

    /** Si sale en la fila de estilos (PERSONALIZADA solo aparece cuando ya lo es). */
    val esPreset: Boolean get() = this != PERSONALIZADA

    /** Las curvas del estilo. El corte no mezcla; PERSONALIZADA sin curvas propias usa las del fundido. */
    fun curvas(): CurvasMezcla = when (this) {
        GRAVES -> CurvasMezcla(PresetCarril.VOL_ENTRAR_Y_SALIR.carril(), PresetCarril.GRAVES_CENTRO.carril(), PresetCarril.FILTRO_NINGUNO.carril())
        SUBIDA -> CurvasMezcla(PresetCarril.VOL_ENTRAR_Y_CORTAR.carril(), PresetCarril.GRAVES_NINGUNO.carril(), PresetCarril.FILTRO_PASO_ALTO_SALE.carril())
        else -> CurvasMezcla(PresetCarril.VOL_SUAVE.carril(), PresetCarril.GRAVES_NINGUNO.carril(), PresetCarril.FILTRO_NINGUNO.carril())
    }
}

/** Un punto de una curva de la mezcla: `t` de 0 (empieza la mezcla) a 1 (acaba), `v` de 0 a 1. */
data class PuntoCurva(val t: Float, val v: Float)

/** Carriles del editor de mezcla y su valor neutro (sin efecto). */
enum class Carril(val etiqueta: String, val neutro: Float) {
    /** 1 = volumen entero, 0 = silencio. */
    VOLUMEN("Volumen", 1f),
    /** 1 = graves enteros, 0 = graves quitados (estante en 180 Hz a −30 dB). */
    GRAVES("EQ de graves", 1f),
    /** 0,5 = sin filtro; por debajo, paso bajo (más grave cuanto más abajo); por encima, paso alto. */
    FILTRO("Filtro", 0.5f),
}

/** Curvas ya hechas de cada carril: la que se va (`sale`) y la que entra (`entra`). */
enum class PresetCarril(val carril: Carril, val etiqueta: String, val sale: List<PuntoCurva>, val entra: List<PuntoCurva>) {
    VOL_SUAVE(Carril.VOLUMEN, "Fundido suave", potenciaConstante(salida = true), potenciaConstante(salida = false)),
    VOL_SOLAPAR(Carril.VOLUMEN, "Solapar", plano(1f), plano(1f)),
    VOL_ENTRAR_Y_SALIR(Carril.VOLUMEN, "Entrar y salir", puntos(0f to 1f, 0.5f to 1f, 0.75f to 0.71f, 1f to 0f), puntos(0f to 0f, 0.25f to 0.71f, 0.5f to 1f, 1f to 1f)),
    VOL_ENTRAR_Y_CORTAR(Carril.VOLUMEN, "Entrar y cortar", plano(1f), puntos(0f to 0f, 0.5f to 0.71f, 1f to 1f)),

    GRAVES_NINGUNO(Carril.GRAVES, "Ninguno", plano(1f), plano(1f)),
    GRAVES_CENTRO(Carril.GRAVES, "Cambio de graves en el centro", escalon(0.5f, desde = 1f, hasta = 0f), escalon(0.5f, desde = 0f, hasta = 1f)),
    GRAVES_PRINCIPIO(Carril.GRAVES, "Cambio de graves al principio", escalon(0.2f, desde = 1f, hasta = 0f), escalon(0.2f, desde = 0f, hasta = 1f)),
    GRAVES_FINAL(Carril.GRAVES, "Cambio de graves al final", escalon(0.8f, desde = 1f, hasta = 0f), escalon(0.8f, desde = 0f, hasta = 1f)),
    GRAVES_GRADUAL(Carril.GRAVES, "Cambio de graves poco a poco", puntos(0f to 1f, 1f to 0f), puntos(0f to 0f, 1f to 1f)),

    FILTRO_NINGUNO(Carril.FILTRO, "Ninguno", plano(0.5f), plano(0.5f)),
    FILTRO_PASO_BAJO_ENTRA(Carril.FILTRO, "Paso bajo al entrar", plano(0.5f), puntos(0f to 0.08f, 0.6f to 0.5f, 1f to 0.5f)),
    FILTRO_PASO_ALTO_SALE(Carril.FILTRO, "Paso alto al salir", puntos(0f to 0.5f, 0.4f to 0.5f, 1f to 0.92f), plano(0.5f)),
    FILTRO_PASO_BAJO_ENTRA_Y_SALE(Carril.FILTRO, "Paso bajo al entrar y al salir", puntos(0f to 0.5f, 0.4f to 0.5f, 1f to 0.08f), puntos(0f to 0.08f, 0.6f to 0.5f, 1f to 0.5f)),
    FILTRO_PASO_BAJO_ENTRA_PASO_ALTO_SALE(Carril.FILTRO, "Paso bajo al entrar, paso alto al salir", puntos(0f to 0.5f, 0.4f to 0.5f, 1f to 0.92f), puntos(0f to 0.08f, 0.6f to 0.5f, 1f to 0.5f));

    fun carril(): CarrilMezcla = CarrilMezcla(carril, this, sale, entra)

    companion object {
        fun de(carril: Carril): List<PresetCarril> = entries.filter { it.carril == carril }
    }
}

/** Un carril de una mezcla concreta: de qué preset viene (null = personalizado) y la curva de cada canción. */
data class CarrilMezcla(val carril: Carril, val preset: PresetCarril?, val sale: List<PuntoCurva>, val entra: List<PuntoCurva>) {
    fun saleEn(t: Float): Float = Curva.valor(sale, t, carril.neutro)
    fun entraEn(t: Float): Float = Curva.valor(entra, t, carril.neutro)

    /** Si hace algo (un carril de graves o filtro en su valor neutro no hace falta aplicarlo). */
    val usado: Boolean get() = (sale + entra).any { abs(it.v - carril.neutro) > 0.01f }

    /** El mismo carril con la curva de una canción cambiada; deja de ser de un preset. */
    fun conCurva(deLaQueSale: Boolean, puntos: List<PuntoCurva>): CarrilMezcla {
        val p = Curva.ordenar(puntos)
        return if (deLaQueSale) copy(preset = null, sale = p) else copy(preset = null, entra = p)
    }
}

/** Las tres curvas de una mezcla. */
data class CurvasMezcla(val volumen: CarrilMezcla, val graves: CarrilMezcla, val filtro: CarrilMezcla) {
    fun de(c: Carril): CarrilMezcla = when (c) { Carril.VOLUMEN -> volumen; Carril.GRAVES -> graves; Carril.FILTRO -> filtro }
    fun con(nuevo: CarrilMezcla): CurvasMezcla = when (nuevo.carril) {
        Carril.VOLUMEN -> copy(volumen = nuevo); Carril.GRAVES -> copy(graves = nuevo); Carril.FILTRO -> copy(filtro = nuevo)
    }

    companion object {
        /** Lo que se quitan los graves con el carril a 0 (estante en 180 Hz). */
        const val GRAVES_MIN_DB = -30f
        /** Ganancia del estante de graves para un valor del carril. */
        fun gravesDb(v: Float): Float = GRAVES_MIN_DB * (1f - v.coerceIn(0f, 1f))
    }
}

/** Curvas por puntos: entre dos puntos, en línea recta; dos puntos en el mismo `t` hacen un escalón. */
object Curva {
    fun valor(puntos: List<PuntoCurva>, t: Float, siVacia: Float): Float {
        if (puntos.isEmpty()) return siVacia
        if (t <= puntos.first().t) return puntos.first().v
        if (t >= puntos.last().t) return puntos.last().v
        for (i in 0 until puntos.lastIndex) {
            val a = puntos[i]; val b = puntos[i + 1]
            if (t < a.t || t >= b.t) continue
            val ancho = b.t - a.t
            if (ancho < 1e-6f) continue
            return a.v + (b.v - a.v) * (t - a.t) / ancho
        }
        return puntos.last().v
    }

    /** Puntos dentro de 0..1 y ordenados por `t` (los del mismo `t` conservan su orden: así se mantiene un escalón). */
    fun ordenar(puntos: List<PuntoCurva>): List<PuntoCurva> =
        puntos.map { PuntoCurva(it.t.coerceIn(0f, 1f), it.v.coerceIn(0f, 1f)) }.sortedBy { it.t }
}

/**
 * Cómo se pasa de una canción concreta a otra concreta. `segundos` no cuenta en el corte; `duracionMs`, si está, es la
 * duración exacta (para cuadrarla en compases).
 * Puntos elegidos en el editor de mezcla: `salidaMs` es dónde empieza a irse la primera (null = al final, justo para que
 * la mezcla acabe con ella) y `entradaMs`, desde dónde entra la segunda (null = desde el principio).
 * `curvas`: las de cada carril elegidas a mano; null = las del estilo.
 */
data class Transicion(
    val estilo: EstiloTransicion,
    val segundos: Int,
    val salidaMs: Long? = null,
    val entradaMs: Long? = null,
    val duracionMs: Long? = null,
    val curvas: CurvasMezcla? = null,
) {
    /** Cuánto se solapan las dos canciones, en ms (0 en el corte). */
    val solapeMs: Long get() = if (estilo == EstiloTransicion.CORTE) 0L else (duracionMs ?: (segundos * 1000L)).coerceIn(MIN_SEG * 1000L, MAX_SEG * 1000L)

    /** Tiene algún punto elegido a mano (si no, la mezcla va al final de una y al principio de la otra). */
    val conPuntos: Boolean get() = salidaMs != null || entradaMs != null

    /** Las curvas con que suena: las elegidas o las del estilo. */
    fun curvasEfectivas(): CurvasMezcla = curvas ?: estilo.curvas()

    /**
     * Dónde empieza la transición en la canción que se va, que acaba en `finMs`. El punto elegido nunca deja la mezcla
     * a medias: como tarde, empieza a tiempo de terminar con la canción.
     */
    fun inicioEn(finMs: Long): Long {
        val ultimo = (finMs - solapeMs).coerceAtLeast(0L)
        return salidaMs?.coerceIn(0L, ultimo) ?: ultimo
    }

    /** Desde dónde entra la siguiente, que dura `duracionMs` (nunca tan tarde que no dé para la mezcla). */
    fun entradaEn(duracionMs: Long): Long {
        val e = entradaMs ?: return 0L
        if (duracionMs <= 0L) return e.coerceAtLeast(0L)
        return e.coerceIn(0L, (duracionMs - solapeMs - 1000L).coerceAtLeast(0L))
    }

    companion object {
        const val MIN_SEG = 2
        const val MAX_SEG = 32

        /** Lo que dura un compás de 4 tiempos a `bpm` pulsos por minuto. */
        fun compasMs(bpm: Float): Long = (4 * 60_000f / bpm).toLong()
    }
}

// Curvas de los presets. Funciones de fichero (no del companion): los valores del enum se crean antes que su companion.
private fun puntos(vararg p: Pair<Float, Float>): List<PuntoCurva> = p.map { PuntoCurva(it.first, it.second) }
private fun plano(v: Float): List<PuntoCurva> = listOf(PuntoCurva(0f, v), PuntoCurva(1f, v))
private fun escalon(t: Float, desde: Float, hasta: Float): List<PuntoCurva> =
    listOf(PuntoCurva(0f, desde), PuntoCurva(t, desde), PuntoCurva(t, hasta), PuntoCurva(1f, hasta))
/** Fundido de potencia constante (como [CurvaFundido]) en 9 puntos. */
private fun potenciaConstante(salida: Boolean): List<PuntoCurva> = (0..8).map { i ->
    val t = i / 8f
    PuntoCurva(t, if (salida) cos(t * PI / 2).toFloat() else sin(t * PI / 2).toFloat())
}
