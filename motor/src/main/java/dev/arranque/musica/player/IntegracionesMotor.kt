package dev.arranque.musica.player

import android.content.Context
import dev.arranque.musica.domain.Cancion
import kotlinx.coroutines.CoroutineScope

/**
 * Lo que cada app engancha al motor sin que el motor la conozca: en el móvil, los widgets y el mini controlador
 * flotante; la tele no engancha nada. Se fija una vez al arrancar el proceso, antes de crear el motor.
 */
interface IntegracionesMotor {
    /** Al crearse el motor. */
    fun alCrear(contexto: Context, motor: MotorMusica, ambito: CoroutineScope) {}
    /** Cada 5 s mientras suena (barras de progreso). */
    fun alAvanzar(contexto: Context) {}
    /** Cambió algo que se ve: canción, play/pausa, aleatorio o repetir. `actual` es null con la cola vacía. */
    fun alCambiarVisible(contexto: Context, actual: Cancion?) {}
}
