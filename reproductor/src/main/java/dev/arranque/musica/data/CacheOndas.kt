package dev.arranque.musica.data

import android.content.Context
import dev.arranque.musica.domain.FormaDeOnda
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import kotlin.math.roundToInt

/**
 * Ondas por bandas del editor de transiciones guardadas en la caché de la app (un archivo pequeño por canción y tramo,
 * un byte por banda y trozo: unos 7 KB por tramo de 100 s). Android puede vaciarla si le falta espacio: entonces se
 * vuelven a calcular. No va en la copia de seguridad.
 */
object CacheOndas {
    private const val VERSION = 1
    /** Lo más que ocupa la carpeta; pasado esto se borran las más antiguas. */
    private const val MAX_BYTES = 24L * 1024 * 1024

    private fun carpeta(contexto: Context) = File(contexto.cacheDir, "ondas").apply { mkdirs() }
    private fun archivo(contexto: Context, clave: String) = File(carpeta(contexto), clave.replace(Regex("[^A-Za-z0-9_.-]"), "_") + ".onda")

    fun leer(contexto: Context, clave: String): FormaDeOnda.Bandas? = try {
        val f = archivo(contexto, clave)
        if (!f.exists()) null else DataInputStream(f.inputStream().buffered()).use { e ->
            if (e.readInt() != VERSION) return@use null
            val n = e.readInt()
            if (n !in 0..2_000_000) return@use null
            val bytes = ByteArray(n * 3)
            e.readFully(bytes)
            f.setLastModified(System.currentTimeMillis())
            fun banda(k: Int) = FloatArray(n) { (bytes[k * n + it].toInt() and 0xFF) / 255f }
            FormaDeOnda.Bandas(banda(0), banda(1), banda(2))
        }
    } catch (_: Exception) {
        null
    }

    fun guardar(contexto: Context, clave: String, b: FormaDeOnda.Bandas) {
        try {
            val n = b.size
            val bytes = ByteArray(n * 3)
            listOf(b.graves, b.medios, b.agudos).forEachIndexed { k, v -> for (i in 0 until n) bytes[k * n + i] = (v[i].coerceIn(0f, 1f) * 255f).roundToInt().toByte() }
            val destino = archivo(contexto, clave)
            val temporal = File(destino.path + ".tmp")
            DataOutputStream(temporal.outputStream().buffered()).use { s -> s.writeInt(VERSION); s.writeInt(n); s.write(bytes) }
            temporal.renameTo(destino)
            recortar(contexto)
        } catch (_: Exception) {
        }
    }

    private fun recortar(contexto: Context) {
        val archivos = carpeta(contexto).listFiles()?.sortedBy { it.lastModified() } ?: return
        var total = archivos.sumOf { it.length() }
        for (f in archivos) {
            if (total <= MAX_BYTES) break
            total -= f.length()
            f.delete()
        }
    }
}
