package dev.arranque.musica.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Icon
import dev.arranque.musica.presentation.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.Origen
import dev.arranque.musica.domain.formatearTiempo
import dev.arranque.musica.enlinea.YouTubeMusic
import dev.arranque.musica.tube.CopiasLocales
import dev.arranque.musica.tube.ImportarLista
import dev.arranque.musica.tube.PistaHallada
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** La lista que se está importando: cuántas se han encontrado, y las que no, para elegirlas a mano antes de guardarla. */
@Composable
fun VentanaImportar(bib: BibliotecaViewModel) {
    val e = ImportarLista.estado.collectAsState().value ?: return
    val ctx = LocalContext.current.applicationContext
    val ambito = rememberCoroutineScope()
    var guardando by remember { mutableStateOf(false) }
    var eligiendo by remember { mutableStateOf<Int?>(null) }
    val total = e.pistas.size
    val tuyas = e.pistas.count { it.cancion?.origen == Origen.LOCAL }
    val sinRed = e.pistas.count { it.sinRed }
    val faltan = e.pistas.withIndex().filter { it.value.buscada && it.value.cancion == null && !it.value.sinRed }

    Ventana(
        if (e.listas.size == 1) "Importar «${e.listas[0]}»" else "Importar ${e.listas.size} listas",
        // Un toque fuera no tira lo buscado: para eso está «Cancelar».
        alCerrar = {},
        detalle = if (e.buscando) "Buscando $total canciones. Primero en tu biblioteca y luego en YouTube Music" else null,
        botones = {
            TextButton(onClick = { ImportarLista.cancelar() }, enabled = !guardando) { Text("Cancelar") }
            TextButton(onClick = { guardando = true; ambito.launch { bib.aviso.value = Aviso(ImportarLista.guardar(ctx)); guardando = false } }, enabled = !e.buscando && !guardando && e.halladas > 0) {
                Text(if (guardando) "Guardando…" else "Crear con ${e.halladas}", fontWeight = FontWeight.Bold)
            }
        },
    ) {
        if (e.buscando) {
            BarraProgreso(progress = { if (total == 0) 0f else e.hechas / total.toFloat() }, modifier = Modifier.fillMaxWidth().height(6.dp), color = Paleta.Primario, trackColor = Paleta.Borde)
            Text("${e.hechas} de $total", Modifier.padding(top = 8.dp, bottom = 8.dp), fontSize = 13.sp, color = Paleta.TextoSec)
        }
        Cuenta(Iconos.Carpeta, "$tuyas de tu biblioteca")
        Cuenta(Iconos.Nota, "${e.halladas - tuyas} de YouTube Music")
        if (faltan.isNotEmpty()) Cuenta(Iconos.Buscar, "${faltan.size} sin encontrar")
        if (!e.buscando && sinRed > 0) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$sinRed no se han podido buscar: YouTube Music no responde o no hay conexión", Modifier.weight(1f), fontSize = 13.sp, lineHeight = 18.sp, color = Paleta.TextoSec)
            TextButton(onClick = { ImportarLista.buscar() }) { Text("Reintentar") }
        }
        if (!e.buscando && faltan.isNotEmpty()) {
            Text("Sin encontrar: toca una para elegirla. Las que dejes no se añaden", Modifier.padding(top = 14.dp, bottom = 4.dp), fontSize = 13.sp, lineHeight = 18.sp, color = Paleta.TextoSec)
            for ((i, p) in faltan.take(MAX_A_LA_VISTA)) Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClickLabel = "Elegir cuál es") { eligiendo = i }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(p.pista.titulo, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(p.pista.artistas.joinToString(", "), fontSize = 12.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(if (p.candidatas.isEmpty()) "Buscar" else "${p.candidatas.size} parecidas", Modifier.padding(start = 10.dp), fontSize = 13.sp, color = Paleta.Primario, fontWeight = FontWeight.SemiBold)
            }
            if (faltan.size > MAX_A_LA_VISTA) Text("Y ${faltan.size - MAX_A_LA_VISTA} más: salen al ir resolviendo estas", Modifier.padding(top = 6.dp), fontSize = 12.sp, color = Paleta.TextoSec)
        }
    }
    eligiendo?.let { i -> e.pistas.getOrNull(i)?.let { p -> ElegirPista(p, { eligiendo = null }) { ImportarLista.elegir(i, it); eligiendo = null } } ?: run { eligiendo = null } }
}

private const val MAX_A_LA_VISTA = 40

@Composable
private fun Cuenta(icono: androidx.compose.ui.graphics.vector.ImageVector, texto: String) = Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(icono, null, Modifier.size(20.dp), tint = Paleta.Primario)
    Spacer(Modifier.width(12.dp))
    Text(texto, fontSize = 15.sp)
}

/** Elegir a mano cuál es una canción: lo que ya salió o lo que se busque aquí. */
@Composable
private fun ElegirPista(p: PistaHallada, alCerrar: () -> Unit, alElegir: (Cancion) -> Unit) {
    var texto by remember { mutableStateOf("") }
    var salen by remember { mutableStateOf(p.candidatas) }
    var aviso by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(texto) {
        if (texto.isBlank()) { salen = p.candidatas; aviso = null; return@LaunchedEffect }
        delay(400)
        aviso = "Buscando…"
        val tuyas = withContext(Dispatchers.Default) { CopiasLocales.indice.buscar(texto, 5) }
        val otras = try { YouTubeMusic.buscar(texto).canciones.take(10) } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
        salen = tuyas + otras
        aviso = if (salen.isEmpty()) "Nada con «${texto.trim()}»" else null
    }
    val duracion = p.pista.duracionMs.takeIf { it > 0 }?.let { " · ${formatearTiempo(it)}" }.orEmpty()
    Ventana("¿Cuál es?", alCerrar, "«${p.pista.titulo}» · ${p.pista.artistas.joinToString(", ")}$duracion", botones = { TextButton(onClick = alCerrar) { Text("Cerrar") } }) {
        CampoTexto(texto, { texto = it }, Modifier.fillMaxWidth().padding(bottom = 8.dp), placeholder = { Text("Buscar otra cosa") }, singleLine = true)
        aviso?.let { Text(it, Modifier.padding(vertical = 6.dp), fontSize = 13.sp, color = Paleta.TextoSec) }
        GrupoEleccion(margen = false) {
            salen.forEachIndexed { i, c ->
                FilaEleccion(c.titulo, listOfNotNull(c.artista, c.albumConocido(), c.duracionMs.takeIf { it > 0 }?.let(::formatearTiempo)).joinToString(" · "), false, if (c.origen == Origen.LOCAL) Iconos.Carpeta else Iconos.Nota, ultima = i == salen.lastIndex, lados = false) { alElegir(c) }
            }
        }
    }
}

private fun Cancion.albumConocido(): String? = album.takeIf { it.isNotBlank() && !it.startsWith("Álbum desconocido") }
