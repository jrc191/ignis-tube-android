package dev.arranque.musica.tele

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import dev.arranque.musica.presentation.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Manrope
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.colorDePortada
import dev.arranque.musica.presentation.esCristal
import dev.arranque.musica.presentation.esEscena

/**
 * Cabecera de un disco, una lista o un mix en la tele: la portada a la izquierda y, a su lado, el título y los botones en
 * filas. «Reproducir» va el primero, así que es donde cae el foco al entrar: abrir y pulsar OK ya suena.
 */
@Composable
internal fun CabeceraDetalleTele(
    titulo: String, subtitulo: String, datos: String, uriColor: String?,
    portada: @Composable () -> Unit, alReproducir: () -> Unit, alAleatorio: () -> Unit,
    extra: (@Composable ColumnScope.() -> Unit)?, debajo: (@Composable ColumnScope.() -> Unit)?,
) {
    val primero = remember { FocusRequester() }
    // Después del foco que pone la pantalla al abrirse, que caía en la primera canción.
    LaunchedEffect(Unit) { repeat(4) { withFrameNanos { } }; runCatching { primero.requestFocus() } }
    // Escena y Cristal, teñidos con el color de la portada; Material, liso.
    val fondo = if (!esEscena && !esCristal) Modifier else {
        val c = colorDePortada(uriColor)
        val k = if (esEscena) 0.5f else 0.35f
        Modifier.background(Brush.verticalGradient(listOf(Color(c.red * k, c.green * k, c.blue * k), Paleta.Lienzo)))
    }
    Row(
        Modifier.fillMaxWidth().then(fondo).padding(start = 32.dp, end = 32.dp, top = 36.dp, bottom = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        portada()
        Column(Modifier.weight(1f)) {
            Text(
                titulo, fontSize = 38.sp, lineHeight = 42.sp, fontFamily = Manrope, letterSpacing = (-0.8).sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                fontWeight = if (esEscena) FontWeight.ExtraBold else if (esCristal) FontWeight.Bold else FontWeight.SemiBold,
            )
            if (subtitulo.isNotEmpty()) Text(subtitulo, Modifier.padding(top = 4.dp), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(datos, Modifier.padding(top = 2.dp), fontSize = 15.sp, color = Paleta.TextoSec)
            Spacer(Modifier.height(18.dp))
            FilaBotonesTele {
                PildoraTele("Reproducir", extra = Modifier.focusRequester(primero), icono = Iconos.Reproducir, alPulsar = alReproducir)
                PildoraTele("Aleatorio", icono = Iconos.Aleatorio, alPulsar = alAleatorio)
            }
            debajo?.invoke(this)
            extra?.invoke(this)
        }
    }
}

/** Botones uno al lado del otro. */
@Composable
internal fun FilaBotonesTele(contenido: @Composable () -> Unit) =
    Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { contenido() }
