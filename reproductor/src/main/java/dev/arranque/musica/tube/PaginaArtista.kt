package dev.arranque.musica.tube

import dev.arranque.musica.presentation.FilaDeslizante
import dev.arranque.musica.presentation.arrastrarConRaton
import dev.arranque.musica.domain.albumConocido
import android.content.Intent
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import dev.arranque.musica.presentation.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.AlbumEnLinea
import dev.arranque.musica.domain.ArtistaEnLinea
import dev.arranque.musica.domain.ArtistaResumen
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.CoincidenciasEnLinea
import dev.arranque.musica.domain.DiscoEnLinea
import dev.arranque.musica.domain.Discografia
import dev.arranque.musica.domain.EnlaceEnLinea
import dev.arranque.musica.domain.ModoSeguir
import dev.arranque.musica.domain.NombresMusica
import dev.arranque.musica.domain.UriEnLinea
import dev.arranque.musica.enlinea.YouTubeMusic
import dev.arranque.musica.presentation.ImagenQueAparece
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Manrope
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.Portada
import dev.arranque.musica.presentation.ReproductorViewModel
import dev.arranque.musica.presentation.conInferior
import dev.arranque.musica.presentation.esPrisma
import dev.arranque.musica.presentation.mezclar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** Lo que se sabe de un artista en YouTube Music mientras la app está abierta (también «no existe»). Los fallos no. */
object ArtistasEnLinea {
    private class Guardado(val artista: ArtistaEnLinea?)
    private val guardados = ConcurrentHashMap<String, Guardado>()

    private fun clave(nombre: String) = NombresMusica.normalizar(nombre)

    /** Lo ya pedido: `Pair(true, artista)` si está en memoria (artista null = no lo hay), `Pair(false, null)` si no. */
    fun enMemoria(nombre: String): Pair<Boolean, ArtistaEnLinea?> =
        guardados[clave(nombre)]?.let { true to it.artista } ?: (false to null)

    suspend fun obtener(nombre: String): ArtistaEnLinea? {
        guardados[clave(nombre)]?.let { return it.artista }
        val a = withContext(Dispatchers.IO) { YouTubeMusic.artista(nombre) }
        guardados[clave(nombre)] = Guardado(a)
        return a
    }
}

/**
 * Las canciones populares de cada artista (las cien de «Ver todo»), por id de lista, mientras la app está abierta. Son
 * lo que mezcla «Aleatorio»: con solo las cinco de la página, al acabarse entraba la radio y volvían a sonar sus éxitos.
 */
object TodasDelArtista {
    private val guardadas = ConcurrentHashMap<String, List<Cancion>>()

    fun enMemoria(lista: String?): List<Cancion>? = lista?.let { guardadas[it] }

    suspend fun obtener(lista: String): List<Cancion> {
        guardadas[lista]?.let { return it }
        return withContext(Dispatchers.IO) { YouTubeMusic.cancionesDeLista(lista) }.also { if (it.isNotEmpty()) guardadas[lista] = it }
    }
}

/**
 * Discos ya pedidos (tipo, pistas y canciones) mientras la app está abierta. El mapa es estado de Compose: las tarjetas
 * se completan solas («2026 · 8 pistas») cuando llega su disco.
 */
object DiscosEnLinea {
    val vistos = mutableStateMapOf<String, DiscoEnLinea>()

    /** Lo pide si aún no se tiene. Desde el hilo principal (el mapa es de Compose). */
    suspend fun obtener(id: String): DiscoEnLinea? {
        vistos[id]?.let { return it }
        val d = withContext(Dispatchers.IO) { YouTubeMusic.disco(id) } ?: return null
        vistos[id] = d
        return d
    }
}

/** Estado de la parte de YouTube Music de la página de un artista. */
sealed interface CargaArtista {
    data object Cargando : CargaArtista
    data class Listo(val artista: ArtistaEnLinea) : CargaArtista
    /** YouTube Music no tiene un artista con ese nombre. */
    data object NoEncontrado : CargaArtista
    data object Fallo : CargaArtista
    /** «Solo con Wi-Fi» y la red es de datos móviles: no se pide. */
    data object SinRed : CargaArtista
}

