package dev.arranque.musica.compartir

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.UriEnLinea
import dev.arranque.musica.escritorio.linux.Linux
import java.awt.Desktop
import java.io.File

/** Compartir una canción desde el PC: el enlace, y la tarjeta o el vídeo guardados en Imágenes o Vídeos. */
class EnviarCancion(private val ctx: Context) {
    fun enlace(c: Cancion, videoclip: String?, esVideo: Boolean, desdeMs: Long = 0): String {
        val propio = UriEnLinea.videoId(c.uri)
        return when {
            esVideo && videoclip != null -> "https://youtu.be/$videoclip" + (if (desdeMs >= 1_000) "?t=${desdeMs / 1000}" else "")
            propio != null -> "https://music.youtube.com/watch?v=$propio"
            videoclip != null -> "https://music.youtube.com/watch?v=$videoclip"
            else -> "https://music.youtube.com/search?q=" + Uri.encode("${c.titulo} ${c.artista}")
        }
    }
    fun texto(c: Cancion, enlace: String) = "${c.titulo} · ${c.artista}\n$enlace"
    fun copiar(enlace: String) = ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Enlace", enlace))

    // Las apps del móvil: en el PC no salen.
    val instagram: String? = null
    val whatsapp: String? = "whatsapp"
    fun aStories(archivo: File): Boolean = false

    /** WhatsApp Web o el del PC, con el texto escrito; la imagen queda copiada para pegarla. */
    fun aWhatsApp(archivo: File, texto: String): Boolean = copiarImagen(archivo).let { abrir("https://wa.me/?text=" + Uri.encode(texto)) }
    fun porSms(texto: String): Boolean = abrir("sms:?body=" + Uri.encode(texto))
    fun aOtras(archivo: File, texto: String): Boolean = try { if (Linux.es) Linux.abrir(archivo.parent) else { Desktop.getDesktop().open(archivo.parentFile); true } } catch (_: Exception) { false }

    fun aGaleria(b: Bitmap, nombre: String): Boolean = guardar("Pictures", nombre, "jpg") { f -> f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 95, it) } }
    fun videoAGaleria(archivo: File, nombre: String): Boolean = guardar("Videos", nombre, "mp4") { archivo.copyTo(it, overwrite = true) }

    private fun guardar(carpeta: String, nombre: String, extension: String, f: (File) -> Unit): Boolean = try {
        val dir = File(if (Linux.es) Linux.carpeta(carpeta.uppercase(), carpeta) else File(System.getProperty("user.home"), carpeta), "Ignis Tube").apply { mkdirs() }
        f(File(dir, nombre.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().ifEmpty { "cancion" } + ".$extension"))
        true
    } catch (_: Exception) { false }

    private fun copiarImagen(archivo: File) {
        if (archivo.extension == "mp4") return
        try {
            val img = javax.imageio.ImageIO.read(archivo) ?: return
            java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(object : java.awt.datatransfer.Transferable {
                override fun getTransferDataFlavors() = arrayOf(java.awt.datatransfer.DataFlavor.imageFlavor)
                override fun isDataFlavorSupported(f: java.awt.datatransfer.DataFlavor) = f == java.awt.datatransfer.DataFlavor.imageFlavor
                override fun getTransferData(f: java.awt.datatransfer.DataFlavor) = img
            }, null)
        } catch (_: Exception) {}
    }

    private fun abrir(url: String): Boolean = try { if (Linux.es) Linux.abrir(url) else { Desktop.getDesktop().browse(java.net.URI(url)); true } } catch (_: Exception) { false }
}
