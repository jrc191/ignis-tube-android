package dev.arranque.musica.enlinea

import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.ExtractedStream
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.StreamResolveException
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.models.YouTubeClient
import com.metrolist.innertubex.pages.AlbumItem
import com.metrolist.innertubex.pages.ArtistItem
import com.metrolist.innertubex.pages.SearchFilter
import com.metrolist.innertubex.pages.SongItem
import com.metrolist.innertubex.pages.albumPage
import com.metrolist.innertubex.pages.artistPage
import com.metrolist.innertubex.pages.PlaylistItem
import com.metrolist.innertubex.pages.BrowseLink
import com.metrolist.innertubex.pages.browsePage
import com.metrolist.innertubex.pages.moodsAndGenres
import com.metrolist.innertubex.pages.home
import com.metrolist.innertubex.pages.playlistPage
import com.metrolist.innertubex.pages.searchPage
import com.metrolist.innertubex.pages.watchQueue
import com.metrolist.innertubex.sabr.ExperimentalSabrApi
import com.metrolist.innertubex.sabr.SabrBootstrap
import com.metrolist.innertubex.sabr.SabrFailureKind
import com.metrolist.innertubex.sabr.SabrFormatId
import com.metrolist.innertubex.sabr.SabrProtocolException
import com.metrolist.innertubex.sabr.SabrVideoStream
import dev.arranque.musica.domain.AlbumEnLinea
import dev.arranque.musica.domain.ArtistaEnLinea
import dev.arranque.musica.domain.ArtistaResumen
import dev.arranque.musica.domain.DiscoEnLinea
import dev.arranque.musica.domain.ElementoEnLinea
import dev.arranque.musica.domain.GeneroEnLinea
import dev.arranque.musica.domain.SeccionListas
import dev.arranque.musica.domain.ListaEnLinea
import dev.arranque.musica.domain.ReglasBusqueda
import dev.arranque.musica.domain.EnlaceEnLinea
import dev.arranque.musica.domain.AudioEnLinea
import dev.arranque.musica.domain.AudioNoDisponible
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.CatalogoEnLinea
import dev.arranque.musica.domain.NombresMusica
import dev.arranque.musica.domain.PoliticaRed
import dev.arranque.musica.domain.RedNoPermitida
import dev.arranque.musica.domain.ReglasRed
import dev.arranque.musica.domain.ResolutorAudio
import dev.arranque.musica.domain.ResultadosEnLinea
import dev.arranque.musica.domain.SeccionAlbumes
import dev.arranque.musica.domain.UriEnLinea
import dev.arranque.musica.domain.CandidatoVideo
import dev.arranque.musica.domain.ReglasVideo
import dev.arranque.musica.domain.VideoEnDisco
import dev.arranque.musica.domain.VideosEnLinea
import dev.arranque.musica.domain.cancionEnLinea
import io.ktor.client.HttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.compression.ContentEncoding
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Protocol

/**
 * YouTube Music sin cuenta, con InnerTubeX: busca canciones y convierte un id de vídeo en el enlace de su audio.
 * Sin tokens de atestación (PO token): InnerTubeX prueba los clientes que no los necesitan. `politica` se consulta antes
 * de cada petición: si la red no está permitida, lanza [RedNoPermitida]; con ahorro, pide el audio de menos calidad.
 */
class ClienteYouTube(private val politica: () -> PoliticaRed?) : CatalogoEnLinea, ResolutorAudio, VideosEnLinea {
    private val json = Json { ignoreUnknownKeys = true }
    private val http = crearHttp(OkHttpClient())
    private val tube = InnerTube(http)
    private val cifrado = YouTubeCipherService(http)

