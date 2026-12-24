@file:Suppress("unused", "UNUSED_PARAMETER")

package android.content

import android.content.pm.PackageManager
import android.content.res.Resources
import android.net.Uri
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/*
 * Lo justo de Android para que el código de la app del móvil (:reproductor) compile y funcione en Windows sin cambiarlo. Cada clase
 * lleva solo lo que ese código usa y lo hace de verdad con lo que hay en el PC: archivos, SQLite, Skia y el navegador.
 */

/** La app en el PC: sus carpetas, sus preferencias y sus servicios. */
open class Context(private val raiz: File, val packageName: String) {
    val applicationContext: Context get() = this
    val filesDir: File = File(raiz, "files").apply { mkdirs() }
    val cacheDir: File = File(raiz, "cache").apply { mkdirs() }
    val contentResolver = ContentResolver(this)
    val packageManager = PackageManager()
    val resources = Resources()
    private val preferencias = ConcurrentHashMap<String, SharedPreferences>()

    fun getSharedPreferences(nombre: String, modo: Int): SharedPreferences =
        preferencias.computeIfAbsent(nombre) { PreferenciasEnDisco(File(raiz, "shared_prefs/$nombre.json")) }
    fun getDatabasePath(nombre: String): File = File(raiz, "databases/$nombre").apply { parentFile.mkdirs() }
    fun getSystemService(nombre: String): Any? = servicios[nombre]
    @Suppress("UNCHECKED_CAST")
    fun <T> getSystemService(clase: Class<T>): T = servicios.values.firstOrNull(clase::isInstance) as T
    fun checkSelfPermission(permiso: String): Int = PackageManager.PERMISSION_GRANTED
    fun getString(id: Int): String = resources.getString(id)
    /** Abre una dirección en el navegador o un archivo con su programa; lo demás no existe en el PC. */
    fun startActivity(i: Intent) { alAbrir(i) }

    /** Lo pone el arranque de la app. */
    var alAbrir: (Intent) -> Unit = { throw ActivityNotFoundException() }

    private val servicios: Map<String, Any> by lazy {
        mapOf(
            CLIPBOARD_SERVICE to ClipboardManager(), AUDIO_SERVICE to android.media.AudioManager(), CONNECTIVITY_SERVICE to android.net.ConnectivityManager(), "ventana" to android.view.WindowManager(), "avisos" to android.app.NotificationManager(),
        )
    }

    companion object {
        const val MODE_PRIVATE = 0
        const val AUDIO_SERVICE = "audio"
        const val CLIPBOARD_SERVICE = "clipboard"
        const val CONNECTIVITY_SERVICE = "connectivity"
        const val SENSOR_SERVICE = "sensor"
        const val ACCESSIBILITY_SERVICE = "accessibility"
    }
}

class ActivityNotFoundException : RuntimeException("No hay nada en el PC que lo abra")

class ComponentName(val paquete: String, val clase: String)

class Intent(var action: String? = null, var data: Uri? = null) {
    constructor(c: Context, clase: Class<*>) : this("abrir")
    var type: String? = null
    var clipData: ClipData? = null
    var component: ComponentName? = null
    val extras = HashMap<String, Any?>()
    fun setType(t: String) = apply { type = t }
    fun setDataAndType(u: Uri, t: String) = apply { data = u; type = t }
    fun setPackage(p: String?) = apply { extras["paquete"] = p }
    fun addFlags(f: Int) = this
    fun putExtra(n: String, v: String?) = apply { extras[n] = v }
    fun putExtra(n: String, v: Uri) = apply { extras[n] = v }
    fun putExtra(n: String, v: Boolean) = apply { extras[n] = v }
    fun getStringExtra(n: String): String? = extras[n] as? String
    fun getBooleanExtra(n: String, si: Boolean): Boolean = extras[n] as? Boolean ?: si

    companion object {
        const val ACTION_SEND = "SEND"; const val ACTION_SENDTO = "SENDTO"; const val ACTION_VIEW = "VIEW"
        const val EXTRA_STREAM = "stream"; const val EXTRA_TEXT = "text"
        const val FLAG_GRANT_READ_URI_PERMISSION = 1; const val FLAG_GRANT_WRITE_URI_PERMISSION = 2; const val FLAG_ACTIVITY_NEW_TASK = 0x10000000; const val FLAG_ACTIVITY_SINGLE_TOP = 4; const val FLAG_ACTIVITY_CLEAR_TOP = 8
        /** En el PC no hay menú de compartir: se queda con lo que se comparte. */
        fun createChooser(i: Intent, titulo: CharSequence?): Intent = i
    }
}

class ClipData(val texto: String?, val uri: Uri?) {
    companion object {
        fun newPlainText(etiqueta: CharSequence?, texto: CharSequence) = ClipData(texto.toString(), null)
        fun newRawUri(etiqueta: CharSequence?, uri: Uri) = ClipData(null, uri)
    }
}

class ClipboardManager {
    fun setPrimaryClip(c: ClipData) {
        try { java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(java.awt.datatransfer.StringSelection(c.texto ?: c.uri.toString()), null) } catch (_: Exception) {}
    }
}

/** Los archivos del PC, por su `file://`. */
class ContentResolver(private val contexto: Context) {
    fun openInputStream(u: Uri): java.io.InputStream? = u.archivo?.inputStream()
    fun openOutputStream(u: Uri, modo: String = "w"): java.io.OutputStream? = u.archivo?.outputStream()
    fun openFileDescriptor(u: Uri, modo: String): android.os.ParcelFileDescriptor? = u.archivo?.let { android.os.ParcelFileDescriptor(java.io.RandomAccessFile(it, if ('w' in modo) "rw" else "r")) }
    fun query(u: Uri, columnas: Array<String>?, donde: String?, args: Array<String>?, orden: String?): android.database.Cursor? {
        val f = u.archivo?.takeIf { it.exists() } ?: return null
        return android.database.Cursor(columnas!!.toList(), listOf(columnas.map { c -> when (c) { "_size" -> f.length(); "_display_name" -> f.name; else -> null } }))
    }
    // En el PC no hacen falta permisos para volver a abrir una carpeta.
    fun takePersistableUriPermission(u: Uri, permisos: Int) {}
    fun releasePersistableUriPermission(u: Uri, permisos: Int) {}
}

class ContentValues {
    val valores = LinkedHashMap<String, Any?>()
    fun put(c: String, v: String?) { valores[c] = v }
    fun put(c: String, v: Long?) { valores[c] = v }
    fun put(c: String, v: Int?) { valores[c] = v }
    fun put(c: String, v: Float?) { valores[c] = v }
    fun put(c: String, v: Double?) { valores[c] = v }
    fun put(c: String, v: ByteArray?) { valores[c] = v }
    fun put(c: String, v: Boolean?) { valores[c] = v?.let { if (it) 1 else 0 } }
    fun putNull(c: String) { valores[c] = null }
}
