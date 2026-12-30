package dev.arranque.musica.presentation

import dev.arranque.musica.domain.albumConocido
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.overlay.OverlayNavegacion
import dev.arranque.musica.player.IntegracionesMotor
import dev.arranque.musica.player.MotorMusica
import dev.arranque.musica.player.ServicioMusica
import dev.arranque.musica.widget.ActualizadorWidgets
import kotlinx.coroutines.CoroutineScope

/** Arranque del proceso: engancha al motor (que vive en su propio módulo) lo que es solo del móvil. */
class AppMusica : Application() {
    override fun onCreate() {
        super.onCreate()
        // Ignis Tube TV: si la vez anterior se cerró por un error, no se arranca nada; la actividad lo enseña.
        if (dev.arranque.musica.tele.InformeFallo.activo(this)) {
            dev.arranque.musica.tele.InformeFallo.instalar(this)
            if (dev.arranque.musica.tele.InformeFallo.pendiente(this) != null) return
        }
        // Ignis Tube TV (mismo código, otro APK): la biblioteca sale del móvil emparejado. En el móvil no hace nada.
        dev.arranque.musica.tele.Tele.iniciar(this)
        MotorMusica.integraciones = IntegracionesMovil
        // Ignis Tube: las canciones yt:// las resuelve YouTube Music.
        dev.arranque.musica.player.FuentesEnLinea.resolutor = dev.arranque.musica.enlinea.YouTubeMusic
        // «Solo con Wi-Fi» y «Ahorro de datos»: los consultan el catálogo y el reproductor antes de cada petición.
        dev.arranque.musica.tube.RedYouTube.iniciar(this)
    }
}

/** Servicio de medios, widgets y mini controlador flotante sobre apps de navegación. */
private object IntegracionesMovil : IntegracionesMotor {
    private var controlador: ListenableFuture<MediaController>? = null

    override fun alNecesitarServicio(contexto: Context) {
        try { ContextCompat.startForegroundService(contexto, Intent(contexto, ServicioMusica::class.java).putExtra(ServicioMusica.EXTRA_ARRANQUE, true)) } catch (_: Exception) {}
        // Un controlador enlazado mantiene el servicio y su notificación mientras la app esté viva (recomendado por Media3).
        if (controlador == null) {
            val token = SessionToken(contexto, ComponentName(contexto, ServicioMusica::class.java))
            controlador = MediaController.Builder(contexto, token).buildAsync()
        }
    }

    override fun alCrear(contexto: Context, motor: MotorMusica, ambito: CoroutineScope) {
        // Mini controlador flotante (apagado salvo que el usuario lo active y dé permiso).
        if (!dev.arranque.musica.tele.Tele.activa) OverlayNavegacion.iniciar(contexto, motor, ambito)
        // Verso de la letra en la notificación y el widget grande (Ajustes → Letra).
        dev.arranque.musica.player.LetraFuera.iniciar(contexto, motor, ambito)
    }

    override fun alAvanzar(contexto: Context) = ActualizadorWidgets.progreso(contexto)

    override fun alCambiarVisible(contexto: Context, actual: Cancion?) {
        if (actual != null) ActualizadorWidgets.recordar(contexto, actual.titulo, actual.artista, actual.albumConocido.orEmpty(), actual.uri)
        ActualizadorWidgets.actualizar(contexto)
    }
}
