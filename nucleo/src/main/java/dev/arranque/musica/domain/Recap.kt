package dev.arranque.musica.domain

import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/**
 * Una fila del historial por días: lo escuchado de una canción en un día y una hora concretos. `ultima`: cuándo sonó la
 * canción por última vez (ms desde 1970; 0 si no se sabe), para ordenar las de la misma hora.
 */
class FilaHistorial(val cancionId: String, val dia: Long, val hora: Int, val veces: Int, val ms: Long, val ultima: Long = 0)

/** Tramo de días (en días desde 1970, ambos incluidos) que resume un recap. */
data class Rango(val desde: Long, val hasta: Long, val titulo: String, val textoAnterior: String = "que en el tramo anterior") {
    val dias: Long get() = hasta - desde + 1
    /** El tramo de la misma duración justo antes (para comparar). */
    fun anterior(): Rango = Rango(desde - dias, desde - 1, "")

    companion object {
        fun anio(anio: Int, hoy: LocalDate = LocalDate.now()): Rango {
            val fin = minOf(LocalDate.of(anio, 12, 31), hoy)
            return Rango(LocalDate.of(anio, 1, 1).toEpochDay(), fin.toEpochDay(), "Tu $anio en música", "que en ${anio - 1}")
        }
        fun mes(ym: YearMonth, hoy: LocalDate = LocalDate.now()): Rango {
            val fin = minOf(ym.atEndOfMonth(), hoy)
            return Rango(ym.atDay(1).toEpochDay(), fin.toEpochDay(), "Tu ${nombreMes(ym.monthValue)} de ${ym.year}", "que el mes anterior")
        }
        fun ultimosDias(dias: Int, hoy: LocalDate = LocalDate.now()): Rango =
            Rango(hoy.toEpochDay() - dias + 1, hoy.toEpochDay(), "Últimos $dias días", "que los $dias días anteriores")
    }
}

/** Personalidad de oyente: se elige con reglas sencillas a partir de cuándo y cómo escuchas. */
enum class Personalidad(val titulo: String, val texto: String) {
    NOCTAMBULO("Noctámbulo", "Tu música suena cuando los demás duermen: buena parte la escuchas entre las 22:00 y las 4:00."),
    MADRUGADOR("Madrugador", "Empiezas el día con música: escuchas mucho entre las 6:00 y las 10:00."),
    FIN_DE_SEMANA("De fin de semana", "Sábado y domingo son lo tuyo: ahí se concentra tu escucha."),
    FIEL("Fiel", "Pocos artistas, muchas horas: tus favoritos se llevan casi todo tu tiempo."),
    EXPLORADOR("Explorador", "Saltas de artista en artista: tu tiempo está muy repartido."),
    REPETIDOR("En bucle", "Cuando una canción te gusta, la pones una y otra vez."),
    CONSTANTE("Constante", "Escuchas música casi todos los días, pase lo que pase."),
    ECLECTICO("Ecléctico", "Un poco de todo, a cualquier hora: no hay quien te encasille."),
}

class PuestoCancion(val cancion: Cancion, val veces: Int, val ms: Long)

/** Un mes de la carrera de artistas: tiempo acumulado hasta ese mes de los artistas que compiten. */
class MesCarrera(val mes: YearMonth, val acumulado: List<Pair<String, Long>>)

