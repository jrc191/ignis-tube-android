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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import dev.arranque.musica.escritorio.red.BuscadorRed
import dev.arranque.musica.escritorio.red.Conexion
import dev.arranque.musica.escritorio.red.MovilVisto
import dev.arranque.musica.red.ClienteRed
import dev.arranque.musica.red.EstadoTeleRed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun CabeceraPanel(titulo: String, final: @Composable RowScope.() -> Unit = {}) {
    val nav = LocalNav.current
    Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 10.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(titulo, Modifier.weight(1f), fontFamily = Formas.titulo, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        final()
        BotonIcono(Iconos.Cerrar, "Cerrar", tamano = 32.dp, lado = 18.dp) { nav.panel = null }
    }
}

@Composable
fun PanelLateral(p: Panel) = when (p) { Panel.COLA -> PanelCola(); Panel.LETRA -> PanelLetra(); Panel.APARATOS -> PanelAparatos() }

// ---------- Cola ----------

@Composable
private fun PanelCola() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val e by app.mando.estado.collectAsState()
    val otro by app.mando.otro.collectAsState()
    Column(Modifier.fillMaxSize()) {
        CabeceraPanel(otro?.let { "Cola de ${it.nombre}" } ?: "Cola") {
            if (e.cola.isNotEmpty()) BotonIcono(Iconos.ListaMas, "Guardar la cola en una lista", tamano = 32.dp, lado = 18.dp) { nav.paraLista = e.cola }
            if (e.cola.size > 1) BotonIcono(Iconos.Borrar, "Vaciar la cola", tamano = 32.dp, lado = 18.dp) { app.mando.limpiarCola() }
        }
        if (e.cola.isEmpty()) { Mensaje("La cola está vacía", "Pon algo a sonar y aquí verás lo que viene después", Iconos.ColaMusica); return }
        val estado = rememberLazyListState()
        LaunchedEffect(e.actual?.id) { if (e.indice >= 0) estado.scrollToItem((e.indice - 1).coerceAtLeast(0)) }
        // Arrastrar para ordenar: se mueve en la pantalla y se manda al soltar.
        var desde by remember { mutableStateOf<Int?>(null) }
        var y by remember { mutableStateOf(0f) }
        val alto = with(LocalDensity.current) { 52.dp.toPx() }
        val hasta = desde?.let { (it + (y / alto).let { n -> if (n >= 0) (n + 0.5f).toInt() else (n - 0.5f).toInt() }).coerceIn(e.cola.indices) }
        Box(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), estado, contentPadding = PaddingValues(start = 8.dp, end = 12.dp, bottom = 16.dp)) {
                itemsIndexed(e.cola) { i, c ->
                    val d = desde; val h = hasta
                    val corre = when { d == null || h == null || i == d -> 0f; i in (d + 1)..h -> -alto; i in h until d -> alto; else -> 0f }
                    Column {
                        FilaCancion(
                            c, { app.mando.saltarA(i) },
                            Modifier.zIndex(if (i == d) 1f else 0f).graphicsLayer { translationY = if (i == d) y else corre }.alpha(if (!e.aleatorio && i < e.indice) 0.5f else 1f).then(if (i == d) Modifier.background(Paleta.Elevada, RoundedCornerShape(Formas.fila)) else Modifier),
                            compacta = true, extra = listOf(AccionCancion("Quitar de la cola", Iconos.Cerrar) { app.mando.quitarDeCola(i) }),
                        ) {
                            Icon(
                                Iconos.Arrastrar, "Arrastrar para ordenar",
                                Modifier.size(30.dp).padding(6.dp).pointerInput(i, e.cola.size) {
                                    detectDragGestures(
                                        onDragStart = { desde = i; y = 0f }, onDragCancel = { desde = null },
                                        onDragEnd = { val a = desde; val b = a?.let { (it + Math.round(y / alto)).coerceIn(e.cola.indices) }; desde = null; if (a != null && b != null && a != b) app.mando.moverEnCola(a, b) },
                                    ) { cambio, delta -> cambio.consume(); y += delta.y }
                                },
                                tint = Paleta.TextoSec,
                            )
                        }
                    }
                }
            }
            Barra(Modifier.align(Alignment.CenterEnd)) { VerticalScrollbar(rememberScrollbarAdapter(estado), Modifier.fillMaxHeight(), style = LocalScrollbarStyle.current) }
        }
    }
}

