package dev.arranque.musica.tele.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.media3.session.MediaSession
import dev.arranque.musica.player.MotorMusica

/**
 * Única pantalla de la app de la tele. La sesión multimedia vive con ella: el mando (play, pausa, siguiente) y el
 * Asistente controlan el mismo reproductor que la interfaz.
 */
class TeleActivity : ComponentActivity() {
    private var sesion: MediaSession? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val motor = MotorMusica.obtener(this)
        sesion = try { MediaSession.Builder(this, motor.player).build() } catch (_: IllegalStateException) { null }
        setContent { TemaTele { AppTele(motor) } }
    }

    override fun onDestroy() {
        sesion?.release()
        sesion = null
        super.onDestroy()
    }
}