/** Todo lo que cuenta un recap (y las secciones ampliadas de Estadísticas). Calculado solo con datos del móvil. */
class Recap(
    val rango: Rango,
    val totalMs: Long = 0,
    val reproducciones: Int = 0,
    /** Tiempo del tramo anterior de la misma duración (para el «+20 %»); -1 si el historial no lo cubre entero (la comparación engañaría). */
    val totalAnteriorMs: Long = -1,
    val cancionesDistintas: Int = 0,
    val artistasDistintos: Int = 0,
    val topCanciones: List<PuestoCancion> = emptyList(),
    val topArtistas: List<Pair<String, Long>> = emptyList(),
    val topAlbumes: List<Triple<String, String, Long>> = emptyList(),
    val portadaAlbum: Map<String, String> = emptyMap(),
    val topGeneros: List<Pair<String, Long>> = emptyList(),
    /** Año «medio» de lo que escuchas, ponderado por tiempo; 0 si las canciones no tienen año. */
    val anioMusical: Int = 0,
    val decadas: List<Pair<Int, Long>> = emptyList(),
    val msPorHora: LongArray = LongArray(24),
    /** Lunes = 0 … domingo = 6. */
    val msPorDiaSemana: LongArray = LongArray(7),
    /** 7 × 24: [díaSemana * 24 + hora]. */
    val mapaCalor: LongArray = LongArray(7 * 24),
    val porMes: List<Pair<YearMonth, Long>> = emptyList(),
    val carrera: List<MesCarrera> = emptyList(),
    val diaRecord: Pair<LocalDate, Long>? = null,
    val diasActivos: Int = 0,
    val rachaMax: Int = 0,
    /** Artistas que escuchaste por primera vez en este tramo (según el historial por días). */
    val descubrimientos: List<Pair<String, Long>> = emptyList(),
    val msSinPerdida: Long = 0,
    val msDsd: Long = 0,
    val personalidad: Personalidad = Personalidad.ECLECTICO,
    /** Primer día con historial por días (para avisar de que el recap puede estar incompleto). */
    val primerDiaHistorial: Long = -1,
    /** Tiempo de cada día del tramo, en orden (para el anillo de días); como mucho 366 días. */
    val msPorDiaTramo: LongArray = LongArray(0),
    /** De cada descubrimiento: el día de su primera escucha y la canción con la que empezó. */
    val primerEncuentro: Map<String, Pair<LocalDate, Cancion?>> = emptyMap(),
    /** La canción más antigua (por año) que sonó en el tramo. */
    val cancionMasAntigua: Cancion? = null,
    /** Tiempo por formato (FLAC, MP3, DSD…), de más a menos. */
    val msPorFormato: List<Pair<String, Long>> = emptyList(),
) {
    val vacio: Boolean get() = totalMs <= 0
    val minutos: Long get() = totalMs / 60_000
    /** El tramo empieza antes de que existiera el historial por días. */
    val incompleto: Boolean get() = primerDiaHistorial < 0 || primerDiaHistorial > rango.desde
    val horaPico: Int get() = msPorHora.indices.maxByOrNull { msPorHora[it] } ?: 0
    val diaSemanaPico: Int get() = msPorDiaSemana.indices.maxByOrNull { msPorDiaSemana[it] } ?: 0
}

