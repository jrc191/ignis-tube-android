package dev.arranque.musica.data

import android.content.Context
import android.net.Uri
import dev.arranque.musica.domain.LectorSaltos
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/** Lee a saltos un archivo del móvil. `usar` lo abre y lo cierra; null si no se puede. */
internal class LectorUri private constructor(private val canal: FileChannel) : LectorSaltos {
    override val tamano: Long = canal.size()

    override fun leer(pos: Long, n: Int): ByteArray {
        val b = ByteBuffer.allocate(n)
        while (b.hasRemaining()) if (canal.read(b, pos + b.position()) < 0) break
        return b.array().copyOf(b.position())
    }

    companion object {
        fun <T> usar(contexto: Context, uri: Uri, f: (LectorSaltos) -> T?): T? = try {
            contexto.contentResolver.openFileDescriptor(uri, "r")?.use { d -> FileInputStream(d.fileDescriptor).use { f(LectorUri(it.channel)) } }
        } catch (_: Exception) {
            null
        }
    }
}
