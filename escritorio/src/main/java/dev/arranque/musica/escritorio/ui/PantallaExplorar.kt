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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import dev.arranque.musica.escritorio.Contenedor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Lo último que se encontró: al volver atrás desde un artista, los resultados siguen ahí. */
private object UltimaBusqueda { var consulta = ""; var r: ResultadosEnLinea? = null }

@Composable
fun PantallaExplorar() {
    val app = LocalApp.current
    val nav = LocalNav.current
    var texto by remember { mutableStateOf(nav.consulta) }
    var sugerencias by remember { mutableStateOf<List<String>>(emptyList()) }
    var conFoco by remember { mutableStateOf(false) }
    val foco = remember { FocusRequester() }
    LaunchedEffect(nav.pedirBuscar) { if (nav.pedirBuscar > 0) { nav.pedirBuscar = 0; foco.requestFocus() } }
    LaunchedEffect(texto) {
        if (texto == nav.consulta) return@LaunchedEffect
        if (texto.isBlank()) { nav.consulta = ""; sugerencias = emptyList(); return@LaunchedEffect }
        delay(200)
        sugerencias = try { withContext(Dispatchers.IO) { app.catalogo.sugerencias(texto) } } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
        delay(450)   // al dejar de escribir se busca sola
        if (texto.trim().length >= 2) nav.consulta = texto.trim()
    }
    fun buscar(q: String) { texto = q; nav.consulta = q.trim(); sugerencias = emptyList() }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 28.dp, end = 28.dp, top = 18.dp, bottom = 6.dp)) {
            Campo(texto, { texto = it }, "¿Qué quieres escuchar?", Modifier.widthIn(max = 560.dp).fillMaxWidth().onFocusChanged { conFoco = it.hasFocus }, Iconos.Buscar, 48.dp, foco = foco) { buscar(texto) }
            if (conFoco && sugerencias.isNotEmpty() && texto.isNotBlank()) Row(Modifier.padding(top = 10.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { sugerencias.forEach { s -> Filtro(s, false) { buscar(s) } } }
        }
        if (nav.consulta.isBlank()) Generos() else Resultados(app, nav.consulta)
    }
}

