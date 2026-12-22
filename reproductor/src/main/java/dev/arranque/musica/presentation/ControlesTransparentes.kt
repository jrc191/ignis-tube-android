package dev.arranque.musica.presentation

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.dp

/** Dentro de los controles del reproductor con «Controles transparentes»: el color de los botones, que van sin fondo ni caja. Nulo, los de siempre. */
internal val LocalControlesTransparentes = staticCompositionLocalOf<Color?> { null }

/** Una sombra difusa con la forma de lo que hay dentro (iconos, textos y barra), para que se lea sobre cualquier imagen sin taparla. */
@Composable
internal fun Modifier.sombraDelContenido(): Modifier {
    val capa = rememberGraphicsLayer()
    return drawWithContent {
        val contenido = this
        capa.record { contenido.drawContent() }
        capa.colorFilter = ColorFilter.tint(Color.Black)
        capa.alpha = 0.75f
        // Antes de Android 12 no hay desenfoque: queda una sombra nítida, un poco desplazada.
        if (Build.VERSION.SDK_INT >= 31) capa.renderEffect = BlurEffect(3.dp.toPx(), 3.dp.toPx(), TileMode.Decal)
        translate(top = 1.dp.toPx()) { drawLayer(capa) }
        drawContent()
    }
}
