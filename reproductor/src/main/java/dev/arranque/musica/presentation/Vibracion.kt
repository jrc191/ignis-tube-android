package dev.arranque.musica.presentation

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

/**
 * Vibra solo si está encendido Ajustes → Apariencia → Vibración. Android, además, respeta su propio ajuste de
 * «respuesta táctil»: si el usuario la tiene apagada en el sistema, no vibra aunque aquí esté encendida.
 */
fun HapticFeedback.vibrar(tipo: HapticFeedbackType) {
    if (Ajustes.vibracion) performHapticFeedback(tipo)
}

/**
 * Recuerda si un gesto ha pasado ya su umbral (el punto a partir del cual, al soltar, hace algo) y vibra una vez
 * al cruzarlo. Si el dedo vuelve atrás, se rearma: cruzarlo de nuevo vuelve a vibrar.
 */
class Umbral {
    private var pasado = false

    fun actualizar(haptica: HapticFeedback, ahoraPasado: Boolean) {
        if (ahoraPasado && !pasado) haptica.vibrar(HapticFeedbackType.GestureThresholdActivate)
        pasado = ahoraPasado
    }

    fun reiniciar() { pasado = false }
}
