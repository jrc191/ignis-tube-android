@file:Suppress("UNUSED_PARAMETER")

package dev.arranque.musica.widget

import android.content.Context

/** Los widgets son de la pantalla de inicio del móvil: en el PC su ajuste no sale. */
enum class EstiloWidget(val etiqueta: String, val descripcion: String) { SOLIDO("Sólido", "") }
object ActualizadorWidgets {
    fun estilo(c: Context) = EstiloWidget.SOLIDO
    fun fijarEstilo(c: Context, e: EstiloWidget) {}
}
