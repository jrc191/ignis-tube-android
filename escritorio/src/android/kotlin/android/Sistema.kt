@file:Suppress("unused", "UNUSED_PARAMETER")

package android.os

object Build {
    val MODEL: String = System.getenv("COMPUTERNAME") ?: dev.arranque.musica.escritorio.linux.Linux.equipo ?: "PC"
    val SUPPORTED_ABIS = arrayOf("x86_64")
    /** 33: con los efectos de Android 12 y 13 (desenfoque y ondas), y sin lo que es de 14 en adelante (USB bit-perfect, que aquí va por WASAPI). */
    object VERSION { const val SDK_INT = 33 }
}

object SystemClock { fun elapsedRealtime(): Long = System.nanoTime() / 1_000_000 }

class Looper { companion object { private val principal = Looper(); fun getMainLooper() = principal } }
class Handler(l: Looper = Looper.getMainLooper()) {
    fun post(r: Runnable): Boolean { javax.swing.SwingUtilities.invokeLater(r); return true }
    fun postDelayed(r: Runnable, ms: Long): Boolean { javax.swing.Timer(ms.toInt()) { r.run() }.apply { isRepeats = false; start() }; return true }
}

class ParcelFileDescriptor(private val f: java.io.RandomAccessFile) : java.io.Closeable {
    val statSize: Long get() = f.length()
    val fileDescriptor: java.io.FileDescriptor get() = f.fd
    override fun close() = f.close()
}
