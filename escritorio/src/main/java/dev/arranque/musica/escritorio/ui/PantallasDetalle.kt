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
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Cabecera de discos, listas y artistas: la imagen, el título grande y las acciones, sobre un degradado del color de la portada. */
@Composable
fun Cabecera(foto: String?, tipo: String, titulo: String, detalle: String, canciones: List<Cancion>, redonda: Boolean = false, icono: ImageVector = Iconos.Nota, acciones: @Composable RowScope.() -> Unit = {}) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val e by app.mando.estado.collectAsState()
    val imagenes = LocalImagenes.current
    val color by produceState<Color?>(null, foto) { value = foto?.let { imagenes.color(it) } }
    val arriba by androidx.compose.animation.animateColorAsState(if (esCristal) Color.Transparent else (color ?: Paleta.Texto).copy(alpha = if (color == null) 0.08f else if (Paleta.Oscuro) 0.55f else 0.35f))
    // Está sonando algo de aquí: el botón pausa en vez de empezar de nuevo.
    val dentro = e.actual != null && canciones.any { it.id == e.actual?.id }
    Column(Modifier.padding(horizontal = if (esMaterial) 10.dp else 0.dp).fillMaxWidth().clip(RoundedCornerShape(if (esMaterial) Formas.panel else 0.dp)).background(Brush.verticalGradient(listOf(arriba, Color.Transparent))).padding(start = 20.dp, end = 20.dp, top = 32.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Portada(foto, Modifier.size(196.dp).shadow(if (esCristal) 24.dp else 12.dp, if (redonda) CircleShape else RoundedCornerShape(Formas.portada)), lado = 480, forma = if (redonda) CircleShape else RoundedCornerShape(Formas.portada), icono = icono)
            Spacer(Modifier.width(24.dp))
            Column(Modifier.weight(1f)) {
                Text(tipo, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (esMaterial) Paleta.Primario else Paleta.TextoSec)
                Text(titulo, fontFamily = Formas.titulo, fontSize = (if (titulo.length > 28) 34 else if (titulo.length > 16) 44 else 56).sp, lineHeight = (if (titulo.length > 28) 40 else if (titulo.length > 16) 50 else 62).sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
                Text(detalle, color = Paleta.TextoSec, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (canciones.isNotEmpty()) {
                BotonReproducir(dentro && e.reproduciendo) { if (dentro) app.mando.alternar() else app.mando.reproducir(canciones) }
                BotonIcono(Iconos.Aleatorio, "Aleatorio", tamano = 44.dp, lado = 26.dp) { app.mando.mezclar(canciones) }
                BotonIcono(Iconos.ColaMusica, "Añadir todo a la cola", tamano = 44.dp, lado = 24.dp) { app.mando.anadir(canciones, false); app.avisar("${canciones(canciones.size)} a la cola") }
                BotonIcono(Iconos.ListaMas, "Guardar en una lista", tamano = 44.dp, lado = 24.dp) { nav.paraLista = canciones }
            }
            acciones()
        }
    }
}

/** Las canciones de una lista, dentro de una [Cuadricula]. */
fun LazyGridScope.filas(l: List<Cancion>, album: Boolean = true, conPortada: Boolean = true, extra: (Int, Cancion) -> List<AccionCancion> = { _, _ -> emptyList() }, alReproducir: (Int) -> Unit) =
    itemsIndexed(l, key = { i, c -> "$i${c.id}" }, span = { _, _ -> GridItemSpan(maxLineSpan) }) { i, c -> FilaCancion(c, { alReproducir(i) }, numero = i + 1, album = album, conPortada = conPortada, extra = extra(i, c)) }

private fun resumen(l: List<Cancion>) = "${canciones(l.size)} · ${duracion(l.sumOf { it.duracionMs })}"

@Composable
fun PantallaColeccion(p: Pantalla.Coleccion) {
    val app = LocalApp.current
    val nav = LocalNav.current
    Cuadricula {
        ancho("cab") { Cabecera(p.canciones.firstOrNull()?.uri, p.tipo, p.titulo, "${p.subtitulo} · ${resumen(p.canciones)}", p.canciones, icono = if (p.tipo == "Álbum") Iconos.Disco else Iconos.Nota) { p.artista?.let { a -> Boton("Ver a $a", icono = Iconos.Persona) { nav.ir(Pantalla.Artista(a)) } } } }
        filas(p.canciones) { app.mando.reproducir(p.canciones, it) }
    }
}

@Composable
fun PantallaFavoritas() {
    val app = LocalApp.current
    val f by app.biblioteca.favoritas.collectAsState()
    Cuadricula {
        ancho("cab") { Cabecera(f.firstOrNull()?.uri, "Lista", "Tus favoritas", resumen(f), f, icono = Iconos.Corazon) }
        if (f.isEmpty()) ancho { Mensaje("Aún no tienes favoritas", "Pulsa el corazón de una canción y saldrá aquí", Iconos.CorazonVacio) }
        filas(f) { app.mando.reproducir(f, it) }
    }
}

@Composable
fun PantallaListaPropia(id: Long) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val ambito = rememberCoroutineScope()
    val listas by app.biblioteca.listas.collectAsState()
    val l = listas.firstOrNull { it.id == id } ?: return
    val c by produceState(emptyList<Cancion>(), l) { value = app.biblioteca.cancionesDe(id) }
    var renombrar by remember { mutableStateOf(false) }
    var borrar by remember { mutableStateOf(false) }
    fun guardar(n: List<Cancion>) = ambito.launchSeguro { app.biblioteca.fijarLista(id, n) }
    Cuadricula {
        ancho("cab") {
            Cabecera(l.portadaUri, "Lista", l.nombre, resumen(c), c) {
                BotonIcono(Iconos.Editar, "Cambiar el nombre", tamano = 44.dp, lado = 22.dp) { renombrar = true }
                BotonIcono(Iconos.Borrar, "Borrar la lista", tamano = 44.dp, lado = 22.dp) { borrar = true }
            }
        }
        if (l.canciones == 0) ancho { Mensaje("La lista está vacía", "Añade canciones con «Añadir a una lista…» en su menú", Iconos.ListaMas, "Buscar canciones" to { nav.buscar() }) }
        filas(c, extra = { i, _ ->
            buildList {
                if (i > 0) add(AccionCancion("Subir", Iconos.Arriba) { guardar(c.toMutableList().apply { add(i - 1, removeAt(i)) }) })
                if (i < c.lastIndex) add(AccionCancion("Bajar", Iconos.Abajo) { guardar(c.toMutableList().apply { add(i + 1, removeAt(i)) }) })
                add(AccionCancion("Quitar de esta lista", Iconos.Cerrar) { guardar(c.toMutableList().apply { removeAt(i) }) })
            }
        }) { app.mando.reproducir(c, it) }
    }
    if (renombrar) VentanaTexto("Cambiar el nombre", "Nombre de la lista", l.nombre, alCerrar = { renombrar = false }) { t -> ambito.launchSeguro { app.biblioteca.renombrarLista(id, t) } }
    if (borrar) VentanaConfirmar("¿Borrar «${l.nombre}»?", "Las canciones no se borran, solo la lista.", "Borrar", { borrar = false }) { nav.atras(); ambito.launchSeguro { app.biblioteca.borrarLista(id) } }
}

@Composable
fun PantallaListaMovil(id: Long) {
    val app = LocalApp.current
    val listas by app.movil.listas.collectAsState()
    val l = listas.firstOrNull { it.id == id } ?: return
    val c = remember(l) { app.movil.cancionesDe(id) }
    Cuadricula {
        ancho("cab") { Cabecera(l.portadaUri, "Lista de tu móvil", l.nombre, resumen(c), c, icono = Iconos.Movil) }
        filas(c) { app.mando.reproducir(c, it) }
    }
}

@Composable
fun PantallaListaYouTube(l: ListaEnLinea) {
    val app = LocalApp.current
    val (c, reintentar) = cargar(l.id) { withContext(Dispatchers.IO) { app.catalogo.cancionesDeLista(l.id) } }
    val canciones = (c as? Carga.Listo)?.valor.orEmpty()
    Cuadricula {
        ancho("cab") { Cabecera(l.miniatura, "Lista de YouTube Music", l.titulo, listOf(l.autor, if (canciones.isEmpty()) "" else resumen(canciones)).filter { it.isNotBlank() }.joinToString(" · "), canciones) }
        when (c) { Carga.EnCurso -> ancho { Cargando() }; Carga.Fallo -> ancho { FalloRed(reintentar) }; is Carga.Listo -> filas(canciones) { app.mando.reproducir(canciones, it) } }
    }
}

@Composable
fun PantallaDisco(id: String) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val (d, reintentar) = cargar(id) { withContext(Dispatchers.IO) { app.catalogo.disco(id) } }
    Cuadricula {
        when (d) {
            Carga.EnCurso -> ancho { Cargando() }
            Carga.Fallo -> ancho { FalloRed(reintentar) }
            is Carga.Listo -> d.valor?.let { x ->
                ancho("cab") { Cabecera(x.album.miniatura, x.tipo ?: "Disco", x.album.titulo, listOfNotNull(x.artista, x.album.anio?.toString(), resumen(x.canciones)).joinToString(" · "), x.canciones, icono = Iconos.Disco) { Artistas.separar(x.artista).firstOrNull()?.let { a -> Boton("Ver a $a", icono = Iconos.Persona) { nav.ir(Pantalla.Artista(a)) } } } }
                filas(x.canciones, album = false, conPortada = false) { app.mando.reproducir(x.canciones, it) }
            } ?: ancho { Mensaje("Este disco ya no está", "YouTube Music no lo encuentra", Iconos.Disco) }
        }
    }
}

