package dev.arranque.musica.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import dev.arranque.musica.domain.Artistas
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * Fotos de perfil de artistas para el podio de estadísticas. Se buscan en Deezer (API pública, sin cuenta ni clave),
 * se descargan una sola vez y se guardan en el móvil. Solo sale el nombre del artista; nada más.
 * Si no hay foto o no hay red, la interfaz muestra la inicial del artista.
 */
object FotosArtistas {
    private const val MAX_BYTES = 2 * 1024 * 1024
    private const val LADO = 400
    private const val REINTENTO_SIN_FOTO_MS = 7L * 24 * 3600 * 1000
    private const val REINTENTO_FALLO_MS = 10L * 60 * 1000

    private val memoria = object : LruCache<String, Bitmap>(6 * 1024 * 1024) {
        override fun sizeOf(k: String, v: Bitmap) = v.byteCount
    }
    private val red = Semaphore(2)
    private val fallosRecientes = HashMap<String, Long>()

    /** Foto ya en memoria (sin tocar disco ni red), para pintarla al instante sin fundido al hacer scroll. */
    fun enMemoria(nombre: String): Bitmap? = Artistas.clave(nombre).takeIf { it.isNotEmpty() }?.let { memoria.get(it) }

    suspend fun obtener(contexto: Context, nombre: String): Bitmap? = withContext(Dispatchers.IO) {
        val clave = Artistas.clave(nombre)
        if (clave.isEmpty() || clave.startsWith("artista desconocido")) return@withContext null
        memoria.get(clave)?.let { return@withContext it }
        // El nombre del fichero es un hash: el nombre del artista nunca llega a formar parte de una ruta.
        val dir = File(contexto.filesDir, "fotos_artistas").apply { mkdirs() }
        val h = hash(clave)
        val foto = File(dir, "$h.jpg")
        val sinFoto = File(dir, "$h.no")
        if (foto.isFile) {
            BitmapFactory.decodeFile(foto.path, dev.arranque.musica.tele.opcionesImagen())?.let { memoria.put(clave, it); return@withContext it }
            foto.delete()
        }
        if (sinFoto.isFile && System.currentTimeMillis() - sinFoto.lastModified() < REINTENTO_SIN_FOTO_MS) return@withContext null
        synchronized(fallosRecientes) { fallosRecientes[clave] }?.let { if (System.currentTimeMillis() - it < REINTENTO_FALLO_MS) return@withContext null }
        try {
            red.withPermit {
                val url = buscarUrl(nombre, clave)
                if (url == null) { sinFoto.writeText(""); sinFoto.setLastModified(System.currentTimeMillis()); return@withPermit null }
                val bytes = descargar(url)
                val bmp = reducir(bytes) ?: return@withPermit null
                foto.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
                memoria.put(clave, bmp)
                bmp
            }
        } catch (_: Exception) {
            synchronized(fallosRecientes) { fallosRecientes[clave] = System.currentTimeMillis() }
            null
        }
    }

    /** Borra las fotos descargadas. */
    suspend fun borrarTodas(contexto: Context) = withContext(Dispatchers.IO) {
        memoria.evictAll()
        File(contexto.filesDir, "fotos_artistas").listFiles()?.forEach { it.delete() }
        Unit
    }

    private fun buscarUrl(nombre: String, clave: String): String? {
        val cuerpo = String(abrir("https://api.deezer.com/search/artist?limit=5&q=" + URLEncoder.encode(nombre, "UTF-8")).use { it.leerHasta(256 * 1024) }, Charsets.UTF_8)
        val datos = JSONObject(cuerpo).optJSONArray("data") ?: return null
        for (i in 0 until datos.length()) {
            val a = datos.getJSONObject(i)
            // Solo se acepta un artista con exactamente el mismo nombre: mejor sin foto que la foto de otra persona.
            if (Artistas.clave(a.optString("name")) != clave) continue
            val url = a.optString("picture_big").ifBlank { a.optString("picture_medium") }
            if (url.isBlank() || url.contains("/artist//")) continue   // Deezer pone una imagen genérica si no hay foto.
            return url
        }
        return null
    }

    private fun descargar(url: String): ByteArray = abrir(url).use { it.leerHasta(MAX_BYTES) }

    private fun abrir(direccion: String): java.io.InputStream {
        val u = URL(direccion)
        // Solo HTTPS y solo los dominios de Deezer: un nombre de artista raro no puede mandarnos a otro sitio.
        require(u.protocol == "https" && (u.host == "api.deezer.com" || u.host.endsWith(".dzcdn.net") || u.host.endsWith(".deezer.com"))) { "destino no permitido" }
        val con = u.openConnection() as HttpURLConnection
        con.instanceFollowRedirects = false
        con.connectTimeout = 8000
        con.readTimeout = 8000
        con.setRequestProperty("User-Agent", "IgnisMusica/0.1")
        if (con.responseCode != 200) { con.disconnect(); throw java.io.IOException("HTTP ${con.responseCode}") }
        return object : java.io.FilterInputStream(con.inputStream) { override fun close() { try { super.close() } finally { con.disconnect() } } }
    }

    private fun reducir(bytes: ByteArray): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        var muestra = 1
        while (o.outWidth / (muestra * 2) >= LADO && o.outHeight / (muestra * 2) >= LADO) muestra *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, dev.arranque.musica.tele.opcionesImagen(muestra))
    }

    private fun hash(clave: String): String =
        MessageDigest.getInstance("SHA-256").digest(clave.toByteArray(Charsets.UTF_8)).take(10).joinToString("") { "%02x".format(it) }
}
