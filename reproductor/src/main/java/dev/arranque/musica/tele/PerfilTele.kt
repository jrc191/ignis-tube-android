package dev.arranque.musica.tele

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.presentation.Actualizaciones
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Manrope
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.tube.IconosTube
import kotlinx.coroutines.launch

/**
 * Cabecera de Ajustes en Ignis Tube TV con el estilo Escena, como la cuenta de las apps de música de la tele: un avatar,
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
    Column(Modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 36.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(84.dp).clip(CircleShape).background(Paleta.Primario), contentAlignment = Alignment.Center) {
                Icon(Iconos.Llama, null, Modifier.size(44.dp), tint = Color.Black)
            }
            Spacer(Modifier.width(22.dp))
            Column {
                Text("PERFIL", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Paleta.TextoSec, letterSpacing = 1.5.sp)
                Text("Ignis Tube TV", fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope, letterSpacing = (-1).sp)
                Text("$modo  ·  versión ${Actualizaciones.versionInstalada(ctx)}", fontSize = 15.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Acceso(Iconos.Biblioteca, "Tu móvil", if (emparejado == null) "Emparejar" else "Sincronizar u olvidar", alMovil)
            Acceso(IconosTube.Explorar, "YouTube Music", "Calidad y red", alYouTube)
            Acceso(Iconos.Ajustes, "Apariencia", "Estilo y tamaño", alApariencia)
            Acceso(Iconos.Ecualizador, "Sonido", "Ecualizador y salida", alSonido)
            Acceso(
                Iconos.Sincronizar, "Actualizaciones",
                when {
                    Actualizaciones.comprobando -> "Comprobando…"
                    Actualizaciones.estado != null -> Actualizaciones.estado.orEmpty()
                    else -> "Buscar una versión nueva"
                },
            ) { ambito.launch { Actualizaciones.comprobar(ctx, aMano = true) } }
        }
        Spacer(Modifier.height(18.dp))
        Text("Todos los ajustes", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope)
    }
}

/** Un acceso: tarjeta gris con icono, título y una línea; con el foco, blanca con el texto negro. */
@Composable
private fun Acceso(icono: ImageVector, titulo: String, detalle: String, alPulsar: () -> Unit) {
    var foco by remember { mutableStateOf(false) }
    val escala by animateFloatAsState(if (foco) 1.05f else 1f, label = "acceso-tele")
    val forma = RoundedCornerShape(10.dp)
    val texto = if (foco) Color.Black else Paleta.Texto
    Column(
        Modifier.width(196.dp).height(124.dp).graphicsLayer { scaleX = escala; scaleY = escala }
            .onFocusChanged { foco = it.isFocused }
            .clip(forma).background(if (foco) Color.White else Paleta.Tonal)
            .then(if (foco) Modifier.border(2.dp, Color.White, forma) else Modifier)
            .clickable(interactionSource = null, indication = null, onClickLabel = titulo, onClick = alPulsar)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Icon(icono, null, Modifier.size(28.dp), tint = if (foco) Color.Black else Paleta.Primario)
        Column {
            Text(titulo, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = texto, maxLines = 1)
            Text(detalle, fontSize = 13.sp, color = if (foco) Color.Black.copy(alpha = 0.7f) else Paleta.TextoSec, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
