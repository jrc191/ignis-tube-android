package dev.arranque.musica.domain

import java.io.Closeable
import java.io.File
import java.io.InterruptedIOException
import java.io.RandomAccessFile
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Un vídeo que se guarda en un archivo temporal mientras se ve: quien lo descarga añade trozos seguidos y quien lo
 * reproduce lee por donde quiera; si pide lo que aún no ha llegado, espera. Al cerrarlo se borra.
 */
class VideoEnDisco(private val archivo: File) : Closeable {
    private val cerrojo = ReentrantLock()
    private val cambio = cerrojo.newCondition()
    private val datos = RandomAccessFile(archivo, "rw").apply { setLength(0) }
    private var tamano = 0L
    private var acabado = false
    private var cerrado = false

    /** Hasta qué momento del vídeo hay imagen guardada. */
    @Volatile var hastaMs = 0L
        private set

    /** Si la descarga se cortó antes del final, dónde acaba lo que hay; null si va bien o ya está entero. */
    @Volatile var cortadoEnMs: Long? = null
        private set

    /** Ya está todo. */
    @Volatile var entero = false
        private set

    fun escribir(trozo: ByteArray, finMs: Long) = cerrojo.withLock {
        if (cerrado) return@withLock
        datos.seek(tamano)
        datos.write(trozo)
        tamano += trozo.size
        hastaMs = maxOf(hastaMs, finMs)
        cambio.signalAll()
    }

    /** Ya no llega nada más: lo que se lea a partir de aquí es el final. */
    fun terminar(entero: Boolean) = cerrojo.withLock {
        acabado = true
        if (!entero) cortadoEnMs = hastaMs
        this.entero = entero
        cambio.signalAll()
    }

    /** Lee desde `posicion` (esperando si hace falta) y devuelve cuántos bytes, o -1 si es el final. */
    fun leer(posicion: Long, destino: ByteArray, desde: Int, largo: Int): Int {
        if (largo == 0) return 0
        cerrojo.withLock {
            try {
                while (posicion >= tamano && !acabado && !cerrado) cambio.await()
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw InterruptedIOException("Se dejó de leer el vídeo")
            }
            if (cerrado || posicion >= tamano) return -1
            datos.seek(posicion)
            return datos.read(destino, desde, minOf(largo.toLong(), tamano - posicion).toInt())
        }
    }

    override fun close() = cerrojo.withLock {
        if (cerrado) return@withLock
        cerrado = true
        cambio.signalAll()
        datos.close()
        archivo.delete()
        Unit
    }
}
