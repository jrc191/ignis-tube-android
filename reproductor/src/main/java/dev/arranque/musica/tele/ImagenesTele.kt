package dev.arranque.musica.tele

import android.graphics.Bitmap
import android.graphics.BitmapFactory

/**
 * Opciones para decodificar portadas, miniaturas y fotos de artistas. En la tele van en RGB_565: no tienen
 * transparencia, ocupan la mitad de memoria y suben antes al procesador gráfico, que en una tele es lo que más se nota
 * al recorrer listas con el mando. En el móvil, como siempre (ARGB_8888: sin bandas en los degradados).
 */
internal fun opcionesImagen(muestra: Int = 1): BitmapFactory.Options = BitmapFactory.Options().apply {
    inSampleSize = muestra
    if (Tele.activa) inPreferredConfig = Bitmap.Config.RGB_565
}
