package dev.arranque.musica.escritorio.ui

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.escritorio.datos.AjustesApp
import dev.arranque.musica.escritorio.datos.Estilo
import dev.arranque.musica.escritorio.datos.Tema

/** Los colores de un estilo: los mismos valores que en el móvil. */
class DatosPaleta(
    val oscuro: Boolean, val lienzo: Color, val superficie: Color, val elevada: Color, val borde: Color, val primario: Color, val sobrePrimario: Color,
    val texto: Color, val textoSec: Color, val error: Color, val tonal: Color, val activo: Color,
)

private val escena = DatosPaleta(
    true, Color(0xFF000000), Color(0xFF121212), Color(0xFF242424), Color(0xFF3E3E3E), Color(0xFF1ED760), Color(0xFF000000),
    Color(0xFFFFFFFF), Color(0xFFB3B3B3), Color(0xFFF15E6C), Color(0xFF2A2A2A), Color(0xFF1A4D2E),
)
private val materialOscura = DatosPaleta(
    true, Color(0xFF0E1116), Color(0xFF151A22), Color(0xFF1D2430), Color(0xFF3A4252), Color(0xFF76F265), Color(0xFF0E1116),
    Color(0xFFEEF1F6), Color(0xFFA9B2C1), Color(0xFFFFB4AB), Color(0xFF2A3D27), Color(0xFF123A12),
)
private val materialClara = DatosPaleta(
    false, Color(0xFFF6F8FB), Color(0xFFFFFFFF), Color(0xFFE8EDF4), Color(0xFFC3CCD8), Color(0xFF1C7A12), Color(0xFFFFFFFF),
    Color(0xFF10151C), Color(0xFF4A5565), Color(0xFFB3261E), Color(0xFFD3E8CE), Color(0xFFDDF5D8),
)
private val cristalOscura = DatosPaleta(
    true, Color(0xFF0A0A0C), Color(0x8F1C1C1E), Color(0xFF2C2C2E), Color(0x33FFFFFF), Color(0xFF0A84FF), Color(0xFFFFFFFF),
    Color(0xFFFFFFFF), Color(0xFFA6A6AD), Color(0xFFFF453A), Color(0x33FFFFFF), Color(0x29FFFFFF),
)
private val cristalClara = DatosPaleta(
    false, Color(0xFFF2F2F7), Color(0xA6FFFFFF), Color(0xFFFFFFFF), Color(0x1F000000), Color(0xFF007AFF), Color(0xFFFFFFFF),
    Color(0xFF000000), Color(0xFF5C5C61), Color(0xFFD70015), Color(0x14000000), Color(0x14000000),
)

/** Los acentos que se pueden elegir, además del propio de cada estilo. */
val acentos: List<Pair<String, Color>> = listOf(
    "Rojo" to Color(0xFFFF453A), "Naranja" to Color(0xFFFF9F0A), "Verde" to Color(0xFF30D158), "Cian" to Color(0xFF64D2FF), "Azul" to Color(0xFF0A84FF), "Morado" to Color(0xFFBF5AF2), "Rosa" to Color(0xFFFF375F),
)

/** Colores en uso. Leerlos en una pantalla la apunta a los cambios de tema. */
object Paleta {
    internal var datos by mutableStateOf(escena)
    internal var acento by mutableStateOf<Color?>(null)
    val Lienzo get() = datos.lienzo
    val Superficie get() = datos.superficie
    val Elevada get() = datos.elevada
    val Borde get() = datos.borde
    val Primario get() = acento ?: datos.primario
    val SobrePrimario get() = if (acento == null) datos.sobrePrimario else if (acento == acentos[3].second || acento == acentos[2].second || acento == acentos[1].second) Color.Black else Color.White
    val Texto get() = datos.texto
    val TextoSec get() = datos.textoSec
    val Error get() = datos.error
    val Tonal get() = datos.tonal
    val Activo get() = datos.activo
    val Oscuro get() = datos.oscuro
    fun propioDe(e: Estilo) = when (e) { Estilo.ESCENA -> escena.primario; Estilo.MATERIAL -> materialOscura.primario; Estilo.CRISTAL -> cristalOscura.primario }
}