object CalculadoraRecap {
    /**
     * Calcula el recap de `rango` con todo el historial por días (`filas`) y la biblioteca (`porId`).
     * Se usa el historial completo para saber qué artistas son «descubrimientos» y para comparar con el tramo anterior.
     * Las canciones que ya no están en la biblioteca cuentan para el tiempo total pero no salen en los tops.
     */
    fun calcular(filas: List<FilaHistorial>, porId: Map<String, Cancion>, rango: Rango): Recap {
        val primerDia = filas.minOfOrNull { it.dia } ?: -1L
        val dentro = filas.filter { it.dia in rango.desde..rango.hasta }
        if (dentro.isEmpty() || dentro.sumOf { it.ms } <= 0) return Recap(rango, primerDiaHistorial = primerDia)

        val ant = rango.anterior()
        val totalAnterior = if (primerDia in 0..ant.desde) filas.filter { it.dia in ant.desde..ant.hasta }.sumOf { it.ms } else -1L

        // Por canción
        val vecesPor = HashMap<String, Int>()
        val msPor = HashMap<String, Long>()
        val msPorHora = LongArray(24)
        val msPorSemana = LongArray(7)
        val mapa = LongArray(7 * 24)
        val msPorDia = HashMap<Long, Long>()
        val msPorMes = HashMap<YearMonth, Long>()
        for (f in dentro) {
            vecesPor.merge(f.cancionId, f.veces, Int::plus)
            msPor.merge(f.cancionId, f.ms, Long::plus)
            val h = f.hora.coerceIn(0, 23)
            val fecha = LocalDate.ofEpochDay(f.dia)
            val ds = fecha.dayOfWeek.value - 1
            msPorHora[h] += f.ms
            msPorSemana[ds] += f.ms
            mapa[ds * 24 + h] += f.ms
            msPorDia.merge(f.dia, f.ms, Long::plus)
            msPorMes.merge(YearMonth.from(fecha), f.ms, Long::plus)
        }
        val total = msPor.values.sum()

        val conocidas = msPor.keys.mapNotNull { porId[it] }
        val topCanciones = conocidas.map { PuestoCancion(it, vecesPor[it.id] ?: 0, msPor[it.id] ?: 0) }
            .filter { it.veces > 0 }.sortedWith(compareByDescending<PuestoCancion> { it.veces }.thenByDescending { it.ms }).take(10)

        // Artistas (cada artista de una canción con varios suma el tiempo entero, como en el resumen de siempre)
        val msArtista = HashMap<String, Long>()
        val formas = HashMap<String, HashMap<String, Int>>()
        for (c in conocidas) for (a in c.artistas) {
            val k = Artistas.clave(a)
            if (k.isEmpty()) continue
            msArtista.merge(k, msPor[c.id] ?: 0, Long::plus)
            formas.getOrPut(k) { HashMap() }.merge(a, 1, Int::plus)
        }
        fun nombre(k: String) = Artistas.elegirNombre(formas.getValue(k))
        val topArtistas = msArtista.entries.sortedByDescending { it.value }.take(20).map { nombre(it.key) to it.value }

        // Álbumes (clave: álbum + primer artista, para no mezclar «Grandes éxitos» de gente distinta)
        val msAlbum = HashMap<Pair<String, String>, Long>()
        val portada = HashMap<String, String>()
        for (c in conocidas) {
            if (c.albumConocido == null) continue
            val k = c.album.trim() to (c.artistas.firstOrNull() ?: c.artista).trim()
            msAlbum.merge(k, msPor[c.id] ?: 0, Long::plus)
            portada.putIfAbsent(k.first + "\u0000" + k.second, c.uri)
        }
        val topAlbumes = msAlbum.entries.sortedByDescending { it.value }.take(5).map { Triple(it.key.first, it.key.second, it.value) }

        // Géneros: «Pop; Rock» reparte el tiempo; se agrupan sin distinguir mayúsculas.
        val msGenero = HashMap<String, Long>()
        val formaGenero = HashMap<String, String>()
        for (c in conocidas) {
            val partes = c.genero.split(';', '/', ',').map { it.trim() }.filter { it.isNotEmpty() && !it.all(Char::isDigit) }
            if (partes.isEmpty()) continue
            val cuota = (msPor[c.id] ?: 0) / partes.size
            for (g in partes) {
                val k = g.lowercase(Locale.ROOT)
                msGenero.merge(k, cuota, Long::plus)
                formaGenero.putIfAbsent(k, g.replaceFirstChar { it.titlecase(Locale.ROOT) })
            }
        }
        val topGeneros = msGenero.entries.sortedByDescending { it.value }.take(8).map { formaGenero.getValue(it.key) to it.value }

        // Año musical y décadas (solo canciones con un año razonable)
        val actual = LocalDate.now().year + 1
        var sumaAnio = 0.0
        var msConAnio = 0L
        val msDecada = HashMap<Int, Long>()
        for (c in conocidas) if (c.anio in 1900..actual) {
            val t = msPor[c.id] ?: 0
            sumaAnio += c.anio.toDouble() * t
            msConAnio += t
            msDecada.merge(c.anio / 10 * 10, t, Long::plus)
        }
        val anioMusical = if (msConAnio > 0) Math.round(sumaAnio / msConAnio).toInt() else 0
        val decadas = msDecada.entries.sortedByDescending { it.value }.map { it.key to it.value }

        // Días: récord, activos y racha más larga
        val record = msPorDia.maxByOrNull { it.value }?.let { LocalDate.ofEpochDay(it.key) to it.value }
        val activos = msPorDia.keys.sorted()
        var racha = 0
        var mejor = 0
        var previo = Long.MIN_VALUE
        for (d in activos) { racha = if (d == previo + 1) racha + 1 else 1; mejor = maxOf(mejor, racha); previo = d }

        // Meses del tramo (todos, aunque alguno esté vacío) y carrera de artistas mes a mes
        val meses = ArrayList<YearMonth>()
        var m = YearMonth.from(LocalDate.ofEpochDay(rango.desde))
        val ultimoMes = YearMonth.from(LocalDate.ofEpochDay(rango.hasta))
        while (!m.isAfter(ultimoMes)) { meses += m; m = m.plusMonths(1) }
        val porMes = meses.map { it to (msPorMes[it] ?: 0L) }
        val carrera = carreraArtistas(dentro, porId, meses, topArtistas.take(5).map { Artistas.clave(it.first) }.toSet(), ::nombre)

        // Descubrimientos: artistas cuyo primer día en todo el historial cae dentro del tramo
        val primerDiaArtista = HashMap<String, Long>()
        for (f in filas) {
            val c = porId[f.cancionId] ?: continue
            for (a in c.artistas) primerDiaArtista.merge(Artistas.clave(a), f.dia) { x, y -> minOf(x, y) }
        }
        val descubiertos = if (primerDia < rango.desde) msArtista.entries
            .filter { (primerDiaArtista[it.key] ?: Long.MIN_VALUE) >= rango.desde }
            .sortedByDescending { it.value }.take(5) else emptyList()
        val descubrimientos = descubiertos.map { nombre(it.key) to it.value }
        // Canción «puerta de entrada»: la que más sonó el primer día que apareció el artista.
        val claves = descubiertos.map { it.key }.toSet()
        val puerta = HashMap<String, Pair<String, Long>>()
        if (claves.isNotEmpty()) for (f in dentro) {
            val c = porId[f.cancionId] ?: continue
            for (a in c.artistas) {
                val k = Artistas.clave(a)
                if (k !in claves || f.dia != primerDiaArtista[k]) continue
                if ((puerta[k]?.second ?: -1L) < f.ms) puerta[k] = c.id to f.ms
            }
        }
        val primerEncuentro = descubiertos.associate { e ->
            nombre(e.key) to (LocalDate.ofEpochDay(primerDiaArtista.getValue(e.key)) to puerta[e.key]?.first?.let { porId[it] })
        }

        val masAntigua = conocidas.filter { it.anio in 1900..actual }.minWithOrNull(compareBy<Cancion> { it.anio }.thenByDescending { msPor[it.id] ?: 0 })
        val msFormato = HashMap<String, Long>()
        for (c in conocidas) msFormato.merge(c.etiquetaFormato, msPor[c.id] ?: 0, Long::plus)
        val porFormato = msFormato.entries.filter { it.value > 0 }.sortedByDescending { it.value }.map { it.key to it.value }
        val dias = rango.dias.coerceIn(1, 366).toInt()
        val porDiaTramo = LongArray(dias) { msPorDia[rango.desde + it] ?: 0L }

        val msSinPerdida = conocidas.filter { it.sinPerdida }.sumOf { msPor[it.id] ?: 0 }
        val msDsd = conocidas.filter { it.esDsd }.sumOf { msPor[it.id] ?: 0 }

        val reproducciones = vecesPor.values.sum()
        val personalidad = elegirPersonalidad(
            total, msPorHora, msPorSemana, topArtistas, reproducciones, vecesPor.size, activos.size, rango.dias,
        )

        return Recap(
            rango = rango, totalMs = total, reproducciones = reproducciones, totalAnteriorMs = totalAnterior,
            cancionesDistintas = vecesPor.size, artistasDistintos = msArtista.size,
            topCanciones = topCanciones, topArtistas = topArtistas, topAlbumes = topAlbumes,
            portadaAlbum = portada, topGeneros = topGeneros, anioMusical = anioMusical, decadas = decadas,
            msPorHora = msPorHora, msPorDiaSemana = msPorSemana, mapaCalor = mapa, porMes = porMes, carrera = carrera,
            diaRecord = record, diasActivos = activos.size, rachaMax = mejor, descubrimientos = descubrimientos,
            msSinPerdida = msSinPerdida, msDsd = msDsd, personalidad = personalidad, primerDiaHistorial = primerDia,
            msPorDiaTramo = porDiaTramo, primerEncuentro = primerEncuentro, cancionMasAntigua = masAntigua, msPorFormato = porFormato,
        )
    }

