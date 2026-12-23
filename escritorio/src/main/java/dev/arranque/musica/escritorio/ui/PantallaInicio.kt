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
import dev.arranque.musica.escritorio.Contenedor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime

/** Lo de YouTube Music de Inicio. Se guarda media hora: al volver a Inicio sale al momento. */
private object InicioRed {
    class Datos(val novedades: List<AlbumEnLinea>, val radios: List<Pair<String, String?>>, val listas: List<ListaEnLinea>, val parecidos: List<ArtistaResumen>)
    private var hora = 0L
    private var clave = ""
    private var datos: Datos? = null

    suspend fun obtener(app: Contenedor, seguidos: List<ArtistaSeguido>, escuchados: List<String>): Datos = coroutineScope {
        val k = seguidos.joinToString { it.id }
        datos?.takeIf { System.currentTimeMillis() - hora < 30 * 60_000 && clave == k }?.let { return@coroutineScope it }
        val listas = async(Dispatchers.IO) { app.catalogo.listasActuales() }
        val semillas = InicioEnLinea.semillas(escuchados, seguidos.map { it.nombre })
        // Cada artista por su lado: si uno falla, salen los demás.
        val artistas = (semillas + seguidos.map { it.nombre }).distinct().take(10).map { n -> n to async { try { app.artista(n) } catch (e: java.io.IOException) { null } } }.associate { (n, d) -> n to d.await() }
        val novedades = seguidos.mapNotNull { s -> artistas[s.nombre]?.let { a -> a.secciones.flatMap { it.albumes }.maxByOrNull { it.anio ?: 0 }?.let { it.copy(artista = it.artista.ifBlank { a.nombre }) } } }.sortedByDescending { it.anio ?: 0 }
        Datos(
            novedades, semillas.map { it to artistas[it]?.foto }, listas.await(),
            InicioEnLinea.parecidos(semillas, semillas.map { artistas[it]?.similares.orEmpty() }, max = 12),
        ).also { datos = it; clave = k; hora = System.currentTimeMillis() }
    }
}

