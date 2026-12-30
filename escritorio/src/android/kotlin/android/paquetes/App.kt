@file:Suppress("unused", "UNUSED_PARAMETER")

package android.app

import android.content.Context
import android.content.Intent

/** Solo para los `as? Activity` del código del móvil: en el PC no hay. */
class Activity { val window: android.view.Window? = null; val isChangingConfigurations = false }

class PendingIntent(val intent: Intent) {
    companion object {
        const val FLAG_IMMUTABLE = 1; const val FLAG_UPDATE_CURRENT = 2
        fun getActivity(c: Context, id: Int, i: Intent, b: Int) = PendingIntent(i)
    }
}
class NotificationChannel(val id: String, val nombre: String, val importancia: Int)
class Notification(val titulo: String, val texto: String, val abrir: Intent?)

/** Los avisos salen como notificaciones de Windows, desde el icono junto al reloj. */
class NotificationManager {
    fun createNotificationChannel(c: NotificationChannel) {}
    fun notify(id: Int, n: Notification) { alAvisar(n) }
    companion object { const val IMPORTANCE_DEFAULT = 3; @Volatile var alAvisar: (Notification) -> Unit = {} }
}
