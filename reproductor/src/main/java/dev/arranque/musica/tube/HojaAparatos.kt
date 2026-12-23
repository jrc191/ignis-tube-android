package dev.arranque.musica.tube

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.presentation.Deslizador
import dev.arranque.musica.presentation.Dialogo
import dev.arranque.musica.presentation.FilaEleccion
import dev.arranque.musica.presentation.GrupoEleccion
import dev.arranque.musica.presentation.Hoja
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.TituloHoja
import dev.arranque.musica.red.AparatoRed
import dev.arranque.musica.red.EstadoTeleRed
import dev.arranque.musica.red.OrdenRed
import dev.arranque.musica.red.TipoOrden
import dev.arranque.musica.tele.PildoraTele
import dev.arranque.musica.tele.Tele
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private val ambito = CoroutineScope(Dispatchers.Main)

/** Pasa la música a un aparato; si allí no se puede oír, lo dice. */
private fun pasar(contexto: android.content.Context, a: AparatoRed) {
    val app = contexto.applicationContext
    ambito.launch { if (!Aparatos.pasar(a.id)) Toast.makeText(app, "Lo que suena no se puede oír en ${a.nombre}", Toast.LENGTH_SHORT).show() }
}

/** El nombre con el que se enseña: el de este aparato, sin nombre propio. */
private fun nombreDe(a: AparatoRed) = when {
    a.id != Aparatos.yo -> a.nombre
    a.aparato == EstadoTeleRed.APARATO_TELE -> "Esta tele"
    else -> "Este móvil"
}

private fun detalleDe(a: AparatoRed, activo: Boolean): String? = when {
    activo && a.estado.reproduciendo -> "Sonando ahora"
    activo -> "En pausa"
    else -> null
}

/** Los aparatos conectados, para elegir en cuál suena. No pinta nada si solo está este. */
@Composable
internal fun FilasAparatos(alElegir: () -> Unit) {
    val vista by Aparatos.vista.collectAsState()
    val ctx = LocalContext.current
    val s = vista?.sesion ?: return
    if (Aparatos.demas(vista).isEmpty()) return
    GrupoEleccion {
        s.aparatos.sortedByDescending { it.id == Aparatos.yo }.forEachIndexed { i, a ->
            val activo = a.id == (s.activo ?: Aparatos.yo)
            FilaEleccion(nombreDe(a), detalleDe(a, activo), activo, iconoAparato(a.aparato), ultima = i == s.aparatos.lastIndex) { pasar(ctx, a); alElegir() }
        }
    }
    Aparatos.otro(vista)?.let { VolumenAparato(it) }
}

/** El volumen del aparato en el que suena, si deja cambiarlo. */
@Composable
private fun VolumenAparato(a: AparatoRed) {
    val suyo = a.estado.volumen ?: return
    var v by remember(suyo) { mutableStateOf(suyo.toFloat()) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Iconos.VolBajo, "Volumen de ${a.nombre}", Modifier.size(20.dp), tint = Paleta.TextoSec)
        Spacer(Modifier.width(10.dp))
        Deslizador(v, { v = it }, Modifier.weight(1f), valueRange = 0f..100f, onValueChangeFinished = { Aparatos.ordenar(a.id, OrdenRed(0, TipoOrden.VOLUMEN.name, valor = v.toInt())) })
        Spacer(Modifier.width(10.dp))
        Icon(Iconos.VolAlto, null, Modifier.size(20.dp), tint = Paleta.TextoSec)
    }
}

/** «Dónde suena»: los aparatos conectados y el volumen del que está sonando. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HojaAparatos(alCerrar: () -> Unit) = Hoja(onDismissRequest = alCerrar, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    TituloHoja("Dónde suena", "La música sigue por donde va al cambiar de aparato")
    Column(Modifier.navigationBarsPadding()) {
        FilasAparatos(alCerrar)
        Spacer(Modifier.height(20.dp))
    }
}

/**
 * Encima del mini reproductor del móvil. Si suena en otro aparato, dice en cuál (el mini reproductor ya enseña y maneja lo de allí);
 * si no, y hay alguno conectado, «Reproducir en…».
 */
@Composable
fun BarraAparatos(hayCola: Boolean) {
    val vista by Aparatos.vista.collectAsState()
    val ctx = LocalContext.current
    var abierta by remember { mutableStateOf(false) }
    if (abierta) HojaAparatos { abierta = false }
    val otro = Aparatos.otro(vista)
    val demas = Aparatos.demas(vista)
    if (otro == null && (demas.isEmpty() || !hayCola)) return
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (otro != null) Pastilla(iconoAparato(otro.aparato), "Sonando en ${otro.nombre}", true) { abierta = true }
        else demas.forEach { a -> Pastilla(iconoAparato(a.aparato), "Reproducir en ${a.nombre}", false) { pasar(ctx, a) } }
    }
}

@Composable
private fun Pastilla(icono: androidx.compose.ui.graphics.vector.ImageVector, texto: String, activa: Boolean, alPulsar: () -> Unit) = Row(
    Modifier.clip(RoundedCornerShape(50)).background(if (activa) Paleta.ContenedorPrimario else Paleta.Superficie).clickable(onClick = alPulsar).padding(horizontal = 12.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Icon(icono, null, Modifier.size(18.dp), tint = Paleta.Primario)
    Spacer(Modifier.width(6.dp))
    Text(texto, fontSize = 13.sp, color = if (activa) Paleta.Primario else Paleta.Texto, fontWeight = if (activa) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
}

/** Lo mismo en la tele, para el mando: una lista con el foco en el aparato donde suena. */
@Composable
internal fun DialogoAparatosTele(alCerrar: () -> Unit) {
    val vista by Aparatos.vista.collectAsState()
    val ctx = LocalContext.current
    val foco = remember { FocusRequester() }
    val s = vista?.sesion
    LaunchedEffect(Unit) { withFrameNanos { }; withFrameNanos { }; runCatching { foco.requestFocus() } }
    Dialogo(
        onDismissRequest = alCerrar, confirmButton = {}, title = { Text("Dónde suena") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (s == null || s.aparatos.size < 2) Text(
                    if (Tele.emparejado.value == null) "Empareja la tele con tu móvil para pasar la música de un aparato a otro" else "No hay más aparatos conectados. Abre Ignis Tube en el móvil o en el PC",
                    color = Paleta.TextoSec,
                ) else s.aparatos.sortedByDescending { it.id == Aparatos.yo }.forEach { a ->
                    val activo = a.id == (s.activo ?: Aparatos.yo)
                    PildoraTele(nombreDe(a) + (detalleDe(a, activo)?.let { " · $it" } ?: ""), activo, if (activo) Modifier.focusRequester(foco) else Modifier, iconoAparato(a.aparato)) { pasar(ctx, a); alCerrar() }
                }
            }
        },
    )
}
