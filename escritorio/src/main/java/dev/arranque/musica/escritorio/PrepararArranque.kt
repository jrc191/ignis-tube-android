package dev.arranque.musica.escritorio

import android.view.View
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import dev.arranque.musica.player.MotorMusica
import java.awt.Toolkit
import java.io.File
import java.nio.file.Files
import javax.swing.SwingUtilities
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * Que abrir la app sea rápido. Java puede guardar ya leídas las clases que usa el programa (`ignis.jsa`, junto a él), y entonces la
 * ventana sale en la mitad de tiempo; pero solo lo hace al cerrarse, y la app suele quedarse junto al reloj. Así que la primera
 * vez de cada versión, un rato después de abrirla, se arranca otra copia sin ventana ni sonido y con datos de usar y tirar, que
 * pinta la app unos segundos y se cierra.
 */
internal object PrepararArranque {
    const val OPCION = "--preparar-arranque"
    private val version get() = System.getProperty("ignis.version") + "/" + System.getProperty("ignis.ejecucion")

    /** Lo que tarda en cargarse y no depende de nada más, mientras se abre la base de datos. */
    fun adelantar() = thread(isDaemon = true, name = "adelantar") {
        try { Toolkit.getDefaultToolkit(); org.jetbrains.skiko.Library.load() } catch (_: Throwable) {}
    }

    fun siHaceFalta(app: App) {
        val exe = System.getProperty("jpackage.app-path")?.let(::File)?.takeIf { it.isFile } ?: return
        val prefs = app.contexto.getSharedPreferences("arranque", android.content.Context.MODE_PRIVATE)
        if (prefs.getString("version", null) == version) return
        thread(isDaemon = true, name = "preparar-arranque", priority = Thread.MIN_PRIORITY) {
            Thread.sleep(40_000)   // que no compita con lo que se haya abierto a hacer
            try {
                val p = ProcessBuilder(exe.path, OPCION).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).apply { environment().keys.removeIf { it.startsWith("_JPACKAGE") } }.start()
                if (p.waitFor() == 0) prefs.edit().putString("version", version).apply()
            } catch (_: java.io.IOException) {}
        }
    }

    /** La copia sin ventana. Al salir, Java guarda las clases que ha usado. */
    fun hacer() {
        val datos = Files.createTempDirectory("ignis-arranque").toFile()
        System.setProperty("ignis.datos", datos.path)   // antes de tocar nada de la app: nunca sus datos de verdad
        // Si algo la deja colgada, no se queda ahí para siempre.
        thread(isDaemon = true) { Thread.sleep(60_000); Runtime.getRuntime().halt(1) }
        val codigo = try {
            MotorMusica.opcionesMpv = mapOf("ao" to "null")
            val app = App()
            lateinit var escena: ImageComposeScene
            SwingUtilities.invokeAndWait { escena = ImageComposeScene(1280, 800, Density(1f)) { Interfaz(app, View(app.contexto)) } }
            val fin = System.nanoTime() + 6_000_000_000
            while (System.nanoTime() < fin) { SwingUtilities.invokeAndWait { escena.render(System.nanoTime()).close() }; Thread.sleep(30) }
            SwingUtilities.invokeAndWait { escena.close() }
            app.cerrar()
            0
        } catch (e: Throwable) { e.printStackTrace(); 1 }
        datos.deleteRecursively()
        exitProcess(codigo)
    }
}
