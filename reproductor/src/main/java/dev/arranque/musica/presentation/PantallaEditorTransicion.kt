@file:OptIn(kotlinx.coroutines.FlowPreview::class)

package dev.arranque.musica.presentation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.AnalisisCancion
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.Carril
import dev.arranque.musica.domain.CarrilMezcla
import dev.arranque.musica.domain.CurvasMezcla
import dev.arranque.musica.domain.EstiloTransicion
import dev.arranque.musica.domain.FormaDeOnda
import dev.arranque.musica.domain.PresetCarril
import dev.arranque.musica.domain.PuntoCurva
import dev.arranque.musica.domain.Transicion
import dev.arranque.musica.domain.formatearTiempo
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlin.math.abs
import kotlin.math.roundToInt

/** Tramos que se leen de cada canción para dibujar sus ondas: el final de la que se va y el principio de la que entra. */
private const val TRAMO_SALE_MS = 100_000L
private const val TRAMO_ENTRA_MS = 100_000L

/** Tramo (desde, duración) del final de la canción que sale cuya onda se dibuja en el editor. */
private fun tramoOndaSale(c: Cancion): Pair<Long, Long> =
    (c.duracionMs - TRAMO_SALE_MS).coerceAtLeast(0L).let { it to (c.duracionMs - it).coerceAtLeast(1000L) }

/** Tramo (desde, duración) del principio de la canción que entra. */
private fun tramoOndaEntra(c: Cancion): Pair<Long, Long> = 0L to minOf(TRAMO_ENTRA_MS, c.duracionMs).coerceAtLeast(1000L)

/**
 * Prepara, una a una y sin prisa, las ondas de todas las transiciones de la mezcla (el final de cada canción y el
 * principio de la siguiente), para que al abrir una transición se vean al momento. Quedan guardadas en el móvil.
 */
suspend fun precalcularOndas(orden: List<Cancion>, rep: ReproductorViewModel) {
    for (i in 0 until orden.size - 1) {
        val de = orden[i]; val a = orden[i + 1]
        tramoOndaSale(de).let { (d, n) -> rep.ondaPorBandas(de, d, n, ONDA_POR_SEGUNDO) }
        tramoOndaEntra(a).let { (d, n) -> rep.ondaPorBandas(a, d, n, ONDA_POR_SEGUNDO) }
    }
}
/** Trozos de onda por segundo (resolución de lo leído; lo que se pinta depende del ancho). */
private const val ONDA_POR_SEGUNDO = 25

// Colores del editor, como los de Spotify: ondas por bandas y una línea por carril.
private val ColorGraves = Color(0xFF2E4FD6)
private val ColorMedios = Color(0xFFC97B32)
private val ColorAgudos = Color(0xFFF4E8D2)
private val ColorCabezal = Color(0xFF1ED760)
private fun Carril.color(): Color = when (this) {
    Carril.VOLUMEN -> Color(0xFF4FC3F7)
    Carril.GRAVES -> Color(0xFFFFD54F)
    Carril.FILTRO -> Color(0xFFF48FB1)
}

/**
 * Editor de una transición a pantalla completa, como el de Spotify: arriba la canción que se va y abajo la que entra,
 * con sus ondas por bandas (graves, medios, agudos) y la caja de la mezcla. Las ondas se arrastran para elegir dónde se
 * mezclan; las líneas de colores son los carriles (volumen, graves, filtro) y con «Personalizar» se editan con puntos.
 */
@Composable
fun PantallaEditorTransicion(de: Cancion, a: Cancion, rep: ReproductorViewModel, alTerminar: () -> Unit) {
    // Primero se lee lo guardado (null = automática) para empezar el editor con ello.
    val cargada by produceState<Pair<Boolean, Transicion?>>(false to null, de.id, a.id) { value = true to rep.transicionEntre(de.id, a.id) }
    if (!cargada.first) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Paleta.Primario) }
        return
    }
    EditorTransicion(de, a, cargada.second, rep, alTerminar)
}

