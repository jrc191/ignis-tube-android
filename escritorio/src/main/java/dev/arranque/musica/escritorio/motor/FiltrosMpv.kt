package dev.arranque.musica.escritorio.motor

import dev.arranque.musica.domain.AjustesAudio
import dev.arranque.musica.domain.Efectos
import dev.arranque.musica.domain.Normalizacion
import dev.arranque.musica.domain.TipoBanda
import java.util.Locale
import kotlin.math.abs

/** Los ajustes de sonido del móvil, traducidos a filtros de FFmpeg que mpv aplica en su propia cadena. */
object FiltrosMpv {
    private fun n(v: Double) = String.format(Locale.ROOT, "%.4f", v)

    /** El valor de la propiedad `af`; vacío si no hay nada que tocar (y entonces el sonido sale tal cual). */
    fun cadena(a: AjustesAudio): String {
        val f = ArrayList<String>()
        val bandas = if (a.activo) a.bandas.filter { abs(it.db) >= 0.01f } else emptyList()
        val ganancia = (if (a.activo) a.preampEfectivoDb.toDouble() else 0.0) + Efectos.margenGravesDb(a.graves)
        if (abs(ganancia) >= 0.01) f += "volume=${n(ganancia)}dB:precision=float"
        for (b in bandas) {
            val tipo = when (b.tipo) { TipoBanda.PICO -> "equalizer"; TipoBanda.ESTANTE_GRAVE -> "lowshelf"; TipoBanda.ESTANTE_AGUDO -> "highshelf" }
            f += "$tipo=f=${b.hz}:t=q:w=${n(b.q.toDouble())}:g=${n(b.db.toDouble())}"
        }
        if (a.graves > 0.01f) f += "lowshelf=f=${Efectos.GRAVES_HZ}:t=q:w=0.7071:g=${n(a.graves.toDouble())}"
        matriz(a)?.let { f += "aformat=channel_layouts=stereo"; f += it }
        if (a.crossfeed) f += "crossfeed=strength=0.4"
        if (a.saltarSilencios) f += "silenceremove=stop_periods=-1:stop_duration=0.6:stop_threshold=-55dB"
        if (f.isEmpty()) return ""
        if (a.limitador) f += "alimiter=limit=0.97:attack=5:release=50:level=false"
        return "lavfi=[${f.joinToString(",")}]"
    }

    /** Los carriles de una mezcla, sin hacer nada aún: se mueven con `af-command` por su nombre. */
    const val CARRILES = "@graves:lavfi=[lowshelf=f=180:t=q:w=0.7:g=0],@bajo:lavfi=[lowpass=f=20000:t=q:w=0.9],@alto:lavfi=[highpass=f=20:t=q:w=0.9]"

    /** Mueve un carril de [CARRILES]: los dB de los graves o el corte (Hz) del filtro. Sin el nombre del filtro de FFmpeg al final, mpv lo rechaza. */
    fun mover(mpv: Mpv, carril: String, valor: Double): Boolean {
        val (filtro, que) = when (carril) { "graves" -> "lowshelf" to "g"; "bajo" -> "lowpass" to "f"; else -> "highpass" to "f" }
        return mpv.orden("af-command", carril, que, "%.2f".format(java.util.Locale.ROOT, valor), filtro)
    }

    /** Frecuencias (paso bajo, paso alto) del carril «Filtro» en `v`, con las cuentas de [dev.arranque.musica.domain.Dsp.filtroMezcla]. */
    fun cortes(v: Float): Pair<Double, Double> {
        val d = (v.coerceIn(0f, 1f) - 0.5) / 0.5
        return (if (d < 0) 20_000 * Math.pow(150.0 / 20_000, -d) else 20_000.0) to (if (d > 0) 20 * Math.pow(3_000.0 / 20, d) else 20.0)
    }

    /** Espacio, mono y balance en una sola mezcla de canales, con las cuentas de [Efectos.ensanchar]. */
    private fun matriz(a: AjustesAudio): String? {
        val balance = if (a.activo) a.balance else 0f
        if (a.espacio <= 0.01f && !(a.activo && a.mono) && abs(balance) < 0.01f) return null
        // Lo que da cada canal de entrada en la salida izquierda (la derecha es simétrica).
        val (propio, cruzado) = if (a.activo && a.mono) 0.5 to 0.5 else Efectos.ensanchar(1.0, 0.0, a.espacio)
        val gi = if (balance > 0) 1.0 - balance else 1.0
        val gd = if (balance < 0) 1.0 + balance else 1.0
        return "pan=stereo|c0=${n(propio * gi)}*c0+${n(cruzado * gi)}*c1|c1=${n(cruzado * gd)}*c0+${n(propio * gd)}*c1"
    }

    fun replayGain(n: Normalizacion): String = when (n) { Normalizacion.NO -> "no"; Normalizacion.PISTA -> "track"; Normalizacion.ALBUM -> "album" }

    /** El volumen de mpv para una amplitud de 0 a 1 (mpv eleva el suyo al cubo). */
    fun volumen(amplitud: Double): String = n(100.0 * Math.cbrt(amplitud.coerceIn(0.0, 1.0)))
}
