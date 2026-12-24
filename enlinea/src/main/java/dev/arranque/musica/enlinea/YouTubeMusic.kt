package dev.arranque.musica.enlinea

import dev.arranque.musica.domain.AlbumEnLinea
import dev.arranque.musica.domain.ArtistaEnLinea
import dev.arranque.musica.domain.DiscoEnLinea
import dev.arranque.musica.domain.EnlaceEnLinea
import dev.arranque.musica.domain.GeneroEnLinea
import dev.arranque.musica.domain.SeccionListas
import dev.arranque.musica.domain.ListaEnLinea
import dev.arranque.musica.domain.AudioEnLinea
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.CatalogoEnLinea
import dev.arranque.musica.domain.PoliticaRed
import dev.arranque.musica.domain.ResolutorAudio
import dev.arranque.musica.domain.ResultadosEnLinea
import dev.arranque.musica.domain.VideoEnDisco
import dev.arranque.musica.domain.VideosEnLinea

/**
 * Punto de acceso único a YouTube Music. El cliente (HTTP, InnerTube, descifrado) se crea la primera vez que se usa,
 * no al abrir la app.
 */
object YouTubeMusic : CatalogoEnLinea, ResolutorAudio, VideosEnLinea {
    /** La pone la app al arrancar: «Solo con Wi-Fi» y «Ahorro de datos». Sin ella, todo permitido y calidad normal. */
    @Volatile var politica: PoliticaRed? = null
    /** Lo más alto que se pide un vídeo: en la pantalla de un móvil no se nota más; la app de Windows lo sube. */
    @Volatile var alturaVideo = 480
    private val cliente by lazy { ClienteYouTube { politica } }

    override suspend fun buscar(consulta: String): ResultadosEnLinea = cliente.buscar(consulta)
    override suspend fun sugerencias(texto: String): List<String> = cliente.sugerencias(texto)
    override suspend fun radio(videoId: String): List<Cancion> = cliente.radio(videoId)
    override suspend fun artista(nombre: String): ArtistaEnLinea? = cliente.artista(nombre)
    override suspend fun disco(id: String): DiscoEnLinea? = cliente.disco(id)
    override suspend fun mas(enlace: EnlaceEnLinea): List<AlbumEnLinea> = cliente.mas(enlace)
    override suspend fun listasActuales(): List<ListaEnLinea> = cliente.listasActuales()
    override suspend fun cancionesDeLista(id: String): List<Cancion> = cliente.cancionesDeLista(id)
    override suspend fun generos(): List<GeneroEnLinea> = cliente.generos()
    override suspend fun paginaGenero(id: String, params: String?): List<SeccionListas> = cliente.paginaGenero(id, params)
    override fun miniatura(videoId: String): String? = cliente.miniatura(videoId)
    override suspend fun resolver(videoId: String, renovar: Boolean): AudioEnLinea = cliente.resolver(videoId, renovar)
    override suspend fun videoMusical(titulo: String, artistas: List<String>): String? = cliente.videoMusical(titulo, artistas)
    override suspend fun descargarAudio(videoId: String, destino: java.io.File, alta: Boolean) = cliente.descargarAudio(videoId, destino, alta)
    override suspend fun descargarVideo(videoId: String, destino: VideoEnDisco, posicion: () -> Long) = cliente.descargarVideo(videoId, destino, posicion)
}
