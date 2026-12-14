package dev.arranque.musica.tube

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.presentation.CampoTexto
import dev.arranque.musica.presentation.EstadoVacio
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.conInferior
import dev.arranque.musica.presentation.esCristal

/** Iconos propios de Ignis Tube (los de Ignis están en Tema.kt; aquí para no tocar ese fichero al traer cambios). */
object IconosTube {
    /** Brújula de Material («explore»). */
    val Explorar: ImageVector = ImageVector.Builder("explorar", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            PathParser().parsePathString(
                "M12 10.9c-.61 0-1.1.49-1.1 1.1s.49 1.1 1.1 1.1c.61 0 1.1-.49 1.1-1.1s-.49-1.1-1.1-1.1zM12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 " +
                    "10-4.48 10-10S17.52 2 12 2zm2.19 12.19L6 18l3.81-8.19L18 6l-3.81 8.19z",
            ).toNodes(),
            fill = SolidColor(Color.Black),
        )
    }.build()
}

/** Últimas búsquedas de Explorar, guardadas en el móvil (como mucho diez). */
class BusquedasRecientes(contexto: Context) {
    private val prefs = contexto.applicationContext.getSharedPreferences("tube", Context.MODE_PRIVATE)
    val lista = mutableStateListOf<String>().apply {
        addAll(prefs.getString(CLAVE, null).orEmpty().split('\n').filter { it.isNotBlank() })
    }

    fun anotar(consulta: String) {
        val q = consulta.trim()
        if (q.length < 2) return
        lista.removeAll { it.equals(q, ignoreCase = true) }
        lista.add(0, q)
        while (lista.size > MAX) lista.removeAt(lista.lastIndex)
        guardar()
    }

    fun quitar(consulta: String) { lista.remove(consulta); guardar() }

    fun borrarTodo() { lista.clear(); guardar() }

    private fun guardar() { prefs.edit().putString(CLAVE, lista.joinToString("\n")).apply() }

    private companion object {
        const val CLAVE = "busquedas_recientes"
        const val MAX = 10
    }
}

/**
 * Pestaña Explorar: buscador de YouTube Music con las búsquedas recientes debajo mientras no se ha escrito nada.
 * `consulta` vive fuera para que «Buscar más de…» (menú o reproductor) pueda traer aquí el nombre de un artista.
 */
@Composable
fun PantallaExplorar(
    consulta: String,
    alCambiar: (String) -> Unit,
    actual: String?,
    reproducir: (List<Cancion>, Int) -> Unit,
    alMenu: (Cancion) -> Unit,
    alAjustes: () -> Unit,
) {
    // «Solo con Wi-Fi» con datos móviles: no se busca nada; se explica y se lleva a los ajustes.
    if (!rememberYouTubePermitido()) {
        Box(Modifier.fillMaxSize()) {
            EstadoVacio(
                IconosTube.Explorar, "Explorar espera al Wi-Fi",
                "«Solo con Wi-Fi» está activado y ahora usas datos móviles o un punto de acceso. Tu música local sigue sonando como siempre.",
                "Ajustes de YouTube Music", alAjustes,
            )
        }
        return
    }
    val ctx = LocalContext.current
    val recientes = remember { BusquedasRecientes(ctx) }
    var reintento by remember { mutableIntStateOf(0) }
    val teclado = LocalSoftwareKeyboardController.current
    val estado = rememberBusquedaEnLinea(consulta, reintento)
    // Sugerencias solo mientras se escribe: elegir una, una reciente o pulsar «buscar» las esconde.
    var sugerir by remember { mutableStateOf(false) }
    val sugerencias = rememberSugerencias(consulta, sugerir).filterNot { it.equals(consulta.trim(), ignoreCase = true) }
    fun elegir(q: String) { sugerir = false; alCambiar(q); recientes.anotar(q); teclado?.hide() }

    Column(Modifier.fillMaxSize()) {
        CampoTexto(
            consulta, { sugerir = true; alCambiar(it) }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), singleLine = true,
            placeholder = { Text("Buscar en YouTube Music", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Iconos.Buscar, null, tint = Paleta.TextoSec) },
            trailingIcon = { if (consulta.isNotEmpty()) IconButton(onClick = { alCambiar("") }) { Icon(Iconos.Cerrar, "Borrar texto") } },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { sugerir = false; recientes.anotar(consulta); teclado?.hide() }),
            shape = if (esCristal) RoundedCornerShape(50) else RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Paleta.Superficie, unfocusedContainerColor = Paleta.Superficie,
                unfocusedBorderColor = if (esCristal) Color.Transparent else Paleta.Borde,
                focusedBorderColor = if (esCristal) Color.Transparent else Paleta.Primario,
            ),
        )
        LazyColumn(Modifier.fillMaxSize(), contentPadding = conInferior(PaddingValues(top = 8.dp, bottom = 16.dp))) {
            items(sugerencias, key = { "s-$it" }) { q ->
                Row(
                    Modifier.fillMaxWidth().clickable { elegir(q) }.padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Iconos.Buscar, null, tint = Paleta.TextoSec)
                    Spacer(Modifier.width(16.dp))
                    Text(q, Modifier.weight(1f).padding(vertical = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 15.sp)
                    // Copia la sugerencia al campo para seguir escribiendo sobre ella.
                    IconButton(onClick = { alCambiar(q) }) { Icon(Iconos.Editar, "Seguir escribiendo «$q»", tint = Paleta.TextoSec) }
                }
            }
            if (estado == BusquedaEnLinea.Inactiva) {
                if (recientes.lista.isEmpty()) item(key = "ayuda") {
                    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(IconosTube.Explorar, null, Modifier.size(48.dp), tint = Paleta.TextoSec)
                        Spacer(Modifier.size(12.dp))
                        Text("Busca canciones y artistas", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Spacer(Modifier.size(4.dp))
                        Text(
                            "Suenan con el reproductor de siempre: ecualizador, fundido y letras. Sin cuenta.",
                            color = Paleta.TextoSec, fontSize = 14.sp,
                        )
                    }
                } else {
                    item(key = "cab-recientes") {
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("BÚSQUEDAS RECIENTES", Modifier.weight(1f), color = Paleta.TextoSec, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            TextButton({ recientes.borrarTodo() }) { Text("Borrar", color = Paleta.Secundario) }
                        }
                    }
                    items(recientes.lista.toList(), key = { "r-$it" }) { q ->
                        Row(
                            Modifier.fillMaxWidth().clickable { elegir(q) }.padding(start = 16.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Start,
                        ) {
                            Icon(Iconos.Historial, null, tint = Paleta.TextoSec)
                            Spacer(Modifier.width(16.dp))
                            Text(q, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 15.sp)
                            IconButton(onClick = { recientes.quitar(q) }) { Icon(Iconos.Cerrar, "Quitar «$q»", tint = Paleta.TextoSec) }
                        }
                    }
                }
            }
            resultadosEnLinea(
                estado, resumen = false, actual = actual,
                // Lo que se escucha se recuerda como búsqueda reciente, aunque no se pulsara «buscar» en el teclado.
                reproducir = { l, i -> recientes.anotar(consulta); reproducir(l, i) },
                reintentar = { reintento++ },
                alMenu = alMenu,
                cabecera = false,
            )
        }
    }
}
