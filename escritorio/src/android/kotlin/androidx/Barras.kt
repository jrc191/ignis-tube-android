@file:Suppress("unused", "UNUSED_PARAMETER")

package androidx.core.view

/** Los iconos de la barra de estado del móvil: en el PC no hay. */
class WindowInsetsControllerCompat { var isAppearanceLightStatusBars = false; var isAppearanceLightNavigationBars = false }
object WindowCompat { fun getInsetsController(v: android.view.Window, vista: Any?) = WindowInsetsControllerCompat() }
