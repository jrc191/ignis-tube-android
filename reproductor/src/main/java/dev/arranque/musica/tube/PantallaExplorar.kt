package dev.arranque.musica.tube

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import dev.arranque.musica.presentation.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.presentation.FilaDeslizante
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.presentation.CampoTexto
import dev.arranque.musica.presentation.EstadoVacio
import dev.arranque.musica.presentation.IconoDeEstilo
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.conInferior
import dev.arranque.musica.presentation.esCristal
import dev.arranque.musica.presentation.esEscena
import dev.arranque.musica.presentation.esPrisma
import dev.arranque.musica.presentation.fundirBordes
import dev.arranque.musica.presentation.vidrio
import dev.chrisbanes.haze.hazeSource

/** Iconos propios de Ignis Tube (los de Ignis están en Tema.kt; aquí para no tocar ese fichero al traer cambios). */
object IconosTube {
    private fun icono(nombre: String, ruta: String): IconoDeEstilo = IconoDeEstilo(ImageVector.Builder(nombre, 24.dp, 24.dp, 24f, 24f).apply {
        addPath(PathParser().parsePathString(ruta).toNodes(), fill = SolidColor(Color.Black))
    }.build())

    val Estrella by icono(
        "star-border",
        "M22 9.24l-7.19-.62L12 2 9.19 8.63 2 9.24l5.46 4.73L5.82 21 12 17.27 18.18 21l-1.63-7.03L22 9.24zM12 15.4l-3.76 2.27 1-4.28-3.32-2.88 4.38-.38L12 6.1l1.71 4.04 4.38.38-3.32 2.88 1 4.28L12 15.4z",
    )
    val EstrellaLlena by icono("star", "M12 17.27L18.18 21l-1.64-7.03L22 9.24l-7.19-.61L12 2 9.19 8.63 2 9.24l5.46 4.73L5.82 21z")
    val Campana by icono(
        "notifications-active",
        "M7.58 4.08L6.15 2.65C3.75 4.48 2.17 7.3 2.03 10.5h2c.15-2.65 1.51-4.97 3.55-6.42zm12.39 6.42h2c-.15-3.2-1.73-6.02-4.12-7.85l-1.42 1.43c2.02 1.45 3.39 3.77 3.54 6.42zM18 11c0-3.07-1.64-5.64-4.5-6.32V4c0-.83-.67-1.5-1.5-1.5s-1.5.67-1.5 1.5v.68C7.63 5.36 6 7.92 6 11v5l-2 2v1h16v-1l-2-2v-5zm-6 11c.14 0 .27-.01.4-.04.65-.14 1.18-.58 1.44-1.18.1-.24.15-.5.15-.78h-4c.01 1.1.9 2 2.01 2z",
    )
    val MasOpciones by icono(
        "more-horiz",
        "M6 10c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm12 0c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm-6 0c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z",
    )
    val Tele by icono("tv", "M21 3H3c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h5v2h8v-2h5c1.1 0 1.99-.9 1.99-2L23 5c0-1.1-.9-2-2-2zm0 14H3V5h18v12z")
    val Pc by icono("computer", "M20 18c1.1 0 1.99-.9 1.99-2L22 6c0-1.1-.9-2-2-2H4c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2H0v2h24v-2h-4zM4 6h16v10H4V6z")
    val Movil by icono("smartphone", "M17 1.01L7 1c-1.1 0-2 .9-2 2v18c0 1.1.9 2 2 2h10c1.1 0 2-.9 2-2V3c0-1.1-.9-1.99-2-1.99zM17 19H7V5h10v14z")
    val Flecha by icono("arrow-forward", "M12 4l-1.41 1.41L16.17 11H4v2h12.17l-5.58 5.59L12 20l8-8z")
    val Radio by icono(
        "radio",
        "M3.24 6.15C2.51 6.43 2 7.17 2 8v12c0 1.1.89 2 2 2h16c1.11 0 2-.9 2-2V8c0-1.11-.89-2-2-2H8.3l8.26-3.34L15.88 1 3.24 6.15zM7 20c-1.66 0-3-1.34-3-3s1.34-3 3-3 3 1.34 3 3-1.34 3-3 3zm13-8h-2v-2h-2v2H4V8h16v4z",
    )