@Composable
fun PantallaGenero(g: GeneroEnLinea) {
    val app = LocalApp.current
    val (c, reintentar) = cargar(g) { withContext(Dispatchers.IO) { app.catalogo.paginaGenero(g.id, g.params) } }
    Cuadricula {
        ancho { Text(g.titulo, Modifier.padding(start = 10.dp, top = 28.dp), fontFamily = Formas.titulo, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold) }
        when (c) {
            Carga.EnCurso -> ancho { Cargando() }
            Carga.Fallo -> ancho { FalloRed(reintentar) }
            is Carga.Listo -> c.valor.forEachIndexed { i, s ->
                if (s.listas.size > 3 && c.valor.size > 1) ancho("s$i") { FilaTarjetas(s.titulo) { items(s.listas, key = { it.id }) { TarjetaLista(it, Modifier.width(ANCHO_TARJETA)) } } }
                else { ancho("t$i") { TituloSeccion(s.titulo) }; items(s.listas, key = { "$i${it.id}" }) { TarjetaLista(it) } }
            }
        }
    }
}

@Composable
fun PantallaRadio(artista: String) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val (c, reintentar) = cargar(artista) { app.radioDe(artista) to app.artista(artista)?.foto }
    Cuadricula {
        when (c) {
            Carga.EnCurso -> ancho { Cargando() }
            Carga.Fallo -> ancho { FalloRed(reintentar) }
            is Carga.Listo -> {
                val (l, foto) = c.valor
                ancho("cab") { Cabecera(foto, "Radio", "Radio de $artista", "Con $artista y artistas parecidos · ${canciones(l.size)}", l, redonda = true, icono = Iconos.Radio) { Boton("Ver a $artista", icono = Iconos.Persona) { nav.ir(Pantalla.Artista(artista)) } } }
                filas(l) { app.mando.reproducir(l, it) }
            }
        }
    }
}