@Composable
fun PantallaInicio() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val ambito = rememberCoroutineScope()
    val canciones by app.biblioteca.canciones.collectAsState()
    val listas by app.biblioteca.listas.collectAsState()
    val favoritas by app.biblioteca.favoritas.collectAsState()
    val seguidos by app.biblioteca.seguidos.collectAsState()
    val delMovil by app.movil.listas.collectAsState()
    val vez by app.biblioteca.escuchado.collectAsState()
    var filtro by remember { mutableStateOf(FiltroInicio.TODO) }
    val resumen by produceState(ResumenEscucha(), vez, canciones.size) { value = app.biblioteca.resumen(Periodo.TODO) }
    val mixes by produceState(emptyList<Mix>(), canciones, favoritas.size) {
        value = withContext(Dispatchers.Default) { ListasAutomaticas.generar(canciones, app.biblioteca.escuchas(), favoritas.mapTo(HashSet()) { it.id }, LocalTime.now().hour, System.currentTimeMillis(), LocalDate.now().toEpochDay()).filter { it.clave != "auto:favoritas" } + GeneradorMixes.generar(canciones, LocalDate.now().toEpochDay()) }
    }
    val escuchados = resumen.topArtistas.map { it.first }.take(6)
    val (red, reintentar) = cargar(seguidos.map { it.id } to escuchados.take(3)) { InicioRed.obtener(app, seguidos, escuchados) }
    fun ve(s: SeccionInicio) = filtro.deja(s)
    fun radio(a: String) = ambito.launch { try { app.radioDe(a).let { if (it.isEmpty()) app.avisar("No hay radio de $a") else app.mando.reproducir(it) } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { app.avisar("No se pudo cargar la radio") } }

    Cuadricula {
        ancho("saludo") {
            Column(Modifier.padding(start = 10.dp, end = 10.dp, top = 22.dp)) {
                Text(when (LocalTime.now().hour) { in 6..13 -> "Buenos días"; in 14..20 -> "Buenas tardes"; else -> "Buenas noches" }, fontFamily = Formas.titulo, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FiltroInicio.entries.forEach { f -> Filtro(f.titulo, filtro == f) { filtro = f } }
                    Spacer(Modifier.weight(1f))
                    BotonIcono(Iconos.Historial, "Historial") { nav.ir(Pantalla.Historial) }
                    BotonIcono(Iconos.Estadisticas, "Estadísticas") { nav.ir(Pantalla.Estadisticas) }
                }
            }
        }
        val accesos = buildList {
            if (favoritas.isNotEmpty()) add(Acceso("Tus favoritas", null, Iconos.Corazon) { nav.ir(Pantalla.Favoritas) })
            listas.filter { it.canciones > 0 }.take(4).forEach { l -> add(Acceso(l.nombre, l.portadaUri, Iconos.Nota) { nav.ir(Pantalla.ListaPropia(l.id)) }) }
            delMovil.filter { it.canciones > 0 }.take(3).forEach { l -> add(Acceso(l.nombre, l.portadaUri, Iconos.Movil) { nav.ir(Pantalla.ListaMovil(l.id)) }) }
            resumen.topArtistas.take(8 - size.coerceAtMost(8)).forEach { (a, _) -> add(Acceso(a, resumen.recientes.firstOrNull { it.tieneArtista(a) }?.uri, Iconos.Persona) { nav.ir(Pantalla.Artista(a)) }) }
        }.take(8)
        if (accesos.isNotEmpty() && ve(SeccionInicio.ACCESOS)) ancho("accesos") {
            Column(Modifier.padding(start = 10.dp, end = 10.dp, top = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                accesos.chunked(4).forEach { f -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { f.forEach { BotonAcceso(it, Modifier.weight(1f)) }; repeat(4 - f.size) { Spacer(Modifier.weight(1f)) } } }
            }
        }
        if (resumen.recientes.isNotEmpty() && ve(SeccionInicio.RECIENTES)) ancho("recientes") {
            FilaTarjetas("Escuchado recientemente", "Ver todo" to { nav.ir(Pantalla.Historial) }) {
                itemsIndexed(resumen.recientes.take(20), key = { _, c -> c.id }) { i, c -> Tarjeta(c.uri, c.titulo, c.artista, Modifier.width(ANCHO_TARJETA), alReproducir = { app.mando.reproducir(resumen.recientes, i) }) { app.mando.reproducir(resumen.recientes, i) } }
            }
        }
        if (mixes.isNotEmpty() && ve(SeccionInicio.MIXES)) ancho("mixes") {
            FilaTarjetas("Mixes para ti") { items(mixes, key = { it.clave }) { m -> Tarjeta(m.portadaUri, m.titulo, m.subtitulo, Modifier.width(ANCHO_TARJETA), alReproducir = { app.mando.reproducir(m.canciones) }) { nav.ir(Pantalla.Coleccion("Mix", m.titulo, m.subtitulo, m.canciones)) } } }
        }
        when (red) {
            Carga.EnCurso -> if (filtro != FiltroInicio.TU_MUSICA) ancho("cargando") { Cargando() }
            Carga.Fallo -> if (filtro != FiltroInicio.TU_MUSICA) ancho("fallo") { FalloRed(reintentar) }
            is Carga.Listo -> {
                val d = red.valor
                if (d.novedades.isNotEmpty() && ve(SeccionInicio.NOVEDADES)) ancho("novedades") { FilaTarjetas("Novedades de tus artistas") { items(d.novedades, key = { it.id }) { a -> TarjetaDisco(a, Modifier.width(ANCHO_TARJETA)) } } }
                if (d.radios.isNotEmpty() && ve(SeccionInicio.RADIOS)) ancho("radios") {
                    FilaTarjetas("Radios para ti") { items(d.radios, key = { it.first }) { (a, foto) -> Tarjeta(foto, "Radio de $a", "Con artistas parecidos", Modifier.width(ANCHO_TARJETA), icono = Iconos.Radio, alReproducir = { radio(a) }) { nav.ir(Pantalla.Radio(a)) } } }
                }
                if (d.listas.isNotEmpty() && ve(SeccionInicio.LISTAS)) ancho("listas") { FilaTarjetas("Listas del momento") { items(d.listas, key = { it.id }) { l -> TarjetaLista(l, Modifier.width(ANCHO_TARJETA)) } } }
                if (d.parecidos.isNotEmpty() && ve(SeccionInicio.PARECIDOS)) ancho("parecidos") { FilaTarjetas("Artistas para descubrir") { items(d.parecidos, key = { it.id }) { a -> Tarjeta(a.foto, a.nombre, "Artista", Modifier.width(ANCHO_TARJETA), redonda = true, icono = Iconos.Persona, alReproducir = { radio(a.nombre) }) { nav.ir(Pantalla.Artista(a.nombre)) } } } }
            }
        }
        val nuevos = canciones.filter { it.albumConocido != null }.sortedByDescending { it.anadida }.distinctBy { it.album }.take(20)
        if (nuevos.isNotEmpty() && ve(SeccionInicio.ALBUMES)) ancho("nuevos") {
            FilaTarjetas("Añadido hace poco") { items(nuevos, key = { it.id }) { c -> val suyas = canciones.filter { it.album == c.album }; Tarjeta(c.uri, c.album, c.artista, Modifier.width(ANCHO_TARJETA), icono = Iconos.Disco, alReproducir = { app.mando.reproducir(suyas) }) { nav.ir(Pantalla.Coleccion("Álbum", c.album, c.artista, suyas, c.artista)) } } }
        }
    }
}

private class Acceso(val titulo: String, val uri: String?, val icono: androidx.compose.ui.graphics.vector.ImageVector, val abrir: () -> Unit)

@Composable
private fun BotonAcceso(a: Acceso, modifier: Modifier) {
    val i = remember { MutableInteractionSource() }
    val encima by i.collectIsHoveredAsState()
    Row(modifier.height(60.dp).clip(RoundedCornerShape(Formas.tarjeta)).background(Paleta.Texto.copy(alpha = if (encima) 0.16f else 0.08f)).clickable(i, null, onClick = a.abrir), verticalAlignment = Alignment.CenterVertically) {
        if (a.uri != null) Portada(a.uri, Modifier.size(60.dp), lado = 120, forma = RoundedCornerShape(if (esEscena) 0.dp else Formas.miniatura), icono = a.icono)
        else Box(Modifier.size(60.dp).background(Paleta.Primario), contentAlignment = Alignment.Center) { Icon(a.icono, null, Modifier.size(26.dp), tint = Paleta.SobrePrimario) }
        Text(a.titulo, Modifier.padding(horizontal = 14.dp), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun TarjetaDisco(a: AlbumEnLinea, modifier: Modifier = Modifier, sinArtista: Boolean = false) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val ambito = rememberCoroutineScope()
    Tarjeta(a.miniatura, a.titulo, listOfNotNull(a.anio?.toString(), a.artista.takeIf { it.isNotBlank() && !sinArtista }).joinToString(" · ").ifEmpty { "Disco" }, modifier, icono = Iconos.Disco, alReproducir = { ambito.reproducirDe(app) { app.catalogo.disco(a.id)?.canciones } }) { nav.ir(Pantalla.Disco(a.id)) }
}

@Composable
fun TarjetaLista(l: ListaEnLinea, modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val ambito = rememberCoroutineScope()
    Tarjeta(l.miniatura, l.titulo, l.autor, modifier, icono = Iconos.ColaMusica, alReproducir = { ambito.reproducirDe(app) { app.catalogo.cancionesDeLista(l.id) } }) { nav.ir(Pantalla.ListaYouTube(l)) }
}

/** Pide unas canciones y las pone a sonar; si no hay o falla, lo dice. */
fun kotlinx.coroutines.CoroutineScope.reproducirDe(app: Contenedor, pedir: suspend () -> List<Cancion>?) {
    launch {
        val c = try { withContext(Dispatchers.IO) { pedir() } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
        if (c.isNullOrEmpty()) app.avisar("No se pudo cargar") else app.mando.reproducir(c)
    }
}
