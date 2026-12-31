package dev.arranque.musica.tube

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import dev.arranque.musica.presentation.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.presentation.FilaDeslizante
import dev.arranque.musica.domain.GeneroEnLinea
import dev.arranque.musica.domain.ListaEnLinea
import dev.arranque.musica.domain.SeccionListas
import dev.arranque.musica.enlinea.YouTubeMusic
import dev.arranque.musica.presentation.Animacion
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Manrope
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.bucle
import dev.arranque.musica.presentation.conInferior
import dev.arranque.musica.presentation.ms
import dev.arranque.musica.presentation.esPrisma
import dev.arranque.musica.presentation.spec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Géneros y momentos de YouTube Music y las páginas ya pedidas, mientras la app está abierta. Cada tarjeta que aparece pide
 * su página para su foto, unas pocas a la vez. La lista y qué foto lleva cada uno se guardan de una vez para otra: Explorar
 * sale entero al abrirlo y lo nuevo se mira por detrás.
 */
object GenerosEnLinea {
    @Volatile var guardados: List<GeneroEnLinea>? = null
        private set
    private val paginas = ConcurrentHashMap<String, List<SeccionListas>>()
    private val turno = Semaphore(6)
    /** La foto de cada género la última vez, por [clave]. */
    private val fotos = ConcurrentHashMap<String, String>()
    private var archivo: java.io.File? = null
    @Volatile private var alDia = false

    fun iniciar(contexto: android.content.Context) {
        if (archivo != null) return
        val f = java.io.File(contexto.applicationContext.cacheDir, "generos.json").also { archivo = it }
        try {
            if (!f.isFile) return
            val o = org.json.JSONObject(f.readText())
            // Las listas de cada género van cambiando: a la semana, fotos nuevas.
            val vieja = System.currentTimeMillis() - o.getLong("cuando") > 7 * 24 * 3_600_000L
            val l = o.getJSONArray("generos")
            guardados = List(l.length()) { i ->
                val g = l.getJSONObject(i)
                fun texto(k: String) = if (g.isNull(k)) null else g.getString(k)
                GeneroEnLinea(g.getString("id"), texto("params"), g.getString("titulo"), if (g.isNull("color")) null else g.getLong("color"), texto("grupo")).also { x -> if (!vieja) texto("foto")?.let { fotos[clave(x)] = it } }
            }.ifEmpty { null }
            if (!vieja) desde = o.getLong("cuando")
        } catch (_: java.io.IOException) {
        } catch (_: org.json.JSONException) {
        }
    }

    private var desde = 0L

    @Synchronized
    private fun guardar() {
        val f = archivo ?: return
        val l = org.json.JSONArray()
        for (g in guardados.orEmpty()) l.put(
            org.json.JSONObject().put("id", g.id).putOpt("params", g.params).put("titulo", g.titulo).putOpt("color", g.color).putOpt("grupo", g.grupo).putOpt("foto", fotos[clave(g)]),
        )
        if (desde == 0L) desde = System.currentTimeMillis()
        try { f.writeText(org.json.JSONObject().put("cuando", desde).put("generos", l).toString()) } catch (_: java.io.IOException) {}
    }

    /** Tarjetas que ya hicieron su entrada: al volver a verlas (o a Explorar) salen quietas. */
    val vistas: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Todos los géneros comparten id (la página de categoría): los distingue `params`. */
    fun clave(g: GeneroEnLinea) = "${g.id}|${g.params.orEmpty()}"

    suspend fun obtener(): List<GeneroEnLinea> {
        guardados?.let { if (alDia) return it }
        val g = try { withContext(Dispatchers.IO) { YouTubeMusic.generos() } } catch (e: CancellationException) { throw e } catch (e: Exception) { return guardados ?: throw e }
        if (g.isEmpty()) return guardados ?: g
        alDia = true
        if (g != guardados) { guardados = g; withContext(Dispatchers.IO) { guardar() } }
        return g
    }

    fun paginaEnMemoria(g: GeneroEnLinea): List<SeccionListas>? = paginas[clave(g)]

    suspend fun pagina(g: GeneroEnLinea): List<SeccionListas> {
        paginas[clave(g)]?.let { return it }
        return turno.withPermit {
            paginas[clave(g)] ?: withContext(Dispatchers.IO) { YouTubeMusic.paginaGenero(g.id, g.params) }.also { paginas[clave(g)] = it }
        }
    }

