package dev.arranque.musica.presentation

import android.app.Application
import android.content.Context
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.overlay.OverlayNavegacion
import dev.arranque.musica.player.IntegracionesMotor
import dev.arranque.musica.player.MotorMusica
import dev.arranque.musica.widget.ActualizadorWidgets
import kotlinx.coroutines.CoroutineScope

/** Arranque del proceso: engancha al motor (que vive en su propio módulo) lo que es solo del móvil. */
class AppMusica : Application() {
    override fun onCreate() {
        super.onCreate()
        MotorMusica.integraciones = IntegracionesMovil
    }
}

/** Widgets y mini controlador flotante sobre apps de navegación. */
private object IntegracionesMovil : IntegracionesMotor {
    override fun alCrear(contexto: Context, motor: MotorMusica, ambito: CoroutineScope) {
        // Mini controlador flotante (apagado salvo que el usuario lo active y dé permiso).
        OverlayNavegacion.iniciar(contexto, motor, ambito)
    }

    override fun alAvanzar(contexto: Context) = ActualizadorWidgets.progreso(contexto)

    override fun alCambiarVisible(contexto: Context, actual: Cancion?) {
        if (actual != null) ActualizadorWidgets.recordar(contexto, actual.titulo, actual.artista, actual.album, actual.uri)
        ActualizadorWidgets.actualizar(contexto)
    }
}
