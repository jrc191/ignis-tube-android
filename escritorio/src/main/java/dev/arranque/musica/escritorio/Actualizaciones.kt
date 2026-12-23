package dev.arranque.musica.escritorio

import dev.arranque.musica.data.pedirJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** La versión de la app; la pone Gradle al empaquetar. */
val VERSION: String = System.getProperty("ignis.version") ?: "desarrollo"
/** El número de la ejecución de la CI, en las de prueba. */
private val EJECUCION: Int = System.getProperty("ignis.ejecucion")?.toIntOrNull() ?: 0
/** Es la app de prueba que hace la CI: vive junto a la de siempre sin tocar sus datos. */
val DE_PRUEBA: Boolean = EJECUCION > 0

/** Mira en el repositorio público de versiones si hay un instalador más nuevo. No descarga nada por su cuenta. */
object Actualizaciones {
    class Nueva(val nombre: String, val url: String)
    private const val VERSIONES = "https://api.github.com/repos/jrc191/ignis-tube-versiones/releases?per_page=20"
    private const val PRUEBA = "windows-prueba"
    private val _nueva = MutableStateFlow<Nueva?>(null)
    val nueva: StateFlow<Nueva?> = _nueva.asStateFlow()

    /** true si hay una más nueva. Sin conexión, como si no la hubiera. */
    suspend fun comprobar(): Boolean {
        if (VERSION == "desarrollo") return false
        val texto = try { withContext(Dispatchers.IO) { pedirJson(VERSIONES) } } catch (_: Exception) { null } ?: return false
        _nueva.value = elegir(texto, VERSION, EJECUCION)
        return _nueva.value != null
    }

    /** La más nueva que toca: a una de prueba (`ejecucion` > 0), la última de prueba; a una publicada, la última publicada. */
    internal fun elegir(json: String, version: String, ejecucion: Int): Nueva? {
        val l = JSONArray(json)
        for (i in 0 until l.length()) {
            val r = l.getJSONObject(i)
            val etiqueta = r.getString("tag_name")
            val archivos = r.getJSONArray("assets").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.filter { it.getString("name").endsWith(".msi") }
            val msi = archivos.firstOrNull() ?: continue
            if (ejecucion > 0) {
                if (etiqueta != PRUEBA) continue
                val n = Regex("-(\\d+)\\.msi$").find(msi.getString("name"))?.groupValues?.get(1)?.toIntOrNull() ?: continue
                return if (n > ejecucion) Nueva("prueba $n", msi.getString("browser_download_url")) else null
            }
            if (!etiqueta.startsWith("v")) continue
            return if (comparar(etiqueta.drop(1), version) > 0) Nueva(etiqueta.drop(1), msi.getString("browser_download_url")) else null
        }
        return null
    }

    /** Orden de versiones semánticas: 0.2.0-beta.2 < 0.2.0-rc.1 < 0.2.0. */
    internal fun comparar(a: String, b: String): Int {
        fun clave(v: String): List<Int> {
            val (n, previa) = v.split('-', limit = 2).let { it[0] to it.getOrNull(1) }
            val x = previa?.substringAfterLast('.')?.toIntOrNull() ?: 0
            return n.split('.').map { it.toIntOrNull() ?: 0 } + when { previa == null -> 99; previa.startsWith("rc") -> 50 + x; else -> x }
        }
        return clave(a).zip(clave(b)).map { (x, y) -> x.compareTo(y) }.firstOrNull { it != 0 } ?: 0
    }

    fun abrir() { _nueva.value?.let { java.awt.Desktop.getDesktop().browse(java.net.URI(it.url)) } }
}
