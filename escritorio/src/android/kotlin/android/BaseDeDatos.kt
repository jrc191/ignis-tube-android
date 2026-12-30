@file:Suppress("unused")

package android.database

/** Filas ya leídas de una consulta. */
class Cursor(private val columnas: List<String>, private val filas: List<List<Any?>>) : java.io.Closeable {
    private var i = -1
    val count: Int get() = filas.size
    fun moveToNext(): Boolean { if (i < filas.size) i++; return i < filas.size }
    fun moveToFirst(): Boolean { i = 0; return filas.isNotEmpty() }
    private fun v(c: Int) = filas[i][c]
    fun isNull(c: Int) = v(c) == null
    fun getString(c: Int): String = v(c)?.toString() ?: nulo()
    fun getLong(c: Int): Long = v(c).let { (it as? Number)?.toLong() ?: it?.toString()?.toDoubleOrNull()?.toLong() ?: 0L }
    fun getInt(c: Int): Int = getLong(c).toInt()
    fun getDouble(c: Int): Double = v(c).let { (it as? Number)?.toDouble() ?: it?.toString()?.toDoubleOrNull() ?: 0.0 }
    fun getFloat(c: Int): Float = getDouble(c).toFloat()
    fun getBlob(c: Int): ByteArray = v(c) as ByteArray
    fun getColumnIndex(n: String): Int = columnas.indexOfFirst { it.equals(n, true) }
    override fun close() {}

    // En Android, `getString` de un valor nulo devuelve null aunque para Kotlin no lo sea (tipo de plataforma).
    @Suppress("UNCHECKED_CAST")
    private fun <T> nulo(): T = null as T
}
