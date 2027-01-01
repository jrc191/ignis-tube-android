package dev.arranque.musica.tele

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import dev.arranque.musica.presentation.Text
import dev.arranque.musica.presentation.esCristal
import dev.arranque.musica.presentation.esEscena
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.presentation.Actualizaciones
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.tube.IconosTube
import kotlinx.coroutines.launch

/**
 * Cabecera de Ajustes en Ignis Tube TV, como la cuenta de las apps de música de la tele: un avatar,
 * el nombre de la app, con qué móvil está y la versión; debajo, accesos grandes a lo que más se cambia en la tele (el
 * móvil, YouTube Music, apariencia, sonido) y «Buscar actualizaciones», que descarga e instala la nueva desde aquí.
 */
@Composable
internal fun PerfilTele(alMovil: () -> Unit, alYouTube: () -> Unit, alApariencia: () -> Unit, alSonido: () -> Unit) {
    val ctx = LocalContext.current
    val ambito = rememberCoroutineScope()
    val emparejado by Tele.emparejado.collectAsState()
    val estado by Tele.estado.collectAsState()
    val modo = emparejado.let { e ->
        when {
            e == null -> "Solo en la tele · YouTube Music"
            estado is EstadoMovil.Conectado -> "Con ${e.nombre}"
            else -> "${e.nombre} · sin conexión"
        }
    }
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(72.dp).clip(if (esEscena || esCristal) CircleShape else RoundedCornerShape(24.dp)).background(Paleta.Primario), contentAlignment = Alignment.Center) {
                Icon(Iconos.Llama, null, Modifier.size(38.dp), tint = Paleta.SobrePrimario)
            }
            Spacer(Modifier.width(22.dp))
            Column {
                TituloTele("Ignis Tube TV")
                Text("$modo  ·  versión ${Actualizaciones.versionInstalada(ctx)}", fontSize = 15.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Acceso(Iconos.Biblioteca, "Tu móvil", if (emparejado == null) "Emparejar" else "Sincronizar u olvidar", Modifier.weight(1f), alMovil)
            Acceso(IconosTube.Explorar, "YouTube Music", "Calidad y red", Modifier.weight(1f), alYouTube)
            Acceso(Iconos.Ajustes, "Apariencia", "Estilo y tamaño", Modifier.weight(1f), alApariencia)
            Acceso(Iconos.Ecualizador, "Sonido", "Ecualizador y salida", Modifier.weight(1f), alSonido)
            Acceso(
                Iconos.Sincronizar, "Actualizar",
                when {
                    Actualizaciones.comprobando -> "Comprobando…"
                    Actualizaciones.estado != null -> Actualizaciones.estado.orEmpty()
                    else -> "Buscar versión"
                },
                Modifier.weight(1f),
            ) { ambito.launch { Actualizaciones.comprobar(ctx, aMano = true) } }
        }
    }
}

private var accesoAbierto: String? = null

/** Un acceso: icono, título y una línea. */
@Composable
private fun Acceso(icono: ImageVector, titulo: String, detalle: String, modifier: Modifier, alPulsar: () -> Unit) {
    val foco = remember { FocusRequester() }
    // Al volver de la pantalla que abrió, el foco vuelve a él (después del que pone la pantalla al entrar).
    LaunchedEffect(Unit) {
        if (accesoAbierto != titulo) return@LaunchedEffect
        accesoAbierto = null
        repeat(4) { withFrameNanos { } }
        runCatching { foco.requestFocus() }
    }
    PulsableTele(null, modifier.focusRequester(foco).height(120.dp), RoundedCornerShape(if (esEscena) 10.dp else if (esCristal) 20.dp else 28.dp), alPulsar = { accesoAbierto = titulo; alPulsar() }) { tinta, foco ->
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Icon(icono, null, Modifier.size(28.dp), tint = if (foco) tinta else Paleta.Primario)
            Column {
                Text(titulo, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = tinta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(detalle, fontSize = 13.sp, color = if (foco) tinta.copy(alpha = 0.7f) else Paleta.TextoSec, maxLines = 2, lineHeight = 16.sp, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