/** Lo último que se ha dibujado, para los gestos (que se crean una vez y no ven la recomposición). */
private class EstadoLinea {
    var n = 0L
    var desdeMs = 0L
    var anchoMs = 1L
    var curvas: CurvasMezcla = EstiloTransicion.FUNDIDO.curvas()
    var editando: Carril? = null
    var inicioSale = 0L
    var entradaEntra = 0L
    var rangoSalida = 0L..0L
    var rangoEntrada = 0L..0L
    /** Las funciones de la última composición (las de la primera verían una automática vieja). */
    var tocar: () -> Unit = {}
    var conCurvas: (CurvasMezcla) -> Unit = {}
}

@Composable
private fun EditorTransicion(de: Cancion, a: Cancion, guardada: Transicion?, rep: ReproductorViewModel, alTerminar: () -> Unit) {
    val audio by rep.audio.collectAsState()
    val preescucha by rep.preescucha.collectAsState()
    val datosDe by produceState<AnalisisCancion?>(null, de.id) { value = rep.analisisDe(de.id) }
    val datosA by produceState<AnalisisCancion?>(null, a.id) { value = rep.analisisDe(a.id) }
    val vozDe by produceState<dev.arranque.musica.domain.Voces?>(null, de.id) { value = rep.vocesDe(de) }
    val vozA by produceState<dev.arranque.musica.domain.Voces?>(null, a.id) { value = rep.vocesDe(a) }
    val porDefectoMs = (audio.fundidoSeg.takeIf { it > 0 } ?: 8) * 1000L

    var auto by remember { mutableStateOf(guardada == null) }
    var estilo by remember { mutableStateOf(guardada?.estilo ?: EstiloTransicion.FUNDIDO) }
    var duracionMs by remember { mutableLongStateOf(guardada?.solapeMs?.takeIf { it > 0 } ?: guardada?.duracionMs ?: porDefectoMs) }
    var salida by remember { mutableStateOf(guardada?.salidaMs) }
    var entrada by remember { mutableStateOf(guardada?.entradaMs) }
    var curvas by remember { mutableStateOf(guardada?.curvasEfectivas() ?: EstiloTransicion.FUNDIDO.curvas()) }
    var editando by remember { mutableStateOf<Carril?>(null) }
    var eligiendo by remember { mutableStateOf<Carril?>(null) }

    // Lo que se guarda (null = automática, la de Ajustes) y lo que se dibuja y se escucha (también para la automática).
    val propuesta: Transicion? = if (auto) null else Transicion(
        estilo, (duracionMs / 1000).toInt().coerceIn(Transicion.MIN_SEG, Transicion.MAX_SEG), salida, entrada, duracionMs,
        curvas.takeIf { estilo == EstiloTransicion.PERSONALIZADA },
    )
    // La automática de las mezclas (por tempo y tonalidad); sin análisis, el fundido de Ajustes.
    val automatica = remember(datosDe, datosA, audio.igualarTempo, vozDe, vozA) {
        dev.arranque.musica.domain.TransicionAutomatica.elegir(datosDe, datosA, de.duracionMs, audio.igualarTempo, vozDe, vozA)
    }
    val vista = propuesta ?: automatica?.transicion ?: Transicion(EstiloTransicion.FUNDIDO, porDefectoMs.toInt() / 1000, duracionMs = porDefectoMs)
    val curvasVista = vista.curvasEfectivas()

    /** Cualquier cambio deja de ser la automática, partiendo de lo que hacía (estilo, duración, punto de salida y curvas). */
    fun tocar() {
        if (!auto) return
        auto = false
        estilo = vista.estilo
        duracionMs = vista.duracionMs ?: porDefectoMs
        if (salida == null) salida = vista.salidaMs
        if (entrada == null) entrada = vista.entradaMs
        curvas = curvasVista
    }
    /** Curvas nuevas: si coinciden con un estilo, ese estilo; si no, personalizada. */
    fun conCurvas(nuevas: CurvasMezcla) {
        tocar()
        curvas = nuevas
        estilo = EstiloTransicion.entries.firstOrNull { it.esPreset && it != EstiloTransicion.CORTE && it.curvas() == nuevas } ?: EstiloTransicion.PERSONALIZADA
    }

    // Se guarda solo, como en Spotify: un momento después de cada cambio y, si queda algo pendiente, al salir (también
    // con la flecha o el gesto de atrás).
    var ultimaGuardada by remember { mutableStateOf(guardada) }
    val propuestaActual by rememberUpdatedState(propuesta)
    LaunchedEffect(Unit) {
        snapshotFlow { propuestaActual }.drop(1).debounce(400).collect { p ->
            if (p != ultimaGuardada) { rep.guardarTransicionMezcla(de.id, a.id, p); ultimaGuardada = p }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            rep.detenerPreescucha()
            if (propuestaActual != ultimaGuardada) rep.guardarTransicionMezcla(de.id, a.id, propuestaActual)
        }
    }
    /** Vuelve a como estaba al abrir el editor (y lo guarda así). */
    fun deshacer() {
        auto = guardada == null
        estilo = guardada?.estilo ?: EstiloTransicion.FUNDIDO
        duracionMs = guardada?.solapeMs?.takeIf { it > 0 } ?: guardada?.duracionMs ?: porDefectoMs
        salida = guardada?.salidaMs
        entrada = guardada?.entradaMs
        curvas = guardada?.curvasEfectivas() ?: EstiloTransicion.FUNDIDO.curvas()
        editando = null
    }
    // Lo que suena en la preescucha deja de valer si se cambia algo.
    LaunchedEffect(propuesta) { rep.detenerPreescucha() }

    val n = vista.solapeMs
    val inicioSale = vista.inicioEn(de.duracionMs)
    val entradaEntra = vista.entradaEn(a.duracionMs)
    val tramoSale = remember(de.id) { tramoOndaSale(de) }
    val tramoEntra = remember(a.id) { tramoOndaEntra(a) }
    val ondaSale by produceState(rep.ondaYaHecha(de, tramoSale.first, tramoSale.second, ONDA_POR_SEGUNDO), de.id) {
        value = rep.ondaPorBandas(de, tramoSale.first, tramoSale.second, ONDA_POR_SEGUNDO)
    }
    val ondaEntra by produceState(rep.ondaYaHecha(a, tramoEntra.first, tramoEntra.second, ONDA_POR_SEGUNDO), a.id) {
        value = rep.ondaPorBandas(a, tramoEntra.first, tramoEntra.second, ONDA_POR_SEGUNDO)
    }
    val rangoSalida = tramoSale.first..(de.duracionMs - n).coerceAtLeast(tramoSale.first)
    val rangoEntrada = 0L..(minOf(tramoEntra.second, a.duracionMs) - n - 1000L).coerceAtLeast(0L)
    // Ventana visible: la mezcla con un margen a cada lado.
    val margen = maxOf(4000L, n * 6 / 10)
    val ref = remember { EstadoLinea() }.apply {
        this.n = n; desdeMs = -margen; anchoMs = n + 2 * margen; this.curvas = curvasVista; this.editando = editando
        this.inicioSale = inicioSale; this.entradaEntra = entradaEntra; this.rangoSalida = rangoSalida; this.rangoEntrada = rangoEntrada
        this.tocar = { tocar() }; this.conCurvas = { conCurvas(it) }
    }
    // Cabezal de la preescucha: suena desde unos segundos antes del punto de salida hasta unos segundos después.
    val antes = minOf(5000L, inicioSale)
    val nSonido = if (vista.estilo == EstiloTransicion.CORTE) 120L else n
    val cabezalMs = preescucha?.let { p -> (p * (antes + nSonido + 5000L)).toLong() - antes }

    // Abajo, el hueco del mini reproductor y la barra de pestañas (como en las demás pantallas), para que nada quede tapado.
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(conInferior(PaddingValues(bottom = 16.dp)))) {
        CabeceraCancion(de, datosDe)
        Canvas(
            Modifier.fillMaxWidth().height(300.dp).padding(horizontal = 8.dp)
                // Sin editar: arrastrar de lado mueve la onda de arriba o la de abajo (dónde sale una y desde dónde entra la otra).
                // Editando un carril: arrastrar un punto lo mueve (de lado y arriba o abajo). Solo uno de los dos a la vez,
                // para que no se quiten el gesto.
                .pointerInput(editando == null) {
                    if (ref.editando == null) {
                        var deArriba = true
                        detectHorizontalDragGestures(onDragStart = { o -> deArriba = o.y < size.height / 2f }) { cambio, dx ->
                            cambio.consume()
                            val ms = (dx / size.width * ref.anchoMs).toLong()
                            if (deArriba) salida = (ref.inicioSale - ms).coerceIn(ref.rangoSalida.first, ref.rangoSalida.last).also { ref.inicioSale = it }
                            else entrada = (ref.entradaEntra - ms).coerceIn(ref.rangoEntrada.first, ref.rangoEntrada.last).also { ref.entradaEntra = it }
                            ref.tocar()
                        }
                        return@pointerInput
                    }
                    var arrastre: Pair<Boolean, Int>? = null
                    detectDragGestures(
                        onDragStart = { o -> arrastre = puntoCerca(ref, o, size.width.toFloat(), size.height.toFloat(), 28.dp.toPx()) },
                        onDragEnd = { arrastre = null }, onDragCancel = { arrastre = null },
                    ) { cambio, _ ->
                        val (sale, i) = arrastre ?: return@detectDragGestures
                        val carril = ref.editando ?: return@detectDragGestures
                        cambio.consume()
                        val g = Geometria(size.width.toFloat(), size.height.toFloat(), ref.desdeMs, ref.anchoMs, 14.dp.toPx())
                        val actual = ref.curvas.de(carril)
                        val lista = (if (sale) actual.sale else actual.entra).toMutableList()
                        if (i !in lista.indices) return@detectDragGestures
                        val t = when (i) {
                            0 -> 0f
                            lista.lastIndex -> 1f
                            else -> (g.tau(cambio.position.x).toFloat() / ref.n.coerceAtLeast(1L)).coerceIn(lista[i - 1].t, lista[i + 1].t)
                        }
                        lista[i] = PuntoCurva(t, g.v(cambio.position.y, sale).coerceIn(0f, 1f))
                        val nuevas = ref.curvas.con(actual.conCurva(sale, lista))
                        ref.curvas = nuevas
                        ref.conCurvas(nuevas)
                    }
                }
                // Editando: tocar la línea añade un punto; mantener pulsado un punto lo quita.
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { o ->
                            val carril = ref.editando ?: return@detectTapGestures
                            if (ref.n <= 0L) return@detectTapGestures
                            val g = Geometria(size.width.toFloat(), size.height.toFloat(), ref.desdeMs, ref.anchoMs, 14.dp.toPx())
                            val sale = o.y < size.height / 2f
                            val t = g.tau(o.x).toFloat() / ref.n
                            if (t <= 0f || t >= 1f) return@detectTapGestures
                            val actual = ref.curvas.de(carril)
                            val v = if (sale) actual.saleEn(t) else actual.entraEn(t)
                            if (abs(g.y(v, sale) - o.y) > 36.dp.toPx()) return@detectTapGestures
                            val lista = (if (sale) actual.sale else actual.entra) + PuntoCurva(t, v)
                            val nuevas = ref.curvas.con(actual.conCurva(sale, lista))
                            ref.curvas = nuevas
                            ref.conCurvas(nuevas)
                        },
                        onLongPress = { o ->
                            val carril = ref.editando ?: return@detectTapGestures
                            val (sale, i) = puntoCerca(ref, o, size.width.toFloat(), size.height.toFloat(), 28.dp.toPx()) ?: return@detectTapGestures
                            val actual = ref.curvas.de(carril)
                            val lista = (if (sale) actual.sale else actual.entra).toMutableList()
                            if (i == 0 || i == lista.lastIndex) return@detectTapGestures   // los extremos no se quitan
                            lista.removeAt(i)
                            val nuevas = ref.curvas.con(actual.conCurva(sale, lista))
                            ref.curvas = nuevas
                            ref.conCurvas(nuevas)
                        },
                    )
                },
        ) {
            val g = Geometria(size.width, size.height, -margen, n + 2 * margen, 14.dp.toPx())
            // Caja de la mezcla.
            if (n > 0) drawRoundRect(Color.White.copy(alpha = 0.06f), topLeft = Offset(g.x(0), 0f), size = Size(g.x(n) - g.x(0), size.height), cornerRadius = CornerRadius(14.dp.toPx()))
            else drawLine(Color.White.copy(alpha = 0.3f), Offset(g.x(0), 0f), Offset(g.x(0), size.height), strokeWidth = 2.dp.toPx())
            // Ondas: la que se va solo suena hasta el final de la mezcla y la que entra, desde el principio.
            dibujarOnda(g, ondaSale, tramoSale.first, inicioSale, arriba = true) { tau -> tau <= n }
            dibujarOnda(g, ondaEntra, tramoEntra.first, entradaEntra, arriba = false) { tau -> tau >= 0 }
            // Carriles: el que se edita, encima y con sus puntos.
            if (n > 0) {
                val orden = Carril.entries.sortedBy { it == editando }
                for (c in orden) {
                    val carril = curvasVista.de(c)
                    val alfa = if (editando == null || editando == c) 1f else 0.35f
                    dibujarCurva(g, carril.sale, n, arriba = true, color = c.color().copy(alpha = alfa), conPuntos = editando == c)
                    dibujarCurva(g, carril.entra, n, arriba = false, color = c.color().copy(alpha = alfa), conPuntos = editando == c)
                }
            }
            cabezalMs?.let { t -> if (t in g.desdeMs..(g.desdeMs + g.anchoMs)) drawLine(ColorCabezal, Offset(g.x(t), 0f), Offset(g.x(t), size.height), strokeWidth = 3.dp.toPx()) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            SelectorDuracion(vista.solapeMs, datosDe?.bpm ?: datosA?.bpm, vista.estilo != EstiloTransicion.CORTE) { tocar(); duracionMs = it }
            Spacer(Modifier.weight(1f))
            val sonando = preescucha != null
            FilledTonalIconButton(onClick = { if (sonando) rep.detenerPreescucha() else rep.preescuchar(de, a, vista) }, Modifier.size(52.dp)) {
                if (sonando) Box(Modifier.size(16.dp).background(Paleta.Texto, RoundedCornerShape(3.dp)))
                else Icon(Iconos.Reproducir, "Escuchar la transición")
            }
        }
        Text(
            if (editando == null) "Arrastra de lado la onda de arriba o la de abajo para elegir dónde se mezclan. La caja es lo que dura la mezcla."
            else "Editando ${editando?.etiqueta?.lowercase()}: arrastra los círculos; toca la línea para añadir uno y mantén pulsado para quitarlo.",
            Modifier.padding(horizontal = 16.dp), fontSize = 12.sp, color = Paleta.TextoSec,
        )
        if (editando != null) TextButton(onClick = { editando = null }, Modifier.padding(start = 8.dp)) { Text("Listo") }
        CabeceraCancion(a, datosA)

        // Estilos (los «presets» de Spotify).
        Text("Estilos", Modifier.padding(start = 16.dp, top = 12.dp, bottom = 6.dp), fontSize = 13.sp, color = Paleta.TextoSec)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChipFiltro("Automática", auto) { auto = true; editando = null; salida = null; entrada = null; duracionMs = porDefectoMs; curvas = EstiloTransicion.FUNDIDO.curvas() }
            EstiloTransicion.entries.filter { it.esPreset }.forEach { st ->
                ChipFiltro(st.etiqueta, !auto && estilo == st) { tocar(); estilo = st; curvas = st.curvas(); if (st == EstiloTransicion.CORTE) editando = null }
            }
            if (!auto && estilo == EstiloTransicion.PERSONALIZADA) ChipFiltro(EstiloTransicion.PERSONALIZADA.etiqueta, true) {}
        }
        Text(
            when {
                auto && automatica != null -> "${automatica.motivo}. Es la que suena en las mezclas mientras no elijas otra; toca algo para ajustarla."
                auto -> (if (audio.fundidoSeg > 0) "La de Ajustes: fundido de ${audio.fundidoSeg} s al final de la canción" else "La de Ajustes: sin fundido (una canción detrás de otra)") +
                    ", porque aún no se han analizado. Elige un estilo o arrastra las ondas para ajustarla."
                else -> estilo.descripcion
            },
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp), fontSize = 12.sp, color = Paleta.TextoSec,
        )
        // Igualar el tempo (nivel 3): como en el motor, en mezclas de al menos 2 s que no son un corte.
        val factorTempo = if (audio.igualarTempo && vista.estilo != EstiloTransicion.CORTE && vista.solapeMs >= 2000) {
            dev.arranque.musica.domain.IgualarTempo.factor(datosDe?.bpm, datosA?.bpm)
        } else null
        if (factorTempo != null) Text(
            "Tempo igualado: durante la mezcla las dos van a ${datosDe?.bpm?.roundToInt()} BPM y se deslizan juntas hasta ${datosA?.bpm?.roundToInt()} " +
                "(${"%.1f".format(kotlin.math.abs(factorTempo - 1) * 100)} %), sin cambiar el tono.",
            Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp), fontSize = 12.sp, color = Paleta.Secundario,
        )
        // Carriles.
        if (vista.estilo != EstiloTransicion.CORTE) {
            Carril.entries.forEach { c ->
                val carril = curvasVista.de(c)
                Row(
                    Modifier.fillMaxWidth().clickable { eligiendo = c }.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(width = 4.dp, height = 22.dp).clip(RoundedCornerShape(2.dp)).background(c.color()))
                    Spacer(Modifier.width(14.dp))
                    Text(c.etiqueta, Modifier.weight(1f), fontSize = 16.sp)
                    Text(carril.preset?.etiqueta ?: "Personalizado", fontSize = 14.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("  ▾", fontSize = 14.sp, color = Paleta.TextoSec)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Los cambios se guardan solos.", Modifier.weight(1f), fontSize = 12.sp, color = Paleta.TextoSec)
            TextButton(onClick = ::deshacer, enabled = propuesta != guardada) { Text("Deshacer cambios") }
            Spacer(Modifier.width(8.dp))
            Button(onClick = alTerminar) { Text("Listo") }
        }
    }

    eligiendo?.let { c ->
        HojaCarril(c, curvasVista.de(c), alElegir = { p -> conCurvas(curvasVista.con(p.carril())); eligiendo = null }, alPersonalizar = {
            // Se parte de lo que hay; el primer punto que se mueva lo vuelve personalizado.
            if (auto) conCurvas(curvasVista)
            editando = c
            eligiendo = null
        }) { eligiendo = null }
    }
}

