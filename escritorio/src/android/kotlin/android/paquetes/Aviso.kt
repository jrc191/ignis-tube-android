@file:Suppress("unused", "UNUSED_PARAMETER")

package android.widget

import android.content.Context
import kotlinx.coroutines.flow.MutableSharedFlow

/** Los avisos cortos salen en la ventana (los recoge `escritorio/Principal`). */
class Toast private constructor(private val texto: String) {
    fun show() { avisos.tryEmit(texto) }
    companion object {
        const val LENGTH_SHORT = 0; const val LENGTH_LONG = 1
        val avisos = MutableSharedFlow<String>(extraBufferCapacity = 8)
        fun makeText(c: Context, t: CharSequence, d: Int) = Toast(t.toString())
    }
}