    /** Tiempo acumulado mes a mes de los artistas que acaban en lo más alto (como una carrera). */
    private fun carreraArtistas(
        dentro: List<FilaHistorial>, porId: Map<String, Cancion>, meses: List<YearMonth>, claves: Set<String>, nombre: (String) -> String,
    ): List<MesCarrera> {
        if (claves.isEmpty() || meses.size < 2) return emptyList()
        val porMes = HashMap<YearMonth, HashMap<String, Long>>()
        for (f in dentro) {
            val c = porId[f.cancionId] ?: continue
            val mes = YearMonth.from(LocalDate.ofEpochDay(f.dia))
            for (a in c.artistas) {
                val k = Artistas.clave(a)
                if (k in claves) porMes.getOrPut(mes) { HashMap() }.merge(k, f.ms, Long::plus)
            }
        }
        val acumulado = HashMap<String, Long>()
        return meses.map { mes ->
            porMes[mes]?.forEach { (k, v) -> acumulado.merge(k, v, Long::plus) }
            MesCarrera(mes, claves.map { nombre(it) to (acumulado[it] ?: 0L) }.sortedByDescending { it.second })
        }
    }

    internal fun elegirPersonalidad(
        total: Long, horas: LongArray, semana: LongArray, topArtistas: List<Pair<String, Long>>,
        reproducciones: Int, distintas: Int, diasActivos: Int, diasRango: Long,
    ): Personalidad {
        if (total <= 0) return Personalidad.ECLECTICO
        fun cuota(v: Long) = v.toDouble() / total
        val noche = (22..23).sumOf { horas[it] } + (0..3).sumOf { horas[it] }
        val manana = (6..9).sumOf { horas[it] }
        val finde = semana[5] + semana[6]
        val top3 = topArtistas.take(3).sumOf { it.second }
        val repeticion = if (distintas > 0) reproducciones.toDouble() / distintas else 0.0
        // Se comprueba de la regla más llamativa a la más general.
        return when {
            cuota(noche) >= 0.35 -> Personalidad.NOCTAMBULO
            cuota(manana) >= 0.35 -> Personalidad.MADRUGADOR
            cuota(finde) >= 0.5 -> Personalidad.FIN_DE_SEMANA
            repeticion >= 6 -> Personalidad.REPETIDOR
            topArtistas.size >= 3 && cuota(top3) >= 0.6 -> Personalidad.FIEL
            diasRango >= 14 && diasActivos >= diasRango * 0.8 -> Personalidad.CONSTANTE
            topArtistas.size >= 15 && cuota(top3) <= 0.25 -> Personalidad.EXPLORADOR
            else -> Personalidad.ECLECTICO
        }
    }
}

private val meses = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
fun nombreMes(m: Int): String = meses[(m - 1).coerceIn(0, 11)]
fun nombreMesCorto(m: Int): String = nombreMes(m).take(3)
private val diasSemana = listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")
fun nombreDiaSemana(i: Int): String = diasSemana[i.coerceIn(0, 6)]
fun inicialDiaSemana(i: Int): String = listOf("L", "M", "X", "J", "V", "S", "D")[i.coerceIn(0, 6)]

/** «1.234» con separador de miles a la española. */
fun conMiles(n: Long): String = String.format(Locale.forLanguageTag("es-ES"), "%,d", n)

