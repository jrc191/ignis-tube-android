package dev.arranque.musica.tele

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Manrope
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.Portada
import dev.arranque.musica.presentation.vidrio

/**
 * Barra lateral de Ignis Tube TV, al estilo de las apps de música de la tele: de cristal, solo iconos y, cuando el foco
 * entra en ella, se despliega con los nombres. Abajo, lo que suena («Sigue escuchando», abre el reproductor) y el modo:
 * con el móvil emparejado o solo en la tele.
 */
@Composable
fun RielTele(
    iconos: List<ImageVector>,
    titulos: List<String>,
    seleccionada: Int?,
    sonando: Cancion?,
    alElegir: (Int) -> Unit,
    alAbrirReproductor: () -> Unit,
) {
    var abierta by remember { mutableStateOf(false) }
    val emparejado by Tele.emparejado.collectAsState()
    val estado by Tele.estado.collectAsState()
    Column(
        Modifier.fillMaxHeight().padding(12.dp).onFocusChanged { abierta = it.hasFocus }
            .vidrio(RoundedCornerShape(28.dp)).animateContentSize().width(if (abierta) 236.dp else 76.dp).padding(vertical = 18.dp, horizontal = 10.dp),
    ) {
        Row(Modifier.padding(start = 12.dp, bottom = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Iconos.Llama, null, Modifier.size(28.dp), tint = Paleta.Primario)
            if (abierta) {
                Spacer(Modifier.width(10.dp))
                Text("Ignis Tube", fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, maxLines = 1)
            }
        }
        iconos.forEachIndexed { i, ic ->
            val activa = i == seleccionada
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(16.dp)).clickable { alElegir(i) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(ic, titulos[i], Modifier.size(24.dp), tint = if (activa) Paleta.Primario else Paleta.Texto)
                if (abierta) {
                    Spacer(Modifier.width(16.dp))
                    Text(titulos[i], fontSize = 17.sp, color = if (activa) Paleta.Primario else Paleta.Texto, fontWeight = if (activa) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        // Lo que suena: pulsarlo abre el reproductor (con la letra y la cola).
        if (sonando != null) Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = alAbrirReproductor).padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Portada(sonando.uri, 44.dp, lado = 160, esquina = 8.dp)
            if (abierta) {
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("SIGUE ESCUCHANDO", fontSize = 10.sp, color = Paleta.TextoSec, fontWeight = FontWeight.Bold)
                    Text(sonando.titulo, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(sonando.artista, fontSize = 12.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        // El modo: con la biblioteca del móvil o solo YouTube Music en la tele.
        if (abierta) {
            Spacer(Modifier.height(10.dp))
            val e = emparejado
            Text(
                when {
                    e == null -> "Solo en la tele"
                    estado is EstadoMovil.Conectado -> "Con ${e.nombre}"
                    else -> "${e.nombre} · sin conexión"
                },
                Modifier.padding(start = 12.dp), fontSize = 12.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
