package dev.arranque.musica.tele.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.enlinea.YouTubeMusic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

/** Lo escrito en Explorar: vive fuera de la pantalla para que el artista pueda mandar aquí un álbum a buscar. */
object BusquedaTele {
    val consulta = MutableStateFlow("")
}

private sealed interface Resultado {
    data object Nada : Resultado
    data object Cargando : Resultado
    data class Lista(val canciones: List<Cancion>) : Resultado
    data object Fallo : Resultado
}

/** YouTube Music en la tele: se escribe con el teclado de la tele (o la voz) y suena con el mismo reproductor. */
@Composable
fun PantallaExplorarTele(nav: Navegacion) {
    val consulta by BusquedaTele.consulta.collectAsState()
    var reintento by remember { mutableIntStateOf(0) }
    val resultado by produceState<Resultado>(Resultado.Nada, consulta, reintento) {
        val q = consulta.trim()
        if (q.length < 2) { value = Resultado.Nada; return@produceState }
        delay(600)
        value = Resultado.Cargando
        value = try {
            Resultado.Lista(withContext(Dispatchers.IO) { YouTubeMusic.buscar(q).canciones })
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Resultado.Fallo
        }
    }

    Column(Modifier.fillMaxSize().padding(start = 40.dp, end = 40.dp, top = 32.dp)) {
        Text("Explorar YouTube Music", color = ColoresTele.Texto, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        CampoTele(consulta, { BusquedaTele.consulta.value = it }, "Canciones, artistas, álbumes", KeyboardType.Text, Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        when (val r = resultado) {
            Resultado.Nada -> Text(
                "Busca cualquier canción: suena con el reproductor de siempre (ecualizador y fundido), sin cuenta.",
                color = ColoresTele.TextoSec, fontSize = 18.sp,
            )
            Resultado.Cargando -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ColoresTele.Primario)
            }
            Resultado.Fallo -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Start) {
                Text("No se pudo buscar en YouTube Music. ¿Hay conexión?", color = ColoresTele.TextoSec, fontSize = 18.sp)
                Spacer(Modifier.width(16.dp))
                BotonTele("Reintentar") { reintento++ }
            }
            is Resultado.Lista -> if (r.canciones.isEmpty()) Text("Nada en YouTube Music.", color = ColoresTele.TextoSec, fontSize = 18.sp)
            else ListaCanciones(r.canciones, nav)
        }
    }
}
