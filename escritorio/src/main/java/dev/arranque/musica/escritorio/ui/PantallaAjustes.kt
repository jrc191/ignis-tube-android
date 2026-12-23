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
import dev.arranque.musica.escritorio.Actualizaciones
import dev.arranque.musica.escritorio.VERSION
import dev.arranque.musica.escritorio.datos.Estilo
import dev.arranque.musica.escritorio.datos.Tema
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
private fun Grupo(titulo: String, contenido: @Composable ColumnScope.() -> Unit) = Column(Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
    Text(titulo, Modifier.padding(start = 4.dp, top = 24.dp, bottom = 8.dp), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Paleta.Primario)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Formas.tarjeta)).background(if (esMaterial) Paleta.Superficie else Paleta.Texto.copy(alpha = 0.05f)), content = contenido)
}

@Composable
private fun Ajuste(titulo: String, detalle: String? = null, final: @Composable RowScope.() -> Unit = {}) = Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f).padding(end = 16.dp)) { Text(titulo, fontWeight = FontWeight.Medium); detalle?.let { Text(it, fontSize = 12.sp, lineHeight = 16.sp, color = Paleta.TextoSec) } }
    final()
}

@Composable
private fun Interruptor(titulo: String, detalle: String?, valor: Boolean, alCambiar: (Boolean) -> Unit) = Box(Modifier.clickable(role = Role.Switch) { alCambiar(!valor) }) {
    Ajuste(titulo, detalle) { Switch(valor, alCambiar, colors = SwitchDefaults.colors(checkedTrackColor = Paleta.Primario, checkedThumbColor = if (esMaterial) Paleta.SobrePrimario else Color.White, uncheckedTrackColor = Paleta.Texto.copy(alpha = 0.15f), uncheckedBorderColor = Color.Transparent, uncheckedThumbColor = Paleta.TextoSec)) }
}

@Composable
private fun <T> Opciones(titulo: String, detalle: String?, valores: List<Pair<T, String>>, elegido: T, alElegir: (T) -> Unit) = Ajuste(titulo, detalle) { Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { valores.forEach { (v, t) -> Filtro(t, v == elegido) { alElegir(v) } } } }