private fun enMemoria(nombre: String): CargaArtista? {
    val (hay, a) = ArtistasEnLinea.enMemoria(nombre)
    return when { !hay -> null; a == null -> CargaArtista.NoEncontrado; else -> CargaArtista.Listo(a) }
}

/** Lo ya guardado sale al momento, sin pasar por «cargando»; `reintento` lo vuelve a pedir tras un fallo. */
@Composable
private fun rememberArtistaEnLinea(nombre: String, reintento: Int): CargaArtista {
    val inicial = remember(nombre) { enMemoria(nombre) ?: CargaArtista.Cargando }
    val estado by produceState(inicial, nombre, reintento) {
        enMemoria(nombre)?.let { value = it; return@produceState }
        value = CargaArtista.Cargando
        value = try {
            ArtistasEnLinea.obtener(nombre)?.let { CargaArtista.Listo(it) } ?: CargaArtista.NoEncontrado
        } catch (e: CancellationException) {
            throw e
        } catch (_: dev.arranque.musica.domain.RedNoPermitida) {
            CargaArtista.SinRed
        } catch (_: Exception) {
            CargaArtista.Fallo
        }
    }
    return estado
}

/** Una canción de «Populares»: la de YouTube o, si ya la tienes, la de tu biblioteca (con el icono de carpeta). */
private class Popular(val cancion: Cancion, val enBiblioteca: Boolean)

/**
 * Página de un artista: cabecera con su foto a lo ancho, su último lanzamiento, «Populares» (las tuyas, de tu biblioteca),
 * lo que tienes de él, sus discos por secciones y artistas parecidos. Lo local se ve al momento; lo de YouTube llega
 * después. «Reproducir» y «Aleatorio» juntan las dos partes en una sola cola. La estrella sigue al artista.
 */
