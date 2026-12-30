package dev.arranque.musica.escritorio.motor

import dev.arranque.musica.domain.ReglasCache
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.BitSet

/** De dónde salen los bytes de una canción que no está en el disco. Bloquea. */
interface OrigenRemoto {
    /** Los bytes de `desde` a `hasta` (incluido) y, si se sabe, el tamaño total. */
    fun pedir(desde: Long, hasta: Long): Pair<ByteArray, Long?>
    fun cancelar()
}

/** Canciones de la red ya oídas enteras, para no volver a descargarlas: se borran las más antiguas al pasar del límite. */
class CacheAudio(private val dir: File, private val limite: () -> Long) {
    init { dir.mkdirs(); dir.listFiles { f -> f.name.endsWith(PARCIAL) }?.forEach { it.delete() } }

    private fun entero(clave: String) = File(dir, "$clave.audio")
    /** Las que ya han llegado enteras pero aún se están leyendo: pasan a su archivo al soltarlas. */
    private val completas = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val _guardadas = MutableStateFlow<Set<String>>(emptySet())
    /** Las claves de las que están enteras. */
    val guardadas: StateFlow<Set<String>> = _guardadas
    init { contar() }

    private fun archivos() = dir.listFiles { f -> f.name.endsWith(".audio") }.orEmpty()
    private fun contar() { _guardadas.value = archivos().mapTo(HashSet()) { it.name.removeSuffix(".audio") } + completas }

    fun tiene(clave: String) = clave in completas || entero(clave).isFile

    fun abrir(clave: String, origen: () -> OrigenRemoto): Flujo {
        val f = entero(clave)
        if (f.isFile) { f.setLastModified(System.currentTimeMillis()); try { return ArchivoEntero(f) } catch (_: IOException) { /* se acaba de borrar: se pide */ } }
        return ArchivoPorTrozos(File.createTempFile("$clave-", PARCIAL, dir), origen(), alLlegar = { if (limite() > 0) { completas += clave; contar() } }) { parcial ->
            completas -= clave
            if (limite() <= 0 || f.exists() || !parcial.renameTo(f)) parcial.delete() else recortar()
            contar()
        }
    }

    /** La baja entera sin que suene. `sigue` se mira entre trozo y trozo. */
    fun bajar(clave: String, origen: () -> OrigenRemoto, sigue: () -> Boolean) {
        if (tiene(clave)) return
        abrir(clave, origen).use { f ->
            val b = ByteArray(1)
            var p = 0L
            while (p < f.tamano && sigue()) { if (f.leer(p, b, 1) < 0) break; p += ArchivoPorTrozos.TROZO }
        }
    }

    fun ocupado(): Long = archivos().sumOf { it.length() }
    fun vaciar() { archivos().forEach { it.delete() }; contar() }

    @Synchronized
    fun recortar() {
        val lista = archivos()
        ReglasCache.sobran(lista.map { Triple(it.name, it.length(), it.lastModified()) }, limite()).forEach { File(dir, it).delete() }
        contar()
    }

    private companion object { const val PARCIAL = ".parte" }
}

private class ArchivoEntero(f: File) : Flujo {
    private val datos = RandomAccessFile(f, "r")
    override val tamano: Long = datos.length()
    override fun leer(posicion: Long, destino: ByteArray, n: Int): Int { datos.seek(posicion); return datos.read(destino, 0, n) }
    override fun close() = datos.close()
}

/**
 * Una canción de la red que se guarda en el disco según se va pidiendo: se descarga por trozos (YouTube corta las descargas
 * largas) y buscar hacia atrás no vuelve a descargar. Al cerrarla, si está entera, se entrega en `alCompletar`; si no, se borra.
 */
internal class ArchivoPorTrozos(private val archivo: File, private val origen: OrigenRemoto, private val alLlegar: () -> Unit = {}, private val alCompletar: (File) -> Unit) : Flujo {
    private val datos = RandomAccessFile(archivo, "rw")
    private val hechos = BitSet()
    @Volatile private var cancelado = false
    private val trozos: Int get() = ((tamano + TROZO - 1) / TROZO).toInt()
    override val tamano: Long

    init {
        try {
            val (b, total) = pedirConReintento(0)
            tamano = total ?: if (b.size < TROZO) b.size.toLong() else throw IOException("No se sabe cuánto ocupa")
            guardar(0, b)
        } catch (e: Throwable) {
            datos.close(); archivo.delete()
            throw e
        }
    }

    private fun pedirConReintento(trozo: Int): Pair<ByteArray, Long?> {
        val desde = trozo.toLong() * TROZO
        var espera = 300L
        repeat(INTENTOS - 1) {
            try { return origen.pedir(desde, desde + TROZO - 1) } catch (e: IOException) {
                if (cancelado || e is NoReintentar) throw e
                Thread.sleep(espera); espera *= 3
            }
        }
        return origen.pedir(desde, desde + TROZO - 1)
    }

    private fun guardar(trozo: Int, b: ByteArray) {
        val esperados = minOf(TROZO.toLong(), tamano - trozo.toLong() * TROZO)
        if (b.size < esperados) throw IOException("Llegaron ${b.size} bytes de $esperados")
        datos.seek(trozo.toLong() * TROZO)
        datos.write(b, 0, esperados.toInt())
        hechos.set(trozo)
        if (hechos.cardinality() == trozos) alLlegar()
    }

    override fun leer(posicion: Long, destino: ByteArray, n: Int): Int {
        if (posicion >= tamano) return -1
        val trozo = (posicion / TROZO).toInt()
        if (!hechos.get(trozo)) {
            if (cancelado) throw IOException("Cancelado")
            guardar(trozo, pedirConReintento(trozo).first)
        }
        val hasta = minOf((trozo + 1L) * TROZO, tamano)
        datos.seek(posicion)
        return datos.read(destino, 0, minOf(n.toLong(), hasta - posicion).toInt())
    }

    override fun cancelar() { cancelado = true; origen.cancelar() }

    override fun close() {
        datos.close()
        if (hechos.cardinality() == trozos) alCompletar(archivo) else archivo.delete()
    }

    companion object {
        const val TROZO = 256 * 1024
        private const val INTENTOS = 3
    }
}

/** Un fallo que no se arregla repitiendo (la canción no está disponible, falta permiso). */
class NoReintentar(mensaje: String, causa: Throwable? = null) : IOException(mensaje, causa)