/** Posiciones en pantalla: `tau` es el tiempo de la mezcla en ms (0 = empieza); arriba la que se va, abajo la que entra. */
private class Geometria(val w: Float, val h: Float, val desdeMs: Long, val anchoMs: Long, val margen: Float) {
    fun x(tau: Long): Float = (tau - desdeMs).toFloat() / anchoMs.coerceAtLeast(1L) * w
    fun tau(x: Float): Long = desdeMs + (x / w.coerceAtLeast(1f) * anchoMs).toLong()
    private fun arriba(sale: Boolean) = if (sale) 0f else h / 2f
    private val alto get() = h / 2f - 2 * margen
    fun y(v: Float, sale: Boolean): Float = arriba(sale) + margen + (1f - v) * alto
    fun v(y: Float, sale: Boolean): Float = 1f - (y - arriba(sale) - margen) / alto
}

/** El punto del carril que se edita más cerca de `o` (si está a menos de `radio`): (de la que sale, índice). */
private fun puntoCerca(ref: EstadoLinea, o: Offset, w: Float, h: Float, radio: Float): Pair<Boolean, Int>? {
    val carril = ref.editando ?: return null
    if (ref.n <= 0L) return null
    val g = Geometria(w, h, ref.desdeMs, ref.anchoMs, radio / 2f)
    val c = ref.curvas.de(carril)
    var mejor: Pair<Boolean, Int>? = null
    var menor = radio
    for (sale in listOf(true, false)) {
        (if (sale) c.sale else c.entra).forEachIndexed { i, p ->
            val d = Offset(g.x((p.t * ref.n).toLong()) - o.x, g.y(p.v, sale) - o.y).getDistance()
            if (d < menor) { menor = d; mejor = sale to i }
        }
    }
    return mejor
}