// ---------- Letra ----------

@Composable
fun rememberLetra(c: Cancion?, vez: Int = 0): Carga<Letra?> {
    val app = LocalApp.current
    var r by remember(c?.id, vez) { mutableStateOf<Carga<Letra?>>(Carga.EnCurso) }
    LaunchedEffect(c?.id, vez) { r = Carga.Listo(c?.let { app.letras.de(it) }) }
    return r
}

@Composable
private fun PanelLetra() {
    val app = LocalApp.current
    val e by app.mando.estado.collectAsState()
    var vez by remember { mutableStateOf(0) }
    var editando by remember { mutableStateOf(false) }
    val ambito = rememberCoroutineScope()
    val c = e.actual
    Column(Modifier.fillMaxSize()) {
        CabeceraPanel("Letra") {
            if (c != null) {
                BotonIcono(Iconos.Editar, "Escribir la letra", tamano = 32.dp, lado = 18.dp) { editando = true }
                BotonIcono(Iconos.Refrescar, "Buscarla otra vez", tamano = 32.dp, lado = 18.dp) { ambito.launch { if (app.letras.buscar(c) == null) app.avisar("No se ha encontrado la letra"); vez++ } }
            }
        }
        LetraViva(c, vez, app.ajustes.letraGrande * 0.72f, Modifier.fillMaxSize().padding(horizontal = 18.dp))
    }
    if (editando && c != null) VentanaTexto("Letra de «${c.titulo}»", "Pega aquí la letra. Si lleva tiempos (LRC), se sincroniza sola", "", grande = true, alCerrar = { editando = false }) { t -> ambito.launch { app.letras.guardar(c, t); vez++ } }
}

/** La letra que sigue a la canción: el verso que suena se resalta y se mantiene centrado; pulsar uno salta a él. */
@Composable
fun LetraViva(c: Cancion?, vez: Int, tamano: Float, modifier: Modifier = Modifier, centrada: Boolean = false) {
    val app = LocalApp.current
    val letra = rememberLetra(c, vez)
    val pos by rememberPosicion(120)
    when {
        c == null -> Mensaje("Nada sonando", "La letra de la canción saldrá aquí", Iconos.Letra)
        letra !is Carga.Listo -> Cargando()
        letra.valor == null -> Mensaje("Sin letra", "No se ha encontrado la letra de esta canción", Iconos.Letra)
        else -> {
            val l = letra.valor
            val i = l.indiceEn(pos + 150)
            val estado = rememberLazyListState()
            var alto by remember { mutableStateOf(0) }
            var tocada by remember { mutableStateOf(0L) }
            LaunchedEffect(estado.isScrollInProgress) { if (estado.isScrollInProgress) tocada = System.currentTimeMillis() }
            LaunchedEffect(i, alto) {
                // Si se está leyendo a mano, no se le quita de las manos.
                if (i < 0 || System.currentTimeMillis() - tocada < 4_000 && estado.isScrollInProgress) return@LaunchedEffect
                if (app.ajustes.animaciones) estado.animateScrollToItem(i, -alto * 2 / 5) else estado.scrollToItem(i, -alto * 2 / 5)
            }
            LazyColumn(modifier.onSizeChanged { alto = it.height }, estado, contentPadding = PaddingValues(top = 12.dp, bottom = 240.dp)) {
                itemsIndexed(l.lineas) { n, v ->
                    val color by androidx.compose.animation.animateColorAsState(when { !l.sincronizada || n == i -> Paleta.Texto; n < i -> Paleta.Texto.copy(alpha = 0.5f); else -> Paleta.Texto.copy(alpha = 0.32f) })
                    Text(
                        v.texto.ifBlank { "♪" }, Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, null, enabled = l.sincronizada) { app.mando.buscar(v.ms) }.padding(vertical = (tamano * 0.28f).dp),
                        color = color, fontFamily = Formas.titulo, fontSize = (if (l.sincronizada) tamano else tamano * 0.8f).sp, lineHeight = (tamano * 1.25f).sp, fontWeight = if (l.sincronizada) FontWeight.Bold else FontWeight.Medium, textAlign = if (centrada) TextAlign.Center else null,
                    )
                }
            }
        }
    }
}

