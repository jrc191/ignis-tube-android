package dev.arranque.musica.tele

import android.app.Application
import dev.arranque.musica.enlinea.YouTubeMusic
import dev.arranque.musica.player.FuentesEnLinea
import dev.arranque.musica.player.MotorMusica
import dev.arranque.musica.tele.red.Movil

/**
 * Arranque de la app de la tele: las canciones `yt://` las resuelve YouTube Music; las del móvil se piden con su token;
 * y el motor lee del móvil el análisis y las transiciones, para mezclar igual que allí.
 */
class TeleApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Movil.iniciar(this)
        FuentesEnLinea.resolutor = YouTubeMusic
        FuentesEnLinea.cabeceras = Movil::cabeceras
        FuentesEnLinea.portada = { id -> YouTubeMusic.miniatura(id) }
        MotorMusica.obtener(this).also {
            it.analisis = Movil.analisis
            it.transiciones = Movil.transiciones
        }
    }
}
