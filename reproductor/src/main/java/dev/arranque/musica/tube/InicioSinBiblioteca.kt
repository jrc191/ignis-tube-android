package dev.arranque.musica.tube

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.presentation.Paleta

/**
 * Inicio sin música en el móvil: en Ignis Tube no es una biblioteca vacía, porque todo YouTube Music está en Explorar.
 * Se lleva allí y, aparte, se ofrece elegir la carpeta de la música local.
 */
@Composable
fun InicioSinBiblioteca(
    alExplorar: () -> Unit,
    alCarpetas: () -> Unit,
    abrirRadio: (String) -> Unit = {},
    abrirLista: (dev.arranque.musica.domain.ListaEnLinea) -> Unit = {},
) {
    // Debajo, las radios de los artistas que sigues y las listas actuales de YouTube Music.
    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize(), contentPadding = dev.arranque.musica.presentation.conInferior(androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp))) {
        item(key = "bienvenida") { Bienvenida(alExplorar, alCarpetas) }
        seccionesInicioEnLinea(emptyList(), abrirRadio, abrirLista)
    }
}

@Composable
private fun Bienvenida(alExplorar: () -> Unit, alCarpetas: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(32.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(IconosTube.Explorar, null, Modifier.size(48.dp), tint = Paleta.TextoSec)
        Spacer(Modifier.height(12.dp))
        Text("Empieza por Explorar", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            "Busca cualquier canción o artista de YouTube Music y suena con el reproductor de siempre, sin cuenta.",
            color = Paleta.TextoSec, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Button(alExplorar, colors = ButtonDefaults.buttonColors(containerColor = Paleta.Primario, contentColor = Paleta.SobrePrimario)) {
            Text("Ir a Explorar")
        }
        Spacer(Modifier.height(8.dp))
        val texto = if (dev.arranque.musica.tele.Tele.activa) "Ver la música de mi móvil: conectar" else "Tengo música en el móvil: elegir carpeta"
        TextButton(alCarpetas) { Text(texto, color = Paleta.Secundario, textAlign = TextAlign.Center) }
    }
}
