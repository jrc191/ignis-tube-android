package dev.arranque.musica.compartir

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.UriEnLinea
import java.io.File

private const val INSTAGRAM = "com.instagram.android"
private val WHATSAPP = listOf("com.whatsapp", "com.whatsapp.w4b")

/** Envío de la tarjeta de una canción a otras apps. Solo se da acceso al archivo de la tarjeta. */
class EnviarCancion(private val ctx: Context) {
    /**
     * El enlace de la canción: el suyo si es de YouTube Music, el del videoclip si se comparte el vídeo o es lo único que se
     * sabe, y si no, una búsqueda en YouTube Music.
     */
    fun enlace(c: Cancion, videoclip: String?, esVideo: Boolean): String {
        val propio = UriEnLinea.videoId(c.uri)
        return when {
            esVideo && videoclip != null -> "https://youtu.be/$videoclip"
            propio != null -> "https://music.youtube.com/watch?v=$propio"
            videoclip != null -> "https://music.youtube.com/watch?v=$videoclip"
            else -> "https://music.youtube.com/search?q=" + Uri.encode("${c.titulo} ${c.artista}")
        }
    }

    fun texto(c: Cancion, enlace: String) = "${c.titulo} · ${c.artista}\n$enlace"

    fun copiar(enlace: String) = ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Enlace", enlace))

    /**
     * La entrada «Stories» del menú de compartir de Instagram. La acción oficial (`ADD_TO_STORY`) exige un identificador de
     * app de Facebook desde 2023; esta es la misma que sale en el menú de Android y no lo pide.
     */
    @Suppress("DEPRECATION")
    private fun stories(): ComponentName? = runCatching {
        ctx.packageManager.queryIntentActivities(Intent(Intent.ACTION_SEND).setType("image/jpeg").setPackage(INSTAGRAM), 0)
            .firstOrNull { "story" in it.activityInfo.name.lowercase() || "stories" in it.activityInfo.name.lowercase() }
            ?.let { ComponentName(it.activityInfo.packageName, it.activityInfo.name) }
    }.getOrNull()

    val instagram: String? = INSTAGRAM.takeIf(::instalada)
    val whatsapp: String? = WHATSAPP.firstOrNull(::instalada)

    fun instalada(paquete: String): Boolean = runCatching { ctx.packageManager.getPackageInfo(paquete, 0) }.isSuccess

    /** A Instagram Stories con la imagen a pantalla completa. Sin esa entrada, a Instagram, que pregunta dónde ponerla. */
    fun aStories(archivo: File): Boolean = abrir(imagen(archivo, null).apply { stories()?.let { component = it } ?: setPackage(INSTAGRAM) })

    fun aWhatsApp(archivo: File, texto: String): Boolean = abrir(imagen(archivo, texto).setPackage(whatsapp))

    fun porSms(texto: String): Boolean = abrir(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")).putExtra("sms_body", texto))

    fun aOtras(archivo: File, texto: String): Boolean =
        abrir(Intent.createChooser(imagen(archivo, texto), null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))

    /** A la galería, en «Imágenes/Ignis Tube». Desde Android 10 no hace falta permiso; antes no se ofrece. */
    fun aGaleria(b: Bitmap, nombre: String): Boolean {
        if (Build.VERSION.SDK_INT < 29) return false
        val r = ctx.contentResolver
        return try {
            val valores = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, nombre.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().ifEmpty { "cancion" } + ".jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Ignis Tube")
            }
            val uri = r.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, valores) ?: return false
            r.openOutputStream(uri)?.use { b.compress(Bitmap.CompressFormat.JPEG, 95, it) } ?: false
        } catch (_: Exception) {
            false
        }
    }

    private fun imagen(archivo: File, texto: String?): Intent {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.compartir", archivo)
        return Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, uri)
            .apply { texto?.let { putExtra(Intent.EXTRA_TEXT, it) }; clipData = ClipData.newRawUri(null, uri) }
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    private fun abrir(i: Intent): Boolean = try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (_: Exception) { false }
}