    /** Brújula de Material («explore»). */
    val Explorar by IconoDeEstilo(ImageVector.Builder("explorar", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            PathParser().parsePathString(
                "M12 10.9c-.61 0-1.1.49-1.1 1.1s.49 1.1 1.1 1.1c.61 0 1.1-.49 1.1-1.1s-.49-1.1-1.1-1.1zM12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 " +
                    "10-4.48 10-10S17.52 2 12 2zm2.19 12.19L6 18l3.81-8.19L18 6l-3.81 8.19z",
            ).toNodes(),
            fill = SolidColor(Color.Black),
        )
    }.build())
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
    abrirArtista: (String) -> Unit,
    abrirDisco: (dev.arranque.musica.domain.AlbumEnLinea) -> Unit,
    abrirGenero: (dev.arranque.musica.domain.GeneroEnLinea) -> Unit = {},
    /** Vive fuera, como `consulta`: al volver de un artista o un disco, la lista sigue por donde iba. */
    estadoLista: LazyListState = rememberLazyListState(),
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
    val foco = LocalFocusManager.current
    // Buscado algo, el teclado se va y el campo suelta el foco (si no, Android lo vuelve a sacar). Tocar el campo lo trae.
    // En la tele no se suelta el foco: con el mando siempre tiene que haber algo enfocado (si no, el siguiente botón
    // del mando lo devolvía al buscador o a la barra lateral y no se podía bajar a los resultados).
    val tele = dev.arranque.musica.tele.Tele.activa
    fun soltarTeclado() { if (!tele) foco.clearFocus(); teclado?.hide() }
    val estado = rememberBusquedaEnLinea(consulta, reintento)
    val seguidos by ArtistasSeguidos.lista.collectAsState()
    val novedades = rememberNovedades(seguidos)
    // Sugerencias solo mientras se escribe: elegir una, una reciente o pulsar «buscar» las esconde.
    var sugerir by remember { mutableStateOf(false) }
    val sugerencias = rememberSugerencias(consulta, sugerir).filterNot { it.equals(consulta.trim(), ignoreCase = true) }
    fun elegir(q: String) { sugerir = false; alCambiar(q); recientes.anotar(q); soltarTeclado() }
    // Al deslizar los resultados también se va: ya se está mirando lo encontrado. Con el campo vacío (las búsquedas
    // recientes a la vista) solo se esconde el teclado: soltar el foco cambiaría la lista bajo el dedo.
    val consultaActual by androidx.compose.runtime.rememberUpdatedState(consulta)
    // En la tele la lista se mueve sola al bajar con el mando: no tiene que tocar ni el teclado ni el foco.
    if (!tele) LaunchedEffect(estadoLista) {
        snapshotFlow { estadoLista.isScrollInProgress }.collect { if (it) { if (consultaActual.isBlank()) teclado?.hide() else soltarTeclado() } }
    }
    val verArtista: (String) -> Unit = { soltarTeclado(); abrirArtista(it) }
    val verDisco: (dev.arranque.musica.domain.AlbumEnLinea) -> Unit = { soltarTeclado(); abrirDisco(it) }
    val generos = rememberGeneros()
    // Como en Apple Music: con el campo tocado y vacío, las búsquedas recientes; si no, artistas, novedades y géneros.
    var enfocado by remember { mutableStateOf(false) }
    // En la tele, el teclado de Escena y Material ocupa media pantalla: caben menos géneros por fila.
    val columnas = if (tele && !esCristal) (if (esEscena) 3 else 2) else (LocalConfiguration.current.screenWidthDp / 190).coerceIn(2, 5)
    // El buscador flota sobre la lista: lo de debajo pasa por detrás y se desvanece bajo él.
    // Desde el acceso «Buscar» (o Ctrl + F en el PC) se empieza a escribir sin tocar el campo.
    val focoCampo = remember { androidx.compose.ui.focus.FocusRequester() }
    val enfocar by Aperturas.enfocarBuscador.collectAsState()
    if (!tele) LaunchedEffect(enfocar) {
        if (!enfocar) return@LaunchedEffect
        repeat(3) { androidx.compose.runtime.withFrameNanos { } }
        if (runCatching { focoCampo.requestFocus() }.isSuccess) teclado?.show()
        Aperturas.enfocarBuscador.value = false
    }
    val densidad = LocalDensity.current
    var altoCampo by remember { mutableStateOf(74.dp) }

    // Ignis Tube TV: un buscador para el mando (dictado y teclado en pantalla), sin campo de texto: el teclado de Android
    // tapaba media pantalla y con el mando costaba. Va a la izquierda o, en Cristal, arriba.
    val focoResultados = remember { androidx.compose.ui.focus.FocusRequester() }
    var irAResultados by remember { mutableStateOf(false) }
    // Al elegir una búsqueda o dictarla, el foco va a los resultados en cuanto llegan.
    LaunchedEffect(estado, irAResultados) {
        if (!irAResultados || estado !is BusquedaEnLinea.Lista) return@LaunchedEffect
        androidx.compose.runtime.withFrameNanos { }
        androidx.compose.runtime.withFrameNanos { }
        runCatching { focoResultados.requestFocus() }
        irAResultados = false
    }
    fun elegirEnTele(q: String) { elegir(q); irAResultados = true }
    val dictado = if (tele) dev.arranque.musica.tele.rememberDictado({ sugerir = false; alCambiar(it) }, ::elegirEnTele) else null
    val buscador: @Composable (Modifier) -> Unit = { m ->
        dev.arranque.musica.tele.BuscadorTele(consulta, { sugerir = true; alCambiar(it) }, recientes.lista.toList(), ::elegirEnTele, dictado, m)
    }
    Column(Modifier.fillMaxSize()) {
    if (tele && esCristal) buscador(Modifier)
    Row(Modifier.fillMaxWidth().weight(1f)) {
    if (tele && !esCristal) buscador(Modifier.width(if (esEscena) 400.dp else 460.dp).fillMaxHeight())
    Box(Modifier.weight(1f).fillMaxHeight().padding(horizontal = if (tele && esCristal) 12.dp else 0.dp)) {
        // Prisma: el buscador es de cristal y la lista pasa por detrás.
        val flota = esPrisma && !tele
        val fuente = dev.chrisbanes.haze.rememberHazeState()
        LazyColumn(Modifier.fillMaxSize().then(if (flota) Modifier.hazeSource(fuente).fundirBordes(altoCampo, 0.dp) else Modifier).then(if (tele) Modifier.focusRequester(focoResultados).focusGroup() else Modifier), state = estadoLista, contentPadding = conInferior(PaddingValues(top = if (tele) 28.dp else altoCampo - 4.dp, bottom = 16.dp))) {
            // En la tele, las sugerencias en una línea y sin el lápiz: un solo botón por cada una.
            if (tele && sugerencias.isNotEmpty()) item(key = "sugerencias-tele") {
                FilaDeslizante(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(sugerencias, key = { it }) { q -> dev.arranque.musica.tele.PildoraTele(q, icono = Iconos.Buscar) { elegirEnTele(q) } }
                }
            }
            if (!tele) items(sugerencias, key = { "s-$it" }, contentType = { "sugerencia" }) { q ->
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
                // En la tele, pasar por el campo con el mando no cambia lo de debajo (se movería todo a cada paso).
                val soloRecientes = enfocado && !tele
                val conGeneros = generos.isNotEmpty() && !soloRecientes
                if (!soloRecientes) tusArtistas(seguidos, novedades, verArtista, verDisco)
                if (conGeneros) generosEnRejilla(generos, columnas) { soltarTeclado(); abrirGenero(it) }
                else if (recientes.lista.isEmpty()) item(key = "ayuda") {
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
                    items(recientes.lista.toList(), key = { "r-$it" }, contentType = { "reciente" }) { q ->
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
                reproducir = { l, i -> recientes.anotar(consulta); soltarTeclado(); reproducir(l, i) },
                reintentar = { reintento++ },
                alMenu = alMenu,
                cabecera = false,
                abrirArtista = verArtista,
                abrirDisco = verDisco,
            )
        }
        if (!tele) Box(
            Modifier.fillMaxWidth()
                .then(if (flota) Modifier else Modifier.background(Brush.verticalGradient(0f to Paleta.Lienzo, 0.72f to Paleta.Lienzo, 1f to Color.Transparent)))
                .onSizeChanged { altoCampo = with(densidad) { it.height.toDp() } }
                .padding(bottom = 10.dp),
        ) {
            androidx.compose.runtime.CompositionLocalProvider(dev.arranque.musica.presentation.LocalVidrio provides if (flota) fuente else dev.arranque.musica.presentation.LocalVidrio.current) { CampoTexto(
                consulta, { sugerir = true; alCambiar(it) },
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = if (flota) 8.dp else 4.dp).then(if (flota) Modifier.vidrio(androidx.compose.foundation.shape.CircleShape) else Modifier).focusRequester(focoCampo).onFocusChanged { enfocado = it.hasFocus }, singleLine = true,
                placeholder = { Text("Buscar en YouTube Music", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Iconos.Buscar, null, tint = Paleta.TextoSec) },
                trailingIcon = { if (consulta.isNotEmpty()) IconButton(onClick = { alCambiar("") }) { Icon(Iconos.Cerrar, "Borrar texto") } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    sugerir = false; recientes.anotar(consulta); soltarTeclado()
                }),
                shape = if (esCristal) RoundedCornerShape(50) else RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = if (flota) Color.Transparent else Paleta.Superficie, unfocusedContainerColor = if (flota) Color.Transparent else Paleta.Superficie,
                    unfocusedBorderColor = if (esCristal || esEscena) Color.Transparent else Paleta.Borde,
                    focusedBorderColor = if (esCristal) Color.Transparent else Paleta.Primario,
                ),
            ) }
        }
    }
    }
    }
}

