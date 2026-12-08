package dev.arranque.musica.data

import android.content.Context
import android.net.Uri
import dev.arranque.musica.domain.AnalisisCancion
import dev.arranque.musica.domain.AnalisisMusical
import dev.arranque.musica.domain.Cancion

/** Decodifica los tramos que hacen falta de una canción y les pasa los cálculos del dominio. */
object AnalizadorArchivo {
    /** Cambia cuando cambian los cálculos: lo analizado con otra versión se vuelve a analizar (en segundo plano). */
    const val VERSION = 4
    /** Lo analizado desde esta versión ya trae tempo y tonalidad válidos: se usa mientras se vuelve a analizar. */
    const val VERSION_MINIMA = 3

    /** Tramos del principio y del final: dan para el intro, el outro, el silencio final y un compás de cada lado. */
    private const val TRAMO_BORDE_MS = 45_000L

    fun analizar(contexto: Context, c: Cancion): AnalisisCancion {
        val uri = Uri.parse(c.uri)
        // Un minuto del centro (donde casi siempre ya está el ritmo y el tono de la canción): tempo, tonalidad y el nivel
        // de referencia de «suena con fuerza».
        val desde = if (c.duracionMs > 90_000) c.duracionMs / 2 - 30_000 else 0L
        val medio = DecodificadorAudio.decodificar(contexto, uri, desde, 60_000)
        val bpm = medio?.let { AnalisisMusical.bpm(it.muestras, it.fs) }
        val referencia = medio?.let { AnalisisMusical.nivel(it.muestras) } ?: 0f

        // Principio: dónde acaba el intro y el primer compás tras el silencio inicial.
        val inicio = if (c.duracionMs > 30_000) DecodificadorAudio.decodificar(contexto, uri, 0L, TRAMO_BORDE_MS) else null
        val introFin = inicio?.let { AnalisisMusical.finDelIntro(it.muestras, it.fs, referencia)?.plus(it.inicioMs) }
        val compasInicio = if (inicio != null && bpm != null) {
            AnalisisMusical.unCompas(inicio.muestras, inicio.fs, bpm)?.let { uno ->
                val suena = AnalisisMusical.inicioDelSonido(inicio.muestras, inicio.fs)
                inicio.inicioMs + AnalisisMusical.primerCompasDesde(uno, 240_000.0 / bpm, suena)
            }
        } else null

        // Final: silencio del final, dónde empieza el outro y un compás cerca.
        val fin = if (c.duracionMs > 30_000) {
            DecodificadorAudio.decodificar(contexto, uri, (c.duracionMs - TRAMO_BORDE_MS).coerceAtLeast(0L), TRAMO_BORDE_MS + 1_000)
        } else null
        val finSonido = fin?.let { AnalisisMusical.finDelSonido(it.muestras, it.fs, it.inicioMs) }
        val outroInicio = fin?.let { AnalisisMusical.inicioDelOutro(it.muestras, it.fs, referencia)?.plus(it.inicioMs) }
        val compasFin = if (fin != null && bpm != null) AnalisisMusical.unCompas(fin.muestras, fin.fs, bpm)?.plus(fin.inicioMs) else null

        return AnalisisCancion(
            finSonidoMs = finSonido,
            bpm = bpm,
            camelot = medio?.let { AnalisisMusical.tonalidad(it.muestras, it.fs) },
            introFinMs = introFin,
            outroInicioMs = outroInicio,
            compasInicioMs = compasInicio,
            compasFinMs = compasFin,
        )
    }

    /**
     * Cambia cuando cambia cómo se busca el estribillo: el análisis en segundo plano lo busca entonces en toda la
     * biblioteca (lo ya guardado se sigue usando).
     */
    const val VERSION_ESTRIBILLO = 2

    /**
     * Hasta dónde se decodifica para buscar el estribillo: el primero casi siempre llega antes del 60 % de la canción,
     * así que no hace falta el resto (decodificar es lo que más tarda). Entre 90 s y 3 min.
     */
    private fun tramoEstribillo(duracionMs: Long): Long =
        if (duracionMs <= 0) 180_000L else (duracionMs * 6 / 10).coerceIn(minOf(duracionMs, 90_000L), 180_000L)

    /** Dónde empieza el estribillo (ms); null si no se puede decodificar o dura menos de 30 s. */
    fun estribillo(contexto: Context, c: Cancion): Long? {
        if (c.duracionMs in 1 until 30_000) return null
        val largo = tramoEstribillo(c.duracionMs)
        val t = DecodificadorAudio.decodificar(contexto, Uri.parse(c.uri), 0L, largo) ?: return null
        return AnalisisMusical.estribillo(t.muestras, t.fs)?.plus(t.inicioMs)
    }
}