/** Onda por bandas de una canción en su mitad: graves (azul), medios (naranja) y agudos (claro), en barras. */
private fun DrawScope.dibujarOnda(g: Geometria, onda: FormaDeOnda.Bandas?, tramoDesde: Long, base: Long, arriba: Boolean, suena: (Long) -> Boolean) {
    val centro = if (arriba) size.height / 4f else size.height * 3f / 4f
    val amp = size.height / 4f - 6.dp.toPx()
    if (onda == null || onda.size == 0) {
        drawLine(ColorAgudos.copy(alpha = 0.3f), Offset(0f, centro), Offset(size.width, centro), strokeWidth = 2f)
        return
    }
    val barra = 3.dp.toPx()
    var x = 0f
    while (x < size.width) {
        val tau = g.tau(x + barra / 2f)
        val i = ((base + tau - tramoDesde) * ONDA_POR_SEGUNDO / 1000L).toInt()
        if (i in 0 until onda.size) {
            val alfa = if (suena(tau)) 1f else 0.28f
            val gr = onda.graves[i]; val me = onda.medios[i]; val ag = onda.agudos[i]
            fun barraDe(v: Float, color: Color) {
                val alto = (v.coerceIn(0f, 1f) * amp).coerceAtLeast(1f)
                drawRect(color.copy(alpha = alfa), topLeft = Offset(x, centro - alto), size = Size(barra * 0.8f, alto * 2))
            }
            barraDe(gr + me + ag, ColorGraves)
            barraDe(me + ag, ColorMedios)
            barraDe(ag, ColorAgudos)
        }
        x += barra
    }
}

