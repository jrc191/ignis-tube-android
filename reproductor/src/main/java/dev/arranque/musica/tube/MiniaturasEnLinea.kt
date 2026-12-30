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
        val w = if (politica.ahorro) ancho / 2 else ancho
        val pedida = url.replace(Regex("=w\\d+-h\\d+"), "=w$w-h${w * 5 / 12}")
        val bytes = descargar(pedida) ?: return null
        val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, dev.arranque.musica.tele.opcionesImagen()) ?: return null
        return if (b.width > w) Bitmap.createScaledBitmap(b, w, b.height * w / b.width, true) else b
    }

    /** Imagen https (miniatura de un vídeo, portada de un álbum, foto de un artista) en cuadrado de `maxLado` píxeles. */
    fun cargarUrl(url: String, maxLado: Int): Bitmap? {
        // Con ahorro de datos, la miniatura pequeña.
        val bytes = descargar(ReglasRed.miniatura(url, RedYouTube.politica.ahorro)) ?: return null
        val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, dev.arranque.musica.tele.opcionesImagen()) ?: return null
        // Las de i.ytimg.com son 4:3 con franjas negras arriba y abajo (vídeo 16:9): se recorta solo la imagen.
        val lado = minOf(b.width, b.height, if ("i.ytimg.com" in url) b.width * 9 / 16 else Int.MAX_VALUE)
        val cuadrada = Bitmap.createBitmap(b, (b.width - lado) / 2, (b.height - lado) / 2, lado, lado)
        return if (lado > maxLado) Bitmap.createScaledBitmap(cuadrada, maxLado, maxLado, true) else cuadrada
    }

    /** Del disco si ya se había visto; si no, se baja (con «Solo con Wi-Fi» y sin Wi-Fi, no) y se guarda. */
    private fun descargar(url: String): ByteArray? {
        if (!url.startsWith("https://")) return null
        ImagenesEnDisco.leer(url)?.let { return it.takeIf { b -> b.isNotEmpty() } }
        if (!RedYouTube.politica.permitida()) return null
        return bajar(url)?.also { ImagenesEnDisco.guardar(url, it) }
    }

    private fun bajar(url: String): ByteArray? {
        return try {
            val con = URL(url).openConnection() as HttpURLConnection
            con.connectTimeout = 10_000
            con.readTimeout = 15_000
            // La grande de algunos vídeos no existe: se apunta vacía para no preguntar cada vez.
            if (con.responseCode == 404) { con.disconnect(); ImagenesEnDisco.guardar(url, ByteArray(0)); return null }
            if (con.responseCode != 200 || con.contentLengthLong > MAX_BYTES) { con.disconnect(); return null }
            // Leída entera, la conexión se queda abierta para la siguiente imagen: abrir una cuesta más que bajarla.
            con.inputStream.use { entrada -> entrada.readNBytesCompat(MAX_BYTES + 1) }.takeIf { it.size <= MAX_BYTES }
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