@Composable
fun PantallaAjustes() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val a = app.ajustes
    val ambito = rememberCoroutineScope()
    val audio by app.motor.audio.collectAsState()
    val salidas by app.motor.salidas.collectAsState()
    val carpetas by app.biblioteca.carpetas.collectAsState()
    val movil by app.movil.emparejado.collectAsState()
    val version by Actualizaciones.nueva.collectAsState()
    LaunchedEffect(Unit) { app.motor.buscarSalidas() }
    val e by app.motor.estado.collectAsState()
    val s = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(s).padding(start = 28.dp, end = 28.dp, top = 24.dp, bottom = 40.dp)) {
            Text("Ajustes", fontFamily = Formas.titulo, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
            Grupo("Apariencia") {
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { Estilo.entries.forEach { x -> MuestraEstilo(x, a.estilo == x, Modifier.weight(1f)) { a.estilo = x } } }
                if (a.estilo != Estilo.ESCENA) Opciones("Tema", null, Tema.entries.map { it to it.etiqueta }, a.tema) { a.tema = it }
                Ajuste("Color de acento") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (listOf("El del estilo" to Paleta.propioDe(a.estilo)) + acentos).forEachIndexed { i, (n, c) -> Box(Modifier.size(28.dp).clip(CircleShape).background(c).clickable { a.acento = i - 1 }.semantics { contentDescription = n }, contentAlignment = Alignment.Center) { if (a.acento == i - 1) Icon(Iconos.Check, null, Modifier.size(18.dp), tint = Color.Black) } }
                    }
                }
                Interruptor("Animaciones", null, a.animaciones) { a.animaciones = it }
                Opciones("Tamaño de la letra", null, listOf(22 to "Pequeña", 28 to "Normal", 36 to "Grande"), a.letraGrande) { a.letraGrande = it }
            }
            Grupo("Tu móvil") {
                Ajuste(movil?.nombre ?: "Sin emparejar", if (movil == null) "Ve y maneja desde aquí lo que suena en el móvil, y al revés, por la Wi-Fi de casa" else "Emparejado con este PC") { Boton(if (movil == null) "Conectar" else "Ver", principal = movil == null) { nav.panel = Panel.APARATOS } }
            }
            Grupo("YouTube Music") {
                Interruptor("Radio al acabar la cola", "Añade canciones parecidas para que la música no se pare", a.radio) { a.radio = it }
                Interruptor("Videoclip en el reproductor", "Sin sonido y al compás de la canción, hasta 480p. Si no lo hay, queda la portada", a.video) { a.video = it }
                Interruptor("Ahorro de datos", "Audio de menor calidad y sin videoclips", a.ahorroDatos) { a.ahorroDatos = it }
                Opciones("Guardar lo escuchado", "Para no volver a descargarlo (ahora ocupa ${app.cacheAudio.ocupado() / 1_048_576} MB)", listOf(0 to "Nada", 512 to "512 MB", 1024 to "1 GB", 4096 to "4 GB"), a.cacheMb) { a.cacheMb = it; if (it == 0) app.cacheAudio.vaciar() }
            }
            Grupo("Sonido") {
                Ajuste("Ecualizador", if (audio.activo) "Activado: ${audio.preset}" else "Apagado") { Boton("Abrir", icono = Iconos.Ecualizador) { nav.ir(Pantalla.Ecualizador) } }
                var abierto by remember { mutableStateOf(false) }
                val actual = salidas.firstOrNull { it.id.hashCode() == e.salidaId } ?: salidas.firstOrNull { it.id == "auto" }
                Ajuste("Salida de audio", actual?.takeIf { it.id != "auto" }?.nombre ?: "La de Windows") {
                    Box {
                        Boton("Cambiar", icono = Iconos.Altavoz) { abierto = true }
                        DropdownMenu(abierto, { abierto = false }, shape = RoundedCornerShape(Formas.tarjeta), containerColor = Paleta.Elevada) { salidas.forEach { x -> DropdownMenuItem({ Text(if (x.id == "auto") "La de Windows" else x.nombre) }, { abierto = false; app.motor.fijarSalidaDe(x.id) }, trailingIcon = { if (x == actual) Icon(Iconos.Check, null, Modifier.size(18.dp)) }) } }
                    }
                }
                Interruptor("Modo exclusivo", "El sonido va directo al dispositivo, sin pasar por el mezclador de Windows. Las demás apps se quedan sin sonido mientras tanto", audio.bitPerfectUsb) { v -> app.motor.actualizarAudio { it.copy(bitPerfectUsb = v) } }
                Ajuste("Fundido entre canciones", if (audio.fundidoSeg == 0) "Apagado: una canción sigue a otra sin corte" else "${audio.fundidoSeg} segundos") { Deslizador(audio.fundidoSeg / 12f, "Fundido entre canciones", Modifier.width(200.dp)) { v -> app.motor.actualizarAudio { it.copy(fundidoSeg = (v * 12).roundToInt()) } } }
                Opciones("Igualar el volumen", "Con el ReplayGain de cada archivo", Normalizacion.entries.map { it to it.etiqueta }, audio.normalizacion) { v -> app.motor.actualizarAudio { it.copy(normalizacion = v) } }
                Interruptor("Apagado suave", "El temporizador baja el volumen el último medio minuto", audio.apagadoSuave) { v -> app.motor.actualizarAudio { it.copy(apagadoSuave = v) } }
                Interruptor("Recordar por dónde iba", "En pistas de 20 minutos o más", audio.recordarPosicion) { v -> app.motor.actualizarAudio { it.copy(recordarPosicion = v) } }
            }
            Grupo("Letra") {
                Interruptor("Buscar letras en línea", "Se envían solo el título, el artista, el álbum y la duración", a.letraEnLinea) { a.letraEnLinea = it }
                Interruptor("Usar también NetEase", "Tiene más letras sincronizadas", a.letraNetease) { a.letraNetease = it }
            }
            Grupo("Carpetas de música") {
                carpetas.forEach { c -> Ajuste(java.io.File(c).name.ifEmpty { c }, c) { BotonIcono(Iconos.Borrar, "Quitar $c") { ambito.launchSeguro { app.biblioteca.quitarCarpeta(c) } } } }
                Ajuste("Añadir una carpeta", "No se mueve ni se cambia ningún archivo") { Boton("Elegir", icono = Iconos.CarpetaMas) { elegirCarpeta()?.let { c -> ambito.launchSeguro { app.biblioteca.anadirCarpeta(c) } } } }
            }
            Grupo("Aplicación") {
                Interruptor("Seguir sonando al cerrar la ventana", "La app se queda junto al reloj", a.cerrarABandeja) { a.cerrarABandeja = it }
                Interruptor("Avisar de versiones nuevas", null, a.buscarVersiones) { a.buscarVersiones = it }
                Ajuste("Ignis Tube para Windows $VERSION", version?.let { "Hay una versión nueva: ${it.nombre}" } ?: "App no oficial, sin relación con YouTube ni Google") {
                    if (version != null) Boton("Descargar", principal = true) { Actualizaciones.abrir() }
                    else Boton("Buscar versión nueva") { ambito.launch { if (!Actualizaciones.comprobar()) app.avisar("Ya tienes la última versión") } }
                }
            }
        }
        Barra(Modifier.align(Alignment.CenterEnd)) { VerticalScrollbar(rememberScrollbarAdapter(s), Modifier.fillMaxHeight(), style = LocalScrollbarStyle.current) }
    }
}

