package dev.arranque.musica.escritorio.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import dev.arranque.musica.domain.*
import kotlinx.coroutines.launch

private enum class Pestana(val titulo: String) { LISTAS("Listas"), ALBUMES("Álbumes"), ARTISTAS("Artistas"), CANCIONES("Canciones"), CARPETAS("Carpetas"), MOVIL("En tu móvil") }

@Composable
fun PantallaBiblioteca() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val ambito = rememberCoroutineScope()
    val canciones by app.biblioteca.canciones.collectAsState()
    val listas by app.biblioteca.listas.collectAsState()
    val favoritas by app.biblioteca.favoritas.collectAsState()
    val seguidos by app.biblioteca.seguidos.collectAsState()
    val carpetas by app.biblioteca.carpetas.collectAsState()
    val escaneando by app.biblioteca.escaneando.collectAsState()
    val delMovil by app.movil.canciones.collectAsState()
    val listasMovil by app.movil.listas.collectAsState()
    val movil by app.movil.emparejado.collectAsState()
    val p = Pestana.entries[nav.pestanaBiblioteca]
    var filtro by remember { mutableStateOf("") }
    fun vale(vararg t: String) = filtro.isBlank() || NombresMusica.normalizar(t.joinToString(" ")).contains(NombresMusica.normalizar(filtro))
    val filtradas = remember(canciones, filtro) { canciones.filter { vale(it.titulo, it.artista, it.album) } }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 28.dp, end = 28.dp, top = 22.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Biblioteca", Modifier.weight(1f), fontFamily = Formas.titulo, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
                Campo(filtro, { filtro = it }, "Filtrar", Modifier.width(220.dp), Iconos.Buscar, 38.dp)
                if (escaneando) CircularProgressIndicator(Modifier.padding(8.dp).size(20.dp), color = Paleta.Primario, strokeWidth = 2.dp)
                else BotonIcono(Iconos.Refrescar, "Buscar cambios en las carpetas") { ambito.launch { app.biblioteca.sincronizar() } }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pestana.entries.filter { it != Pestana.MOVIL || movil != null }.forEach { x -> Filtro(x.titulo, x == p) { nav.pestanaBiblioteca = x.ordinal } } }
        }
        Cuadricula {
            fun sinMusica() = ancho("vacia") { Mensaje("Aquí irá tu música", "Elige la carpeta donde la tienes. Solo se leen las que elijas", Iconos.CarpetaMas, "Elegir carpeta" to { elegirCarpeta()?.let { c -> ambito.launchSeguro { app.biblioteca.anadirCarpeta(c) } } }) }
            when (p) {
                Pestana.LISTAS -> {
                    item("nueva") { Tarjeta(null, "Lista nueva", "Crear una lista", icono = Iconos.Mas) { nav.nuevaLista = true } }
                    if (vale("Tus favoritas")) item("fav") { Tarjeta(favoritas.firstOrNull()?.uri, "Tus favoritas", canciones(favoritas.size), icono = Iconos.Corazon, alReproducir = { app.mando.reproducir(favoritas) }) { nav.ir(Pantalla.Favoritas) } }
                    items(listas.filter { vale(it.nombre) }, key = { it.id }) { l -> Tarjeta(l.portadaUri, l.nombre, canciones(l.canciones), icono = Iconos.ColaMusica, alReproducir = { ambito.reproducirDe(app) { app.biblioteca.cancionesDe(l.id) } }) { nav.ir(Pantalla.ListaPropia(l.id)) } }
                }
                Pestana.ALBUMES -> {
                    val albumes = filtradas.filter { it.albumConocido != null }.groupBy { it.album }.toSortedMap(String.CASE_INSENSITIVE_ORDER)
                    if (canciones.isEmpty()) sinMusica()
                    items(albumes.entries.toList(), key = { it.key }) { (n, l) -> val a = l.map { it.artista }.distinct().singleOrNull() ?: "Varios artistas"; Tarjeta(l.first().uri, n, a, icono = Iconos.Disco, alReproducir = { app.mando.reproducir(l) }) { nav.ir(Pantalla.Coleccion("Álbum", n, a, l.sortedBy { it.pista }, l.first().artistas.firstOrNull())) } }
                }
                Pestana.ARTISTAS -> {
                    val s = seguidos.filter { vale(it.nombre) }
                    if (s.isNotEmpty()) { ancho("ts") { TituloSeccion("Los que sigues") }; items(s, key = { "s" + it.id }) { a -> Tarjeta(a.foto, a.nombre, "Siguiendo", redonda = true, icono = Iconos.Persona) { nav.ir(Pantalla.Artista(a.nombre)) } } }
                    val grupos = agruparPorArtista(filtradas).sortedBy { it.nombre.lowercase() }
                    if (grupos.isNotEmpty()) { ancho("ta") { TituloSeccion("En tus carpetas") }; items(grupos, key = { "a" + it.clave }) { g -> Tarjeta(g.canciones.first().uri, g.nombre, canciones(g.canciones.size), redonda = true, icono = Iconos.Persona, alReproducir = { app.mando.reproducir(g.canciones) }) { nav.ir(Pantalla.Artista(g.nombre)) } } }
                    if (s.isEmpty() && canciones.isEmpty()) sinMusica()
                }
                Pestana.CANCIONES -> {
                    if (canciones.isEmpty()) sinMusica()
                    else ancho("r") { Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Boton("Reproducir", icono = Iconos.Reproducir, principal = true) { app.mando.reproducir(filtradas) }; Boton("Aleatorio", icono = Iconos.Aleatorio) { app.mando.mezclar(filtradas) }; Text("${canciones(filtradas.size)} · ${duracion(filtradas.sumOf { it.duracionMs })}", Modifier.padding(start = 8.dp), color = Paleta.TextoSec) } }
                    filas(filtradas) { app.mando.reproducir(filtradas, it) }
                }
                Pestana.CARPETAS -> {
                    if (carpetas.isEmpty()) sinMusica() else ancho("mas") { Row(Modifier.padding(10.dp)) { Boton("Añadir carpeta", icono = Iconos.CarpetaMas) { elegirCarpeta()?.let { c -> ambito.launchSeguro { app.biblioteca.anadirCarpeta(c) } } } } }
                    filtradas.groupBy { java.io.File(it.uri).parent.orEmpty() }.toSortedMap(String.CASE_INSENSITIVE_ORDER).forEach { (ruta, l) ->
                        item("k$ruta") { Tarjeta(l.first().uri, java.io.File(ruta).name, canciones(l.size), icono = Iconos.Carpeta, alReproducir = { app.mando.reproducir(l) }) { nav.ir(Pantalla.Coleccion("Carpeta", java.io.File(ruta).name, ruta, l)) } }
                    }
                }
                Pestana.MOVIL -> {
                    val suyas = delMovil.filter { vale(it.titulo, it.artista, it.album) }
                    if (delMovil.isEmpty() && listasMovil.isEmpty()) ancho { Mensaje("Aún no ha llegado su biblioteca", "Abre Ignis Tube en el móvil, en la misma Wi-Fi", Iconos.Movil, "Ver aparatos" to { nav.panel = Panel.APARATOS }) }
                    if (listasMovil.isNotEmpty()) { ancho("tlm") { TituloSeccion("Listas de ${movil?.nombre ?: "tu móvil"}") }; items(listasMovil.filter { vale(it.nombre) }, key = { "m${it.id}" }) { l -> Tarjeta(l.portadaUri, l.nombre, canciones(l.canciones), icono = Iconos.ColaMusica, alReproducir = { app.mando.reproducir(app.movil.cancionesDe(l.id)) }) { nav.ir(Pantalla.ListaMovil(l.id)) } } }
                    if (suyas.isNotEmpty()) { ancho("tcm") { TituloSeccion("Canciones") }; filas(suyas) { app.mando.reproducir(suyas, it) } }
                }
            }
        }
    }
}