/**
 * Añade a `salida` el último lanzamiento de `a`. Una colaboración puede ser la novedad de dos artistas que sigues: una
 * sola tarjeta con los dos nombres (repetirla daría dos claves iguales en la LazyRow y la app se cerraría).
 */
private fun anotarNovedad(salida: MutableList<Pair<String, dev.arranque.musica.domain.AlbumEnLinea>>, a: dev.arranque.musica.domain.ArtistaEnLinea) {
    val disco = dev.arranque.musica.domain.Discografia.ultimoLanzamiento(a.secciones) ?: return
    val i = salida.indexOfFirst { it.second.id == disco.id }
    if (i >= 0) salida[i] = "${salida[i].first} · ${a.nombre}" to salida[i].second else salida += a.nombre to disco
}

/**
 * El último lanzamiento de cada artista que sigues (como mucho 12), del más nuevo al más viejo. Vacío mientras carga.
 * Los artistas ya pedidos salen desde el primer fotograma: al volver a Explorar las novedades no parpadean.
 */
@Composable
internal fun rememberNovedades(seguidos: List<dev.arranque.musica.domain.ArtistaSeguido>): List<Pair<String, dev.arranque.musica.domain.AlbumEnLinea>> {
    val yaPedidas = remember {
        val salida = mutableListOf<Pair<String, dev.arranque.musica.domain.AlbumEnLinea>>()
        for (s in seguidos.take(12)) ArtistasEnLinea.enMemoria(s.nombre).second?.let { anotarNovedad(salida, it) }
        salida.sortedByDescending { it.second.anio ?: 0 }
    }
    val lista by androidx.compose.runtime.produceState(yaPedidas, seguidos.map { it.id }) {
        val salida = mutableListOf<Pair<String, dev.arranque.musica.domain.AlbumEnLinea>>()
        for (s in seguidos.take(12)) {
            val a = try { ArtistasEnLinea.obtener(s.nombre) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null } ?: continue
            anotarNovedad(salida, a)
            // Se enseñan según llegan, sin quitar antes las que ya se veían desde la memoria.
            if (salida.size >= value.size) value = salida.sortedByDescending { it.second.anio ?: 0 }
        }
        value = salida.sortedByDescending { it.second.anio ?: 0 }
    }
    return lista
}