    /** La foto de la tarjeta: la portada de la primera lista de su página. */
    suspend fun portada(g: GeneroEnLinea): String? = fotos[clave(g)]
        ?: pagina(g).firstNotNullOfOrNull { s -> s.listas.firstNotNullOfOrNull { it.miniatura } }?.also { fotos[clave(g)] = it; withContext(Dispatchers.IO) { guardar() } }
}

/**
 * Desde dónde crece la página de un género al abrirla: el centro de la tarjeta pulsada, en fracción de la ventana.
 * Lo lee la transición de la navegación.
 */
object OrigenZoom {
    var origen: TransformOrigin = TransformOrigin.Center
        private set

    fun desde(centro: Offset, ancho: Int, alto: Int) {
        if (ancho <= 0 || alto <= 0) return
        origen = TransformOrigin((centro.x / ancho).coerceIn(0f, 1f), (centro.y / alto).coerceIn(0f, 1f))
    }
}

/** Gama de respaldo para los géneros que llegan sin color: vivos, como los de Apple Music. */
private val gama = listOf(
    0xFFE8344E, 0xFFF0537A, 0xFFE9B10A, 0xFF1DB866, 0xFF2D7FF9, 0xFF8E5CF6, 0xFFF06A35, 0xFF14B8A6, 0xFFD946EF, 0xFF6366F1,
)

/**
 * El color de un género: el del catálogo, avivado si es apagado u oscuro. Sin él, o si es gris (avivar un gris lo
 * vuelve rojo, porque no tiene tono), uno de la gama según su nombre.
 */
