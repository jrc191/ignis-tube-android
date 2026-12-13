package dev.arranque.musica.enlinea

import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.pages.SearchFilter
import com.metrolist.innertubex.pages.SongItem
import com.metrolist.innertubex.pages.searchPage
import dev.arranque.musica.domain.AudioEnLinea
import dev.arranque.musica.domain.CatalogoEnLinea
import dev.arranque.musica.domain.ResolutorAudio
import dev.arranque.musica.domain.ResultadosEnLinea
import dev.arranque.musica.domain.UriEnLinea
import dev.arranque.musica.domain.cancionEnLinea
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.compression.ContentEncoding
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * YouTube Music sin cuenta, con InnerTubeX: busca canciones y convierte un id de vídeo en el enlace de su audio.
 * Sin tokens de atestación (PO token): InnerTubeX prueba los clientes que no los necesitan.
 */
class ClienteYouTube : CatalogoEnLinea, ResolutorAudio {
    private val json = Json { ignoreUnknownKeys = true }
    private val http = HttpClient(OkHttp) {
        install(ContentNegotiation) { json(json) }
        install(ContentEncoding) {
            gzip(0.9F)
            deflate(0.8F)
        }
        install(HttpTimeout) {
            requestTimeoutMillis = 30_000
            connectTimeoutMillis = 15_000
            socketTimeoutMillis = 30_000
        }
        expectSuccess = false
    }
    private val tube = InnerTube(http)
    private val cifrado = YouTubeCipherService(http)
    private val extractor = InnerTubeExtractor(
        configParser = YtConfigParserImpl(http, tube, cipherService = cifrado),
        cipherService = cifrado,
        innerTube = tube,
    )

    /** Solo audio por HTTP con rangos: el reproductor no sabe leer SABR ni HLS de YouTube. */
    private val pistas = ContentHints().withStreamCapabilities(
        allowHls = false,
        allowSabr = false,
        allowBoundedRange = true,
        allowProgressive = false,
    )

    private val miniaturas = ConcurrentHashMap<String, String>()
    private val resueltos = ConcurrentHashMap<String, AudioEnLinea>()

    override suspend fun buscar(consulta: String): ResultadosEnLinea {
        val pagina = tube.searchPage(consulta, SearchFilter.SONGS)
        val canciones = pagina.items.filterIsInstance<SongItem>().mapNotNull { s ->
            if (UriEnLinea.videoId(UriEnLinea.ESQUEMA + s.id) == null) return@mapNotNull null
            s.thumbnail?.let { miniaturas[s.id] = ampliar(it) }
            cancionEnLinea(s.id, s.title, s.artists.map { it.name }, s.album?.name, (s.durationSeconds ?: 0) * 1000L)
        }
        return ResultadosEnLinea(canciones)
    }

    override fun miniatura(videoId: String): String? =
        miniaturas[videoId] ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"

    // expiresAt es un kotlin.time.Instant, experimental en algunas versiones de Kotlin.
    @OptIn(kotlin.time.ExperimentalTime::class)
    override suspend fun resolver(videoId: String, renovar: Boolean): AudioEnLinea {
        if (!renovar) resueltos[videoId]?.takeIf { it.vigente(System.currentTimeMillis()) }?.let { return it }
        val s = extractor.extract(videoId, pistas) ?: throw IOException("YouTube no da audio para $videoId")
        val audio = AudioEnLinea(
            videoId = videoId,
            url = s.audioUrl,
            cabeceras = s.headers,
            tamano = s.contentLengthBytes?.takeIf { it > 0 },
            // Como mucho 1 MiB por petición (lo que usa Metrolist); algunos clientes piden menos.
            trozo = s.rangeChunkSizeBytes.coerceIn(64L * 1024, 1024L * 1024),
            caducaMs = s.expiresAt?.toEpochMilliseconds(),
            mime = s.mimeType,
        )
        resueltos[videoId] = audio
        return audio
    }

    companion object {
        /** Las miniaturas de YouTube Music llevan el tamaño en la URL («=w120-h120…»): se piden más grandes. */
        internal fun ampliar(url: String): String = url.replace(Regex("=w\\d+-h\\d+"), "=w544-h544")
    }
}
