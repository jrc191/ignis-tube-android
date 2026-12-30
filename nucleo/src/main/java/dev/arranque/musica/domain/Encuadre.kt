package dev.arranque.musica.domain

/**
 * Cómo se ve algo ampliado con los dedos: `escala` respecto a verlo entero y cuánto se ha movido su centro del de la pantalla
 * (`x`, `y`, en puntos). `ancho` y `alto` son lo que mide entero; `pantallaAncho` y `pantallaAlto`, el sitio que hay.
 */
data class Encuadre(
    val ancho: Float, val alto: Float, val pantallaAncho: Float, val pantallaAlto: Float,
    val escala: Float = 1f, val x: Float = 0f, val y: Float = 0f,
) {
    /** Pellizcar y arrastrar: el punto que hay entre los dedos (`cx`, `cy`, desde el centro de la pantalla) no se mueve de ahí. */
    fun mover(zoom: Float, dx: Float, dy: Float, cx: Float, cy: Float): Encuadre {
        val nueva = (escala * zoom).coerceIn(1f, MAXIMA)
        val k = nueva / escala
        return copy(escala = nueva, x = (x - cx) * k + cx + dx, y = (y - cy) * k + cy + dy).dentro()
    }

    /** Amplía una parte (de 0 a 1 en cada eje) hasta llenar la pantalla con ella, sin cortarla. */
    fun enfocar(izquierda: Float, arriba: Float, derecha: Float, abajo: Float): Encuadre {
        val e = minOf(pantallaAncho / (ancho * (derecha - izquierda)), pantallaAlto / (alto * (abajo - arriba))).coerceIn(1f, MAXIMA)
        return copy(escala = e, x = (0.5f - (izquierda + derecha) / 2) * ancho * e, y = (0.5f - (arriba + abajo) / 2) * alto * e).dentro()
    }

    /** Sin pasarse de los bordes: lo que cabe en un eje va centrado en él. */
    private fun dentro(): Encuadre {
        val mx = ((ancho * escala - pantallaAncho) / 2).coerceAtLeast(0f); val my = ((alto * escala - pantallaAlto) / 2).coerceAtLeast(0f)
        return copy(x = x.coerceIn(-mx, mx), y = y.coerceIn(-my, my))
    }

    companion object {
        const val MAXIMA = 8f

        /** Entero y lo más grande que cabe, con la proporción `forma` (ancho entre alto). */
        fun entero(pantallaAncho: Float, pantallaAlto: Float, forma: Float): Encuadre {
            val w = minOf(pantallaAncho, pantallaAlto * forma)
            return Encuadre(w, w / forma, pantallaAncho, pantallaAlto)
        }
    }
}
