package dev.arranque.musica.escritorio.linux

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import java.io.File
import java.util.concurrent.TimeUnit

/** Lo que en Linux se hace de otra forma que en Windows y no necesita hablar con el escritorio (para eso, [Bus]). */
internal object Linux {
    val es: Boolean = System.getProperty("os.name").orEmpty() == "Linux"
    private val casa = File(System.getProperty("user.home"))

    /** Un archivo, una carpeta o un enlace, con lo que tenga elegido el escritorio. Java solo sabe hacerlo en GNOME. */
    fun abrir(que: String): Boolean = lanzar("xdg-open", que)

    fun aLaPapelera(f: File): Boolean = try {
        ProcessBuilder("gio", "trash", f.path).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start().let { it.waitFor(10, TimeUnit.SECONDS) && it.exitValue() == 0 }
    } catch (_: java.io.IOException) { false }

    /** Los ajustes de sonido o de Bluetooth del escritorio que haya. */
    fun ajustes(kde: String, gnome: String): Boolean = lanzar("systemsettings", kde) || lanzar("gnome-control-center", gnome)

    /** Con las variables de antes de empaquetar: el arranque de la app no tiene que cambiar nada en otros programas. */
    fun lanzar(vararg orden: String): Boolean = try {
        ProcessBuilder(*orden).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).apply { environment().keys.removeIf { it.startsWith("_JPACKAGE") || it == "LD_LIBRARY_PATH" } }.start()
        true
    } catch (_: java.io.IOException) { false }

    /** El nombre del equipo, como lo ven los demás aparatos. */
    val equipo: String? by lazy {
        fun leer(f: String) = try { File(f).readText().trim() } catch (_: java.io.IOException) { "" }
        val bonito = Regex("^PRETTY_HOSTNAME=\"?([^\"\n]+)", RegexOption.MULTILINE).find(leer("/etc/machine-info"))?.groupValues?.get(1)
        (bonito ?: leer("/etc/hostname").ifEmpty { leer("/proc/sys/kernel/hostname") }.substringBefore('.')).takeIf { it.isNotBlank() }
    }

    /** Música, Imágenes o Vídeos, que en cada idioma se llaman de una forma: `MUSIC`, `PICTURES`, `VIDEOS`. */
    fun carpeta(cual: String, siNo: String): File = deUsuario(try { File(System.getenv("XDG_CONFIG_HOME") ?: "$casa/.config", "user-dirs.dirs").readText() } catch (_: java.io.IOException) { "" }, cual, casa) ?: File(casa, siNo)

    internal fun deUsuario(texto: String, cual: String, casa: File): File? =
        Regex("^\\s*XDG_${cual}_DIR=\"([^\"]+)\"", RegexOption.MULTILINE).find(texto)?.groupValues?.get(1)?.replace("\$HOME", casa.path)?.let(::File)?.takeIf { it.path.trimEnd('/') != casa.path }

    /** El nombre con el que el escritorio junta la ventana con su entrada del menú (icono, accesos). Sin esto, Java pone el de una clase. */
    fun ponerNombre(nombre: String) {
        try {
            val t = java.awt.Toolkit.getDefaultToolkit()
            t.javaClass.getDeclaredField("awtAppClassName").apply { isAccessible = true }.set(null, nombre)
        } catch (_: Throwable) {}
    }

    private interface Libc : Library {
        fun setlocale(categoria: Int, cual: String?): String?
        fun setenv(nombre: String, valor: String, encima: Int): Int
        fun unsetenv(nombre: String): Int
    }

    /**
     * mpv no arranca si los decimales van con coma, como en español: Java pone los del idioma del sistema al abrir la primera ventana.
     * Se cambian solo para el código nativo; lo que escribe la app sigue igual. También en las variables, por si se vuelven a leer.
     */
    fun decimalesConPunto() {
        if (!es) return
        try {
            val c = Native.load("c", Libc::class.java)
            System.getenv("LC_ALL")?.takeIf { it.isNotEmpty() }?.let { c.setenv("LC_CTYPE", it, 1); c.setenv("LANG", it, 1); c.unsetenv("LC_ALL") }
            c.setenv("LC_NUMERIC", "C", 1)
            c.setlocale(LC_NUMERIC, "C")
        } catch (_: Throwable) {}
    }
    private const val LC_NUMERIC = 1

    @Suppress("FunctionName")
    private interface X11 : Library {
        fun XOpenDisplay(nombre: String?): Pointer?
        fun XResourceManagerString(d: Pointer): String?
        fun XCloseDisplay(d: Pointer): Int
    }

    /**
     * Cuánto hay que agrandar la ventana. Con la pantalla al 125 o al 150 %, KDE y GNOME piden a los programas que pasan por X11 que
     * se agranden ellos, y Java solo atiende a escalas enteras.
     */
    val escala: Float by lazy {
        val deJava = try { java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration.defaultTransform.scaleX } catch (_: Throwable) { 1.0 }
        if (deJava > 1.0) return@lazy 1f
        try {
            val x = Native.load("X11", X11::class.java)
            val d = x.XOpenDisplay(null) ?: return@lazy 1f
            try { escalaDe(x.XResourceManagerString(d)) } finally { x.XCloseDisplay(d) }
        } catch (_: Throwable) { 1f }
    }

    internal fun escalaDe(recursos: String?): Float =
        (Regex("^Xft\\.dpi:\\s*([\\d.]+)", RegexOption.MULTILINE).find(recursos.orEmpty())?.groupValues?.get(1)?.toFloatOrNull() ?: 96f).div(96f).coerceIn(1f, 3f)
}