/** Explorar sin búsqueda: los artistas que sigues y sus novedades. */
private fun androidx.compose.foundation.lazy.LazyListScope.tusArtistas(
    seguidos: List<dev.arranque.musica.domain.ArtistaSeguido>,
    novedades: List<Pair<String, dev.arranque.musica.domain.AlbumEnLinea>>,
    abrirArtista: (String) -> Unit,
    abrirDisco: (dev.arranque.musica.domain.AlbumEnLinea) -> Unit,
) {
    if (seguidos.isEmpty()) return
    item(key = "cab-seguidos") {
        Text("TUS ARTISTAS", Modifier.padding(start = 16.dp, top = 4.dp, bottom = 8.dp), color = Paleta.TextoSec, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
    item(key = "seguidos") {
        FilaDeslizante(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(seguidos, key = { it.id }, contentType = { "seguido" }) { s ->
                Column(Modifier.width(88.dp).clickable { abrirArtista(s.nombre) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    val f = s.foto
                    if (f != null) ImagenEnLinea(f, 80.dp, androidx.compose.foundation.shape.CircleShape, s.nombre)
                    else Box(Modifier.size(80.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Paleta.Elevada), contentAlignment = Alignment.Center) {
                        Text(s.nombre.take(1).uppercase(), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Paleta.Secundario)
                    }
                    Text(s.nombre, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                    if (s.modo == dev.arranque.musica.domain.ModoSeguir.FAN) Text("Fan", color = Paleta.Primario, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
    if (novedades.isNotEmpty()) {
        item(key = "cab-novedades") {
            Text("NOVEDADES DE TUS ARTISTAS", Modifier.padding(start = 16.dp, top = 18.dp, bottom = 8.dp), color = Paleta.TextoSec, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        item(key = "novedades") {
            FilaDeslizante(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(novedades, key = { it.second.id }, contentType = { "novedad" }) { (quienes, a) ->
                    // Todos los artistas del disco en cuanto llega su ficha (la tarjeta la pide); mientras, los que sigues.
                    val artistas = DiscosEnLinea.vistos[a.id]?.artista?.takeIf { it.isNotBlank() }
                        ?.let { dev.arranque.musica.domain.Artistas.separar(it).joinToString(" · ") } ?: quienes
                    Column {
                        TarjetaDisco(a, 150.dp) { abrirDisco(a) }
                        Text(artistas, Modifier.width(150.dp), color = Paleta.TextoSec, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
    item(key = "fin-seguidos") { Spacer(Modifier.size(12.dp)) }
}