@Composable
fun PantallaArtista(nombre: String) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val ambito = rememberCoroutineScope()
    val locales by app.biblioteca.canciones.collectAsState()
    val delMovil by app.movil.canciones.collectAsState()
    val seguidos by app.biblioteca.seguidos.collectAsState()
    val suyas = remember(nombre, locales, delMovil) { (locales + delMovil).filter { it.tieneArtista(nombre) }.distinctBy { it.id } }
    val (c, reintentar) = cargar(nombre) { app.artista(nombre) }
    val a = (c as? Carga.Listo)?.valor
    val modo = remember(seguidos, a) { app.biblioteca.modoDe(a?.id, nombre) }
    val populares = a?.populares.orEmpty()
    Cuadricula {
        ancho("cab") {
            Cabecera(a?.foto ?: suyas.firstOrNull()?.uri, "Artista", a?.nombre ?: nombre, listOfNotNull(a?.oyentes, if (suyas.isEmpty()) null else "${canciones(suyas.size)} en tu música").joinToString(" · "), populares.ifEmpty { suyas }, redonda = true, icono = Iconos.Persona) {
                if (a != null) {
                    Boton(when (modo) { null -> "Seguir"; ModoSeguir.SEGUIDOR -> "Siguiendo"; ModoSeguir.FAN -> "Fan" }, icono = if (modo == null) Iconos.Estrella else Iconos.EstrellaLlena, principal = modo == null) { ambito.launchSeguro { app.biblioteca.seguir(a, if (modo == null) ModoSeguir.SEGUIDOR else null) } }
                    Boton("Radio", icono = Iconos.Radio) { ambito.launch { try { app.mando.reproducir(app.radioDe(nombre)) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { app.avisar("No se pudo cargar la radio") } } }
                }
            }
        }
        if (suyas.isNotEmpty()) {
            ancho("tl") { TituloSeccion("En tu música", accion = if (suyas.size > 5) "Ver las ${suyas.size}" to { nav.ir(Pantalla.Coleccion("Artista", nombre, "En tu música", suyas)) } else null) }
            filas(suyas.take(5)) { app.mando.reproducir(suyas, it) }
        }
        when (c) {
            Carga.EnCurso -> ancho("c") { Cargando() }
            Carga.Fallo -> ancho("f") { FalloRed(reintentar) }
            is Carga.Listo -> if (a == null) { if (suyas.isEmpty()) ancho { Mensaje("No está en YouTube Music", "No hay ningún artista que se llame «$nombre»", Iconos.Persona) } } else {
                if (populares.isNotEmpty()) {
                    ancho("tp") { TituloSeccion("Populares", accion = a.todas?.let { id -> "Ver todas" to { nav.ir(Pantalla.ListaYouTube(ListaEnLinea(id, "Lo más escuchado de ${a.nombre}", "YouTube Music", a.foto))) } }) }
                    itemsIndexed(populares, key = { _, x -> "pop${x.id}" }, span = { _, _ -> GridItemSpan(maxLineSpan) }) { i, x -> FilaCancion(x, { app.mando.reproducir(populares, i) }, numero = i + 1, album = true) }
                }
                a.secciones.forEachIndexed { n, s ->
                    ancho("sec$n") {
                        var albumes by remember(s) { mutableStateOf(s.albumes) }
                        var pedido by remember(s) { mutableStateOf(false) }
                        FilaTarjetas(s.titulo, s.mas?.takeIf { !pedido }?.let { m -> "Ver todo" to { pedido = true; ambito.launch { try { withContext(Dispatchers.IO) { app.catalogo.mas(m) }.takeIf { it.isNotEmpty() }?.let { albumes = it } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { pedido = false; app.avisar("No se pudo cargar") } } } }) {
                            items(albumes, key = { it.id }) { TarjetaDisco(it, Modifier.width(ANCHO_TARJETA), sinArtista = true) }
                        }
                    }
                }
                if (a.similares.isNotEmpty()) ancho("sim") { FilaTarjetas("Artistas parecidos") { items(a.similares, key = { it.id }) { x -> Tarjeta(x.foto, x.nombre, "Artista", Modifier.width(ANCHO_TARJETA), redonda = true, icono = Iconos.Persona) { nav.ir(Pantalla.Artista(x.nombre)) } } } }
            }
        }
    }
}
