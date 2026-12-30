@file:Suppress("UNUSED_PARAMETER")

package dev.arranque.musica.tele

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.arranque.musica.escritorio.red.BuscadorRed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Un móvil que comparte su biblioteca en la red de casa, tal como se anuncia. */
data class MovilVisto(val servicio: String, val id: String, val nombre: String, val host: String, val puerto: Int, val version: Int)

/** Los móviles de la red mientras se está en «Tu móvil», con el mDNS de [BuscadorRed]. */
class BuscadorMoviles(contexto: Context) {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _vistos = MutableStateFlow<List<MovilVisto>>(emptyList())
    val vistos: StateFlow<List<MovilVisto>> = _vistos.asStateFlow()
    private var tarea: Job? = null

    @Synchronized
    fun empezar() {
        if (tarea?.isActive == true) return
        tarea = ambito.launch { while (true) { _vistos.value = BuscadorRed.buscar().map { MovilVisto(it.id, it.id, it.nombre, it.host, it.puerto, it.version) }; delay(3_000) } }
    }

    @Synchronized
    fun parar() { tarea?.cancel(); tarea = null }
}

/** El dictado con el mando es de la tele. */
internal class Dictado {
    val escuchando = false
    val nivel = 0f
    val aviso: String? = null
    fun pulsar() {}
    fun empezar() {}
    companion object { var pedido by mutableStateOf(false) }
}

@Composable
internal fun rememberDictado(alTexto: (String) -> Unit, alAcabar: (String) -> Unit): Dictado? = null
