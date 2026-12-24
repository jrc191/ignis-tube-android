package dev.arranque.musica.compartir

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import dev.arranque.musica.red.CancionRed
import dev.arranque.musica.red.Copias
import java.io.File
import java.io.IOException
import java.io.OutputStream

/** Los archivos que el móvil recibe del PC: en su carpeta de Música, a la vista de cualquier app (antes de Android 10, en la de Ignis). */
internal object AlmacenCopias {
    /** Guarda lo que escriba `escribir` y devuelve su uri. Si falla a medias no queda nada. */
    fun guardar(ctx: Context, c: CancionRed, escribir: (OutputStream) -> Unit): String {
        val (artista, disco, archivo) = Copias.lugar(c)
        if (Build.VERSION.SDK_INT < 29) {
            val f = File(ctx.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: ctx.filesDir, "${Copias.EN_MOVIL}/$artista/$disco/$archivo")
            f.parentFile?.mkdirs()
            val parcial = File(f.path + ".parcial")
            try {
                parcial.outputStream().use(escribir)
                if (!parcial.renameTo(f)) throw IOException("No se pudo guardar")
            } finally { parcial.delete() }
            return Uri.fromFile(f).toString()
        }
        val r = ctx.contentResolver
        val uri = r.insert(
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, archivo)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/${Copias.EN_MOVIL}/$artista/$disco")
                put(MediaStore.MediaColumns.MIME_TYPE, MimeTypeMap.getSingleton().getMimeTypeFromExtension(archivo.substringAfterLast('.'))?.takeIf { it.startsWith("audio/") } ?: "audio/mpeg")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            },
        ) ?: throw IOException("Android no deja guardar música")
        try {
            (r.openOutputStream(uri, "w") ?: throw IOException("No se pudo guardar")).use(escribir)
            r.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            return uri.toString()
        } catch (e: Throwable) {
            try { r.delete(uri, null, null) } catch (_: Exception) {}
            throw e
        }
    }

    /** Solo hace falta en el PC. */
    fun yaEsta(c: CancionRed): String? = null
    fun guardarLetra(uri: String, l: dev.arranque.musica.domain.Letra): String? = null

    fun existe(ctx: Context, uri: String): Boolean = try { ctx.contentResolver.openFileDescriptor(Uri.parse(uri), "r")?.use { true } ?: false } catch (_: Exception) { false }

    fun borrar(ctx: Context, uri: String) {
        val u = Uri.parse(uri)
        try { if (u.scheme == "file") u.path?.let { File(it).delete() } else ctx.contentResolver.delete(u, null, null) } catch (_: Exception) {}
    }

    fun libre(ctx: Context): Long = (ctx.getExternalFilesDir(null) ?: ctx.filesDir).usableSpace
}
