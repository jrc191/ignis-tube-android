@file:Suppress("unused", "UNUSED_PARAMETER")

package android.view

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

class KeyEvent(val keyCode: Int = 0, val action: Int = 0) {
    companion object {
        const val KEYCODE_VOLUME_UP = 24; const val KEYCODE_VOLUME_DOWN = 25; const val KEYCODE_VOLUME_MUTE = 164; const val KEYCODE_SEARCH = 84; const val KEYCODE_VOICE_ASSIST = 231
        const val ACTION_DOWN = 0; const val ACTION_UP = 1
    }
}

/** La app puede desenfocarse detrás de un diálogo o una hoja: lo hace la propia ventana (`escritorio/Principal`). */
class WindowManager {
    val isCrossWindowBlurEnabled = true
    class LayoutParams { var blurBehindRadius = 0; companion object { const val FLAG_BLUR_BEHIND = 4 } }
}

/** Una ventana encima de la app: un diálogo, un menú o una hoja. */
class Window {
    val decorView: Any? = null
    var attributes = WindowManager.LayoutParams()
    fun addFlags(f: Int) { if (f == WindowManager.LayoutParams.FLAG_BLUR_BEHIND) detras++ }
    fun clearFlags(f: Int) { if (f == WindowManager.LayoutParams.FLAG_BLUR_BEHIND) detras-- }
    companion object {
        /** Cuántas piden ahora que se desenfoque la app de detrás. */
        var detras by mutableIntStateOf(0)
            private set
    }
}

/** La vista de Compose. */
open class View(val context: android.content.Context) {
    var keepScreenOn = false
        set(v) { field = v; alEncender(v) }
    val parent: Any = object : androidx.compose.ui.window.DialogWindowProvider { override val window = Window() }
    val width = 0; val height = 0
    /** Lo pone la ventana: que el PC no apague la pantalla. */
    var alEncender: (Boolean) -> Unit = {}
}