// ---------- Historial y estadísticas ----------

@Composable
private fun CabeceraSimple(titulo: String, acciones: @Composable RowScope.() -> Unit = {}) = Row(Modifier.padding(start = 10.dp, end = 10.dp, top = 24.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(titulo, Modifier.weight(1f), fontFamily = Formas.titulo, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold); acciones()
}

@Composable
fun PantallaHistorial() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val vez by app.biblioteca.escuchado.collectAsState()
    val grupos by produceState<List<GrupoHistorial>?>(null, vez) { value = HistorialPorDias.agrupar(app.biblioteca.historial(), app.biblioteca.escuchables()) }
    Cuadricula {
        ancho("c") { CabeceraSimple("Historial") { Boton("Estadísticas", icono = Iconos.Estadisticas) { nav.ir(Pantalla.Estadisticas) } } }
        val g = grupos
        if (g == null) ancho { Cargando() } else if (g.isEmpty()) ancho { Mensaje("Aún no hay nada", "Lo que escuches en este PC saldrá aquí", Iconos.Historial) }
        g?.forEach { x ->
            ancho("t" + x.titulo) { TituloSeccion(x.titulo) }
            itemsIndexed(x.entradas, key = { i, _ -> x.titulo + i }, span = { _, _ -> GridItemSpan(maxLineSpan) }) { i, en ->
                FilaCancion(en.cancion, { app.mando.reproducir(x.entradas.map { it.cancion }.distinctBy { it.id }.let { l -> l.drop(l.indexOfFirst { it.id == en.cancion.id }) }) }, album = true) { Text(HistorialPorDias.cuando(en) + if (en.veces > 1) " · ${en.veces} veces" else "", fontSize = 12.sp, color = Paleta.TextoSec) }
            }
        }
    }
}

