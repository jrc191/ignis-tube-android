package dev.arranque.musica.domain

/** La parte del alto y del ancho de un vídeo que ocupan sus franjas negras, en cada lado (0,12 = un 12 % arriba y otro abajo). */
data class Franjas(val alto: Float, val ancho: Float) {
    companion object { val NINGUNA = Franjas(0f, 0f) }
}

/**
 * Las franjas negras que trae grabadas un videoclip rodado en formato de cine (o antiguo, a los lados): son parte de la imagen,
 * así que para llenar la pantalla hay que saber cuánto ocupan y dejarlas fuera.
 */
object FranjasVideo {
    /** Más que esto no es una franja, sino una escena oscura. */
    private const val MAXIMA = 0.25f

    /** Mide las franjas con varios fotogramas de `ancho` × `alto` puntos de brillo. */
    fun medir(fotogramas: List<IntArray>, ancho: Int, alto: Int): Franjas =
        MedidorFranjas(ancho, alto).also { m -> fotogramas.forEach(m::anadir) }.franjas(minimo = 2, maxima = MAXIMA)
}

/**
 * Las franjas según van llegando fotogramas de `ancho` × `alto` puntos de brillo. Una línea es franja si es negra en todos, y
 * solo cuenta lo que se repite en los dos lados: una escena con el cielo negro no basta.
 */
class MedidorFranjas(private val ancho: Int, private val alto: Int) {
    private val filas = BooleanArray(alto) { true }
    private val columnas = BooleanArray(ancho) { true }
    /** Los que sirven para medir. */
    var utiles = 0
        private set

    fun anadir(f: IntArray) {
        // Un fotograma casi negro entero (un fundido) no dice nada.
        if (f.size != ancho * alto || f.count { it > NEGRO } <= f.size / 10) return
        utiles++
        for (y in 0 until alto) if (filas[y]) filas[y] = (0 until ancho).count { f[y * ancho + it] > NEGRO } <= ancho / 50
        for (x in 0 until ancho) if (columnas[x]) columnas[x] = (0 until alto).count { f[it * ancho + x] > NEGRO } <= alto / 50
    }

    /** Con menos de `minimo` fotogramas aún no se sabe; una franja de más de `maxima` no lo es. */
    fun franjas(minimo: Int, maxima: Float): Franjas {
        if (utiles < minimo) return Franjas.NINGUNA
        fun borde(l: BooleanArray): Float {
            val menor = minOf(l.indexOfFirst { !it }, l.reversedArray().indexOfFirst { !it })
            // Un punto más: el borde de la franja sale algo difuminado.
            return if (menor < 2 || menor.toFloat() / l.size > maxima) 0f else (menor + 1f) / l.size
        }
        return Franjas(borde(filas), borde(columnas))
    }

    private companion object {
        /** Brillo (0–255) hasta el que un punto es negro: la compresión no lo deja en cero. */
        const val NEGRO = 26
    }
}