/** Curva de un carril dentro de la caja de la mezcla; con `puntos`, los círculos que se pueden mover. */
private fun DrawScope.dibujarCurva(g: Geometria, puntos: List<PuntoCurva>, n: Long, arriba: Boolean, color: Color, conPuntos: Boolean) {
    if (puntos.isEmpty()) return
    val camino = Path()
    puntos.forEachIndexed { i, p ->
        val o = Offset(g.x((p.t * n).toLong()), g.y(p.v, arriba))
        if (i == 0) camino.moveTo(o.x, o.y) else camino.lineTo(o.x, o.y)
    }
    drawPath(camino, color, style = Stroke(width = 2.5.dp.toPx()))
    if (conPuntos) puntos.forEach { p ->
        val o = Offset(g.x((p.t * n).toLong()), g.y(p.v, arriba))
        drawCircle(Color(0xFF15161A), radius = 7.dp.toPx(), center = o)
        drawCircle(color, radius = 7.dp.toPx(), center = o, style = Stroke(width = 2.dp.toPx()))
    }
}

/** Portada, título y artista, con tempo, tonalidad y duración a la derecha (como en el editor de Spotify). */
@Composable
private fun CabeceraCancion(c: Cancion, datos: AnalisisCancion?) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Portada(c.uri, 48.dp, lado = 120)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(c.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 16.sp)
            Text(c.artista, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, color = Paleta.TextoSec)
        }
        Column(horizontalAlignment = Alignment.End) {
            datos?.bpm?.let { Text("${it.roundToInt()} BPM", fontSize = 13.sp) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                datos?.camelot?.let {
                    Text(it.toString(), Modifier.clip(RoundedCornerShape(5.dp)).background(Paleta.ContenedorPrimario).padding(horizontal = 5.dp, vertical = 1.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(6.dp))
                }
                Text(formatearTiempo(c.duracionMs), fontSize = 12.sp, color = Paleta.TextoSec)
            }
        }
    }
}

