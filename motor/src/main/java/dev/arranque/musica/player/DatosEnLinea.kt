package dev.arranque.musica.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import dev.arranque.musica.domain.AudioEnLinea
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.PoliticaRed
import dev.arranque.musica.domain.RedNoPermitida
import dev.arranque.musica.domain.ResolutorAudio
import dev.arranque.musica.domain.UriEnLinea
import kotlinx.coroutines.runBlocking
import java.io.IOException

/** Quién convierte las canciones `yt://` en audio. Lo pone la app al arrancar; sin él, esas canciones fallan al abrirse. */
object FuentesEnLinea {
    @Volatile var resolutor: ResolutorAudio? = null
    /** «Solo con Wi-Fi» y «Ahorro de datos». Sin ella, todo permitido. */
    @Volatile var politica: PoliticaRed? = null
    /** URL https de la portada de un vídeo (para la notificación y la pantalla de bloqueo), o null si no se sabe. */
    @Volatile var portada: ((videoId: String) -> String?)? = null
    /**
     * Cabeceras para las uri http(s) que no son de YouTube: la tele pide el audio al móvil con su token
     * (`Authorization: Bearer …`). Null o vacío = sin cabeceras.
     */
    @Volatile var cabeceras: ((uri: String) -> Map<String, String>)? = null
    /** Radio al acabar la cola: canciones parecidas a una de YouTube. Null o lista vacía = sin radio. */
    @Volatile var radio: (suspend (semilla: Cancion) -> List<Cancion>)? = null
    /**
     * Ignis Tube TV: la misma canción en YouTube Music, para oírla cuando su archivo no se puede (el móvil no responde, o
     * la tele no lee el formato). Null = sin respaldo. Con respaldo, una canción que no suena de ninguna forma se salta
     * sola en lugar de quedarse parada con el aviso de error.
     */
    @Volatile var respaldo: (suspend (Cancion) -> Cancion?)? = null
    /**
     * Ignis Tube TV: si ya se sabe que el archivo de esta canción no va a llegar (el móvil no responde): se pasa al
     * respaldo sin esperar a que falle la conexión.
     */
    @Volatile var inalcanzable: ((Cancion) -> Boolean)? = null
    /** Tu copia de una canción de YouTube Music, si la tienes en la biblioteca: suena esa. Null = siempre la de YouTube. */
    @Volatile var copiaLocal: ((Cancion) -> Cancion?)? = null
    /** Si ahora se puede bajar por adelantado lo que viene en la cola. Null = nunca. */
    @Volatile var adelantar: (() -> Boolean)? = null
    /** Archivos que ya no se pudieron oír (ids): de esas canciones suena la de YouTube. */
    val fallidas: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** Lo que suena al pedir `c`: tu copia si la tienes y se puede oír; si no, la misma `c`. */
    fun preferirLocal(c: Cancion): Cancion {
        if (UriEnLinea.origen(c.uri) != dev.arranque.musica.domain.Origen.YOUTUBE) return c
        val copia = copiaLocal?.invoke(c) ?: return c
        return if (copia.id in fallidas || inalcanzable?.invoke(copia) == true) c else copia
    }

    /** Lanza [RedNoPermitida] si ahora no se puede pedir nada a YouTube Music. */
    fun comprobarRed() {
        if (politica?.permitida() == false) throw RedNoPermitida()
    }
}

/** Fábrica de datos del reproductor: los archivos de siempre y, además, las canciones `yt://`. */
@UnstableApi
class FabricaDatos(contexto: Context) : DataSource.Factory {
    private val normal = DefaultDataSource.Factory(contexto)
    private val http = DefaultHttpDataSource.Factory()
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(30_000)

    override fun createDataSource(): DataSource = DatosEnLinea(normal.createDataSource(), http)
}

/**
 * Abre `yt://<videoId>` pidiendo el enlace al [ResolutorAudio] (justo al abrir: caducan) y lo lee por HTTP en trozos de
 * [AudioEnLinea.trozo] bytes, porque YouTube corta o frena las descargas largas. Si el enlace ya no vale (403/410) pide
 * otro una vez. Antes de cada petición mira la política de red ([FuentesEnLinea.comprobarRed]). Cualquier otra uri va al
 * [DataSource] normal.
 *
 * Lo que llega se guarda en [CacheAudio]: si la canción ya está entera se lee de ahí, sin pedir nada, y si está a medias solo se
 * pide lo que falta.
 */
