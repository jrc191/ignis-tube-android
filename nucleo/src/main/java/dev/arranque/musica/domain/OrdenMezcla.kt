package dev.arranque.musica.domain

import kotlin.math.abs
import kotlin.math.ln

/**
 * Ordena canciones para que cada paso a la siguiente mezcle bien, como haría un DJ: tonalidad compatible en la rueda
 * Camelot y tempo parecido. Kotlin puro.
 */
object OrdenMezcla {
    /**
     * Coste de pasar de `a` a `b` (0 = perfecto). Cada paso en la rueda Camelot cuenta 1 y cada 3 % de diferencia de
     * tempo, otro 1. Si falta un dato, se cuenta un coste medio para que esas canciones no se amontonen al final.
     */
    fun coste(a: AnalisisCancion?, b: AnalisisCancion?): Double {
        val ca = a?.camelot
        val cb = b?.camelot
        val ta = a?.bpm
        val tb = b?.bpm
        val clave = if (ca != null && cb != null) ca.distancia(cb).toDouble() else 2.0
        val tempo = if (ta != null && tb != null) diferenciaTempo(ta, tb) / 3.0 else 1.5
        return clave + tempo
    }

    /** Diferencia de tempo en %, simétrica, contando que una canción al doble o a la mitad de tempo también encaja. */
    fun diferenciaTempo(a: Float, b: Float): Double {
        if (a <= 0f || b <= 0f) return 0.0
        val r = abs(ln(b.toDouble() / a))
        return minOf(r, abs(r - LN2)) * 100.0
    }

    /**
     * Devuelve `siguientes` reordenadas para mezclar a partir de `actual` (que suena y no se mueve). Primero va eligiendo
     * siempre la más compatible con la anterior; luego, en colas de hasta 400, invierte tramos si así baja el coste total.
     */
    fun ordenar(actual: Cancion?, siguientes: List<Cancion>, datos: Map<String, AnalisisCancion>): List<Cancion> {
        if (siguientes.size < 2) return siguientes
        val pendientes = siguientes.toMutableList()
        val orden = ArrayList<Cancion>(siguientes.size)
        var previa: AnalisisCancion? = actual?.let { datos[it.id] }
        if (actual == null) { orden += pendientes.removeAt(0); previa = datos[orden[0].id] }
        while (pendientes.isNotEmpty()) {
            var mejor = 0
            var menor = Double.MAX_VALUE
            for (i in pendientes.indices) {
                val c = coste(previa, datos[pendientes[i].id])
                if (c < menor) { menor = c; mejor = i }
            }
            val elegida = pendientes.removeAt(mejor)
            orden += elegida
            previa = datos[elegida.id]
        }
        if (orden.size <= 400) mejorar(actual?.let { datos[it.id] }, actual != null, orden, datos)
        return orden
    }

    /**
     * Mete `nuevas` en una mezcla ya hecha sin mover las demás (que pueden estar colocadas a mano): cada una va al hueco
     * donde menos encarece la mezcla, contando que el primer hueco solo tiene vecina detrás y el último, delante.
     */
    fun insertar(orden: List<Cancion>, nuevas: List<Cancion>, datos: Map<String, AnalisisCancion>): List<Cancion> {
        val r = orden.toMutableList()
        for (c in nuevas) {
            if (r.isEmpty()) { r += c; continue }
            val a = datos[c.id]
            var mejor = r.size
            var menor = coste(datos[r.last().id], a)
            for (p in 0 until r.size) {
                val siguiente = datos[r[p].id]
                val extra = if (p == 0) coste(a, siguiente)
                else { val previa = datos[r[p - 1].id]; coste(previa, a) + coste(a, siguiente) - coste(previa, siguiente) }
                if (extra < menor - 1e-9) { menor = extra; mejor = p }
            }
            r.add(mejor, c)
        }
        return r
    }

    /** 2-opt: si invertir el tramo i..j abarata los dos enlaces de sus bordes, se invierte. Unas pocas pasadas bastan. */
    private fun mejorar(inicio: AnalisisCancion?, hayInicio: Boolean, o: MutableList<Cancion>, datos: Map<String, AnalisisCancion>) {
        val n = o.size
        repeat(6) {
            var mejoro = false
            for (i in 0 until n - 1) {
                for (j in i + 1 until n) {
                    // Con la canción que suena delante, el primer enlace también cuenta; sin ella, la primera es libre.
                    val antes = if (i > 0) datos[o[i - 1].id] else inicio
                    val cuentaAntes = i > 0 || hayInicio
                    val despues = if (j < n - 1) datos[o[j + 1].id] else null
                    val ai = datos[o[i].id]
                    val aj = datos[o[j].id]
                    var actualCoste = 0.0
                    var nuevoCoste = 0.0
                    if (cuentaAntes) { actualCoste += coste(antes, ai); nuevoCoste += coste(antes, aj) }
                    if (j < n - 1) { actualCoste += coste(aj, despues); nuevoCoste += coste(ai, despues) }
                    if (nuevoCoste + 1e-9 < actualCoste) {
                        o.subList(i, j + 1).reverse()
                        mejoro = true
                    }
                }
            }
            if (!mejoro) return
        }
    }

    private val LN2 = ln(2.0)
}