/** Una ventana en miniatura con las formas y colores de cada estilo. */
@Composable
private fun MuestraEstilo(x: Estilo, elegido: Boolean, modifier: Modifier, alElegir: () -> Unit) {
    val (lienzo, panel, r) = when (x) { Estilo.ESCENA -> Triple(Color.Black, Color(0xFF1A1A1A), 3.dp); Estilo.MATERIAL -> Triple(Color(0xFF0E1116), Color(0xFF1D2430), 10.dp); Estilo.CRISTAL -> Triple(Color(0xFF3A2350), Color(0x40FFFFFF), 7.dp) }
    Column(modifier.clip(RoundedCornerShape(Formas.tarjeta)).border(2.dp, if (elegido) Paleta.Primario else Color.Transparent, RoundedCornerShape(Formas.tarjeta)).clickable(role = Role.RadioButton, onClick = alElegir).semantics { selected = elegido }.padding(8.dp)) {
        Row(Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(8.dp)).background(if (x == Estilo.CRISTAL) Brush.linearGradient(listOf(Color(0xFF5B2A86), Color(0xFF1B3A6B))) else SolidColor(lienzo)).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.width(18.dp).fillMaxHeight().clip(RoundedCornerShape(r)).background(panel))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(r)).background(panel))
                Box(Modifier.height(16.dp).fillMaxWidth().clip(RoundedCornerShape(r)).background(panel), contentAlignment = Alignment.Center) { Box(Modifier.size(9.dp).clip(if (x == Estilo.MATERIAL) RoundedCornerShape(3.dp) else CircleShape).background(Paleta.propioDe(x))) }
            }
        }
        Text(x.etiqueta, Modifier.padding(top = 8.dp), fontWeight = FontWeight.SemiBold); Text(x.detalle, fontSize = 11.sp, lineHeight = 14.sp, color = Paleta.TextoSec)
    }
}

// ---------- Ecualizador ----------

