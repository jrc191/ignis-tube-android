package dev.arranque.musica.domain

/**
 * Cómo poner una imagen o un vídeo en un hueco de otra forma. Llenarlo del todo recorta lo que sobra: en un móvil en vertical es lo
 * que se busca, pero en una ventana ancha se comería media imagen.
 */
object EncajeImagen {
    /** Lo más que se recorta en una ventana: menos que esto apenas se nota y evita franjas finas. */
    const val RECORTE = 0.12f

    /** Lo que se amplía `ancho` × `alto` en un hueco de `huecoAncho` × `huecoAlto`: hasta llenarlo o, si se perdería demasiado, casi entera. */
    fun escala(ancho: Float, alto: Float, huecoAncho: Float, huecoAlto: Float): Float {
        val llena = maxOf(huecoAncho / ancho, huecoAlto / alto)
        val entera = minOf(huecoAncho / ancho, huecoAlto / alto)
        return if (huecoAlto > huecoAncho * 1.2f) llena else minOf(llena, entera / (1 - RECORTE))
    }
}
