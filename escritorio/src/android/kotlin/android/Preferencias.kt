package android.content

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.Executors

interface SharedPreferences {
    val all: Map<String, *>
    fun getString(c: String, si: String?): String?
    fun getStringSet(c: String, si: Set<String>?): Set<String>?
    fun getInt(c: String, si: Int): Int
    fun getLong(c: String, si: Long): Long
    fun getFloat(c: String, si: Float): Float
    fun getBoolean(c: String, si: Boolean): Boolean
    operator fun contains(c: String): Boolean
    fun edit(): Editor
    fun registerOnSharedPreferenceChangeListener(l: OnSharedPreferenceChangeListener)
    fun unregisterOnSharedPreferenceChangeListener(l: OnSharedPreferenceChangeListener)

    fun interface OnSharedPreferenceChangeListener { fun onSharedPreferenceChanged(p: SharedPreferences?, clave: String?) }

    interface Editor {
        fun putString(c: String, v: String?): Editor
        fun putStringSet(c: String, v: Set<String>?): Editor
        fun putInt(c: String, v: Int): Editor
        fun putLong(c: String, v: Long): Editor
        fun putFloat(c: String, v: Float): Editor
        fun putBoolean(c: String, v: Boolean): Editor
        fun remove(c: String): Editor
        fun clear(): Editor
        fun apply()
        fun commit(): Boolean
    }
}

/**
 * Preferencias en un archivo JSON. Cada valor se guarda con su tipo («i:3», «l:3»…), porque el código las lee con él. Se escribe en
 * otro hilo y en un archivo aparte que sustituye al bueno: si se apaga el PC a medias, no se pierden.
 */
internal class PreferenciasEnDisco(private val archivo: File) : SharedPreferences {
    private val datos: MutableMap<String, Any> = leer()
    private val oyentes = java.util.concurrent.CopyOnWriteArrayList<SharedPreferences.OnSharedPreferenceChangeListener>()

    override val all: Map<String, *> get() = synchronized(datos) { HashMap(datos) }
    private inline fun <reified T> de(c: String): T? = synchronized(datos) { datos[c] } as? T
    override fun getString(c: String, si: String?): String? = de<String>(c) ?: si
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(c: String, si: Set<String>?): Set<String>? = de<Set<*>>(c) as Set<String>? ?: si
    override fun getInt(c: String, si: Int): Int = de<Int>(c) ?: si
    override fun getLong(c: String, si: Long): Long = de<Long>(c) ?: si
    override fun getFloat(c: String, si: Float): Float = de<Float>(c) ?: si
    override fun getBoolean(c: String, si: Boolean): Boolean = de<Boolean>(c) ?: si
    override fun contains(c: String): Boolean = synchronized(datos) { c in datos }
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener) { oyentes += l }
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener) { oyentes -= l }

    override fun edit() = object : SharedPreferences.Editor {
        private val cambios = LinkedHashMap<String, Any?>()
        private var limpiar = false
        private fun poner(c: String, v: Any?) = apply { cambios[c] = v }
        override fun putString(c: String, v: String?) = poner(c, v)
        override fun putStringSet(c: String, v: Set<String>?) = poner(c, v?.toSet())
        override fun putInt(c: String, v: Int) = poner(c, v)
        override fun putLong(c: String, v: Long) = poner(c, v)
        override fun putFloat(c: String, v: Float) = poner(c, v)
        override fun putBoolean(c: String, v: Boolean) = poner(c, v)
        override fun remove(c: String) = poner(c, null)
        override fun clear() = apply { limpiar = true }
        private fun aplicar(): List<String> = synchronized(datos) {
            val tocadas = (if (limpiar) datos.keys.toList() else emptyList()) + cambios.keys
            if (limpiar) datos.clear()
            cambios.forEach { (c, v) -> if (v == null) datos.remove(c) else datos[c] = v }
            tocadas.distinct()
        }
        override fun apply() { val t = aplicar(); disco.execute { escribir() }; t.forEach { c -> oyentes.forEach { it.onSharedPreferenceChanged(this@PreferenciasEnDisco, c) } } }
        override fun commit(): Boolean { apply(); disco.submit {}.get(); return true }
    }

    private fun leer(): MutableMap<String, Any> = try {
        val j = JSONObject(archivo.readText())
        j.keys().asSequence().associateWithTo(HashMap()) { c ->
            when (val v = j.get(c)) {
                is JSONArray -> v.map { it.toString() }.toSet()
                else -> v.toString().let { t -> val x = t.drop(2); when (t[0]) { 'i' -> x.toInt(); 'l' -> x.toLong(); 'f' -> x.toFloat(); 'b' -> x.toBoolean(); else -> x } }
            }
        }
    } catch (_: Exception) { HashMap() }

    private fun escribir() {
        val j = JSONObject()
        all.forEach { (c, v) ->
            j.put(c, when (v) { is Int -> "i:$v"; is Long -> "l:$v"; is Float -> "f:$v"; is Boolean -> "b:$v"; is Set<*> -> JSONArray(v); else -> "s:$v" })
        }
        try {
            archivo.parentFile.mkdirs()
            val nuevo = File(archivo.path + ".nuevo")
            nuevo.writeText(j.toString())
            Files.move(nuevo.toPath(), archivo.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: java.io.IOException) {}
    }

    companion object {
        private val disco = Executors.newSingleThreadExecutor { Thread(it, "preferencias").apply { isDaemon = true } }
        /** Espera a que esté todo escrito: antes de cerrar la app. */
        fun terminar() { try { disco.submit {}.get(3, java.util.concurrent.TimeUnit.SECONDS) } catch (_: Exception) {} }
    }
}

/** Para el arranque y el cierre, que están en otro paquete. */
object Guardado { fun terminar() = PreferenciasEnDisco.terminar() }
