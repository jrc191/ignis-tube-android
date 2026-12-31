@file:Suppress("unused", "UNUSED_PARAMETER")

package android.provider

import android.content.ContentResolver
import android.net.Uri

object Settings {
    const val ACTION_USAGE_ACCESS_SETTINGS = "a"; const val ACTION_MANAGE_OVERLAY_PERMISSION = "b"; const val ACTION_APPLICATION_DETAILS_SETTINGS = "c"
    const val ACTION_MANAGE_UNKNOWN_APP_SOURCES = "d"; const val ACTION_BLUETOOTH_SETTINGS = "ms-settings:bluetooth"; const val ACTION_APP_NOTIFICATION_SETTINGS = "e"
    const val EXTRA_APP_PACKAGE = "f"
}
object OpenableColumns { const val SIZE = "_size"; const val DISPLAY_NAME = "_display_name" }
object DocumentsContract {
    /** A la papelera del sistema, no borrado del todo. */
    fun deleteDocument(r: ContentResolver, u: Uri): Boolean = u.archivo?.let { if (dev.arranque.musica.escritorio.linux.Linux.es) dev.arranque.musica.escritorio.linux.Linux.aLaPapelera(it) else java.awt.Desktop.getDesktop().moveToTrash(it) } ?: false
}