fun colorGenero(g: GeneroEnLinea): Color {
    val hsv = FloatArray(3)
    g.color?.let { android.graphics.Color.colorToHSV((it or 0xFF000000L).toInt(), hsv) }
    if (g.color == null || hsv[1] < 0.15f) android.graphics.Color.colorToHSV(gama[Math.floorMod(g.titulo.hashCode(), gama.size)].toInt(), hsv)
    // Intensos y algo oscuros, como en Apple Music: los pastel del catálogo se ven lechosos en las tarjetas.
    hsv[1] = hsv[1].coerceIn(0.6f, 0.9f)
    hsv[2] = hsv[2].coerceIn(0.55f, 0.86f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/**
 * Filtro bicolor: la foto pasa a grises y luego las sombras toman `oscuro` y las luces `claro`. Es el aspecto de las
 * tarjetas de géneros de Apple Music (fotos teñidas del color de la tarjeta).
 */
private fun filtroBicolor(oscuro: Color, claro: Color): ColorFilter {
    fun fila(o: Float, c: Float) = floatArrayOf((c - o) * 0.299f, (c - o) * 0.587f, (c - o) * 0.114f, 0f, o * 255f)
    return ColorFilter.colorMatrix(
        ColorMatrix(fila(oscuro.red, claro.red) + fila(oscuro.green, claro.green) + fila(oscuro.blue, claro.blue) + floatArrayOf(0f, 0f, 0f, 1f, 0f)),
    )
}

private fun sombraDe(c: Color) = lerp(c, Color.Black, 0.5f)
private fun luzDe(c: Color) = lerp(c, Color.White, 0.14f)

/** Fotos de las tarjetas, por género. Pequeñas (360 px): una tarjeta ocupa media pantalla de ancho como mucho. */
private val fotosGenero = LruCache<String, Bitmap>(80)

/** La foto bicolor de un género; null mientras llega, si no hay o con ahorro de datos (entonces, solo el color). */
@Composable
private fun rememberFotoGenero(g: GeneroEnLinea): Pair<Bitmap?, Boolean> {
    val clave = GenerosEnLinea.clave(g)
    val inicial = remember(clave) { fotosGenero.get(clave) }
    val ahorro = AjustesTube.ahorroDatos
    val foto by produceState(inicial, clave, ahorro) {
        if (value != null || ahorro) return@produceState
        value = try {
            GenerosEnLinea.portada(g)?.let { url -> withContext(Dispatchers.IO) { MiniaturasEnLinea.cargarUrl(url, 360) } }?.also { fotosGenero.put(clave, it) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
    return foto to (foto != null && foto === inicial)
}

@Composable
private fun FotoBicolor(foto: Bitmap, inmediata: Boolean, color: Color, modifier: Modifier) {
    val imagen = remember(foto) { foto.asImageBitmap() }
    val filtro = remember(color) { filtroBicolor(sombraDe(color), luzDe(color)) }
    val a = remember(foto) { Animatable(if (inmediata || !Animacion.PORTADAS.activa) 1f else 0f) }
    LaunchedEffect(foto) { if (a.value < 1f) a.animateTo(1f, tween(ms(260))) }
    // Algo ampliada (fuera la insignia de la esquina) y recortada por el tercio de arriba, donde suelen ir las caras:
    // el texto de las portadas va casi siempre abajo o en el centro.
    Image(
        imagen, null, modifier.graphicsLayer { alpha = a.value; scaleX = 1.16f; scaleY = 1.16f },
        alignment = androidx.compose.ui.BiasAlignment(0f, -0.3f), contentScale = ContentScale.Crop, colorFilter = filtro,
    )
}

/**
 * Pulsación de las tarjetas: se hunden un poco con un muelle y vuelven al soltar, sin la onda de Material. Respeta
 * Ajustes → Animaciones («Tarjetas»).
 */
@Composable
fun Modifier.pulsacionTarjeta(descripcion: String? = null, alMantener: (() -> Unit)? = null, alPulsar: () -> Unit): Modifier {
    val fuente = remember { MutableInteractionSource() }
    val pulsada by fuente.collectIsPressedAsState()
    val escala by animateFloatAsState(
        if (pulsada) 0.95f else 1f,
        Animacion.TARJETAS.spec(spring(dampingRatio = 0.55f, stiffness = 600f)), label = "pulsacion",
    )
    return graphicsLayer { scaleX = escala; scaleY = escala }
        .combinedClickable(fuente, indication = null, role = Role.Button, onClickLabel = descripcion, onLongClick = alMantener, onClick = alPulsar)
}

/**
 * Tarjeta de un género, como las de Apple Music: su color, la foto teñida de ese color, un velo abajo y el nombre en
 * blanco en la esquina. La primera vez aparece escalonada (según `indice`).
 */
@Composable
fun TarjetaGenero(g: GeneroEnLinea, indice: Int, modifier: Modifier = Modifier, alPulsar: (GeneroEnLinea) -> Unit) {
    val clave = GenerosEnLinea.clave(g)
    val color = remember(g) { colorGenero(g) }
    val (foto, inmediata) = rememberFotoGenero(g)
    val forma = RoundedCornerShape(10.dp)
    val vista = LocalView.current
    var centro by remember { mutableStateOf(Offset.Zero) }

    // Entrada: solo las primeras de la rejilla y una vez por sesión; al desplazarse, las demás salen ya quietas.
    val anima = Animacion.TARJETAS.activa && clave !in GenerosEnLinea.vistas && indice < 12
    // Prisma: el color de cada género, rebajado con el gris del estilo para que la rejilla no se coma la pantalla.
    val tono = if (esPrisma) androidx.compose.ui.graphics.lerp(color, Color(0xFF5A5F66), 0.3f) else color
    val entrada = remember(clave) { Animatable(if (anima) 0f else 1f) }
    LaunchedEffect(clave) {
        if (entrada.value < 1f) {
            delay(ms(40 * indice).toLong())
            entrada.animateTo(1f, tween(ms(420), easing = FastOutSlowInEasing))
        }
        GenerosEnLinea.vistas += clave
    }

    Box(
        modifier
            .graphicsLayer {
                val e = entrada.value
                alpha = e
                translationY = (1f - e) * 18.dp.toPx()
            }
            .onGloballyPositioned { centro = it.boundsInWindow().center }
            .pulsacionTarjeta(g.titulo) {
                OrigenZoom.desde(centro, vista.width, vista.height)
                alPulsar(g)
            }
            .aspectRatio(1.7f)
            .clip(forma)
            .background(tono),
    ) {
        if (foto != null) FotoBicolor(foto, inmediata, tono, Modifier.fillMaxSize())
        if (esPrisma) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.2f)))
        else Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to sombraDe(color).copy(alpha = 0.7f))))
        Box(Modifier.fillMaxSize().border(0.5.dp, Color.White.copy(alpha = 0.14f), forma))
        Text(
            g.titulo, Modifier.align(Alignment.BottomStart).padding(start = if (esPrisma) 16.dp else 10.dp, end = if (esPrisma) 16.dp else 10.dp, bottom = 8.dp),
            color = Color.White, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Los géneros en rejilla dentro de una LazyColumn, por grupos («Estados de ánimo y momentos», «Géneros»). Cada fila es
 * un elemento: solo se componen las que se ven.
 */
fun LazyListScope.generosEnRejilla(generos: List<GeneroEnLinea>, columnas: Int, alPulsar: (GeneroEnLinea) -> Unit) {
    var indice = 0
    generos.groupBy { it.grupo.orEmpty() }.forEach { (grupo, lista) ->
        item(key = "gen-cab-$grupo", contentType = "gen-cab") {
            Text(
                grupo.ifBlank { "Géneros y momentos" }, Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 10.dp),
                fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope,
            )
        }
        lista.chunked(columnas).forEachIndexed { f, fila ->
            val base = indice
            indice += fila.size
            item(key = "gen-$grupo-$f", contentType = "gen-fila") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    fila.forEachIndexed { i, g -> TarjetaGenero(g, base + i, Modifier.weight(1f), alPulsar) }
                    repeat(columnas - fila.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Los géneros de YouTube Music: los guardados al momento; si no hay, se piden. Vacío sin red o si fallan. */
@Composable
fun rememberGeneros(): List<GeneroEnLinea> {
    val permitido = rememberYouTubePermitido()
    val lista by produceState(GenerosEnLinea.guardados.orEmpty(), permitido) {
        if (!permitido) return@produceState
        value = try { GenerosEnLinea.obtener() } catch (e: CancellationException) { throw e } catch (_: Exception) { value }
    }
    return lista
}

// ---------- Página de un género ----------

/**
 * Página de un género, como en Apple Music: el nombre en grande, un carrusel con la primera fila (tarjetas anchas con
 * su etiqueta y título encima) y después las demás filas de listas. La barra de arriba enseña el nombre al desplazarse.
 * Si la tarjeta ya pidió la página, sale al instante; si no, huecos que laten mientras llega (en vez de una rueda).
 */
@Composable
fun PaginaGenero(g: GeneroEnLinea, alAtras: () -> Unit, abrirLista: (ListaEnLinea) -> Unit) {
    var reintento by remember { mutableIntStateOf(0) }
    var fallo by remember { mutableStateOf(false) }
    val secciones by produceState(GenerosEnLinea.paginaEnMemoria(g), g, reintento) {
        if (value != null) return@produceState
        fallo = false
        value = try {
            GenerosEnLinea.pagina(g)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            fallo = true
            null
        }
    }
    val lista = rememberLazyListState()
    val plegada by remember { derivedStateOf { lista.firstVisibleItemIndex > 0 || lista.firstVisibleItemScrollOffset > 90 } }

    Box(Modifier.fillMaxSize().background(Paleta.Lienzo)) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), state = lista, contentPadding = conInferior(PaddingValues(top = 60.dp, bottom = 16.dp))) {
            item(key = "titulo") {
                Text(
                    g.titulo, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, letterSpacing = (-0.5).sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            val s = secciones
            when {
                s == null && fallo -> item(key = "fallo") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("No se pudo cargar «${g.titulo}» de YouTube Music. ¿Hay conexión?", Modifier.weight(1f), color = Paleta.TextoSec, fontSize = 14.sp)
                        TextButton({ reintento++ }) { Text("Reintentar") }
                    }
                }
                s == null -> item(key = "cargando") { FilasEsperando() }
                s.isEmpty() -> item(key = "vacio") {
                    Text("YouTube Music no tiene listas para «${g.titulo}».", Modifier.padding(16.dp), color = Paleta.TextoSec, fontSize = 14.sp)
                }
                else -> s.forEachIndexed { n, sec ->
                    if (n == 0) item(key = "destacadas", contentType = "destacadas") { Destacadas(sec, abrirLista) }
                    else item(key = "sec-$n", contentType = "fila-listas") {
                        Column {
                            if (sec.titulo.isNotBlank()) Text(
                                sec.titulo, Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 10.dp),
                                fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope,
                            )
                            FilaDeslizante(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(sec.listas, key = { it.id }) { l -> TarjetaListaEnLinea(l) { abrirLista(l) } }
                            }
                        }
                    }
                }
            }
        }
        BarraGenero(g.titulo, plegada, alAtras)
    }
}

/**
 * La primera fila de un género, a lo grande: tarjetas casi del ancho de la pantalla que encajan al soltar, con la
 * etiqueta (la fila), el título y el autor encima de la portada, y la siguiente asomando por el borde.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Destacadas(sec: SeccionListas, abrirLista: (ListaEnLinea) -> Unit) {
    val ancho = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp - 48.dp).coerceAtMost(420.dp)
    val fila = rememberLazyListState()
    FilaDeslizante(
        state = fila, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        flingBehavior = androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior(fila, androidx.compose.foundation.gestures.snapping.SnapPosition.Start),
    ) {
        items(sec.listas.take(12), key = { it.id }) { l ->
            Column(Modifier.width(ancho).pulsacionTarjeta(l.titulo) { abrirLista(l) }) {
                if (sec.titulo.isNotBlank()) Text(sec.titulo.uppercase(), color = Paleta.TextoSec, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp, maxLines = 1)
                Text(l.titulo, fontSize = 17.sp, lineHeight = 21.sp, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(l.autor, color = Paleta.TextoSec, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                PortadaAncha(l.miniatura, Modifier.fillMaxWidth().aspectRatio(1.35f).clip(RoundedCornerShape(12.dp)))
            }
        }
    }
}

/** Portadas anchas del carrusel (la cuadrada de la lista, recortada). */
private val portadasAnchas = LruCache<String, Bitmap>(12)

@Composable
private fun PortadaAncha(url: String?, modifier: Modifier) {
    val inicial = remember(url) { url?.let { portadasAnchas.get(it) } }
    val foto by produceState(inicial, url) {
        if (value != null || url == null) return@produceState
        value = withContext(Dispatchers.IO) { runCatching { MiniaturasEnLinea.cargarUrl(url, 720) }.getOrNull() }?.also { portadasAnchas.put(url, it) }
    }
    Box(modifier.background(Paleta.Elevada)) {
        foto?.let { dev.arranque.musica.presentation.ImagenQueAparece(it, it === inicial, null, Modifier.fillMaxSize()) }
    }
}

/** Tarjeta de una lista de YouTube Music: portada cuadrada, título y autor. */
@Composable
fun TarjetaListaEnLinea(l: ListaEnLinea, alPulsar: () -> Unit) {
    Column(Modifier.width(148.dp).pulsacionTarjeta(l.titulo, alPulsar = alPulsar)) {
        val m = l.miniatura
        if (m != null) ImagenEnLinea(m, 148.dp, RoundedCornerShape(14.dp), null)
        else Box(Modifier.size(148.dp).clip(RoundedCornerShape(14.dp)).background(Paleta.Elevada), contentAlignment = Alignment.Center) {
            Icon(Iconos.ColaMusica, null, tint = Paleta.TextoSec)
        }
        Spacer(Modifier.height(6.dp))
        Text(l.titulo, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, fontFamily = Manrope, fontSize = 14.sp, lineHeight = 18.sp)
        if (l.autor.isNotBlank()) Text(l.autor, fontSize = 12.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Mientras llega la página: dos filas de huecos que laten, con la forma de lo que va a salir. */
@Composable
private fun FilasEsperando() {
    val latido by rememberInfiniteTransition(label = "esperando").bucle(0.45f, 0.9f, 800, "latido", modo = RepeatMode.Reverse, reposo = 0.7f)
    Column(Modifier.graphicsLayer { alpha = latido }) {
        repeat(2) {
            Box(Modifier.padding(start = 16.dp, top = 22.dp, bottom = 12.dp).size(160.dp, 22.dp).clip(RoundedCornerShape(6.dp)).background(Paleta.Superficie))
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(3) { Box(Modifier.size(148.dp).clip(RoundedCornerShape(14.dp)).background(Paleta.Superficie)) }
            }
        }
    }
}

/** Barra de la página del género: atrás siempre; el nombre y el fondo se funden al plegarse la cabecera. */
@Composable
private fun BarraGenero(titulo: String, plegada: Boolean, alAtras: () -> Unit) {
    val p by animateFloatAsState(if (plegada) 1f else 0f, Animacion.TARJETAS.spec(tween(ms(180))), label = "barra-genero")
    Row(
        Modifier.fillMaxWidth().background(Paleta.Lienzo.copy(alpha = 0.94f * p)).statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(Paleta.Superficie.copy(alpha = 0.8f)).clickable(role = Role.Button, onClickLabel = "Atrás", onClick = alAtras), contentAlignment = Alignment.Center) {
            Icon(Iconos.Atras, "Atrás", tint = Paleta.Texto)
        }
        Text(
            titulo, Modifier.weight(1f).padding(horizontal = 12.dp).graphicsLayer { alpha = p; translationY = (1f - p) * 6.dp.toPx() },
            fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFamily = Manrope, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(44.dp))
    }
}
