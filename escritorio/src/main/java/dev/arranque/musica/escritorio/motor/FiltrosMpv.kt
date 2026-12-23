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
        if (f.isEmpty()) return ""
        if (a.limitador) f += "alimiter=limit=0.97:attack=5:release=50:level=false"
        return "lavfi=[${f.joinToString(",")}]"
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
