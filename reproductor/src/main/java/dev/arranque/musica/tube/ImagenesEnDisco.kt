package dev.arranque.musica.tube

import android.content.Context
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * Las imágenes de YouTube Music ya descargadas, tal como llegaron: al abrir la app salen al momento (y sin conexión) en vez de
 * bajarse otra vez. Van en la carpeta de caché, así que el sistema puede vaciarla; al pasarse de tamaño se quitan las que
 * llevan más tiempo sin verse.
 */
object ImagenesEnDisco {
    private const val MAX_BYTES = 150L * 1024 * 1024
    /** Se guarda cuándo se vio por última vez, pero no más de una vez al día. */
    private const val UN_DIA = 24 * 3_600_000L
    @Volatile private var carpeta: File? = null

    fun iniciar(contexto: Context) {
        if (carpeta != null) return
        carpeta = File(contexto.applicationContext.cacheDir, "imagenes").apply { mkdirs() }
        kotlin.concurrent.thread(isDaemon = true, name = "imagenes-en-disco") { recortar() }
    }

    fun leer(url: String): ByteArray? {
        val f = archivo(url) ?: return null
        return try {
            if (!f.isFile) return null
            f.readBytes().also { if (System.currentTimeMillis() - f.lastModified() > UN_DIA) f.setLastModified(System.currentTimeMillis()) }
        } catch (_: IOException) {
            null
        }
    }

    /** A un archivo aparte y luego a su nombre: si se corta a medias no queda una imagen rota. */
    fun guardar(url: String, bytes: ByteArray) {
        val f = archivo(url) ?: return
        try {
            val parte = File.createTempFile("img", ".parte", f.parentFile)
            parte.writeBytes(bytes)
            // En Windows, renombrar no sustituye al que ya hubiera.
            java.nio.file.Files.move(parte.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        } catch (_: IOException) {
        }
    }

    private fun archivo(url: String): File? = carpeta?.let { File(it, MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { b -> "%02x".format(b) }) }

    private fun recortar(maximo: Long = MAX_BYTES) {
        val todas = carpeta?.listFiles().orEmpty()
        // Las de hace poco se están guardando ahora mismo.
        todas.filter { it.name.endsWith(".parte") && System.currentTimeMillis() - it.lastModified() > UN_DIA }.forEach { it.delete() }
        val porUso = todas.filterNot { it.name.endsWith(".parte") }.map { Triple(it, it.lastModified(), it.length()) }.sortedByDescending { it.second }
        var suma = 0L
        for ((f, _, n) in porUso) { suma += n; if (suma > maximo) f.delete() }
    }
}
