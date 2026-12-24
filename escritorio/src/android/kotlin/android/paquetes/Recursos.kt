@file:Suppress("unused")

package android.content.res

/** El tamaño de la ventana y el tema de Windows; lo pone la ventana en cada cambio. */
class Configuration(val orientation: Int = ORIENTATION_LANDSCAPE, val screenWidthDp: Int = 1280, val screenHeightDp: Int = 800, val uiMode: Int = UI_MODE_NIGHT_YES) {
    val smallestScreenWidthDp: Int get() = minOf(screenWidthDp, screenHeightDp)
    companion object {
        const val ORIENTATION_PORTRAIT = 1; const val ORIENTATION_LANDSCAPE = 2
        const val UI_MODE_NIGHT_MASK = 0x30; const val UI_MODE_NIGHT_YES = 0x20; const val UI_MODE_NIGHT_NO = 0x10
    }
}

class Resources {
    @Volatile var configuration = Configuration()
    fun getString(id: Int): String = "Ignis Tube"
}