@Composable
fun PantallaEstadisticas() {
    val app = LocalApp.current
    val nav = LocalNav.current
    var periodo by remember { mutableStateOf(Periodo.MES) }
    var borrar by remember { mutableStateOf(false) }
    val ambito = rememberCoroutineScope()
    val vez by app.biblioteca.escuchado.collectAsState()
    val r by produceState<ResumenEscucha?>(null, periodo, vez) { value = app.biblioteca.resumen(periodo) }
    Cuadricula(minimo = 220.dp) {
        ancho("c") { CabeceraSimple("Estadísticas") { Periodo.entries.forEach { p -> Filtro(p.etiqueta, p == periodo) { periodo = p } } } }
        val x = r ?: return@Cuadricula
        if (x.totalMs == 0L) { ancho { Mensaje("Sin datos todavía", "Cuando escuches música en este PC, aquí verás tus cifras", Iconos.Estadisticas) }; return@Cuadricula }
        item("h") { Cifra(duracion(x.totalMs), "de música") }
        item("v") { Cifra(conMiles(x.reproducciones.toLong()), "reproducciones") }
        item("a") { Cifra("${x.topArtistas.size}" + if (x.topArtistas.size == 30) "+" else "", "artistas distintos") }
        ancho("ta") { TituloSeccion("Tus artistas") }
        ancho("ar") { Barras(x.topArtistas.take(8).map { Triple(it.first, it.second.toFloat(), duracion(it.second)) }) { nav.ir(Pantalla.Artista(it)) } }
        ancho("tc") { TituloSeccion("Tus canciones") }
        val top = x.topCanciones.take(20)
        itemsIndexed(top, key = { _, c -> c.first.id }, span = { _, _ -> GridItemSpan(maxLineSpan) }) { i, (c, n) -> FilaCancion(c, { app.mando.reproducir(top.map { it.first }, i) }, numero = i + 1, album = true) { Text("$n ${if (n == 1) "vez" else "veces"}", fontSize = 12.sp, color = Paleta.TextoSec) } }
        ancho("b") { Row(Modifier.padding(10.dp, 24.dp)) { Boton("Borrar el historial de este PC", icono = Iconos.Borrar) { borrar = true } } }
    }
    if (borrar) VentanaConfirmar("¿Borrar el historial?", "Se pierden las estadísticas de este PC. No se puede deshacer.", "Borrar", { borrar = false }) { ambito.launchSeguro { app.biblioteca.borrarHistorial() } }
}

@Composable
private fun Cifra(n: String, t: String) = Column(Modifier.padding(6.dp).fillMaxWidth().clip(RoundedCornerShape(Formas.tarjeta)).background(if (esMaterial) Paleta.Tonal else Paleta.Texto.copy(alpha = 0.06f)).padding(20.dp)) {
    Text(n, fontFamily = Formas.titulo, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = Paleta.Primario); Text(t, color = Paleta.TextoSec)
}

@Composable
private fun Barras(l: List<Triple<String, Float, String>>, abrir: (String) -> Unit) = Column(Modifier.padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    val max = l.maxOfOrNull { it.second } ?: 1f
    l.forEach { (n, v, t) ->
        Row(Modifier.clip(RoundedCornerShape(Formas.fila)).clickable { abrir(n) }.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(n, Modifier.width(180.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.weight(1f)) { Box(Modifier.fillMaxWidth((v / max).coerceAtLeast(0.01f)).height(14.dp).clip(RoundedCornerShape(if (esEscena) 3.dp else 7.dp)).background(Paleta.Primario)) }
            Text(t, Modifier.width(96.dp).padding(start = 12.dp), fontSize = 12.sp, color = Paleta.TextoSec)
        }
    }
}
