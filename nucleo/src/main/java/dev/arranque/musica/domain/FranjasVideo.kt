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
    /** Brillo (0–255) hasta el que un punto es negro: la compresión no lo deja en cero. */
    private const val NEGRO = 26
    /** Más que esto no es una franja, sino una escena oscura. */
    private const val MAXIMA = 0.25f

    /**
     * Mide las franjas con varios fotogramas de `ancho` × `alto` puntos de brillo. Una línea es franja si es negra en todos, y
     * solo cuenta lo que se repite en los dos lados: una escena con el cielo negro no basta.
     */
    fun medir(fotogramas: List<IntArray>, ancho: Int, alto: Int): Franjas {
        // Un fotograma casi negro entero (un fundido) no dice nada.
        val utiles = fotogramas.filter { f -> f.size == ancho * alto && f.count { it > NEGRO } > f.size / 10 }
        if (utiles.size < 2) return Franjas.NINGUNA
        fun negra(n: Int, punto: (IntArray, Int) -> Int) = utiles.all { f -> (0 until n).count { punto(f, it) > NEGRO } <= n / 50 }
        fun borde(largo: Int, n: Int, punto: (IntArray, Int, Int) -> Int): Float {
            val a = (0 until largo).indexOfFirst { l -> !negra(n) { f, k -> punto(f, l, k) } }
            val b = (0 until largo).indexOfFirst { l -> !negra(n) { f, k -> punto(f, largo - 1 - l, k) } }
            val menor = minOf(a, b)
            // Un punto más: el borde de la franja sale algo difuminado.
            return if (menor < 2 || menor.toFloat() / largo > MAXIMA) 0f else (menor + 1f) / largo
        }
        return Franjas(borde(alto, ancho) { f, l, k -> f[l * ancho + k] }, borde(ancho, alto) { f, l, k -> f[k * ancho + l] })
    }
}
