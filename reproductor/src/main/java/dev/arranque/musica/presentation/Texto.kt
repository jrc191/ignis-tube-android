package dev.arranque.musica.presentation

import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import dev.arranque.musica.tele.Tele

/*
 * El texto de la app. Es el de Material tal cual, salvo en Prisma, que lleva cada texto a uno de sus cuatro estilos
 * ([EstiloTexto]) sin que cada pantalla tenga que preguntar. La letra de las canciones (su tamaño se elige en Ajustes), las
 * tarjetas para compartir y las láminas del resumen usan el de Material directamente: tienen su propio diseño.
 */

@Composable
fun Text(
    text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified, fontSize: TextUnit = TextUnit.Unspecified, fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null, fontFamily: FontFamily? = null, letterSpacing: TextUnit = TextUnit.Unspecified, textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null, lineHeight: TextUnit = TextUnit.Unspecified, overflow: TextOverflow = TextOverflow.Clip, softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE, minLines: Int = 1, onTextLayout: ((TextLayoutResult) -> Unit)? = null, style: TextStyle = LocalTextStyle.current,
) {
    val m = medidas(fontSize, lineHeight, fontWeight, fontFamily, letterSpacing, style)
    androidx.compose.material3.Text(
        text = text, modifier = modifier, color = color, fontSize = m.tamano, fontStyle = fontStyle, fontWeight = m.peso, fontFamily = m.familia, letterSpacing = m.espaciado,
        textDecoration = textDecoration, textAlign = textAlign, lineHeight = m.linea, overflow = overflow, softWrap = softWrap, maxLines = maxLines, minLines = minLines,
        onTextLayout = onTextLayout, style = style,
    )
}

@Composable
fun Text(
    text: AnnotatedString, modifier: Modifier = Modifier, color: Color = Color.Unspecified, fontSize: TextUnit = TextUnit.Unspecified, fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null, fontFamily: FontFamily? = null, letterSpacing: TextUnit = TextUnit.Unspecified, textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null, lineHeight: TextUnit = TextUnit.Unspecified, overflow: TextOverflow = TextOverflow.Clip, softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE, minLines: Int = 1, onTextLayout: (TextLayoutResult) -> Unit = {}, style: TextStyle = LocalTextStyle.current,
) {
    val m = medidas(fontSize, lineHeight, fontWeight, fontFamily, letterSpacing, style)
    androidx.compose.material3.Text(
        text = text, modifier = modifier, color = color, fontSize = m.tamano, fontStyle = fontStyle, fontWeight = m.peso, fontFamily = m.familia, letterSpacing = m.espaciado,
        textDecoration = textDecoration, textAlign = textAlign, lineHeight = m.linea, overflow = overflow, softWrap = softWrap, maxLines = maxLines, minLines = minLines,
        onTextLayout = onTextLayout, style = style,
    )
}

private class Medidas(val tamano: TextUnit, val linea: TextUnit, val peso: FontWeight?, val familia: FontFamily?, val espaciado: TextUnit)

/** Lo que pide la pantalla o, en Prisma, el estilo de texto que le toca. En la tele se mira de lejos: allí el tamaño no se toca. */
private fun medidas(tamano: TextUnit, linea: TextUnit, peso: FontWeight?, familia: FontFamily?, espaciado: TextUnit, base: TextStyle): Medidas {
    if (!esPrisma) return Medidas(tamano, linea, peso, familia, espaciado)
    val p = EstiloTexto.peso(peso ?: base.fontWeight)
    if (Tele.activa) return Medidas(tamano, linea, p, Inter, 0.sp)
    val e = EstiloTexto.de(if (tamano.isSp) tamano else base.fontSize)
    return Medidas(e.tamano, e.linea, p, Inter, 0.sp)
}