/** Lo que cambia de forma entre estilos: así ninguna pantalla pregunta por el estilo para sus esquinas o huecos. */
object Formas {
    internal var estilo by mutableStateOf(Estilo.ESCENA)
    val panel: Dp get() = when (estilo) { Estilo.ESCENA -> 8.dp; Estilo.MATERIAL -> 28.dp; Estilo.CRISTAL -> 20.dp }
    val tarjeta: Dp get() = when (estilo) { Estilo.ESCENA -> 6.dp; Estilo.MATERIAL -> 20.dp; Estilo.CRISTAL -> 14.dp }
    val portada: Dp get() = when (estilo) { Estilo.ESCENA -> 4.dp; Estilo.MATERIAL -> 16.dp; Estilo.CRISTAL -> 10.dp }
    val miniatura: Dp get() = when (estilo) { Estilo.ESCENA -> 4.dp; Estilo.MATERIAL -> 10.dp; Estilo.CRISTAL -> 7.dp }
    val fila: Dp get() = when (estilo) { Estilo.ESCENA -> 4.dp; Estilo.MATERIAL -> 16.dp; Estilo.CRISTAL -> 10.dp }
    val boton: Shape get() = if (estilo == Estilo.CRISTAL) RoundedCornerShape(12.dp) else CircleShape
    val hueco: Dp get() = if (estilo == Estilo.MATERIAL) 0.dp else 8.dp
    /** Títulos grandes: Manrope en Escena y Material; en Cristal, Inter, como en iOS. */
    val titulo: FontFamily get() = if (estilo == Estilo.CRISTAL) Inter else Manrope
}

val esCristal get() = Formas.estilo == Estilo.CRISTAL
val esEscena get() = Formas.estilo == Estilo.ESCENA
val esMaterial get() = Formas.estilo == Estilo.MATERIAL

private fun familia(recurso: String) = FontFamily(
    listOf(400, 500, 600, 700, 800).map { p -> Font("fuentes/$recurso.ttf", FontWeight(p), variationSettings = FontVariation.Settings(FontVariation.weight(p))) },
)
val Manrope: FontFamily = familia("manrope")
val Inter: FontFamily = familia("inter")

@Composable
fun TemaIgnis(a: AjustesApp, contenido: @Composable () -> Unit) {
    val claro = a.tema == Tema.CLARO && a.estilo != Estilo.ESCENA
    Formas.estilo = a.estilo
    Paleta.datos = when (a.estilo) { Estilo.ESCENA -> escena; Estilo.MATERIAL -> if (claro) materialClara else materialOscura; Estilo.CRISTAL -> if (claro) cristalClara else cristalOscura }
    Paleta.acento = acentos.getOrNull(a.acento)?.second
    val d = Paleta.datos
    val esquema = (if (d.oscuro) darkColorScheme() else lightColorScheme()).copy(
        primary = Paleta.Primario, onPrimary = Paleta.SobrePrimario, background = d.lienzo, onBackground = d.texto, surface = d.elevada, onSurface = d.texto,
        onSurfaceVariant = d.textoSec, surfaceContainer = d.elevada, surfaceContainerHigh = d.elevada, surfaceContainerHighest = d.elevada, outline = d.borde, outlineVariant = d.borde,
        error = d.error, secondaryContainer = d.tonal, onSecondaryContainer = d.texto,
    )
    val texto = TextStyle(fontFamily = Inter, fontSize = 14.sp, letterSpacing = 0.sp, color = d.texto)
    MaterialTheme(esquema, typography = Typography().run { copy(bodyLarge = texto, bodyMedium = texto, labelLarge = texto.copy(fontWeight = FontWeight.SemiBold)) }) {
        CompositionLocalProvider(LocalContentColor provides d.texto, LocalTextStyle provides texto, content = contenido)
    }
}
