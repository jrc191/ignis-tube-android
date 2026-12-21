package dev.arranque.musica.escena

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * Estilo Escena: lo que la cabecera de un álbum o una lista cuenta a la barra superior. Al bajar, la portada se difumina
 * y encoge y el título pasa a la barra, que toma el color de la portada (como en las apps de música).
 */
object CabeceraEscena {
    private var abiertas by mutableIntStateOf(0)
    /** Hay una cabecera de álbum o lista a la vista: la barra superior usa su color y su título se funde. */
    val activa: Boolean get() = abiertas > 0
    /** 0 = la portada se ve entera (sin título en la barra); 1 = ya se ha ido (título en la barra). */
    var progreso by mutableFloatStateOf(0f)
    /** Color de la portada, oscurecido: el de arriba del degradado y el de la barra. */
    var tinte by mutableStateOf(Color.Unspecified)

    fun abrir() { abiertas++; progreso = 0f }
    fun cerrar() { abiertas = (abiertas - 1).coerceAtLeast(0) }
}
