package dev.arranque.musica.presentation

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import dev.arranque.musica.presentation.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.data.FotosArtistas

/**
 * Foto de perfil redonda del artista (se descarga una vez y se guarda: la misma en el podio y en su ficha).
 * Si no hay foto, `respaldo` (la portada de una de sus canciones) o, sin nada, su inicial.
 */
@Composable
fun FotoArtista(nombre: String, tamano: Dp, modifier: Modifier = Modifier, respaldo: String? = null) {
    val ctx = LocalContext.current.applicationContext
    val activa = Ajustes.fotosArtistas
    val inicial = androidx.compose.runtime.remember(nombre, activa) { if (activa) FotosArtistas.enMemoria(nombre) else null }
    val res by produceState<Pair<Boolean, Bitmap?>>((inicial != null) to inicial, nombre, activa) {
        value = true to (if (activa) FotosArtistas.enMemoria(nombre) ?: FotosArtistas.obtener(ctx, nombre) else null)
    }
    Box(modifier.size(tamano).clip(CircleShape).background(Paleta.Elevada), contentAlignment = Alignment.Center) {
        val (listo, f) = res
        when {
            f != null -> ImagenQueAparece(f, f === inicial, "Foto de $nombre", Modifier.size(tamano))
            respaldo != null && (listo || !activa) -> Portada(respaldo, tamano, esquina = 0.dp, lado = 400)
            respaldo == null -> Text(nombre.trim().take(1).uppercase(), fontSize = (tamano.value * 0.42f).sp, fontWeight = FontWeight.Bold, color = Paleta.Secundario)
        }
    }
}
