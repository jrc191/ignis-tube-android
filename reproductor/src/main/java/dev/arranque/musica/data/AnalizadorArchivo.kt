package dev.arranque.musica.data

import android.content.Context
import android.net.Uri
import dev.arranque.musica.domain.AnalisisCancion
import dev.arranque.musica.domain.AnalisisMusical
import dev.arranque.musica.domain.Cancion

/** Decodifica los tramos que hacen falta de una canción y les pasa los cálculos del dominio. */
object AnalizadorArchivo {
    /** Cambia cuando cambian los cálculos: lo analizado con otra versión se vuelve a analizar. */
    const val VERSION = 1

    fun analizar(contexto: Context, c: Cancion): AnalisisCancion {
        val uri = Uri.parse(c.uri)
        // Los últimos 20 s bastan para encontrar el silencio final.
        val fin = if (c.duracionMs > 30_000) {
            DecodificadorAudio.decodificar(contexto, uri, c.duracionMs - 20_000, 21_000)
                ?.let { AnalisisMusical.finDelSonido(it.muestras, it.fs, it.inicioMs) }
        } else null
        return AnalisisCancion(finSonidoMs = fin)
    }
}
