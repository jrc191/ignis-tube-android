package dev.arranque.musica.presentation

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.ListaReproduccion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private object CacheImagenes {
    val cache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) { override fun sizeOf(k: String, v: Bitmap) = v.byteCount }
}

/** Imagen guardada en la app (la foto de una lista). La ruta cambia al cambiar la foto, así que nunca se ve una vieja. */
@Composable
fun ImagenArchivo(ruta: String, tamano: Dp, esquina: Dp, modifier: Modifier = Modifier) {
    val inicial = remember(ruta) { CacheImagenes.cache.get(ruta) }
    val bmp by produceState(inicial, ruta) {
        value = CacheImagenes.cache.get(ruta) ?: withContext(Dispatchers.IO) { BitmapFactory.decodeFile(ruta)?.also { CacheImagenes.cache.put(ruta, it) } }
    }
    Box(modifier.size(tamano).clip(RoundedCornerShape(esquina)).background(Paleta.Elevada), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) ImagenQueAparece(b, b === inicial, null, Modifier.fillMaxSize())
        else Icon(Iconos.ColaMusica, null, tint = Paleta.Secundario)
    }
}

/** Cuadrado pequeño de una lista en los listados: su foto o, si no tiene, un icono. */
@Composable
fun MiniaturaLista(l: ListaReproduccion, tamano: Dp = 44.dp, esquina: Dp = if (esEscena) 4.dp else 10.dp) {
    val foto = l.portada   // copia local: el modelo vive en otro módulo y Kotlin no hace smart cast de sus propiedades
    if (foto != null) ImagenArchivo(foto, tamano, esquina)
    else if (l.portadaUri != null) Portada(l.portadaUri, tamano, lado = 120, esquina = esquina)
    else Box(Modifier.size(tamano).clip(RoundedCornerShape(esquina)).background(Paleta.Elevada), contentAlignment = Alignment.Center) { Icon(Iconos.ColaMusica, null, tint = Paleta.Secundario) }
}

