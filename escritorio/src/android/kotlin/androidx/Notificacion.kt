@file:Suppress("unused", "UNUSED_PARAMETER")

package androidx.core.app

import android.app.Notification
import android.app.PendingIntent
import android.content.Context

object NotificationCompat {
    class BigTextStyle { fun bigText(t: String) = this }
    class Builder(c: Context, canal: String) {
        private var titulo = ""; private var texto = ""; private var abrir: PendingIntent? = null
        fun setSmallIcon(i: Int) = this
        fun setContentTitle(t: String) = apply { titulo = t }
        fun setContentText(t: String) = apply { texto = t }
        fun setStyle(s: BigTextStyle) = this
        fun setAutoCancel(si: Boolean) = this
        fun setContentIntent(p: PendingIntent) = apply { abrir = p }
        fun build() = Notification(titulo, texto, abrir?.intent)
    }
}
