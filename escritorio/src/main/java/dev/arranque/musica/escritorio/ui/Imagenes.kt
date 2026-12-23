package dev.arranque.musica.escritorio.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.arranque.musica.domain.UriEnLinea
import dev.arranque.musica.escritorio.datos.Biblioteca
import dev.arranque.musica.escritorio.datos.Escaner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Portadas y fotos. Se guardan en el disco como llegan y en memoria ya reducidas al tamaño al que se pintan (una miniatura de 48
 * puntos no ocupa como una de 544), con un tope de memoria.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class Imagenes(
    private val dir: File, private val miniatura: (String) -> String?,
    /** Dirección y cabeceras de la portada de una canción del móvil. */
    private val delMovil: (String, Int) -> Pair<String, Map<String, String>>?,
) {
    private val http = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()
    private val cargas = Dispatchers.IO.limitedParallelism(4)
    private var bytes = 0L
    private val memoria = object : LinkedHashMap<String, ImageBitmap>(64, 0.75f, true) {}
    private val sinPortada = java.util.Collections.synchronizedSet(HashSet<String>())

    init { dir.mkdirs() }

    fun enMemoria(uri: String, lado: Int): ImageBitmap? = synchronized(memoria) { memoria["$uri|$lado"] }

    suspend fun cargar(uri: String, lado: Int): ImageBitmap? {
        enMemoria(uri, lado)?.let { return it }
        if (uri in sinPortada) return null
        return withContext(cargas) {
            val datos = try { leer(uri) } catch (e: CancellationException) { throw e } catch (_: Exception) { return@withContext null }
            if (datos == null) { sinPortada += uri; return@withContext null }
            val i = try { reducir(datos, lado, recortar = uri.startsWith(UriEnLinea.ESQUEMA)) } catch (_: Exception) { return@withContext null }
            synchronized(memoria) {
                memoria.put("$uri|$lado", i)?.let { bytes -= it.width * it.height * 4L }
                bytes += i.width * i.height * 4L
                val it = memoria.entries.iterator()
                while (bytes > MAX_MEMORIA && it.hasNext()) { val v = it.next().value; bytes -= v.width * v.height * 4L; it.remove() }
            }
            i
        }
    }

    /** Los bytes de la imagen; null si se sabe que no tiene (no se vuelve a pedir). */
    private fun leer(uri: String): ByteArray? {
        UriEnLinea.videoId(uri)?.let { return deRed(miniatura(it) ?: return null, emptyMap(), uri) }
        if (uri.startsWith(Biblioteca.ESQUEMA_MOVIL)) {
            val f = archivo(uri)
            if (f.isFile) return f.readBytes()
            val (url, c) = delMovil(uri.removePrefix(Biblioteca.ESQUEMA_MOVIL), 544) ?: throw java.io.IOException("Sin móvil")
            return deRed(url, c, uri)
        }
        if (uri.startsWith("https://") || uri.startsWith("http://")) return deRed(uri, emptyMap(), uri)
        return Escaner.portada(uri)
    }

    private fun archivo(clave: String) = File(dir, MessageDigest.getInstance("SHA-1").digest(clave.toByteArray()).joinToString("") { "%02x".format(it) })

    private fun deRed(url: String, cabeceras: Map<String, String>, clave: String): ByteArray? {
        // Las de YouTube cambian de miniatura según de dónde salga la canción: la clave lleva las dos cosas.
        val f = archivo(if (clave.startsWith(Biblioteca.ESQUEMA_MOVIL)) clave else url)
        if (f.isFile) { f.setLastModified(System.currentTimeMillis()); return f.readBytes() }
        http.newCall(Request.Builder().url(url).apply { cabeceras.forEach { (k, v) -> header(k, v) } }.build()).execute().use { r ->
            if (r.code == 404) return null
            if (!r.isSuccessful) throw java.io.IOException("HTTP ${r.code}")
            return r.body.bytes().also { f.writeBytes(it) }
        }
    }

    /** Se queda con lo más reciente hasta `limite` bytes. Se llama al arrancar. */
    fun recortarDisco(limite: Long = 200L * 1024 * 1024) {
        var suma = 0L
        dir.listFiles()?.sortedByDescending { it.lastModified() }?.forEach { suma += it.length(); if (suma > limite) it.delete() }
    }

    private fun reducir(datos: ByteArray, lado: Int, recortar: Boolean): ImageBitmap {
        val i = Image.makeFromEncoded(datos)
        // Las miniaturas 4:3 de YouTube llevan franjas negras y la portada en medio: se recorta el cuadrado de dentro.
        val dentro = if (recortar && i.width * 3 == i.height * 4) i.height * 0.75f else minOf(i.width, i.height).toFloat()
        val cuadrada = recortar || i.width <= i.height * 1.2f
        val origen = if (cuadrada) Rect.makeXYWH((i.width - dentro) / 2, (i.height - dentro) / 2, dentro, dentro) else Rect.makeWH(i.width.toFloat(), i.height.toFloat())
        val e = minOf(1f, lado / minOf(origen.width, origen.height))
        val w = (origen.width * e).toInt().coerceAtLeast(1); val h = (origen.height * e).toInt().coerceAtLeast(1)
        val b = Bitmap().apply { allocN32Pixels(w, h, true) }
        Canvas(b).drawImageRect(i, origen, Rect.makeWH(w.toFloat(), h.toFloat()), FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), Paint(), true)
        i.close()
        b.setImmutable()
        return Image.makeFromBitmap(b).toComposeImageBitmap()
    }

    private val colores = java.util.concurrent.ConcurrentHashMap<String, Color>()

    /** El color que manda en la imagen, apagado lo justo para servir de fondo. */
    suspend fun color(uri: String): Color? = colores[uri] ?: cargar(uri, 48)?.let { i ->
        val p = IntArray(i.width * i.height).also { i.readPixels(it) }
        var r = 0.0; var g = 0.0; var b = 0.0; var t = 0.0
        for (x in p) {
            val xr = x shr 16 and 255; val xg = x shr 8 and 255; val xb = x and 255
            val mx = maxOf(xr, xg, xb); val mn = minOf(xr, xg, xb)
            // Pesan más los colores vivos; los casi negros o blancos, casi nada.
            val peso = 0.02 + (mx - mn) / 255.0 * (if (mx < 40) 0.1 else 1.0)
            r += xr * peso; g += xg * peso; b += xb * peso; t += peso
        }
        Color((r / t / 255).toFloat(), (g / t / 255).toFloat(), (b / t / 255).toFloat()).also { colores[uri] = it }
    }

    private companion object { const val MAX_MEMORIA = 40L * 1024 * 1024 }
}