@Composable
fun PantallaEcualizador() {
    val app = LocalApp.current
    val a by app.motor.audio.collectAsState()
    var guardar by remember { mutableStateOf(false) }
    fun cambiar(f: (AjustesAudio) -> AjustesAudio) = app.motor.actualizarAudio(f)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 28.dp, end = 28.dp, top = 24.dp, bottom = 40.dp)) {
        Row(Modifier.widthIn(max = 760.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Ecualizador", Modifier.weight(1f), fontFamily = Formas.titulo, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
            Boton("Guardar como preajuste") { guardar = true }
        }
        Grupo("Curva") {
            Interruptor("Usar el ecualizador", null, a.activo) { v -> cambiar { it.copy(activo = v) } }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PresetsEq.nombres.forEach { n -> Filtro(n, a.preset == n) { cambiar { it.copy(activo = true, preset = n, bandas = PresetsEq.bandasDe(n)) } } }
                a.presetsUsuario.forEach { p -> Filtro(p.nombre, a.preset == p.nombre) { cambiar { it.copy(activo = true, preset = p.nombre, bandas = p.bandas, preampDb = p.preampDb) } } }
            }
            val color = if (a.activo) Paleta.Primario else Paleta.TextoSec
            val linea = Paleta.Texto.copy(alpha = 0.12f)
            androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(120.dp).padding(horizontal = 18.dp)) {
                drawLine(linea, androidx.compose.ui.geometry.Offset(0f, size.height / 2), androidx.compose.ui.geometry.Offset(size.width, size.height / 2))
                val camino = Path()
                val n = 120
                for (i in 0..n) {
                    val hz = 20.0 * Math.pow(1000.0, i / n.toDouble())
                    val y = size.height / 2 * (1 - (Dsp.respuestaDb(a.bandas, hz) / 16).toFloat().coerceIn(-1f, 1f))
                    if (i == 0) camino.moveTo(0f, y) else camino.lineTo(size.width * i / n, y)
                }
                drawPath(camino, color, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 12.dp)) {
                a.bandas.forEachIndexed { i, b -> Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { BandaVertical(b, a.activo) { db -> cambiar { x -> x.copy(activo = true, preset = PresetsEq.PERSONALIZADO, bandas = x.bandas.mapIndexed { k, y -> if (k == i) y.copy(db = db) else y }) } } } }
            }
        }
        Grupo("Efectos") {
            Nivel("Refuerzo de graves", if (a.graves < 0.1f) "Apagado" else "+${a.graves.roundToInt()} dB", a.graves / Efectos.MAX_GRAVES) { v -> cambiar { it.copy(graves = v * Efectos.MAX_GRAVES) } }
            Nivel("Espacio", if (a.espacio < 0.02f) "Como viene" else "${(a.espacio * 100).roundToInt()} %", a.espacio) { v -> cambiar { it.copy(espacio = v) } }
            Nivel("Balance", when { kotlin.math.abs(a.balance) < 0.03f -> "Centrado"; a.balance < 0 -> "Izquierda ${(-a.balance * 100).roundToInt()} %"; else -> "Derecha ${(a.balance * 100).roundToInt()} %" }, (a.balance + 1) / 2) { v -> cambiar { it.copy(activo = true, balance = ((v * 2 - 1).takeIf { x -> kotlin.math.abs(x) > 0.05f } ?: 0f)) } }
            Interruptor("Cruce de canales", "Para auriculares: algo de cada lado pasa al otro, como con altavoces", a.crossfeed) { v -> cambiar { it.copy(crossfeed = v) } }
            Interruptor("Mono", null, a.mono) { v -> cambiar { it.copy(activo = it.activo || v, mono = v) } }
            Interruptor("Limitador", "Evita que sature al subir bandas", a.limitador) { v -> cambiar { it.copy(limitador = v) } }
            Interruptor("Bajar el volumen lo que suban las bandas", null, a.preampAuto) { v -> cambiar { it.copy(preampAuto = v) } }
        }
    }
    if (guardar) VentanaTexto("Guardar preajuste", "Nombre", "", alCerrar = { guardar = false }) { t -> t.trim().take(40).takeIf { it.isNotEmpty() }?.let { n -> cambiar { x -> x.copy(preset = n, presetsUsuario = (x.presetsUsuario.filter { it.nombre != n } + PresetUsuario(n, x.bandas, x.preampDb)).takeLast(30)) } } }
}

@Composable
private fun Nivel(titulo: String, detalle: String, valor: Float, alCambiar: (Float) -> Unit) = Ajuste(titulo, detalle) { Deslizador(valor, titulo, Modifier.width(260.dp), enVivo = true, alSoltar = alCambiar) }

/** Una banda: arrastrar arriba o abajo; doble clic la deja a cero. */
@Composable
private fun BandaVertical(b: BandaParam, activa: Boolean, alCambiar: (Float) -> Unit) {
    val accion by rememberUpdatedState(alCambiar)
    val color = if (activa) Paleta.Primario else Paleta.TextoSec
    val fondo = Paleta.Texto.copy(alpha = 0.14f)
    Text((if (b.db > 0) "+" else "") + "%.1f".format(b.db).replace('.', ','), fontSize = 11.sp, color = Paleta.TextoSec)
    androidx.compose.foundation.Canvas(
        Modifier.width(32.dp).height(150.dp).semantics { contentDescription = "${b.hz} Hz"; progressBarRangeInfo = ProgressBarRangeInfo(b.db, -PresetsEq.MAX_DB..PresetsEq.MAX_DB); setProgress { accion(it); true } }
            .arrastrarVertical({ accion(0f) }) { v -> accion(((1 - v) * 2 - 1).coerceIn(-1f, 1f) * PresetsEq.MAX_DB) },
    ) {
        val x = size.width / 2; val r = 8.dp.toPx(); val y = r + (size.height - 2 * r) * (1 - (b.db / PresetsEq.MAX_DB + 1) / 2)
        drawLine(fondo, androidx.compose.ui.geometry.Offset(x, r), androidx.compose.ui.geometry.Offset(x, size.height - r), 4.dp.toPx(), StrokeCap.Round)
        drawLine(color, androidx.compose.ui.geometry.Offset(x, size.height / 2), androidx.compose.ui.geometry.Offset(x, y), 4.dp.toPx(), StrokeCap.Round)
        drawCircle(if (esCristal) Color.White else color, r, androidx.compose.ui.geometry.Offset(x, y))
    }
    Text(if (b.hz >= 1000) "${b.hz / 1000}k" else "${b.hz}", fontSize = 11.sp, color = Paleta.TextoSec)
}
