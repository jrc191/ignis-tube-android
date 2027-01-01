package dev.arranque.musica.presentation

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import dev.arranque.musica.presentation.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.albumConocido
import dev.arranque.musica.domain.formatearTiempo
import dev.arranque.musica.tube.CopiasLocales
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Qué suena al pedir una canción de YouTube Music. */
sealed interface EleccionVersion {
    data object Automatica : EleccionVersion
    data object YouTube : EleccionVersion
    data class Archivo(val cancion: Cancion) : EleccionVersion
}

/**
 * Corrige a mano qué suena al pedir `enLinea`: lo que decida la app, siempre la de YouTube Music o uno de tus archivos (los
 * que se parecen o, escribiendo, cualquiera de la biblioteca).
 */
@Composable
fun DialogoVersion(enLinea: Cancion, alCerrar: () -> Unit, alElegir: (EleccionVersion) -> Unit) {
    val copias = CopiasLocales.indice
    val automatica = remember(copias, enLinea) { copias.automatica(enLinea) }
    val hayEleccion = enLinea.id in copias.elegidas
    val elegida = copias.elegidas[enLinea.id]
    var texto by remember { mutableStateOf("") }
    // Mira toda la biblioteca: fuera del hilo de la pantalla, y sin buscar a cada letra.
    val archivos by produceState<List<Cancion>?>(null, copias, texto) {
        if (texto.isNotBlank()) delay(200)
        value = withContext(Dispatchers.Default) { if (texto.isBlank()) copias.candidatas(enLinea) else copias.buscar(texto) }
    }
    Ventana(
        "Versión que suena", alCerrar, "«${enLinea.titulo}» · ${enLinea.artista}" + if (enLinea.duracionMs > 0) " · ${formatearTiempo(enLinea.duracionMs)}" else "",
        botones = { TextButton(onClick = alCerrar) { Text("Cerrar") } },
    ) {
        GrupoEleccion(margen = false) {
            FilaEleccion(
                "Automática",
                (if (hayEleccion) "Pondría " else "Ahora, ") + if (automatica == null) "la de YouTube Music: ninguno de tus archivos encaja" else "tu archivo: ${describir(automatica)}",
                !hayEleccion, Iconos.Refrescar, lados = false,
            ) { alElegir(EleccionVersion.Automatica) }
            FilaEleccion("Siempre la de YouTube Music", "Aunque tengas el archivo", hayEleccion && elegida == null, Iconos.Nota, ultima = true, lados = false) { alElegir(EleccionVersion.YouTube) }
        }
        Text("Tus archivos", Modifier.padding(top = 16.dp, bottom = 6.dp), fontSize = 13.sp, color = Paleta.TextoSec)
        CampoTexto(texto, { texto = it }, Modifier.fillMaxWidth().padding(bottom = 6.dp), placeholder = { Text("Buscar en tu biblioteca") }, singleLine = true)
        val lista = archivos
        if (lista != null && lista.isEmpty()) Text(
            if (texto.isBlank()) "Ninguno se parece. Búscalo por título, artista o álbum." else "Nada con «${texto.trim()}»",
            Modifier.padding(vertical = 8.dp), fontSize = 13.sp, color = Paleta.TextoSec,
        )
        GrupoEleccion(margen = false) {
            lista.orEmpty().forEachIndexed { i, c ->
                FilaEleccion(c.titulo, describir(c, conTitulo = false), elegida == c.id, Iconos.Carpeta, ultima = i == lista!!.lastIndex, lados = false) { alElegir(EleccionVersion.Archivo(c)) }
            }
        }
    }
}

private fun describir(c: Cancion, conTitulo: Boolean = true): String =
    listOfNotNull(c.titulo.takeIf { conTitulo }, c.artista, c.albumConocido, c.etiquetaFormato, formatearTiempo(c.duracionMs)).joinToString(" · ")
