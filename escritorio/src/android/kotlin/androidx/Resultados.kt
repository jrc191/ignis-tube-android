@file:Suppress("unused")

package androidx.activity.compose

import android.net.Uri
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

/** Abre un diálogo del sistema (o contesta al momento, si es un permiso) y da el resultado. */
class ManagedActivityResultLauncher<I, O> internal constructor(private val f: (I) -> Unit) { fun launch(i: I) = f(i) }

@Composable
fun <I, O> rememberLauncherForActivityResult(contrato: ActivityResultContracts.Contrato<I, O>, alAcabar: (O) -> Unit): ManagedActivityResultLauncher<I, O> {
    val f by rememberUpdatedState(alAcabar)
    // Después de esta pulsación: el diálogo para el hilo de la ventana mientras está abierto.
    return remember(contrato.javaClass) { ManagedActivityResultLauncher<I, O> { i -> java.awt.EventQueue.invokeLater { f(contrato.pedir(i)) } } }
}

internal object Dialogos {
    private val ventana: Frame? get() = Frame.getFrames().firstOrNull { it.isVisible }
    fun abrir(titulo: String, extensiones: List<String>): Uri? = archivo(titulo, FileDialog.LOAD, null, extensiones)
    fun guardar(titulo: String, nombre: String): Uri? = archivo(titulo, FileDialog.SAVE, nombre, emptyList())

    private fun archivo(titulo: String, modo: Int, nombre: String?, extensiones: List<String>): Uri? {
        dev.arranque.musica.escritorio.linux.Bus.elegir(titulo, carpeta = false, guardarComo = nombre)?.let { return it.archivo?.let(Uri::fromFile) }
        val d = FileDialog(ventana, titulo, modo)
        d.file = nombre ?: extensiones.takeIf { it.isNotEmpty() }?.joinToString(";") { "*.$it" }
        d.isVisible = true
        return d.file?.let { Uri.fromFile(File(d.directory, it)) }
    }

    fun carpeta(titulo: String): Uri? {
        dev.arranque.musica.escritorio.linux.Bus.elegir(titulo, carpeta = true, guardarComo = null)?.let { return it.archivo?.let(Uri::fromFile) }
        val c = javax.swing.JFileChooser().apply { dialogTitle = titulo; fileSelectionMode = javax.swing.JFileChooser.DIRECTORIES_ONLY }
        return if (c.showOpenDialog(ventana) == javax.swing.JFileChooser.APPROVE_OPTION) Uri.fromFile(c.selectedFile) else null
    }
}