@Composable
fun PaginaArtista(
    nombre: String,
    locales: List<Cancion>,
    rep: ReproductorViewModel,
    alMenu: (Cancion) -> Unit,
    explorar: (String) -> Unit,
    alAtras: () -> Unit,
    abrirDisco: (AlbumEnLinea) -> Unit,
    abrirMas: (String, EnlaceEnLinea) -> Unit,
    abrirArtista: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val ambito = rememberCoroutineScope()
    var reintento by remember { mutableIntStateOf(0) }
    // «Solo con Wi-Fi» con datos móviles: solo lo de la biblioteca.
    val permitido = rememberYouTubePermitido()
    val carga = if (permitido) rememberArtistaEnLinea(nombre, reintento) else CargaArtista.SinRed
    val artista = (carga as? CargaArtista.Listo)?.artista
    val populares = remember(locales, artista) {
        artista?.populares.orEmpty().map { yt ->
            locales.firstOrNull { CoincidenciasEnLinea.mismaCancion(it, yt) }?.let { Popular(it, true) } ?: Popular(yt, false)
        }.distinctBy { it.cancion.id }
    }
    // Sin la misma canción dos veces (tu copia y la de YouTube, o dos archivos de la misma): se queda la primera.
    val cola = remember(locales, populares) {
        val ya = populares.map { it.cancion.id }.toSet()
        CoincidenciasEnLinea.sinRepetir(populares.map { it.cancion } + locales.filter { it.id !in ya })
    }
    // Las cien populares del artista para «Aleatorio»: se piden al abrir la página (con ahorro de datos, al pulsarlo).
    val ahorro = AjustesTube.ahorroDatos
    val todas by produceState(TodasDelArtista.enMemoria(artista?.todas), artista?.todas, ahorro) {
        val id = artista?.todas
        if (value != null || id == null || ahorro) return@produceState
        value = try { TodasDelArtista.obtener(id) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
    }
    fun aleatorio(extra: List<Cancion>?) {
        // Las tuyas y las populares primero: si una está repetida en las cien, se queda tu versión.
        val todasMezcladas = CoincidenciasEnLinea.sinRepetir(cola + extra.orEmpty())
        if (todasMezcladas.isNotEmpty()) rep.reproducir(mezclar(todasMezcladas), 0)
    }
    val seguidos by ArtistasSeguidos.lista.collectAsState()
    val modo = remember(seguidos, artista) { ArtistasSeguidos.modoDe(artista?.id, nombre) }
    val actual by rep.actualId.collectAsState()

    val lista = rememberLazyListState()
    val horizontal = LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val altoCabecera = if (horizontal) 320.dp else 460.dp
    // La barra se rellena (y enseña el nombre) cuando la cabecera ya no se ve.
    val plegada by remember { derivedStateOf { lista.firstVisibleItemIndex > 0 || lista.firstVisibleItemScrollOffset > 600 } }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = lista, contentPadding = conInferior(PaddingValues(bottom = 16.dp))) {
            item(key = "cabecera") {
                Cabecera(
                    nombre, artista, locales.firstOrNull(), altoCabecera, modo,
                    alAleatorio = {
                        val id = artista?.todas
                        if (todas != null || id == null) aleatorio(todas)
                        // Aún no han llegado (o hay ahorro de datos): se esperan un poco; si tardan, con lo que hay.
                        else ambito.launch {
                            aleatorio(kotlinx.coroutines.withTimeoutOrNull(4_000) { runCatching { TodasDelArtista.obtener(id) }.getOrNull() })
                        }
                    },
                    alReproducir = { if (cola.isNotEmpty()) rep.reproducir(cola, 0) },
                    alSeguir = { m -> artista?.let { ArtistasSeguidos.fijar(it, m) } },
                )
            }
            when (carga) {
                CargaArtista.Cargando -> item(key = "yt-cargando") {
                    Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) {
                        CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp)
                    }
                }
                CargaArtista.Fallo -> item(key = "yt-fallo") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("No se pudo cargar de YouTube Music. ¿Hay conexión?", Modifier.weight(1f), color = Paleta.TextoSec, fontSize = 14.sp)
                        TextButton({ reintento++ }) { Text("Reintentar") }
                    }
                }
                CargaArtista.SinRed -> item(key = "yt-sin-red") {
                    Text("Sin Wi-Fi: lo de YouTube Music se verá al conectarte a una red Wi-Fi.", Modifier.padding(16.dp), color = Paleta.TextoSec, fontSize = 13.sp)
                }
                CargaArtista.NoEncontrado -> item(key = "yt-buscar") { EnlaceBuscar(nombre) { explorar(nombre) } }
                is CargaArtista.Listo -> Discografia.ultimoLanzamiento(carga.artista.secciones)?.let { ultimo ->
                    item(key = "ultimo") {
                        UltimoLanzamiento(ultimo, { abrirDisco(ultimo) }) {
                            ambito.launch { DiscosEnLinea.obtener(ultimo.id)?.canciones?.takeIf { it.isNotEmpty() }?.let { rep.reproducir(it, 0) } }
                        }
                    }
                }
            }
            if (populares.isNotEmpty()) {
                item(key = "cab-populares") { Titulo("Populares") }
                item(key = "populares") {
                    Paginado(populares, actual, { it.cancion }, { it.enBiblioteca }, { i -> rep.reproducir(populares.map { it.cancion }, i) }, alMenu)
                }
            }
            if (locales.isNotEmpty()) {
                item(key = "cab-biblioteca") { Titulo("En tu biblioteca (${locales.size})") }
                item(key = "biblioteca") { Paginado(locales, actual, { it }, { true }, { i -> rep.reproducir(locales, i) }, alMenu) }
            }
            artista?.let { a ->
                a.secciones.forEachIndexed { n, s ->
                    item(key = "disc-$n") {
                        Column {
                            val enlace = s.mas
                            Titulo(if (enlace == null) "${s.titulo} (${s.albumes.size})" else s.titulo, flecha = enlace != null) {
                                enlace?.let { abrirMas(s.titulo, it) }
                            }
                            FilaDeslizante(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                items(s.albumes, key = { it.id }, contentType = { "disco" }) { d -> TarjetaDisco(d) { abrirDisco(d) } }
                            }
                        }
                    }
                }
                if (a.similares.isNotEmpty()) item(key = "similares") {
                    Column {
                        Titulo("Artistas parecidos")
                        FilaDeslizante(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            items(a.similares, key = { it.id }, contentType = { "artista" }) { r -> TarjetaArtista(r) { abrirArtista(r.nombre) } }
                        }
                    }
                }
            }
        }
        BarraFlotante(
            nombre, plegada, alAtras,
            alCompartir = artista?.let { a ->
                {
                    val texto = "${a.nombre}\nhttps://music.youtube.com/channel/${a.id}"
                    runCatching {
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto), null)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                    Unit
                }
            },
            opciones = buildList {
                if (cola.isNotEmpty()) add("Añadir todo a la cola" to { cola.forEach { rep.alCola(it, false) } })
                populares.firstOrNull { UriEnLinea.videoId(it.cancion.uri) != null }?.let { p ->
                    add("Radio de $nombre" to {
                        ambito.launch {
                            val id = UriEnLinea.videoId(p.cancion.uri) ?: return@launch
                            val radio = try { withContext(Dispatchers.IO) { YouTubeMusic.radio(id) } } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
                            rep.reproducir(listOf(p.cancion) + radio, 0)
                        }
                        Unit
                    })
                }
                add("Buscar en YouTube Music" to { explorar(nombre) })
            },
        )
    }
}