@Composable
private fun Generos() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val (c, reintentar) = cargar("generos") { withContext(Dispatchers.IO) { app.catalogo.generos() } }
    Cuadricula(minimo = 190.dp) {
        when (c) {
            Carga.EnCurso -> ancho { Cargando() }
            Carga.Fallo -> ancho { FalloRed(reintentar) }
            is Carga.Listo -> c.valor.groupBy { it.grupo }.forEach { (g, l) ->
                ancho("g$g") { TituloSeccion(g ?: "Géneros") }
                items(l, key = { it.id + it.params }) { x ->
                    val color = x.color?.let { Color(it) } ?: Paleta.Primario
                    val i = remember { MutableInteractionSource() }
                    val encima by i.collectIsHoveredAsState()
                    val forma = RoundedCornerShape(Formas.tarjeta)
                    // Escena, el color entero; Material, su tono; Cristal, vidrio con una franja.
                    val fondo = when { esEscena -> lerp(color, Color.Black, 0.35f); esMaterial -> lerp(color, Paleta.Lienzo, 0.72f); else -> Paleta.Superficie }
                    Row(Modifier.padding(6.dp).fillMaxWidth().height(if (esEscena) 92.dp else 60.dp).clip(forma).background(if (encima) lerp(fondo, Paleta.Texto, 0.12f) else fondo).clickable(i, null) { nav.ir(Pantalla.Genero(x)) }) {
                        if (!esEscena) Box(Modifier.width(5.dp).fillMaxHeight().background(color))
                        Text(x.titulo, Modifier.weight(1f).align(if (esEscena) Alignment.Top else Alignment.CenterVertically).padding(14.dp), color = if (esEscena) Color.White else Paleta.Texto, fontFamily = Formas.titulo, fontSize = if (esEscena) 18.sp else 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun Resultados(app: Contenedor, consulta: String) {
    val nav = LocalNav.current
    val locales by app.biblioteca.canciones.collectAsState()
    val delMovil by app.movil.canciones.collectAsState()
    val seguidos by app.biblioteca.seguidos.collectAsState()
    val (c, reintentar) = cargar(consulta) {
        UltimaBusqueda.r?.takeIf { UltimaBusqueda.consulta == consulta } ?: withContext(Dispatchers.IO) { app.catalogo.buscar(consulta) }.also { UltimaBusqueda.consulta = consulta; UltimaBusqueda.r = it }
    }
    val ambito = rememberCoroutineScope()
    val propias = remember(consulta, locales, delMovil) {
        val q = NombresMusica.normalizar(consulta).split(" ").filter { it.isNotEmpty() }
        if (q.isEmpty()) emptyList() else (locales + delMovil).filter { s -> val t = NombresMusica.normalizar("${s.titulo} ${s.artista} ${s.album}"); q.all { it in t } }.take(8)
    }
    Cuadricula {
        if (propias.isNotEmpty()) {
            ancho("tm") { TituloSeccion("En tu música") }
            itemsIndexed(propias, key = { _, x -> "p" + x.id }, span = { _, _ -> GridItemSpan(maxLineSpan) }) { i, x -> FilaCancion(x, { app.mando.reproducir(propias, i) }, album = true) }
        }
        when (c) {
            Carga.EnCurso -> ancho("c") { Cargando() }
            Carga.Fallo -> ancho("f") { FalloRed(reintentar) }
            is Carga.Listo -> {
                val r = c.valor
                val canciones = Seguidos.priorizar(r.canciones, seguidos)
                if (canciones.isEmpty() && r.artistas.isEmpty() && r.albumes.isEmpty() && propias.isEmpty()) ancho("nada") { Mensaje("Sin resultados", "Prueba con otras palabras o revisa cómo está escrito", Iconos.Buscar) }
                ancho("principal") {
                    BoxWithConstraints {
                        val dos = maxWidth > 760.dp && r.principal != null
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            r.principal?.takeIf { dos }?.let { p -> Column(Modifier.width(320.dp)) { TituloSeccion("Resultado principal"); Principal(p) } }
                            Column(Modifier.weight(1f)) {
                                if (canciones.isNotEmpty()) TituloSeccion("Canciones")
                                canciones.take(if (dos) 5 else 6).forEachIndexed { i, x -> FilaCancion(x, { app.mando.reproducir(canciones, i) }) }
                            }
                        }
                    }
                }
                if (r.artistas.isNotEmpty()) ancho("ar") { FilaTarjetas("Artistas") { items(r.artistas, key = { it.id }) { a -> Tarjeta(a.foto, a.nombre, "Artista", Modifier.width(ANCHO_TARJETA), redonda = true, icono = Iconos.Persona, alReproducir = { ambito.reproducirDe(app) { app.artista(a.nombre)?.populares } }) { nav.ir(Pantalla.Artista(a.nombre)) } } } }
                if (r.albumes.isNotEmpty()) ancho("al") { FilaTarjetas("Discos") { items(r.albumes, key = { it.id }) { a -> TarjetaDisco(a, Modifier.width(ANCHO_TARJETA)) } } }
                if (canciones.size > 5) {
                    ancho("mc") { TituloSeccion("Más canciones") }
                    itemsIndexed(canciones.drop(5), key = { _, x -> x.id }, span = { _, _ -> GridItemSpan(maxLineSpan) }) { i, x -> FilaCancion(x, { app.mando.reproducir(canciones, i + 5) }, album = true) }
                }
            }
        }
    }
}

@Composable
private fun Principal(p: ElementoEnLinea) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val ambito = rememberCoroutineScope()
    val foto: String?; val titulo: String; val detalle: String; val abrir: () -> Unit; val poner: () -> Unit
    when (p) {
        is ElementoEnLinea.DeCancion -> { foto = p.cancion.uri; titulo = p.cancion.titulo; detalle = "Canción · ${p.cancion.artista}"; poner = { app.mando.reproducir(listOf(p.cancion)) }; abrir = poner }
        is ElementoEnLinea.DeArtista -> { foto = p.artista.foto; titulo = p.artista.nombre; detalle = "Artista"; poner = { ambito.reproducirDe(app) { app.artista(p.artista.nombre)?.populares } }; abrir = { nav.ir(Pantalla.Artista(p.artista.nombre)) } }
        is ElementoEnLinea.DeDisco -> { foto = p.disco.miniatura; titulo = p.disco.titulo; detalle = "Disco · ${p.disco.artista}"; poner = { ambito.reproducirDe(app) { app.catalogo.disco(p.disco.id)?.canciones } }; abrir = { nav.ir(Pantalla.Disco(p.disco.id)) } }
    }
    val i = remember { MutableInteractionSource() }
    val encima by i.collectIsHoveredAsState()
    Box(Modifier.padding(start = 10.dp).fillMaxWidth().height(250.dp).clip(RoundedCornerShape(Formas.panel)).background(Paleta.Texto.copy(alpha = if (encima) 0.12f else 0.06f)).clickable(i, null, onClick = abrir).padding(20.dp)) {
        Column {
            Portada(foto, Modifier.size(104.dp), forma = if (p is ElementoEnLinea.DeArtista) CircleShape else RoundedCornerShape(Formas.portada))
            Spacer(Modifier.height(16.dp))
            Text(titulo, fontFamily = Formas.titulo, fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(detalle, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (encima) Box(Modifier.align(Alignment.BottomEnd)) { BotonReproducir(false, 50.dp, alPulsar = poner) }
    }
}