// ---------- Aparatos ----------

/** El icono de un aparato de la sesión. */
internal fun iconoAparato(aparato: String): ImageVector = when (aparato) {
    EstadoTeleRed.APARATO_TELE -> Iconos.Tele
    EstadoTeleRed.APARATO_PC -> Iconos.Pc
    else -> Iconos.Movil
}

@Composable
private fun PanelAparatos() {
    val app = LocalApp.current
    val emparejado by app.movil.emparejado.collectAsState()
    val conexion by app.movil.conexion.collectAsState()
    val sinActualizar by app.movil.sinActualizar.collectAsState()
    val vista by app.movil.vista.collectAsState()
    val centro by app.movil.centro.collectAsState()
    val pc by app.motor.estado.collectAsState()
    val otro by app.mando.otro.collectAsState()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        CabeceraPanel("Aparatos")
        Column(Modifier.padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val aparatos = vista?.sesion?.aparatos.orEmpty()
            Aparato(Iconos.Pc, "Este PC", pc.actual, pc.reproduciendo, otro == null, null) { aparatos.firstOrNull { it.id == app.movil.yo }?.let(app.mando::elegir) }
            aparatos.filter { it.id != app.movil.yo }.forEach { a ->
                Aparato(iconoAparato(a.aparato), a.nombre, a.estado.cancion?.let(app.movil::ver), a.estado.reproduciendo, otro?.id == a.id, null) { app.mando.elegir(a) }
            }
            emparejado?.let { x ->
                val aviso = when {
                    conexion == Conexion.SIN_PERMISO -> "El móvil ha olvidado este PC: vuelve a emparejarlo"
                    sinActualizar -> "Actualiza Ignis Tube en el móvil para ver y manejar los demás aparatos"
                    vista == null -> "Sin conexión. Abre Ignis Tube en el móvil"
                    else -> null
                }
                if (aviso != null) Aparato(Iconos.Movil, x.nombre, null, false, false, aviso) {}
                centro?.takeIf { !it.esMovil }?.let { Text("${x.nombre} no está: mientras tanto conecta los aparatos ${it.nombre}. Vuelve a él solo.", Modifier.padding(4.dp), fontSize = 12.sp, color = Paleta.TextoSec) }
                Text("Suena en uno y los demás lo ven y lo manejan. Al elegir otro, la música pasa a él por donde iba.", Modifier.padding(4.dp), fontSize = 12.sp, color = Paleta.TextoSec)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (conexion == Conexion.CONECTADO) Boton("Traer su biblioteca", icono = Iconos.Refrescar) { app.movil.refrescar(); app.avisar("Actualizando la biblioteca del móvil…") }
                    Boton("Olvidar") { app.movil.olvidar() }
                }
            }
            if (emparejado == null || conexion == Conexion.SIN_PERMISO) Emparejar()
        }
    }
}

