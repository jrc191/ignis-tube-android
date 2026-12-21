package dev.arranque.musica.domain

/** Qué radios y nombres propone Inicio, sin Android. */
object InicioEnLinea {
    /** Radios «para ti»: de los artistas que más escuchas y luego de los que sigues (sin repetir), como mucho `max`. */
    fun semillas(masEscuchados: List<String>, seguidos: List<String>, max: Int = 6): List<String> {
        val vistos = HashSet<String>()
        return (masEscuchados + seguidos).filter { it.isNotBlank() && vistos.add(NombresMusica.normalizar(it)) }.take(max)
    }

    /**
     * Radios de artistas parecidos: de los parecidos a cada semilla, por turnos (uno de cada una, luego el segundo…),
     * sin las semillas ni repetidos, como mucho `max`.
     */
    fun parecidos(semillas: List<String>, parecidosDe: List<List<ArtistaResumen>>, max: Int = 8): List<ArtistaResumen> {
        val excluidos = semillas.mapTo(HashSet()) { NombresMusica.normalizar(it) }
        val salida = ArrayList<ArtistaResumen>()
        val largo = parecidosDe.maxOfOrNull { it.size } ?: 0
        for (i in 0 until largo) for (l in parecidosDe) {
            val a = l.getOrNull(i) ?: continue
            if (salida.size >= max) return salida
            if (excluidos.add(NombresMusica.normalizar(a.nombre))) salida += a
        }
        return salida
    }

    /** `base` si no hay ya una lista con ese nombre; si no, «base (2)», «base (3)»… (sin distinguir mayúsculas). */
    fun nombreLibre(base: String, existentes: Collection<String>): String {
        val usados = existentes.mapTo(HashSet()) { it.trim().lowercase() }
        val b = base.trim().ifEmpty { "Lista" }
        if (b.lowercase() !in usados) return b
        var n = 2
        while ("$b ($n)".lowercase() in usados) n++
        return "$b ($n)"
    }
}