/** Ficha de una lista: foto (toca para cambiarla), descripción, y botones para editar y añadir canciones. */
@Composable
fun DetalleLista(
    lista: ListaReproduccion, bib: BibliotecaViewModel, rep: ReproductorViewModel,
    alAnadir: () -> Unit, alDescubrir: () -> Unit, alEditarMezcla: () -> Unit, abrir: (Cancion, List<Accion>) -> Unit,
    contenido: @Composable (
        portada: @Composable () -> Unit, extra: @Composable ColumnScope.() -> Unit, mezcla: @Composable ColumnScope.() -> Unit, canciones: List<Cancion>,
    ) -> Unit,
) {
    val id = lista.id
    val canciones by remember(id) { bib.cancionesDeLista(id) }.collectAsState(emptyList())
    var editar by remember { mutableStateOf(false) }
    // El selector de fotos del sistema no pide permisos: la app solo recibe la imagen que elijas.
    val elegirFoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) bib.fijarPortadaLista(id, uri.toString()) }
    val exportar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { uri -> if (uri != null) bib.exportarM3u(id, uri.toString()) }
    val tele = dev.arranque.musica.tele.Tele.activa
    val pedirFoto = { elegirFoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    contenido(
        {
            // En la tele no se pulsa (la foto se cambia en «Editar»): el foco va directo a «Reproducir».
            Box(Modifier.clip(RoundedCornerShape(14.dp)).then(if (tele) Modifier else Modifier.clickable(onClick = pedirFoto))) {
                val foto = lista.portada
                if (foto != null) ImagenArchivo(foto, 200.dp, 14.dp) else Portada(lista.portadaUri ?: canciones.firstOrNull()?.uri, 200.dp, lado = 500, esquina = 14.dp)
            }
        },
        {
            if (lista.descripcion.isNotBlank()) Text(lista.descripcion, Modifier.padding(top = 6.dp), color = Paleta.TextoSec, fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 5, overflow = TextOverflow.Ellipsis)
            if (tele) dev.arranque.musica.tele.FilaBotonesTele {
                dev.arranque.musica.tele.PildoraTele("Añadir canciones", icono = Iconos.ListaMas, alPulsar = alAnadir)
                dev.arranque.musica.tele.PildoraTele("Descubrir", icono = Iconos.Descubrir, alPulsar = alDescubrir)
                dev.arranque.musica.tele.PildoraTele("Editar", icono = Iconos.Editar) { editar = true }
            }
            if (!tele) Spacer(Modifier.height(10.dp))
            if (!tele) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BotonContorno(onClick = alAnadir) { Icon(Iconos.ListaMas, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Añadir canciones") }
                BotonContorno(onClick = { editar = true }) { Icon(Iconos.Editar, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Editar") }
            }
            // Tarjetas con canciones parecidas a las de la lista: a la derecha se añaden, a la izquierda se descartan.
            if (!tele) Spacer(Modifier.height(8.dp))
            if (!tele) BotonTonal(onClick = alDescubrir) { Icon(Iconos.Descubrir, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Descubrir canciones") }
            if (canciones.isNotEmpty() && !tele) TextButton(onClick = { exportar.launch(lista.nombre.replace(Regex("[\\\\/:*?\"<>|]"), "_") + ".m3u") }) { Text("Exportar como .m3u", color = Paleta.Secundario, fontSize = 13.sp) }
            if (canciones.isEmpty()) Text("La lista está vacía. Pulsa «Añadir canciones» para elegir varias de golpe, o «Descubrir canciones» para ir decidiendo una a una.", Modifier.padding(top = 10.dp), color = Paleta.TextoSec, fontSize = 13.sp, textAlign = TextAlign.Center)
        },
        { MezclaDeLaColeccion(dev.arranque.musica.domain.ClaveMezcla.lista(id), canciones, rep, alEditarMezcla) },
        canciones,
    )
    var elegirDeCancion by remember { mutableStateOf(false) }
    if (editar) DialogoEditarLista(
        lista, { n, d -> bib.editarLista(id, n, d); editar = false }, pedirFoto,
        { elegirDeCancion = true }, { bib.fijarPortadaDeCancion(id, null) },
    ) { editar = false }
    if (elegirDeCancion) DialogoPortadaDeCancion(canciones, lista.portadaCancionId, { bib.fijarPortadaDeCancion(id, it); elegirDeCancion = false }) { elegirDeCancion = false }
}

/**
 * «Reproducir mezclada»: la lista (propia o automática) en el orden de su mezcla guardada, con las transiciones
 * elegidas. La primera vez se analiza y se ordena por tonalidad y tempo; después suena al momento. «Editar mezcla» abre
 * el editor. `clave` sale de [dev.arranque.musica.domain.ClaveMezcla].
 */
@Composable
fun ColumnScope.MezclaDeLaColeccion(clave: String, canciones: List<Cancion>, rep: ReproductorViewModel, alEditar: () -> Unit) {
    if (canciones.size < 2) return
    val preparando by rep.preparandoMezcla.collectAsState()
    val mensaje by rep.mensajeMezcla.collectAsState()
    if (dev.arranque.musica.tele.Tele.activa) dev.arranque.musica.tele.FilaBotonesTele {
        dev.arranque.musica.tele.PildoraTele("Reproducir mezclada", icono = Iconos.Orden) { if (preparando == null) rep.reproducirMezclada(clave, canciones) }
        dev.arranque.musica.tele.PildoraTele("Editar mezcla", icono = Iconos.Editar, alPulsar = alEditar)
    } else Spacer(Modifier.height(10.dp))
    if (!dev.arranque.musica.tele.Tele.activa) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BotonTonal(onClick = { rep.reproducirMezclada(clave, canciones) }, enabled = preparando == null) {
            Icon(Iconos.Orden, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Reproducir mezclada")
        }
        BotonContorno(onClick = alEditar) { Icon(Iconos.Editar, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Editar mezcla") }
    }
    preparando?.let { (hechas, total) ->
        Text(
            if (total == 0) "Preparando la mezcla…" else "Analizando tempo y tonalidad: $hechas de $total (solo la primera vez)",
            Modifier.padding(top = 8.dp), fontSize = 12.sp, color = Paleta.Secundario,
        )
        BarraProgreso(progress = { if (total == 0) 0f else hechas / total.toFloat() }, modifier = Modifier.fillMaxWidth(0.8f).padding(top = 4.dp), color = Paleta.Primario, trackColor = Paleta.Borde)
    }
    if (preparando == null) mensaje?.let { Text(it, Modifier.padding(top = 8.dp), fontSize = 12.sp, color = Paleta.Secundario) }
}

@Composable
private fun DialogoEditarLista(
    lista: ListaReproduccion, alGuardar: (String, String) -> Unit, alCambiarFoto: () -> Unit, alDeCancion: () -> Unit, alAutomatica: () -> Unit, alCerrar: () -> Unit,
) {
    var nombre by remember { mutableStateOf(lista.nombre) }
    var descripcion by remember { mutableStateOf(lista.descripcion) }
    DialogoFormulario("Editar lista", alCerrar, { alGuardar(nombre, descripcion) }, nombre.isNotBlank()) {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CampoTexto(nombre, { nombre = it.take(80) }, label = { Text("Nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                CampoTexto(descripcion, { descripcion = it.take(300) }, label = { Text("Descripción") }, minLines = 2, maxLines = 5, modifier = Modifier.fillMaxWidth())
                Text("Portada", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                BotonContorno(onClick = alCambiarFoto, Modifier.fillMaxWidth()) { Text("Elegir una foto de la galería") }
                BotonContorno(onClick = alDeCancion, Modifier.fillMaxWidth()) { Text("Usar la portada de una canción de la lista") }
                if (lista.portada != null || lista.portadaCancionId != null) {
                    TextButton(onClick = alAutomatica, Modifier.fillMaxWidth()) { Text("Automática (la de la primera canción)", color = Paleta.Secundario) }
                }
            }
    }
}

/**
 * Elegir canciones para meter en una lista: buscador y casillas para marcar una o varias, y un solo botón para añadirlas.
 * No aparecen las que la lista ya tiene.
 */
@Composable
fun PantallaAnadirCanciones(listaId: Long, todas: List<Cancion>, bib: BibliotecaViewModel, alTerminar: () -> Unit) {
    val enLista by remember(listaId) { bib.cancionesDeLista(listaId) }.collectAsState(emptyList())
    val ya = remember(enLista) { enLista.map { it.id }.toSet() }
    var q by rememberSaveable { mutableStateOf("") }
    var marcadas by remember { mutableStateOf(setOf<String>()) }
    val candidatas = remember(todas, ya, q) {
        val t = q.trim()
        todas.filter { it.id !in ya && (t.isEmpty() || it.titulo.contains(t, true) || it.artista.contains(t, true) || it.album.contains(t, true)) }
    }
    Column(Modifier.fillMaxSize()) {
        CampoTexto(
            q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), singleLine = true, placeholder = { Text("Buscar canciones, artistas, álbumes") },
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Paleta.Superficie, unfocusedContainerColor = Paleta.Superficie, unfocusedBorderColor = Paleta.Borde, focusedBorderColor = Paleta.Primario),
            trailingIcon = { if (q.isNotEmpty()) IconButton(onClick = { q = "" }) { Icon(Iconos.Cerrar, "Borrar texto") } },
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${candidatas.size} disponibles · ${marcadas.size} marcadas", Modifier.weight(1f), color = Paleta.TextoSec, fontSize = 13.sp)
            TextButton(onClick = { marcadas = if (candidatas.all { it.id in marcadas } && candidatas.isNotEmpty()) marcadas - candidatas.map { it.id }.toSet() else marcadas + candidatas.map { it.id } }) {
                Text(if (candidatas.isNotEmpty() && candidatas.all { it.id in marcadas }) "Quitar marcas" else "Marcar todas", color = Paleta.Secundario, fontWeight = FontWeight.Bold)
            }
        }
        if (candidatas.isEmpty()) Box(Modifier.weight(1f)) {
            EstadoVacio(Iconos.Nota, if (ya.isNotEmpty() && q.isBlank()) "Ya está todo añadido" else "Sin resultados", if (q.isBlank()) "No quedan canciones por añadir a esta lista." else "Ninguna canción coincide con la búsqueda.")
        } else LazyColumn(Modifier.weight(1f)) {
            items(candidatas, key = { it.id }, contentType = { "cancion" }) { c ->
                FilaCancion(
                    c, false, { marcadas = if (c.id in marcadas) marcadas - c.id else marcadas + c.id }, null,
                    alMantener = { marcadas = if (c.id in marcadas) marcadas - c.id else marcadas + c.id }, seleccionado = c.id in marcadas,
                )
            }
        }
        Button(
            onClick = { bib.anadirCancionesALista(listaId, marcadas.toList()); alTerminar() }, enabled = marcadas.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp + LocalRellenoInferior.current).height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Paleta.Primario, contentColor = Paleta.SobrePrimario),
        ) { Text(if (marcadas.isEmpty()) "Marca canciones para añadirlas" else "Añadir ${marcadas.size} ${if (marcadas.size == 1) "canción" else "canciones"}", fontWeight = FontWeight.Bold) }
    }
}

/** Cuadrícula con las portadas de las canciones de la lista (una por álbum) para elegir la de la lista. */
@Composable
private fun DialogoPortadaDeCancion(canciones: List<Cancion>, actual: String?, alElegir: (String) -> Unit, alCerrar: () -> Unit) {
    val opciones = remember(canciones) { canciones.distinctBy { it.album + "|" + it.carpeta } }
    Dialogo(
        onDismissRequest = alCerrar, containerColor = Paleta.Elevada, title = { Text("Portada de la lista") },
        text = {
            if (opciones.isEmpty()) Text("La lista aún no tiene canciones. Añade alguna para poder usar su portada.", color = Paleta.TextoSec)
            else androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                androidx.compose.foundation.lazy.grid.GridCells.Adaptive(88.dp), Modifier.heightIn(max = 340.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(opciones.size, key = { opciones[it].id }) { i ->
                    val c = opciones[i]
                    Box(Modifier.clip(RoundedCornerShape(10.dp)).clickable { alElegir(c.id) }) {
                        BoxWithConstraints { Portada(c.uri, maxWidth, lado = 200, esquina = 10.dp) }
                        if (c.id == actual) Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(22.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Paleta.Primario), contentAlignment = Alignment.Center) {
                            Icon(Iconos.Check, null, Modifier.size(16.dp), tint = Paleta.SobrePrimario)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = alCerrar) { Text("Cerrar") } },
    )
}