@Composable
private fun Aparato(icono: ImageVector, nombre: String, c: Cancion?, sonando: Boolean, elegido: Boolean, aviso: String?, alElegir: () -> Unit) {
    val forma = RoundedCornerShape(Formas.tarjeta)
    Row(
        Modifier.fillMaxWidth().clip(forma).background(if (elegido) (if (esCristal) Paleta.Activo else Paleta.Tonal) else Paleta.Texto.copy(alpha = 0.05f)).clickable(role = Role.RadioButton, onClick = alElegir).semantics { selected = elegido }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icono, null, Modifier.size(28.dp), tint = if (elegido) Paleta.Primario else Paleta.Texto)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(nombre, fontWeight = FontWeight.SemiBold, color = if (elegido) Paleta.Primario else Paleta.Texto, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                aviso ?: c?.let { (if (sonando) "Suena " else "En pausa: ") + "${it.titulo} · ${it.artista}" } ?: "Nada sonando",
                fontSize = 12.sp, color = if (aviso != null) Paleta.Error else Paleta.TextoSec, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        if (c != null && aviso == null) { Spacer(Modifier.width(8.dp)); Miniatura(c.uri, 40.dp) }
    }
}

/** Busca móviles en la red y pide el código de 6 cifras. También deja escribir la dirección. */
@Composable
fun Emparejar() {
    val app = LocalApp.current
    var vistos by remember { mutableStateOf<List<MovilVisto>?>(null) }
    var elegido by remember { mutableStateOf<MovilVisto?>(null) }
    var aMano by remember { mutableStateOf(false) }
    var direccion by remember { mutableStateOf("") }
    var codigo by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var ocupado by remember { mutableStateOf(false) }
    val ambito = rememberCoroutineScope()
    LaunchedEffect(Unit) { while (true) { vistos = withContext(Dispatchers.IO) { BuscadorRed.buscar() }; if (elegido == null) elegido = vistos?.firstOrNull(); delay(3_000) } }
    val destino = if (aMano) ClienteRed.leerDireccion(direccion) else elegido?.let { it.host to it.puerto }

    fun emparejar() {
        val (h, p) = destino ?: return
        if (ocupado || !ClienteRed.codigoCompleto(codigo)) return
        ocupado = true; error = null
        ambito.launch {
            try { app.movil.emparejar(h, p, codigo); app.avisar("Móvil emparejado") } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "No se pudo emparejar"; codigo = "" } finally { ocupado = false }
        }
    }

    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Formas.tarjeta)).background(Paleta.Texto.copy(alpha = 0.05f)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Conectar tu móvil", fontFamily = Formas.titulo, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text("En el móvil, con la misma Wi-Fi, activa «Compartir» en Ajustes → Tele y PC y escribe aquí el código que sale.", fontSize = 13.sp, color = Paleta.TextoSec)
        if (aMano) Campo(direccion, { direccion = it }, "192.168.1.20", Modifier.fillMaxWidth(), Iconos.Movil)
        else {
            vistos?.forEach { v ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Formas.fila)).background(if (elegido?.id == v.id) Paleta.Tonal else Color.Transparent).clickable { elegido = v }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Iconos.Movil, null, Modifier.size(20.dp), tint = Paleta.Primario); Spacer(Modifier.width(10.dp))
                    Text(v.nombre, Modifier.weight(1f)); Text(v.host, fontSize = 12.sp, color = Paleta.TextoSec)
                }
            }
            if (vistos.isNullOrEmpty()) Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(16.dp), color = Paleta.Primario, strokeWidth = 2.dp); Spacer(Modifier.width(10.dp)); Text("Buscando móviles en la red…", fontSize = 13.sp, color = Paleta.TextoSec) }
        }
        Campo(codigo, { codigo = ClienteRed.limpiarCodigo(it) }, "Código de 6 cifras", Modifier.fillMaxWidth(), Iconos.Enlace, alEntrar = ::emparejar)
        error?.let { Text(it, fontSize = 12.sp, color = Paleta.Error) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Boton(if (ocupado) "Conectando…" else "Emparejar", principal = true, habilitado = destino != null && ClienteRed.codigoCompleto(codigo) && !ocupado, alPulsar = ::emparejar)
            Boton(if (aMano) "Buscar en la red" else "Escribir la dirección") { aMano = !aMano }
        }
    }
}
