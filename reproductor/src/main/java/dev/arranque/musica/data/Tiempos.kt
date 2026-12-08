package dev.arranque.musica.data

import android.os.SystemClock
import android.util.Log

/**
 * Cuánto tardan las partes lentas (preparar «Descubrir», buscar un estribillo…), en el registro del sistema con la
 * etiqueta `IgnisTiempos`. Sale en un informe de errores del móvil (Opciones de desarrollador → Informe de errores) o
 * con `adb logcat -s IgnisTiempos`. Nada sale del móvil.
 */
object Tiempos {
    const val ETIQUETA = "IgnisTiempos"

    /** Apunta lo que ha tardado `que` desde `desde` (de [SystemClock.elapsedRealtime]). */
    fun anotar(que: String, desde: Long) {
        Log.i(ETIQUETA, "$que: ${SystemClock.elapsedRealtime() - desde} ms")
    }
}