@UnstableApi
class DatosEnLinea(
    private val normal: DataSource,
    private val http: HttpDataSource.Factory,
) : DataSource {
    private val oyentes = mutableListOf<TransferListener>()
    private var actual: DataSource? = null
    private var uri: Uri? = null
    private var videoId: String? = null
    private var audio: AudioEnLinea? = null
    /** Se lee de un archivo (local, o la canción entera de la caché): lo hace todo el [DataSource] normal. */
    private var deArchivo = false
    private var parcial: CacheAudio.Parcial? = null
    /** Lo que se está leyendo se va guardando. */
    internal val seGuarda: Boolean get() = deArchivo || parcial?.cerrado == false
    private var renovado = false
    private var pos = 0L
    /** Bytes que faltan por leer de lo pedido; [C.LENGTH_UNSET] si no se sabe. */
    private var restante = C.LENGTH_UNSET.toLong()
    /** Bytes que faltan del trozo abierto. */
    private var enTrozo = 0L

    override fun addTransferListener(transferListener: TransferListener) {
        normal.addTransferListener(transferListener)
        oyentes += transferListener
    }

    override fun open(dataSpec: DataSpec): Long {
        val id = UriEnLinea.videoId(dataSpec.uri.toString())
        if (id == null) {
            actual = normal
            deArchivo = true
            val uriTexto = dataSpec.uri.toString()
            val extra = if (uriTexto.startsWith("http")) FuentesEnLinea.cabeceras?.invoke(uriTexto).orEmpty() else emptyMap()
            return normal.open(if (extra.isEmpty()) dataSpec else dataSpec.withAdditionalHeaders(extra))
        }
        uri = dataSpec.uri
        videoId = id
        renovado = false
        pos = dataSpec.position
        CacheAudio.entera(id)?.let { f ->
            try {
                actual = normal
                return normal.open(dataSpec.buildUpon().setUri(Uri.fromFile(f)).build()).also { deArchivo = true }
            } catch (_: IOException) {
                // Android la acaba de borrar: se pide como si no estuviera.
                normal.close()
                actual = null
            }
        }
        // Si lo que se pide ya ha llegado, ni siquiera hace falta el enlace.
        parcial = CacheAudio.parcial(id)?.takeIf { it.seguidos(pos) > 0 }
        val tamano = parcial?.tamano ?: resolver(renovar = false).tamano
        restante = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            tamano != null -> tamano - pos
            else -> C.LENGTH_UNSET.toLong()
        }
        if (restante != 0L && (parcial?.seguidos(pos) ?: 0) == 0L) abrirTrozo()
        return restante
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (deArchivo) return checkNotNull(actual).read(buffer, offset, length)
        if (restante == 0L) return C.RESULT_END_OF_INPUT
        if (enTrozo == 0L) {
            actual?.close()
            actual = null
            val pedidos = if (restante == C.LENGTH_UNSET.toLong()) length else minOf(restante, length.toLong()).toInt()
            val n = parcial?.leer(pos, buffer, offset, pedidos) ?: 0
            if (n > 0) {
                pos += n
                if (restante != C.LENGTH_UNSET.toLong()) restante -= n
                return n
            }
            abrirTrozo()
        }
        val n = checkNotNull(actual).read(buffer, offset, length)
        if (n == C.RESULT_END_OF_INPUT) return n
        parcial?.escribir(pos, buffer, offset, n)
        pos += n
        enTrozo -= n
        if (restante != C.LENGTH_UNSET.toLong()) restante -= n
        return n
    }

    override fun getUri(): Uri? = uri ?: normal.uri

    override fun getResponseHeaders(): Map<String, List<String>> = actual?.responseHeaders ?: emptyMap()

    override fun close() {
        try {
            actual?.close()
        } finally {
            actual = null
            audio = null
            deArchivo = false
            parcial = null
            enTrozo = 0
            uri = null
            videoId = null
        }
    }

    /** Abre el trozo que empieza en [pos]. Si el enlace caducó, pide uno nuevo (una vez por apertura) y reintenta. */
    private fun abrirTrozo() {
        FuentesEnLinea.comprobarRed()
        try {
            abrirTrozoCon(audio ?: resolver(renovar = false))
        } catch (e: HttpDataSource.InvalidResponseCodeException) {
            if (renovado || (e.responseCode != 403 && e.responseCode != 410)) throw e
            renovado = true
            abrirTrozoCon(resolver(renovar = true))
        }
    }

    private fun abrirTrozoCon(a: AudioEnLinea) {
        // Hasta donde empiece lo que ya se tiene.
        val hueco = parcial?.let { it.siguiente(pos) - pos }
        val pedidos = listOfNotNull(restante.takeIf { it != C.LENGTH_UNSET.toLong() }, hueco).minOrNull()
        // Sin tamaño ni límite no se sabe dónde acaba: se pide de una vez.
        val largo = if (a.tamano == null && pedidos == null) C.LENGTH_UNSET.toLong() else a.finTrozo(pos, pedidos) - pos + 1
        val spec = DataSpec.Builder()
            .setUri(a.url)
            .setPosition(pos)
            .setLength(largo)
            .setHttpRequestHeaders(a.cabeceras)
            .build()
        val fuente = http.createDataSource()
        oyentes.forEach(fuente::addTransferListener)
        try {
            fuente.open(spec)
        } catch (e: IOException) {
            fuente.close()
            throw e
        }
        actual = fuente
        enTrozo = if (largo == C.LENGTH_UNSET.toLong()) Long.MAX_VALUE else largo
    }

    private fun resolver(renovar: Boolean): AudioEnLinea {
        val id = checkNotNull(videoId)
        val r = FuentesEnLinea.resolutor ?: throw IOException("No hay catálogo en línea para abrir $id")
        FuentesEnLinea.comprobarRed()
        val a = try {
            runBlocking { r.resolver(id, renovar) }
        } catch (e: IOException) {
            throw e
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw java.io.InterruptedIOException("Se canceló la búsqueda del audio de $id")
        } catch (e: Exception) {
            throw IOException("No se encontró el audio de $id", e)
        }
        audio = a
        val antes = parcial
        parcial = CacheAudio.parcial(a)
        // Ya se había leído un trozo de otro archivo (otra calidad): no se pueden juntar.
        if (antes != null && antes.tamano != a.tamano) throw IOException("El audio de $id ha cambiado")
        return a
    }
}
