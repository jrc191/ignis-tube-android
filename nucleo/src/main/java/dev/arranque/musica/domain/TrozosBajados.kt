package dev.arranque.musica.domain

/** Qué partes de un archivo de `tamano` bytes se tienen ya. Llegan en cualquier orden: al saltar, por delante o por detrás. */
class TrozosBajados(val tamano: Long) {
    /** Tramos [desde, hasta) sin tocarse y en orden. */
    private val tramos = ArrayList<LongArray>()

    fun anadir(desde: Long, hasta: Long) {
        if (hasta <= desde) return
        var a = desde; var b = hasta
        val it = tramos.iterator()
        while (it.hasNext()) {
            val t = it.next()
            if (t[1] < a || t[0] > b) continue
            a = minOf(a, t[0]); b = maxOf(b, t[1])
            it.remove()
        }
        val i = tramos.indexOfFirst { t -> t[0] > a }.let { n -> if (n < 0) tramos.size else n }
        tramos.add(i, longArrayOf(a, b))
    }

    /** Cuántos bytes seguidos hay a partir de `pos`. */
    fun seguidos(pos: Long): Long = tramos.firstOrNull { pos >= it[0] && pos < it[1] }?.let { it[1] - pos } ?: 0

    /** Dónde empieza lo siguiente que ya se tiene después de `pos`; el final si no hay nada más. */
    fun siguiente(pos: Long): Long = tramos.firstOrNull { it[0] > pos }?.get(0) ?: tamano

    val entero: Boolean get() = tramos.size == 1 && tramos[0][0] == 0L && tramos[0][1] >= tamano
}

/** Cuándo se baja por adelantado lo que viene en la cola. */
enum class ModoAdelanto(val etiqueta: String) { NUNCA("Nunca"), CON_WIFI("Solo con Wi-Fi"), SIEMPRE("Siempre") }

/** Las decisiones de la caché de audio de YouTube Music, sin Android. */
object ReglasCache {
    /** Se espera a que la canción lleve un poco: si se va pasando de una a otra, no se baja lo que no se va a oír. */
    const val ESPERA_MS = 15_000L
    /** Espacio que se puede elegir, en MB; 0 = no guardar. */
    val ESPACIOS = listOf(0, 256, 512, 1024, 2048)

    fun adelanta(modo: ModoAdelanto, espacioMb: Int, ahorro: Boolean, dePago: Boolean): Boolean =
        espacioMb > 0 && !ahorro && (modo == ModoAdelanto.SIEMPRE || (modo == ModoAdelanto.CON_WIFI && !dePago))

    /** Lo guardado con «Ahorro de datos» suena peor: con buena red y sin ahorro se vuelve a pedir. */
    fun sirve(conAhorro: Boolean, ahorroAhora: Boolean, disponible: Boolean): Boolean = !conAhorro || ahorroAhora || !disponible

    /** Las que hay que borrar para no pasar de `limite` bytes, empezando por las que hace más que no suenan. (nombre, bytes, última vez) */
    fun sobran(archivos: List<Triple<String, Long, Long>>, limite: Long): List<String> {
        var total = archivos.sumOf { it.second }
        return archivos.sortedBy { it.third }.takeWhile { a -> (total > limite).also { if (it) total -= a.second } }.map { it.first }
    }
}
