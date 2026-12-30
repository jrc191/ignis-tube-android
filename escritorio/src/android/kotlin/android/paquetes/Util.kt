@file:Suppress("unused")

package android.util

/** Memoria limitada con lo último que se ha usado, como la de Android. */
open class LruCache<K : Any, V : Any>(private val max: Int) {
    private val m = LinkedHashMap<K, V>(16, 0.75f, true)
    private var ocupado = 0
    protected open fun sizeOf(k: K, v: V): Int = 1
    @Synchronized fun get(k: K): V? = m[k]
    @Synchronized fun put(k: K, v: V): V? {
        val antes = m.put(k, v)
        ocupado += sizeOf(k, v) - (antes?.let { sizeOf(k, it) } ?: 0)
        val i = m.entries.iterator()
        while (ocupado > max && i.hasNext()) { val e = i.next(); if (e.key == k) continue; ocupado -= sizeOf(e.key, e.value); i.remove() }
        return antes
    }
    @Synchronized fun remove(k: K): V? = m.remove(k)?.also { ocupado -= sizeOf(k, it) }
    @Synchronized fun evictAll() { m.clear(); ocupado = 0 }
    @Synchronized fun snapshot(): Map<K, V> = LinkedHashMap(m)
    @Synchronized fun size(): Int = ocupado
}

object Log { fun w(t: String, m: String, e: Throwable? = null): Int = 0; fun e(t: String, m: String, e: Throwable? = null): Int = 0; fun d(t: String, m: String): Int = 0; fun i(t: String, m: String): Int = 0 }

/** Un archivo que se cambia de una vez: si algo falla a medias, queda el de antes. */
class AtomicFile(private val f: java.io.File) {
    private val nuevo = java.io.File(f.path + ".new")
    fun openRead() = f.inputStream()
    fun readFully(): ByteArray = f.readBytes()
    fun delete() { f.delete(); nuevo.delete() }
    fun startWrite() = nuevo.outputStream()
    fun finishWrite(s: java.io.FileOutputStream) { s.close(); java.nio.file.Files.move(nuevo.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING) }
    fun failWrite(s: java.io.FileOutputStream) { s.close(); nuevo.delete() }
}