/** Duración de la mezcla: en compases si se sabe el tempo (como «8 bars» en Spotify), si no en segundos. */
@Composable
private fun SelectorDuracion(duracionMs: Long, bpm: Float?, activo: Boolean, alElegir: (Long) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    val compas = bpm?.takeIf { it > 0f }?.let { Transicion.compasMs(it) }
    val min = Transicion.MIN_SEG * 1000L
    val max = Transicion.MAX_SEG * 1000L
    val opciones: List<Pair<String, Long>> =
        if (compas != null) listOf(2, 4, 8, 16, 32).map { k -> "$k compases" to k * compas }.filter { it.second in min..max }
        else listOf(2, 4, 6, 8, 12, 16, 24, 32).map { s -> "$s s" to s * 1000L }
    val actual = opciones.firstOrNull { abs(it.second - duracionMs) < 50 }?.first ?: "${(duracionMs / 100) / 10.0} s".replace(".0 s", " s")
    Box {
        BotonContorno(onClick = { abierto = true }, enabled = activo) { Text(if (activo) "$actual  ▾" else "Sin mezcla") }
        Menu(expanded = abierto, onDismissRequest = { abierto = false }, shape = Flotantes.FormaMenu, containerColor = Flotantes.Fondo) {
            opciones.forEach { (texto, ms) ->
                OpcionMenu(texto + if (compas != null) "  (${"%.1f".format(ms / 1000.0)} s)" else "", texto == actual) { abierto = false; alElegir(ms) }
            }
        }
    }
}

/** Presets de un carril, con «Personalizar» para editarlo con puntos (como en Spotify). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HojaCarril(c: Carril, actual: CarrilMezcla, alElegir: (PresetCarril) -> Unit, alPersonalizar: () -> Unit, alCerrar: () -> Unit) {
    Hoja(onDismissRequest = alCerrar, containerColor = Flotantes.Fondo) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 4.dp, height = 22.dp).clip(RoundedCornerShape(2.dp)).background(c.color()))
            Spacer(Modifier.width(12.dp))
            Text(c.etiqueta, Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = alPersonalizar) { Text("Personalizar", color = Paleta.Primario, fontWeight = FontWeight.Bold) }
        }
        HorizontalDivider(color = Paleta.Borde)
        if (actual.preset == null) FilaPreset("Personalizado", true) {}
        PresetCarril.de(c).forEach { p -> FilaPreset(p.etiqueta, actual.preset == p) { alElegir(p) } }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun FilaPreset(texto: String, marcado: Boolean, alPulsar: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = alPulsar).padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(texto, Modifier.weight(1f), fontSize = 16.sp)
        if (marcado) Icon(Iconos.Check, "Elegido", tint = Paleta.Primario)
    }
}