    private fun crearHttp(conexiones: OkHttpClient) = HttpClient(OkHttp) {
        engine { preconfigured = conexiones }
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

    /**
     * Una vía propia para pedir audio y vídeo. YouTube rechaza («no disponible») muchas peticiones sin cuenta según la conexión
     * por la que le llegan, y por la que acepta una las acepta todas. Medido con canciones que fallaban: por HTTP/2, como las
     * búsquedas, casi nunca entran; por HTTP/1.1 y con el visitante de la sesión, a la primera o a la segunda.
     */
    private inner class Canal(visitante: String?) {
        private val propio = crearHttp(
            sesiones.newBuilder().protocols(listOf(Protocol.HTTP_1_1)).connectionPool(ConnectionPool()).dispatcher(Dispatcher()).build(),
        )
        private val tubePropio = InnerTube(propio).also { if (visitante != null) it.visitorData = visitante }
        val extractor = InnerTubeExtractor(
            configParser = YtConfigParserImpl(propio, tubePropio, cipherService = cifrado),
            cipherService = cifrado,
            innerTube = tubePropio,
        )

        fun cerrar() = propio.close()
    }

    /** Todos los canales comparten las sesiones TLS: YouTube acepta mejor una conexión reanudada. */
    private val sesiones = OkHttpClient()

    /** Recuerda el último canal por el que YouTube aceptó una petición. */
    private class Via<T> {
        @Volatile var bueno: T? = null
    }
    private val viaAudio = Via<Canal>()
    /** Aparte de la del audio: a algunos visitantes YouTube les da las canciones enteras, pero corta los vídeos al minuto. */
    private val viaVideo = Via<Canal>()

    /** Solo audio por HTTP con rangos: el reproductor no sabe leer SABR ni HLS de YouTube. */
    private val pistas = ContentHints().withStreamCapabilities(
        allowHls = false,
        allowSabr = false,
        allowBoundedRange = true,
        allowProgressive = false,
    )

    /**
     * Para el vídeo del reproductor, como mucho de `altura` puntos. YouTube ya solo lo da por SABR (su protocolo de trozos), que
     * InnerTubeX sabe leer; por enlaces normales no hay ninguno que valga sin token.
     */
    private fun pistasVideo(altura: Int) = ContentHints(wantVideo = true, maxVideoHeight = altura).withStreamCapabilities(
        allowHls = false,
        allowSabr = true,
        allowBoundedRange = false,
        allowProgressive = false,
    )
    /** Para el vídeo: cada petición dura lo que tarde en verse, así que no lleva tiempo máximo en total. */
    private val httpVideo by lazy {
        HttpClient(OkHttp) {
            install(HttpTimeout) {
                connectTimeoutMillis = 15_000
                socketTimeoutMillis = 30_000
            }
            expectSuccess = false
        }
    }
    /** Videoclip hallado por canción («título|artistas»); vacío si no tiene. */
    private val videoclips = ConcurrentHashMap<String, String>()

    private val miniaturas = ConcurrentHashMap<String, String>()
    private val resueltos = ConcurrentHashMap<String, AudioEnLinea>()

    private fun comprobarRed() {
        if (politica()?.permitida() == false) throw RedNoPermitida()
    }

    /**
     * Dos búsquedas a la vez: la general (resultado principal, artistas, discos), que trae pocas canciones, y la de
     * canciones. Si la general falla, quedan las canciones.
     */
    override suspend fun buscar(consulta: String): ResultadosEnLinea = coroutineScope {
        comprobarRed()
        val general = async {
            try { tube.searchPage(consulta) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        }
        val canciones = tube.searchPage(consulta, SearchFilter.SONGS).items.filterIsInstance<SongItem>().mapNotNull { cancionDe(it) }
        val secciones = general.await()?.sections.orEmpty()
        val elementos = secciones.flatMap { it.items }
        // El catálogo pone primero su «resultado principal».
        val principal = when (val p = secciones.firstOrNull()?.items?.firstOrNull()) {
            is ArtistItem -> ElementoEnLinea.DeArtista(resumenDe(p))
            is AlbumItem -> ElementoEnLinea.DeDisco(albumDe(p))
            is SongItem -> cancionDe(p)?.let { ElementoEnLinea.DeCancion(it) }
            else -> null
        }
        ReglasBusqueda.componer(
            consulta, canciones, principal,
            elementos.filterIsInstance<ArtistItem>().map(::resumenDe),
            elementos.filterIsInstance<AlbumItem>().map(::albumDe),
        )
    }

    private fun resumenDe(a: ArtistItem) = ArtistaResumen(a.id, a.title, a.thumbnail?.let(::ampliar))

    /** La radio de YouTube Music del vídeo (la lista automática «RDAMVM…», como la de Metrolist), sin él mismo. */
    override suspend fun radio(videoId: String): List<Cancion> {
        comprobarRed()
        val cola = tube.watchQueue(videoId = videoId, playlistId = "RDAMVM$videoId")
        return cola.items.items.mapNotNull { cancionDe(it) }.filter { UriEnLinea.videoId(it.uri) != videoId }
    }

    /**
     * Sugerencias de búsqueda de YouTube Music para lo escrito. InnerTubeX da la respuesta en crudo: se leen los
     * `searchSuggestionRenderer` (texto de la sugerencia en sus `runs`) y se descarta lo demás (artistas, canciones).
     */
    override suspend fun sugerencias(texto: String): List<String> {
        val q = texto.trim()
        if (q.length < 2) return emptyList()
        comprobarRed()
        val r = tube.getSearchSuggestions(YouTubeClient.WEB_REMIX, q)
        if (!r.status.isSuccess()) throw IOException("YouTube Music no da sugerencias (${r.status.value})")
        val salida = LinkedHashSet<String>()
        recogerSugerencias(json.parseToJsonElement(r.bodyAsText()), salida)
        return salida.filter { it.isNotBlank() }.take(MAX_SUGERENCIAS)
    }

    private fun recogerSugerencias(e: JsonElement, salida: MutableSet<String>) {
        when (e) {
            is JsonObject -> {
                (e["searchSuggestionRenderer"] as? JsonObject)?.let { s ->
                    val runs = ((s["suggestion"] as? JsonObject)?.get("runs") as? JsonArray).orEmpty()
                    salida += runs.joinToString("") { ((it as? JsonObject)?.get("text") as? JsonPrimitive)?.content.orEmpty() }.trim()
                    return
                }
                e.values.forEach { recogerSugerencias(it, salida) }
            }
            is JsonArray -> e.forEach { recogerSugerencias(it, salida) }
            else -> Unit
        }
    }

    /**
     * Busca entre los artistas el que se llama como `nombre` (normalizado) y lee su página. Los títulos de las secciones
     * vienen traducidos, así que se distinguen por lo que llevan: la primera con canciones son las populares; las que
     * llevan álbumes, filas de discos.
     */
    override suspend fun artista(nombre: String): ArtistaEnLinea? {
        val q = nombre.trim()
        if (q.isEmpty()) return null
        comprobarRed()
        val encontrado = tube.searchPage(q, SearchFilter.ARTISTS).items.filterIsInstance<ArtistItem>()
            .firstOrNull { NombresMusica.mismoArtista(it.title, q) } ?: return null
        comprobarRed()
        val pagina = tube.artistPage(encontrado.id) ?: return null
        val nombreArtista = pagina.artist.title.ifBlank { encontrado.title }
        val seccionPopulares = pagina.sections.firstOrNull { s -> s.items.any { it is SongItem } }
        val populares = seccionPopulares?.items.orEmpty()
            .filterIsInstance<SongItem>().mapNotNull { cancionDe(it, nombreArtista) }
            .distinctBy { it.id }
        // «Ver todo» de las populares: una lista («VL…») con las cien más escuchadas.
        val todas = seccionPopulares?.more?.id?.takeIf { it.startsWith("VL") }?.removePrefix("VL")
        val secciones = pagina.sections.mapNotNull { s ->
            val albumes = s.items.filterIsInstance<AlbumItem>().distinctBy { it.id }.map(::albumDe)
            if (albumes.isEmpty()) null
            else SeccionAlbumes(s.title?.takeIf { it.isNotBlank() } ?: "Álbumes", albumes, s.more?.let { EnlaceEnLinea(it.id, it.params) })
        }
        val similares = pagina.sections.flatMap { s -> s.items.filterIsInstance<ArtistItem>() }
            .filter { it.id != encontrado.id }.distinctBy { it.id }
            .map(::resumenDe)
        // La de la búsqueda es el retrato cuadrado; la de la página, el banner apaisado de la cabecera (va tal cual:
        // ampliar() la haría cuadrada).
        val foto = (encontrado.thumbnail ?: pagina.artist.thumbnail)?.let(::ampliar)
        return ArtistaEnLinea(
            encontrado.id, nombreArtista, foto, populares, secciones,
            banner = pagina.artist.thumbnail, oyentes = pagina.subscriberCountText, similares = similares, todas = todas,
        )
    }

    private fun albumDe(a: AlbumItem) = AlbumEnLinea(a.id, a.title, a.year, a.thumbnail?.let(::ampliar), a.artists.joinToString(", ") { it.name })

    override suspend fun buscarAlbumes(consulta: String): List<AlbumEnLinea> {
        comprobarRed()
        return tube.searchPage(consulta, SearchFilter.ALBUMS).items.filterIsInstance<AlbumItem>().distinctBy { it.id }.map(::albumDe)
    }

    override suspend fun disco(id: String): DiscoEnLinea? {
        comprobarRed()
        val p = tube.albumPage(id) ?: return null
        val artista = p.album.artists.joinToString(", ") { it.name }
        val canciones = p.songs.mapNotNull { cancionDe(it, artista.ifBlank { null }) }.distinctBy { it.id }
        return DiscoEnLinea(albumDe(p.album), p.type, artista, canciones)
    }

    /** Las listas de la portada de YouTube Music (sin cuenta: las de actualidad, géneros, éxitos del momento…). */
    override suspend fun listasActuales(): List<ListaEnLinea> {
        comprobarRed()
        return tube.home().sections.flatMap { it.items }.filterIsInstance<PlaylistItem>().distinctBy { it.id }.map { p ->
            ListaEnLinea(p.playlistId, p.title, p.author?.name ?: p.subtitle.orEmpty(), p.thumbnail?.let(::ampliar))
        }
    }

    override suspend fun cancionesDeLista(id: String): List<Cancion> {
        comprobarRed()
        val p = tube.playlistPage(id) ?: return emptyList()
        return p.items.items.filterIsInstance<SongItem>().mapNotNull { cancionDe(it) }.distinctBy { it.id }
    }

    /** «Géneros y momentos» de YouTube Music: cada botón con su color (la franja que el catálogo pinta a su izquierda). */
    override suspend fun generos(): List<GeneroEnLinea> {
        comprobarRed()
        return tube.moodsAndGenres().sections.flatMap { s ->
            s.items.filterIsInstance<BrowseLink>().map { GeneroEnLinea(it.id, it.params, it.title, it.color, s.title) }
        }.distinctBy { it.id to it.params }
    }

    /** La página de un género: sus filas de listas (las que no traen ninguna se quitan). */
    override suspend fun paginaGenero(id: String, params: String?): List<SeccionListas> {
        comprobarRed()
        return tube.browsePage(id, params).sections.mapNotNull { s ->
            val listas = s.items.filterIsInstance<PlaylistItem>().distinctBy { it.id }.map { p ->
                ListaEnLinea(p.playlistId, p.title, p.author?.name ?: p.subtitle.orEmpty(), p.thumbnail?.let(::ampliar))
            }
            if (listas.isEmpty()) null else SeccionListas(s.title.orEmpty(), listas)
        }
    }

    override suspend fun mas(enlace: EnlaceEnLinea): List<AlbumEnLinea> {
        comprobarRed()
        return tube.browsePage(enlace.id, enlace.params).sections.flatMap { it.items }
            .filterIsInstance<AlbumItem>().distinctBy { it.id }.map(::albumDe)
    }

    /** La canción de un resultado, recordando su miniatura; null si el id no es de un vídeo. */
    private fun cancionDe(s: SongItem, artistaPorDefecto: String? = null): Cancion? {
        if (UriEnLinea.videoId(UriEnLinea.ESQUEMA + s.id) == null) return null
        s.thumbnail?.let { miniaturas[s.id] = ampliar(it) }
        val artistas = s.artists.map { it.name }.filter { it.isNotBlank() }.ifEmpty { listOfNotNull(artistaPorDefecto) }
        return cancionEnLinea(s.id, s.title, artistas, s.album?.name, (s.durationSeconds ?: 0) * 1000L)
    }

    override fun miniatura(videoId: String): String? {
        val ahorro = politica()?.ahorro == true
        return miniaturas[videoId]?.let { ReglasRed.miniatura(it, ahorro) }
            ?: "https://i.ytimg.com/vi/$videoId/${if (ahorro) "mqdefault" else "hqdefault"}.jpg"
    }

    // Con ahorro, el formato de menos bitrate (InnerTubeX prefiere mp4/AAC); si no, el de siempre.
    override suspend fun resolver(videoId: String, renovar: Boolean): AudioEnLinea =
        resolver(videoId, renovar, if (politica()?.ahorro == true) AudioQuality.LOW else AudioQuality.AUTO)

    // expiresAt es un kotlin.time.Instant, experimental en algunas versiones de Kotlin.
    @OptIn(kotlin.time.ExperimentalTime::class)
    private suspend fun resolver(videoId: String, renovar: Boolean, calidad: AudioQuality): AudioEnLinea {
        comprobarRed()
        val clave = "$videoId|$calidad"
        if (!renovar) resueltos[clave]?.takeIf { it.vigente(System.currentTimeMillis()) }?.let { return it }
        val s = try {
            insistir(viaAudio) { it.extract(videoId, pistas, audioQuality = calidad) }
        } catch (e: StreamResolveException) {
            throw if (esRechazo(e)) AudioNoDisponible(videoId, e) else e
        } ?: throw AudioNoDisponible(videoId)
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
        resueltos[clave] = audio
        return audio
    }

    /**
     * Pide por el canal que ya funcionó y, si no hay o YouTube la rechaza, por otros nuevos hasta que acepte. Con el mismo no
     * sirve insistir: InnerTubeX recuerda un minuto el rechazo y contesta sin preguntar.
     */
    private suspend fun insistir(via: Via<Canal>, otroVisitante: Boolean = false, pedir: suspend (InnerTubeExtractor) -> ExtractedStream?): ExtractedStream? {
        var fallo: StreamResolveException? = null
        repeat(INTENTOS) { i ->
            comprobarRed()
            val bueno = via.bueno.takeIf { i == 0 }
            val canal = bueno ?: Canal(visitante(otro = otroVisitante || i >= 2))
            var vale = false
            try {
                return pedir(canal.extractor).also {
                    vale = true
                    via.bueno = canal
                }
            } catch (e: StreamResolveException) {
                if (!esRechazo(e)) throw e
                fallo = e
            } finally {
                if (!vale && bueno == null) canal.cerrar()
            }
        }
        throw checkNotNull(fallo)
    }

    /**
     * El visitante anónimo de la sesión u `otro` recién pedido: a algunos YouTube no les acepta ninguna canción. Sin visitante
     * ni se llega a hacer la petición buena, y al abrir la app no lo hay hasta la primera búsqueda.
     */
    private suspend fun visitante(otro: Boolean): String? {
        val sesion = tube.visitorData
        if (!otro && sesion != null) return sesion
        return try {
            tube.fetchFreshVisitorData() ?: sesion
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            sesion
        }
    }

    override suspend fun descargarAudio(videoId: String, destino: java.io.File, alta: Boolean) {
        val a = resolver(videoId, renovar = false, calidad = if (alta) AudioQuality.AUTO else AudioQuality.LOW)
        destino.outputStream().use { s ->
            var pos = 0L
            while ((a.tamano ?: Long.MAX_VALUE) > pos && pos < MAX_AUDIO) {
                comprobarRed()
                val fin = a.finTrozo(pos)
                val r = httpVideo.get(a.url) {
                    a.cabeceras.forEach { (k, v) -> header(k, v) }
                    header("Range", "bytes=$pos-$fin")
                }
                // Sin tamaño conocido, pedir más allá del final contesta 416: ya está entero.
                if (r.status.value == 416 && pos > 0) break
                if (!r.status.isSuccess()) throw IOException("audio de $videoId: HTTP ${r.status.value}")
                val b = r.body<ByteArray>()
                s.write(b)
                pos += b.size
                if (b.isEmpty() || r.status.value == 200 || b.size < fin - (pos - b.size) + 1) break
            }
        }
    }

    override suspend fun videoMusical(titulo: String, artistas: List<String>): String? {
        comprobarRed()
        val clave = "$titulo|${artistas.joinToString(",")}"
        videoclips[clave]?.let { return it.ifEmpty { null } }
        val q = listOf(titulo, artistas.firstOrNull().orEmpty()).filter { it.isNotBlank() }.joinToString(" ")
        val candidatos = tube.searchPage(q, SearchFilter.VIDEOS).items.filterIsInstance<SongItem>().take(12)
            .map { CandidatoVideo(it.id, it.title, it.artists.map { a -> a.name }, it.musicVideoType) }
        val id = ReglasVideo.elegir(titulo, artistas, candidatos)
        videoclips[clave] = id.orEmpty()
        return id
    }

    /**
     * Baja el vídeo y, si YouTube lo corta (al minuto, a algunos visitantes), sigue por donde iba con otro visitante. El que lo
     * da entero se queda para los siguientes.
     */
    @OptIn(ExperimentalSabrApi::class)
    override suspend fun descargarVideo(videoId: String, destino: VideoEnDisco, altura: Int, posicion: () -> Long) {
        var formato: Pair<SabrFormatId?, Long?>? = null
        var escritos = 0L
        var cortes = 0
        while (true) {
            val arranque = pedirVideo(videoId, altura, otroVisitante = cortes > 0)
            val este = arranque.selectedVideoFormat to arranque.selectedVideoContentLengthBytes
            try {
                // Los trozos solo encajan si son del mismo archivo.
                if (formato != null && formato != este) throw IOException("YouTube ha dado otro formato para seguir el vídeo")
                formato = este
                // Al seguir se pide desde un poco antes: lo que ya está no se escribe otra vez.
                val desde = if (escritos == 0L) 0L else (destino.hastaMs - SOLAPE_MS).coerceAtLeast(0L)
                SabrVideoStream(httpVideo, arranque, playbackPositionMs = posicion, initialPlayerTimeMs = desde).chunks().collect { t ->
                    comprobarRed()
                    if (t.endRangeExclusive <= escritos) return@collect
                    if (t.startRange > escritos) throw IOException("Falta un trozo del vídeo")
                    val nuevos = if (t.startRange == escritos) t.data else t.data.copyOfRange((escritos - t.startRange).toInt(), t.data.size)
                    destino.escribir(nuevos, (t.startMs ?: 0L) + (t.durationMs ?: 0L))
                    escritos = t.endRangeExclusive
                }
                return
            } catch (e: SabrProtocolException) {
                viaVideo.bueno = null
                if (e.kind != SabrFailureKind.ATTESTATION_REQUIRED || ++cortes == INTENTOS) throw IOException("SABR ${e.kind.name}: ${e.message}", e)
            } catch (e: IOException) {
                if (cortes == 0 || e is RedNoPermitida || ++cortes >= INTENTOS) throw e
                viaVideo.bueno = null
            }
        }
    }

    private suspend fun pedirVideo(videoId: String, altura: Int, otroVisitante: Boolean): SabrBootstrap {
        val s = try {
            insistir(viaVideo, otroVisitante) { it.extract(videoId, pistasVideo(altura), audioQuality = AudioQuality.LOW) }
        } catch (e: StreamResolveException) {
            // Qué ha respondido cada cliente: sin eso no se sabe por qué falla.
            val intentos = e.diagnostics?.attempts.orEmpty().filterNot { it.outcome.startsWith("selection:") }.joinToString { "${it.clientName} ${it.outcome}" }
            throw IOException(listOf(e.reason.name, intentos).filter { it.isNotEmpty() }.joinToString(": "), e)
        }
        return s?.sabrVideoBootstrap ?: throw IOException("sin vídeo SABR (${s?.clientName})")
    }

    companion object {
        private const val MAX_SUGERENCIAS = 6
        private const val INTENTOS = 8
        /** Lo que se vuelve a pedir de lo ya bajado al seguir un vídeo cortado, para no dejar huecos. */
        private const val SOLAPE_MS = 8_000L
        /**
         * Fallos que pueden ser de esa petición y no de la canción. InnerTubeX llama NETWORK también a que YouTube conteste con
         * una página que no se entiende (pasa al abrir la app): solo es de la red si lo causó un error de conexión.
         */
        private fun esRechazo(e: StreamResolveException): Boolean = when (e.reason) {
            StreamResolveException.Reason.UNAVAILABLE, StreamResolveException.Reason.NO_PLAYABLE_STREAM -> true
            StreamResolveException.Reason.NETWORK -> generateSequence(e.cause) { it.cause }.take(10).none { it is IOException }
            else -> false
        }
        /** Una canción en la calidad más baja ocupa uno o dos MB. */
        private const val MAX_AUDIO = 16L * 1024 * 1024
        /** Las miniaturas de YouTube Music llevan el tamaño en la URL («=w120-h120…»): se piden más grandes. */
        internal fun ampliar(url: String): String = url.replace(Regex("=w\\d+-h\\d+"), "=w544-h544")
    }
}
