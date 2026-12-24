package dev.arranque.musica.tube

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import dev.arranque.musica.domain.ReglasRed
import dev.arranque.musica.domain.UriEnLinea
import dev.arranque.musica.enlinea.YouTubeMusic
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Portadas de las canciones de YouTube Music: su miniatura, descargada y recortada en cuadrado. */
object MiniaturasEnLinea {
    private const val MAX_BYTES = 2 * 1024 * 1024

    /** Miniatura de `yt://<videoId>` reducida a unos `maxLado` píxeles, o null si no hay red o no existe. */
    fun cargar(uri: String, maxLado: Int): Bitmap? {
        val id = UriEnLinea.videoId(uri) ?: return null
        val url = YouTubeMusic.miniatura(id) ?: return null
        // «hqdefault» mide 360 de alto: para llenar la pantalla se prueba antes la grande, que no todas tienen.
        if (maxLado > 480 && url.endsWith("/hqdefault.jpg")) cargarUrl(url.replace("/hqdefault.jpg", "/maxresdefault.jpg"), maxLado)?.let { return it }
        return cargarUrl(if (maxLado > 544) url.replace("=w544-h544", "=w$maxLado-h$maxLado") else url, maxLado)
    }

    /**
     * Banner apaisado de la cabecera de un artista, sin recortar, de `ancho` píxeles como mucho (la mitad con ahorro de
     * datos). Las URL de YouTube Music llevan el tamaño («=w2880-h1200…»): se pide el que hace falta.
     */
    fun cargarBanner(url: String, ancho: Int): Bitmap? {
        val politica = RedYouTube.politica
        if (!politica.permitida()) return null
        val w = if (politica.ahorro) ancho / 2 else ancho
        val pedida = url.replace(Regex("=w\\d+-h\\d+"), "=w$w-h${w * 5 / 12}")
        val bytes = descargar(pedida) ?: return null
        val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, dev.arranque.musica.tele.opcionesImagen()) ?: return null
        return if (b.width > w) Bitmap.createScaledBitmap(b, w, b.height * w / b.width, true) else b
    }

    /** Imagen https (miniatura de un vídeo, portada de un álbum, foto de un artista) en cuadrado de `maxLado` píxeles. */
    fun cargarUrl(url: String, maxLado: Int): Bitmap? {
        // «Solo con Wi-Fi»: tampoco se descargan imágenes; con ahorro, la miniatura pequeña.
        val politica = RedYouTube.politica
        if (!politica.permitida()) return null
        val bytes = descargar(ReglasRed.miniatura(url, politica.ahorro)) ?: return null
        val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, dev.arranque.musica.tele.opcionesImagen()) ?: return null
        // Las de i.ytimg.com son 4:3 con franjas negras arriba y abajo (vídeo 16:9): se recorta solo la imagen.
        val lado = minOf(b.width, b.height, if ("i.ytimg.com" in url) b.width * 9 / 16 else Int.MAX_VALUE)
        val cuadrada = Bitmap.createBitmap(b, (b.width - lado) / 2, (b.height - lado) / 2, lado, lado)
        return if (lado > maxLado) Bitmap.createScaledBitmap(cuadrada, maxLado, maxLado, true) else cuadrada
    }

    private fun descargar(url: String): ByteArray? {
        if (!url.startsWith("https://")) return null
        return try {
            val con = URL(url).openConnection() as HttpURLConnection
            con.connectTimeout = 10_000
            con.readTimeout = 15_000
            try {
                if (con.responseCode != 200 || con.contentLengthLong > MAX_BYTES) return null
                con.inputStream.use { entrada ->
                    val bytes = entrada.readNBytesCompat(MAX_BYTES + 1)
                    bytes.takeIf { it.size <= MAX_BYTES }
                }
            } finally {
                con.disconnect()
            }
        } catch (_: IOException) {
            null
        }
    }

    /** `readNBytes` es de Android 13; esto vale desde Android 8. */
    private fun java.io.InputStream.readNBytesCompat(n: Int): ByteArray {
        val salida = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (salida.size() < n) {
            val leidos = read(buf, 0, minOf(buf.size, n - salida.size()))
            if (leidos < 0) break
            salida.write(buf, 0, leidos)
        }
        return salida.toByteArray()
    }
}
