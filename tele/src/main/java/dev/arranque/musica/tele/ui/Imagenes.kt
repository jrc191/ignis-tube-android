package dev.arranque.musica.tele.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.UriEnLinea
import dev.arranque.musica.enlinea.YouTubeMusic
import dev.arranque.musica.tele.red.Movil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Portadas y fotos de la tele: del móvil (con su token) o de YouTube Music. Las ya vistas quedan en memoria. */
object Imagenes {
    private const val MAX_BYTES = 3 * 1024 * 1024
    private val cache = LruCache<String, ImageBitmap>(160)

    fun enMemoria(url: String): ImageBitmap? = cache.get(url)

    /** URL de la portada de una canción: la del móvil si es suya; la miniatura si es de YouTube. */
    fun urlDe(c: Cancion, lado: Int): String? =
        UriEnLinea.videoId(c.uri)?.let { YouTubeMusic.miniatura(it) } ?: Movil.urlPortada(c, lado)

    suspend fun cargar(url: String, lado: Int): ImageBitmap? {
        cache.get(url)?.let { return it }
        return withContext(Dispatchers.IO) { descargar(url)?.let { recortar(it, lado, "i.ytimg.com" in url) } }
            ?.asImageBitmap()?.also { cache.put(url, it) }
    }

    private fun descargar(url: String): ByteArray? {
        if (!url.startsWith("http")) return null
        return try {
            val con = URL(url).openConnection() as HttpURLConnection
            con.connectTimeout = 8_000
            con.readTimeout = 15_000
            Movil.cabeceras(url).forEach { (k, v) -> con.setRequestProperty(k, v) }
            try {
                if (con.responseCode != 200 || con.contentLengthLong > MAX_BYTES) return null
                con.inputStream.use { it.readBytes() }.takeIf { it.size <= MAX_BYTES }
            } finally {
                con.disconnect()
            }
        } catch (_: IOException) {
            null
        }
    }

    /** Cuadrada y como mucho de `lado` píxeles. Las de i.ytimg.com traen franjas negras (vídeo 16:9 en 4:3): fuera. */
    private fun recortar(bytes: ByteArray, lado: Int, franjas: Boolean): Bitmap? {
        val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val l = minOf(b.width, b.height, if (franjas) b.width * 9 / 16 else Int.MAX_VALUE)
        val cuadrada = Bitmap.createBitmap(b, (b.width - l) / 2, (b.height - l) / 2, l, l)
        return if (l > lado) Bitmap.createScaledBitmap(cuadrada, lado, lado, true) else cuadrada
    }
}

/** Imagen de `url` en un cuadrado de `tamano`; mientras carga (o si no hay), una nota. */
@Composable
fun ImagenTele(url: String?, tamano: Dp, forma: Shape, modifier: Modifier = Modifier, lado: Int = 512) {
    val inicial = remember(url) { url?.let(Imagenes::enMemoria) }
    val img by produceState(inicial, url) { if (value == null && url != null) value = Imagenes.cargar(url, lado) }
    Box(modifier.size(tamano).clip(forma).background(ColoresTele.Elevada), contentAlignment = Alignment.Center) {
        val i = img
        if (i != null) Image(i, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(IconosTele.Nota, null, Modifier.size(tamano / 3), tint = ColoresTele.TextoSec)
    }
}

@Composable
fun PortadaTele(c: Cancion?, tamano: Dp, forma: Shape, modifier: Modifier = Modifier, lado: Int = 512) {
    val url = remember(c?.id, c?.uri) { c?.let { Imagenes.urlDe(it, lado) } }
    ImagenTele(url, tamano, forma, modifier, lado)
}
