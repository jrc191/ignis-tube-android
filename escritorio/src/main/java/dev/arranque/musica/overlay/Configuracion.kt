@file:Suppress("UNUSED_PARAMETER")

package dev.arranque.musica.overlay

import android.content.Context

/** El mini controlador sobre las apps de navegación solo tiene sentido en el móvil: en el PC ni se ofrece. */
object Distribucion { fun overlayPermitido(contexto: Context) = false }
object AppsNavegacion { fun instaladas(c: Context): List<Pair<String, String>> = emptyList() }
object ConfigOverlay {
    fun activo(c: Context) = false
    fun fijarActivo(c: Context, v: Boolean) {}
    fun cualquierApp(c: Context) = false
    fun fijarCualquierApp(c: Context, v: Boolean) {}
    fun apps(c: Context): Set<String> = emptySet()
    fun fijarApps(c: Context, v: Set<String>) {}
    fun opacidad(c: Context) = 0.7f
    fun fijarOpacidad(c: Context, v: Float) {}
    fun restablecerPosicion(c: Context) {}
    fun puedeDibujar(c: Context) = false
    fun usoConcedido(c: Context) = false
}
