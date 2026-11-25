package dev.arranque.musica.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.Mix
import dev.arranque.musica.domain.ResumenEscucha
import dev.arranque.musica.domain.formatearDuracionLarga

private fun saludo(): String {
    val h = java.time.LocalTime.now().hour
    return when {
        h < 5 -> "Sesión de madrugada"
        h < 13 -> "Buenos días"
        h < 21 -> "Buenas tardes"
        else -> "Buenas noches"
    }
}

/** Pantalla de inicio: seguir escuchando, accesos directos, mixes locales y reproducción rápida. */
@Composable
fun PantallaInicio(
    todas: List<Cancion>, mixes: List<Mix>, resumen: ResumenEscucha, estado: EstadoReproductor, rep: ReproductorViewModel,
    alMix: (Mix) -> Unit, alEcualizador: () -> Unit, alEstadisticas: () -> Unit, alCarpetas: () -> Unit,
) {
    if (todas.isEmpty()) {
        EstadoVacio(Iconos.CarpetaMas, "Tu biblioteca está vacía", "Elige la carpeta donde tienes tu música. Se mantendrá sincronizada sola.", "Elegir carpeta", alCarpetas)
        return
    }
    val albumes = androidx.compose.runtime.remember(todas) {
        todas.groupBy { it.album }.entries.sortedByDescending { e -> e.value.maxOf { it.anadida } }.take(12)
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = conInferior(PaddingValues(bottom = 16.dp))) {
        item { Text(saludo(), Modifier.padding(horizontal = 20.dp, vertical = 12.dp), fontSize = 32.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope) }

        val seguir = estado.actual ?: resumen.recientes.firstOrNull()
        if (Ajustes.seguirEscuchando && seguir != null) {
            item { Titulo("Seguir escuchando") }
            item {
                Row(
                    Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Paleta.Tonal)
                        .clickable { if (estado.actual != null) rep.abrirReproductor(true) else rep.reproducir(todas, todas.indexOfFirst { it.id == seguir.id }.coerceAtLeast(0)) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Portada(seguir.uri, 72.dp, lado = 160, esquina = 16.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(seguir.titulo, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, fontFamily = Manrope)
                        Text(seguir.artista, fontSize = 14.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (estado.actual != null) ProgresoActual(rep)
                    }
                    Spacer(Modifier.width(12.dp))
                    BotonPlay(estado.actual != null && estado.reproduciendo, 52) {
                        if (estado.actual != null) rep.alternar() else rep.reproducir(todas, todas.indexOfFirst { it.id == seguir.id }.coerceAtLeast(0))
                    }
                }
            }
        }

        item { Titulo("Accesos directos") }
        item {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Acceso(Modifier.weight(1f), Iconos.Aleatorio, "Mezclar la biblioteca", true) { rep.reproducir(mezclar(todas), 0) }
                    Acceso(Modifier.weight(1f), Iconos.Ecualizador, "Ecualizador", false, alEcualizador)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Acceso(Modifier.weight(1f), Iconos.Estadisticas, "Estadísticas de escucha", false, alEstadisticas)
                    Acceso(Modifier.weight(1f), Iconos.Carpeta, "Librería local", false, alCarpetas)
                }
            }
        }

        if (Ajustes.mixesEnInicio && mixes.isNotEmpty()) {
            item { Titulo("Mixes para ti") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(mixes, key = { it.clave }) { m ->
                        Column(Modifier.width(148.dp).clickable { alMix(m) }) {
                            Box {
                                Portada(m.portadaUri, 148.dp, lado = 300, esquina = 18.dp)
                                Box(Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(50)).background(Paleta.Lienzo.copy(alpha = 0.75f)).padding(horizontal = 8.dp, vertical = 4.dp)) {
                                    Icon(Iconos.Aleatorio, null, Modifier.size(16.dp), tint = Paleta.Primario)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(m.titulo, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, fontFamily = Manrope)
                            Text(m.subtitulo, fontSize = 12.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        item { Titulo("Reproducción rápida") }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(albumes, key = { it.key }) { e ->
                    Column(Modifier.width(120.dp).clickable { rep.reproducir(e.value.sortedBy { it.pista }, 0) }) {
                        Portada(e.value.firstOrNull()?.uri, 120.dp, lado = 240, esquina = 14.dp)
                        Spacer(Modifier.height(6.dp))
                        Text(e.key, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(e.value.firstOrNull()?.artista ?: "", fontSize = 11.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** Barra de progreso de «Seguir escuchando»: es la única parte de Inicio que lee la posición, que cambia cuatro veces por segundo. */
@Composable
private fun ProgresoActual(rep: ReproductorViewModel) {
    val e by rep.estado.collectAsState()
    if (e.duracionMs <= 0) return
    Spacer(Modifier.height(8.dp))
    LinearProgressIndicator(
        progress = { (e.posicionMs.toFloat() / e.duracionMs).coerceIn(0f, 1f) },
        Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)), color = Paleta.Primario, trackColor = Paleta.Borde,
    )
}

@Composable
private fun Titulo(texto: String) =
    Text(texto, Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 10.dp), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, fontFamily = Manrope)

@Composable
private fun Acceso(modifier: Modifier, icono: ImageVector, texto: String, destacado: Boolean, alPulsar: () -> Unit) {
    Column(
        modifier.heightIn(min = 120.dp).clip(RoundedCornerShape(22.dp)).background(if (destacado) Paleta.Tonal else Paleta.Superficie)
            .clickable(onClick = alPulsar).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(50)).background(if (destacado) Paleta.Texto.copy(alpha = 0.18f) else Paleta.Elevada), contentAlignment = Alignment.Center) {
            Icon(icono, null, tint = Paleta.Texto)
        }
        Text(texto, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 2)
    }
}

/** Estadísticas de escucha: tiempo total, más escuchadas y artistas top. Todo se guarda solo en el móvil. */
@Composable
fun PantallaEstadisticas(
    r: ResumenEscucha, alBorrar: () -> Unit, alArtista: (String) -> Unit = {},
    periodo: dev.arranque.musica.domain.Periodo = dev.arranque.musica.domain.Periodo.TODO, alPeriodo: (dev.arranque.musica.domain.Periodo) -> Unit = {},
) {
    if (r.reproducciones == 0 && periodo == dev.arranque.musica.domain.Periodo.TODO) {
        EstadoVacio(Iconos.Estadisticas, "Aún no hay estadísticas", "Se irán llenando según escuches música. Los datos no salen de tu móvil.")
        return
    }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val ambito = androidx.compose.runtime.rememberCoroutineScope()
    var generando by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var confirmar by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = conInferior(PaddingValues(16.dp)), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(dev.arranque.musica.domain.Periodo.entries.size) { i ->
                    val p = dev.arranque.musica.domain.Periodo.entries[i]
                    ChipFiltro(p.etiqueta, p == periodo) { alPeriodo(p) }
                }
            }
        }
        if (r.reproducciones == 0) {
            item { Text("Aún no hay escuchas en este periodo. El historial por días empieza a contar desde que instalaste esta versión.", color = Paleta.TextoSec, fontSize = 14.sp) }
            return@LazyColumn
        }
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Paleta.Tonal).padding(20.dp)) {
                Text(formatearDuracionLarga(r.totalMs), fontSize = 38.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope)
                Text("escuchados · ${r.reproducciones} reproducciones", color = Paleta.TextoSec)
            }
        }
        item {
            OutlinedButton(
                onClick = {
                    generando = true
                    ambito.launch {
                        val f = generarResumenImagen(ctx, r, if (periodo == dev.arranque.musica.domain.Periodo.TODO) "Todo el tiempo" else "Últimos ${periodo.etiqueta}", Paleta.Primario.toArgb(), Ajustes.fotosArtistas)
                        generando = false
                        if (f != null) compartirImagen(ctx, f)
                    }
                },
                enabled = !generando, modifier = Modifier.fillMaxWidth(),
            ) { Text(if (generando) "Creando imagen…" else "Compartir resumen como imagen") }
        }
        if (r.topArtistas.isNotEmpty()) {
            item { Text("Artistas más escuchados", Modifier.padding(top = 10.dp), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, fontFamily = Manrope) }
            item { PodioArtistas(r.topArtistas.take(3), alArtista) }
            items(r.topArtistas.size - 3.coerceAtMost(r.topArtistas.size), key = { "art${it + 3}" }) { k ->
                val i = k + 3
                val (a, ms) = r.topArtistas[i]
                Row(Modifier.fillMaxWidth().height(48.dp).clickable { alArtista(a) }, verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", Modifier.width(28.dp), color = Paleta.Primario, fontWeight = FontWeight.Bold)
                    Text(a, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(formatearDuracionLarga(ms), fontSize = 12.sp, color = Paleta.TextoSec)
                }
            }
        }
        item { Text("Canciones más escuchadas", Modifier.padding(top = 14.dp), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, fontFamily = Manrope) }
        items(r.topCanciones.size) { i ->
            val (c, veces) = r.topCanciones[i]
            Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}", Modifier.width(28.dp), color = Paleta.Primario, fontWeight = FontWeight.Bold)
                Portada(c.uri, 44.dp, lado = 96)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(c.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(c.artista, fontSize = 12.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text("$veces ${if (veces == 1) "vez" else "veces"}", fontSize = 12.sp, color = Paleta.TextoSec)
            }
        }
        item {
            OutlinedButton(onClick = { confirmar = true }, Modifier.fillMaxWidth().padding(top = 16.dp)) { Text("Borrar historial", color = Paleta.Error) }
        }
    }
    if (confirmar) AlertDialog(
        onDismissRequest = { confirmar = false }, containerColor = Paleta.Elevada, title = { Text("¿Borrar el historial de escucha?") },
        text = { Text("Se pierden las estadísticas. Tu música y tus listas no se tocan.") },
        confirmButton = { TextButton(onClick = { alBorrar(); confirmar = false }) { Text("Borrar", color = Paleta.Error) } },
        dismissButton = { TextButton(onClick = { confirmar = false }) { Text("Cancelar") } },
    )
}


/** Podio dibujado con los 3 artistas más escuchados: el 1.º en el centro y más alto, con su foto de perfil. */
@Composable
private fun PodioArtistas(top: List<Pair<String, Long>>, alArtista: (String) -> Unit) {
    // Orden visual: 2.º, 1.º, 3.º.
    val puestos = listOf(1, 0, 2)
    val alturas = listOf(92.dp, 62.dp, 44.dp)
    val fotos = listOf(96.dp, 76.dp, 68.dp)
    val metales = listOf(Color(0xFFFFC94D), Color(0xFFC9CED6), Color(0xFFD08A4E))
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom,
    ) {
        puestos.forEach { p ->
            val dato = top.getOrNull(p)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                if (dato != null) {
                    val (nombre, ms) = dato
                    Column(
                        Modifier.clip(RoundedCornerShape(16.dp)).clickable { alArtista(nombre) }.padding(4.dp)
                            .semantics { contentDescription = "Puesto ${p + 1}: $nombre, ${formatearDuracionLarga(ms)}" },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        FotoArtista(nombre, fotos[p], Modifier.border(3.dp, metales[p], CircleShape))
                        Spacer(Modifier.height(6.dp))
                        Text(nombre, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Text(formatearDuracionLarga(ms), fontSize = 11.sp, color = Paleta.TextoSec)
                    }
                    Spacer(Modifier.height(6.dp))
                }
                Box(
                    Modifier.fillMaxWidth().height(alturas[p]).clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                        .background(Brush.verticalGradient(listOf(metales[p].copy(alpha = if (dato != null) 0.9f else 0.25f), metales[p].copy(alpha = 0.25f)))),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Text("${p + 1}", Modifier.padding(top = 6.dp), fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope, color = Color(0xFF1B1B1F))
                }
            }
        }
    }
}
