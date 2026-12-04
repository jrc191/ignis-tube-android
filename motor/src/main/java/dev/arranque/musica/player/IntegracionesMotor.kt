package dev.arranque.musica.player

import android.content.Context
import dev.arranque.musica.domain.Cancion
import kotlinx.coroutines.CoroutineScope

/**
 * Lo que cada app engancha al motor sin que el motor la conozca: en el móvil, los widgets y el mini controlador
 * flotante; la tele no engancha nada. Se fija una vez al arrancar el proceso, antes de crear el motor.
 */
interface IntegracionesMotor {
    /** Va a empezar a sonar: hay que arrancar el servicio de medios de la app (notificación, audio con la pantalla apagada). */
    fun alNecesitarServicio(contexto: Context) {}
    /** Al crearse el motor. */
    fun alCrear(contexto: Context, motor: MotorMusica, ambito: CoroutineScope) {}
    /** Cada 5 s mientras suena (barras de progreso). */
    fun alAvanzar(contexto: Context) {}
    /** Cambió algo que se ve: canción, play/pausa, aleatorio o repetir. `actual` es null con la cola vacía. */
    fun alCambiarVisible(contexto: Context, actual: Cancion?) {}
}
