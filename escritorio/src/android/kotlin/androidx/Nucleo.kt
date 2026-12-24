@file:Suppress("unused", "UNUSED_PARAMETER")

package androidx.core.content

import android.content.Context
import android.graphics.drawable.Drawable
import android.net.Uri
import java.io.File

object ContextCompat {
    fun getDrawable(c: Context, id: Int): Drawable? = dev.arranque.musica.R.imagen(id)?.let(::Drawable)
    fun getColor(c: Context, id: Int): Int = 0
}
object FileProvider { fun getUriForFile(c: Context, autoridad: String, f: File): Uri = Uri.fromFile(f) }
