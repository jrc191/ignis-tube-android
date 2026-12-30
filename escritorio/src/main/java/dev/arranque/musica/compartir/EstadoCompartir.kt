@file:Suppress("UNUSED_PARAMETER")

package dev.arranque.musica.compartir

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Quien comparte su biblioteca es el móvil: en el PC, su pantalla de Ajustes es la de emparejarse con él. */
object EstadoCompartir {
    data class Estado(val activo: Boolean = false, val direccion: String? = null, val codigo: String? = null, val error: String? = null)
    val estado: StateFlow<Estado> = MutableStateFlow(Estado())
    fun iniciar(contexto: Context) {}
    fun parar(contexto: Context) {}
}