val LocalImagenes = staticCompositionLocalOf<Imagenes> { error("Sin imágenes") }

/** La imagen de `uri` (de YouTube, del móvil, de un archivo o una dirección), o null mientras llega o si no tiene. */
@Composable
fun rememberImagen(uri: String?, lado: Int): ImageBitmap? {
    val imagenes = LocalImagenes.current
    var i by remember(uri, lado) { mutableStateOf(uri?.let { imagenes.enMemoria(it, lado) }) }
    LaunchedEffect(uri, lado) { if (uri != null && i == null) i = imagenes.cargar(uri, lado) }
    return i
}

/** Una portada con sus esquinas; si no hay, un icono sobre gris. */
@Composable
fun Portada(uri: String?, modifier: Modifier = Modifier, lado: Int = 320, forma: Shape = RoundedCornerShape(Formas.portada), icono: ImageVector = Iconos.Nota) {
    val i = rememberImagen(uri, lado)
    Box(modifier.clip(forma).background(Paleta.Tonal), contentAlignment = Alignment.Center) {
        if (i != null) Image(i, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.Medium)
        else Icon(icono, null, Modifier.fillMaxSize(0.36f), tint = Paleta.TextoSec)
    }
}

@Composable
fun Miniatura(uri: String?, tamano: Dp = 40.dp) = Portada(uri, Modifier.size(tamano), lado = (tamano.value * 2).toInt(), forma = RoundedCornerShape(Formas.miniatura))