/** Foto a lo ancho que se funde con el fondo, el nombre, los oyentes y los botones (aleatorio, reproducir, seguir). */
@Composable
private fun Cabecera(
    nombre: String,
    artista: ArtistaEnLinea?,
    primeraLocal: Cancion?,
    alto: Dp,
    modo: ModoSeguir?,
    alAleatorio: () -> Unit,
    alReproducir: () -> Unit,
    alSeguir: (ModoSeguir?) -> Unit,
) {
    Box(Modifier.fillMaxWidth().height(alto)) {
        val banner = artista?.banner
        val foto = artista?.foto
        when {
            banner != null -> ImagenLlena(banner, true)
            foto != null -> ImagenLlena(foto, false)
            primeraLocal != null -> Portada(primeraLocal.uri, alto, Modifier.fillMaxWidth(), lado = 800, esquina = 0.dp)
            else -> Box(Modifier.fillMaxSize().then(if (esPrisma) Modifier.background(Paleta.Elevada) else Modifier.background(Brush.verticalGradient(listOf(Paleta.Primario.copy(alpha = 0.5f), Paleta.Lienzo)))))
        }
        // Arriba, sombra para que se lean la hora y los botones; abajo, la foto se funde con el fondo.
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.45f), 0.25f to Color.Transparent)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Paleta.Lienzo)))
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                nombre, color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope,
                maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, lineHeight = 46.sp,
            )
            artista?.oyentes?.let { Text(it, color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp) }
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                BotonRedondo(Iconos.Aleatorio, "Aleatorio", 54.dp, Paleta.Superficie.copy(alpha = 0.85f), Paleta.Texto, alAleatorio)
                BotonRedondo(Iconos.Reproducir, "Reproducir", 78.dp, Paleta.Primario, Paleta.SobrePrimario, alReproducir)
                Box {
                    var menu by remember { mutableStateOf(false) }
                    BotonRedondo(
                        when (modo) { ModoSeguir.FAN -> IconosTube.Campana; ModoSeguir.SEGUIDOR -> IconosTube.EstrellaLlena; null -> IconosTube.Estrella },
                        when (modo) { ModoSeguir.FAN -> "Eres fan"; ModoSeguir.SEGUIDOR -> "Siguiendo"; null -> "Seguir" },
                        54.dp, Paleta.Superficie.copy(alpha = 0.85f), if (modo != null) Paleta.Primario else Paleta.Texto,
                        activo = artista != null,
                    ) { menu = true }
                    dev.arranque.musica.presentation.Menu(menu, { menu = false }) {
                        OpcionSeguir("Seguir", "Lo suyo sale antes en las búsquedas y en Explorar", modo == ModoSeguir.SEGUIDOR) { menu = false; alSeguir(ModoSeguir.SEGUIDOR) }
                        OpcionSeguir("Modo fan", "Además, te avisa cuando saque un disco o una canción", modo == ModoSeguir.FAN) { menu = false; alSeguir(ModoSeguir.FAN) }
                        if (modo != null) OpcionSeguir("Dejar de seguir", null, false) { menu = false; alSeguir(null) }
                    }
                }
            }
            if (modo != null) {
                Spacer(Modifier.height(8.dp))
                Text(if (modo == ModoSeguir.FAN) "Eres fan · te avisará de sus novedades" else "Siguiendo", color = Paleta.Primario, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun OpcionSeguir(titulo: String, detalle: String?, elegida: Boolean, alPulsar: () -> Unit) {
    DropdownMenuItem(
        text = {
            Column {
                Text(titulo, fontWeight = if (elegida) FontWeight.Bold else FontWeight.Normal, color = if (elegida) Paleta.Primario else Paleta.Texto)
                detalle?.let { Text(it, fontSize = 12.sp, color = Paleta.TextoSec) }
            }
        },
        trailingIcon = if (elegida) ({ Icon(Iconos.Check, null, tint = Paleta.Primario) }) else null,
        onClick = alPulsar,
    )
}

@Composable
private fun BotonRedondo(icono: ImageVector, descripcion: String, lado: Dp, fondo: Color, tinte: Color, alPulsar: () -> Unit) =
    BotonRedondo(icono, descripcion, lado, fondo, tinte, activo = true, alPulsar)

@Composable
private fun BotonRedondo(icono: ImageVector, descripcion: String, lado: Dp, fondo: Color, tinte: Color, activo: Boolean, alPulsar: () -> Unit) {
    Box(
        Modifier.size(lado).clip(CircleShape).background(fondo).clickable(enabled = activo, onClick = alPulsar).alpha(if (activo) 1f else 0.5f),
        contentAlignment = Alignment.Center,
    ) { Icon(icono, descripcion, Modifier.size(lado * 0.46f), tint = tinte) }
}

/** Barra encima de la cabecera: atrás a la izquierda y, a la derecha, compartir y más opciones. Se rellena al bajar. */
@Composable
private fun BarraFlotante(nombre: String, plegada: Boolean, alAtras: () -> Unit, alCompartir: (() -> Unit)?, opciones: List<Pair<String, () -> Unit>>) {
    val fondo = if (plegada) Paleta.Lienzo else Color.Transparent
    Row(Modifier.fillMaxWidth().background(fondo).statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(Paleta.Superficie.copy(alpha = 0.8f)).clickable(onClick = alAtras), contentAlignment = Alignment.Center) {
            Icon(Iconos.Atras, "Atrás", tint = Paleta.Texto)
        }
        Text(
            nombre, Modifier.weight(1f).padding(horizontal = 12.dp).alpha(if (plegada) 1f else 0f),
            fontSize = 19.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Row(Modifier.clip(RoundedCornerShape(50)).background(Paleta.Superficie.copy(alpha = 0.8f)), verticalAlignment = Alignment.CenterVertically) {
            if (alCompartir != null) IconButton(onClick = alCompartir) { Icon(Iconos.Compartir, "Compartir", tint = Paleta.Texto) }
            Box {
                var menu by remember { mutableStateOf(false) }
                IconButton(onClick = { menu = true }) { Icon(IconosTube.MasOpciones, "Más opciones", tint = Paleta.Texto) }
                dev.arranque.musica.presentation.Menu(menu, { menu = false }) {
                    opciones.forEach { (texto, accion) -> DropdownMenuItem(text = { Text(texto) }, onClick = { menu = false; accion() }) }
                }
            }
        }
    }
}

/** Tarjeta del disco más reciente: portada, «Último lanzamiento», título, «EP · 2026 · 5 pistas» y reproducirlo. */
@Composable
private fun UltimoLanzamiento(a: AlbumEnLinea, alAbrir: () -> Unit, alReproducir: () -> Unit) {
    val disco = DiscosEnLinea.vistos[a.id]
    androidx.compose.runtime.LaunchedEffect(a.id) { try { DiscosEnLinea.obtener(a.id) } catch (e: CancellationException) { throw e } catch (_: Exception) {} }
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Paleta.Superficie)
            .clickable(onClick = alAbrir).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PortadaDisco(a.miniatura, 96.dp, RoundedCornerShape(12.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Último lanzamiento", color = Paleta.TextoSec, fontSize = 13.sp)
            Text(a.titulo, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(Discografia.detalle(disco?.tipo, a.anio, disco?.canciones?.size), color = Paleta.TextoSec, fontSize = 13.sp)
        }
        Spacer(Modifier.width(8.dp))
        BotonRedondo(Iconos.Reproducir, "Reproducir ${a.titulo}", 48.dp, Paleta.Primario.copy(alpha = 0.18f), Paleta.Primario, alReproducir)
    }
}

/** Canciones en páginas de cinco que se pasan de lado, con los puntos debajo. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun <T> Paginado(
    elementos: List<T>,
    actual: String?,
    cancion: (T) -> Cancion,
    enBiblioteca: (T) -> Boolean,
    alPulsar: (Int) -> Unit,
    alMenu: (Cancion) -> Unit,
) {
    val paginas = remember(elementos) { Discografia.paginas(elementos) }
    val estado = rememberPagerState { paginas.size }
    Column {
        HorizontalPager(estado, Modifier.fillMaxWidth().arrastrarConRaton(estado) { estado.animateScrollToPage(estado.currentPage) }, verticalAlignment = Alignment.Top) { p ->
            Column {
                paginas[p].forEachIndexed { i, e ->
                    val c = cancion(e)
                    FilaPopular(c, CopiasLocales.suena(c, actual), enBiblioteca(e), { alPulsar(p * Discografia.POR_PAGINA + i) }) { alMenu(c) }
                }
            }
        }
        if (paginas.size > 1) Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.Center) {
            repeat(paginas.size) { i ->
                Box(Modifier.padding(horizontal = 4.dp).size(8.dp).clip(CircleShape).background(if (i == estado.currentPage) Paleta.Primario else Paleta.Borde))
            }
        }
    }
}

@Composable
private fun FilaPopular(c: Cancion, sonando: Boolean, enBiblioteca: Boolean, alPulsar: () -> Unit, alMenu: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = alPulsar).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Portada(c.uri, 56.dp, esquina = 8.dp, lado = 200)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(c.titulo, color = if (sonando) Paleta.Primario else Paleta.Texto, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Carpeta: ya la tienes en tu biblioteca (suena tu archivo, no el de YouTube).
                if (enBiblioteca) {
                    Icon(Iconos.Carpeta, "En tu biblioteca", Modifier.size(16.dp), tint = Paleta.Secundario)
                    Spacer(Modifier.width(6.dp))
                }
                c.albumConocido?.let { Text(it, color = Paleta.TextoSec, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
        IconButton(onClick = alMenu) { Icon(IconosTube.MasOpciones, "Opciones de ${c.titulo}", tint = Paleta.TextoSec) }
    }
}

@Composable
private fun Titulo(texto: String, flecha: Boolean = false, alPulsar: (() -> Unit)? = null) {
    Row(
        Modifier.then(if (alPulsar != null && flecha) Modifier.clickable(onClick = alPulsar) else Modifier).padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(texto, fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope)
        if (flecha) {
            Spacer(Modifier.width(8.dp))
            Icon(IconosTube.Flecha, "Ver todo", Modifier.size(22.dp), tint = Paleta.TextoSec)
        }
    }
}

/** Disco en una fila o rejilla: portada con su tipo encima, título y «2026 · 8 pistas» (cuando se sabe). */
@Composable
fun TarjetaDisco(a: AlbumEnLinea, ancho: Dp = 160.dp, alPulsar: () -> Unit) {
    val disco = DiscosEnLinea.vistos[a.id]
    // Tipo y pistas solo vienen en la página del disco: se piden al aparecer la tarjeta (no con ahorro de datos).
    if (!AjustesTube.ahorroDatos) androidx.compose.runtime.LaunchedEffect(a.id) {
        try { DiscosEnLinea.obtener(a.id) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
    }
    Column(Modifier.width(ancho).pulsacionTarjeta(a.titulo, alPulsar = alPulsar).padding(bottom = 6.dp)) {
        Box {
            PortadaDisco(a.miniatura, ancho, RoundedCornerShape(12.dp))
            Discografia.tipo(disco?.tipo)?.takeIf { it != "Álbum" }?.let { t ->
                Text(
                    t, Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.6f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(a.titulo, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 19.sp)
        Text(Discografia.detalle(null, a.anio, disco?.canciones?.size), color = Paleta.TextoSec, fontSize = 13.sp)
    }
}

@Composable
private fun TarjetaArtista(r: ArtistaResumen, alPulsar: () -> Unit) {
    Column(Modifier.width(120.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = alPulsar).padding(bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val f = r.foto
        if (f != null) ImagenEnLinea(f, 120.dp, CircleShape, "Foto de ${r.nombre}")
        else Box(Modifier.size(120.dp).clip(CircleShape).background(Paleta.Elevada), contentAlignment = Alignment.Center) {
            Text(r.nombre.take(1).uppercase(), fontSize = 40.sp, fontWeight = FontWeight.Bold, color = Paleta.Secundario)
        }
        Spacer(Modifier.height(8.dp))
        Text(r.nombre, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun PortadaDisco(url: String?, lado: Dp, forma: Shape) {
    if (url != null) ImagenEnLinea(url, lado, forma, null)
    else Box(Modifier.size(lado).clip(forma).background(Paleta.Elevada), contentAlignment = Alignment.Center) { Icon(Iconos.Disco, null, tint = Paleta.TextoSec) }
}

@Composable
private fun EnlaceBuscar(nombre: String, alPulsar: () -> Unit) {
    Row(
        Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paleta.Superficie).clickable(onClick = alPulsar).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(IconosTube.Explorar, null, tint = Paleta.Secundario)
        Spacer(Modifier.width(12.dp))
        Text("Buscar «$nombre» en YouTube Music", Modifier.weight(1f))
        Icon(Iconos.Siguiente, null, tint = Paleta.TextoSec)
    }
}

/** Imágenes de YouTube Music ya descargadas (portadas de discos, fotos de artistas, banners), por URL y tamaño. */
private val imagenes = LruCache<String, Bitmap>(if (dev.arranque.musica.tele.Tele.enPc) 160 else 48)

/** Imagen https cuadrada de `tamano`, descargada la primera vez y guardada en memoria. */
@Composable
fun ImagenEnLinea(url: String, tamano: Dp, forma: Shape, descripcion: String?) {
    val lado = 400
    val clave = "$lado|$url"
    val inicial = remember(clave) { imagenes.get(clave) }
    // Con `key`, al cambiar de imagen se empieza de cero: si no, se quedaba la anterior para siempre.
    val bmp by androidx.compose.runtime.key(clave) { produceState(inicial, clave) {
        // Si no llega (red lenta o cortada un momento), se intenta otra vez al rato en lugar de quedarse vacía.
        for (espera in longArrayOf(0L, 3_000L, 10_000L)) {
            if (value != null) break
            if (espera > 0) kotlinx.coroutines.delay(espera)
            value = withContext(Dispatchers.IO) { MiniaturasEnLinea.cargarUrl(url, lado) }?.also { imagenes.put(clave, it) }
        }
    } }
    Box(Modifier.size(tamano).clip(forma).background(Paleta.Elevada), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) ImagenQueAparece(b, b === inicial, descripcion, Modifier.fillMaxSize())
    }
}

/** Imagen que llena su caja (la cabecera del artista): el banner apaisado o, si no hay, la foto cuadrada. */
@Composable
internal fun ImagenLlena(url: String, esBanner: Boolean) {
    val clave = "llena|$url"
    val inicial = remember(clave) { imagenes.get(clave) }
    // Con `key`, al cambiar de imagen se empieza de cero: si no, se quedaba la anterior para siempre.
    val bmp by androidx.compose.runtime.key(clave) { produceState(inicial, clave) {
        if (value == null) value = withContext(Dispatchers.IO) {
            if (esBanner) MiniaturasEnLinea.cargarBanner(url, 1440) else MiniaturasEnLinea.cargarUrl(url, 900)
        }?.also { imagenes.put(clave, it) }
    } }
    Box(Modifier.fillMaxSize().background(Paleta.Elevada)) {
        bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

/** La imagen apaisada de `url` tal cual (sin recortar a cuadrado), de la memoria o descargada; null si no llega. */
internal suspend fun imagenApaisada(url: String): Bitmap? {
    val clave = "llena|$url"
    imagenes.get(clave)?.let { return it }
    return withContext(Dispatchers.IO) { MiniaturasEnLinea.cargarBanner(url, 1440) }?.also { imagenes.put(clave, it) }
}
