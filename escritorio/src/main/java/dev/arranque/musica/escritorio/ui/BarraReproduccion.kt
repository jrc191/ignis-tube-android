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
import androidx.compose.ui.input.pointer.*
import dev.arranque.musica.escritorio.Destino
import dev.arranque.musica.escritorio.red.Conexion
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Por dónde va la canción: se pregunta solo mientras algo la enseña. */
@Composable
fun rememberPosicion(cadaMs: Long = 250): State<Long> {
    val app = LocalApp.current
    val e by app.mando.estado.collectAsState()
    return produceState(app.mando.posicionMs(), e.actual?.id, e.reproduciendo, e.posicionMs) {
        value = app.mando.posicionMs()
        while (e.reproduciendo) { delay(cadaMs); app.mando.refrescar(); value = app.mando.posicionMs() }
    }
}

/** Una barra que se pulsa o arrastra: la de la canción y la del volumen. `alSoltar` recibe de 0 a 1. */
@Composable
fun Deslizador(valor: Float, texto: String, modifier: Modifier = Modifier, grosor: Dp = 4.dp, enVivo: Boolean = false, marcas: List<Float> = emptyList(), alSoltar: (Float) -> Unit) {
    val i = remember { MutableInteractionSource() }
    val encima by i.collectIsHoveredAsState()
    var arrastre by remember { mutableStateOf<Float?>(null) }
    val accion by rememberUpdatedState(alSoltar)
    val v = (arrastre ?: valor).coerceIn(0f, 1f)
    val color = if (encima || arrastre != null || !esEscena) Paleta.Primario else Paleta.Texto
    val fondo = Paleta.Texto.copy(alpha = 0.2f)
    val g = if (esMaterial) grosor * 1.6f else grosor
    androidx.compose.foundation.Canvas(
        modifier.height(20.dp).hoverable(i).semantics { contentDescription = texto; progressBarRangeInfo = ProgressBarRangeInfo(v, 0f..1f); setProgress { accion(it); true } }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val baja = awaitPointerEvent().changes.first()
                        if (!baja.pressed) continue
                        arrastre = (baja.position.x / size.width).coerceIn(0f, 1f)
                        if (enVivo) accion(arrastre!!)
                        while (true) {
                            val c = awaitPointerEvent().changes.first()
                            if (!c.pressed) break
                            arrastre = (c.position.x / size.width).coerceIn(0f, 1f)
                            if (enVivo) accion(arrastre!!)
                            c.consume()
                        }
                        arrastre?.let { accion(it) }
                        arrastre = null
                    }
                }
            },
    ) {
        val h = g.toPx(); val y = (size.height - h) / 2
        val r = androidx.compose.ui.geometry.CornerRadius(h / 2)
        drawRoundRect(fondo, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Size(size.width, h), r)
        if (v > 0) drawRoundRect(color, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Size(size.width * v, h), r)
        marcas.forEach { drawCircle(Color.White, h * 0.9f, androidx.compose.ui.geometry.Offset(size.width * it, size.height / 2)) }
        if (encima || arrastre != null || esCristal) drawCircle(if (esMaterial) color else Color.White, if (esCristal && !encima) h * 1.1f else 6.dp.toPx(), androidx.compose.ui.geometry.Offset(size.width * v, size.height / 2))
    }
}

@Composable
fun Progreso(modifier: Modifier = Modifier, grosor: Dp = 4.dp) {
    val app = LocalApp.current
    val e by app.mando.estado.collectAsState()
    val pos by rememberPosicion()
    val dur = e.duracionMs.coerceAtLeast(1)
    var pedida by remember { mutableStateOf<Long?>(null) }
    // Tras buscar, se queda donde se soltó hasta que el reproductor llega.
    LaunchedEffect(pedida) { if (pedida != null) { delay(700); pedida = null } }
    val p = pedida ?: pos
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(tiempo(p), Modifier.widthIn(min = 38.dp), fontSize = 11.sp, color = Paleta.TextoSec, textAlign = TextAlign.End)
        Spacer(Modifier.width(8.dp))
        Deslizador(p / dur.toFloat(), "Posición", Modifier.weight(1f), grosor, marcas = listOf(e.puntoA, e.puntoB).filter { it >= 0 }.map { it / dur.toFloat() }) { v -> (v * dur).toLong().let { pedida = it; app.mando.buscar(it) } }
        Spacer(Modifier.width(8.dp))
        Text(tiempo(e.duracionMs), Modifier.widthIn(min = 38.dp), fontSize = 11.sp, color = Paleta.TextoSec)
    }
}

@Composable
fun ControlesPrincipales(grande: Boolean = false) {
    val app = LocalApp.current
    val e by app.mando.estado.collectAsState()
    val destino by app.mando.destino.collectAsState()
    val cargando by app.motor.cargando.collectAsState()
    val hay = e.actual != null
    val t = if (grande) 48.dp else 34.dp
    val l = if (grande) 30.dp else 22.dp
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (grande) 14.dp else 8.dp)) {
        BotonIcono(Iconos.Aleatorio, "Aleatorio", tamano = t, lado = l * 0.85f, activo = e.aleatorio, habilitado = hay) { app.mando.aleatorio(!e.aleatorio) }
        BotonIcono(Iconos.Anterior, "Anterior", tamano = t, lado = l, color = Paleta.Texto, habilitado = hay) { app.mando.anterior() }
        BotonReproducir(
            e.reproduciendo, if (grande) 68.dp else 38.dp, if (esEscena || (esCristal && !grande)) Paleta.Texto else Paleta.Primario, if (esEscena || (esCristal && !grande)) Paleta.Lienzo.copy(alpha = 1f) else Paleta.SobrePrimario,
            cargando && destino == Destino.PC,
        ) { app.mando.alternar() }
        BotonIcono(Iconos.Siguiente, "Siguiente", tamano = t, lado = l, color = Paleta.Texto, habilitado = hay && (e.siguiente >= 0 || e.repetir != Repetir.NO)) { app.mando.siguiente() }
        BotonIcono(if (e.repetir == Repetir.UNA) Iconos.RepetirUna else Iconos.Repetir, "Repetir", tamano = t, lado = l * 0.85f, activo = e.repetir != Repetir.NO, habilitado = hay) {
            app.mando.repetir(when (e.repetir) { Repetir.NO -> Repetir.TODO; Repetir.TODO -> Repetir.UNA; Repetir.UNA -> Repetir.NO })
        }
    }
}

@Composable
fun Volumen(modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val v by app.mando.volumen.collectAsState()
    var antes by remember { mutableStateOf(50) }
    val n = v ?: return
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        BotonIcono(if (n == 0) Iconos.SonidoOff else if (n < 50) Iconos.VolBajo else Iconos.VolAlto, if (n == 0) "Quitar silencio" else "Silenciar", tamano = 32.dp, lado = 20.dp) { if (n == 0) app.mando.fijarVolumen(antes) else { antes = n; app.mando.fijarVolumen(0) } }
        Deslizador(n / 100f, "Volumen", Modifier.width(96.dp).rueda { app.mando.fijarVolumen((n + it * 5).coerceIn(0, 100)) }, enVivo = true) { app.mando.fijarVolumen((it * 100).roundToInt()) }
    }
}

/** La rueda del ratón sobre algo: +1 hacia arriba, −1 hacia abajo. */
@OptIn(ExperimentalComposeUiApi::class)
private fun Modifier.rueda(f: (Int) -> Unit) = onPointerEvent(PointerEventType.Scroll) { e -> val d = e.changes.first().scrollDelta.y; if (d != 0f) f(if (d < 0) 1 else -1) }

/** La barra de abajo: lo que suena, los controles y los paneles. En Cristal flota como una cápsula de vidrio. */
@Composable
fun BarraReproduccion() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val e by app.mando.estado.collectAsState()
    val destino by app.mando.destino.collectAsState()
    val conexion by app.movil.conexion.collectAsState()
    val movil by app.movil.emparejado.collectAsState()
    val c = e.actual
    val forma = when { esCristal -> RoundedCornerShape(26.dp); esMaterial -> RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp); else -> RoundedCornerShape(0.dp) }
    Column(Modifier.padding(horizontal = if (esCristal) 12.dp else 0.dp).padding(bottom = if (esCristal) 12.dp else 0.dp)) {
        Row(
            Modifier.fillMaxWidth().height(80.dp).clip(forma).background(if (esCristal) Paleta.Superficie else if (esMaterial) Paleta.Superficie else Paleta.Lienzo).then(if (esCristal) Modifier.border(1.dp, Paleta.Borde, forma) else Modifier).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                if (c != null) {
                    Box(Modifier.clickable(remember { MutableInteractionSource() }, null) { nav.reproductor = true }.semantics { contentDescription = "Abrir el reproductor" }) { Portada(c.uri, Modifier.size(54.dp), lado = 120, forma = RoundedCornerShape(Formas.miniatura)) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f, fill = false)) {
                        Text(c.titulo, Modifier.clickable(remember { MutableInteractionSource() }, null) { nav.reproductor = true }, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                        Text(c.artista, Modifier.clickable(remember { MutableInteractionSource() }, null) { c.artistas.firstOrNull()?.let { nav.ir(Pantalla.Artista(it)) } }, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = Paleta.TextoSec)
                    }
                    Spacer(Modifier.width(6.dp))
                    BotonFavorita(c)
                } else Text("Nada sonando", color = Paleta.TextoSec)
            }
            Column(Modifier.weight(1.25f).widthIn(max = 640.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                ControlesPrincipales()
                Progreso(Modifier.fillMaxWidth())
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                BotonIcono(Iconos.Letra, "Letra", activo = nav.panel == Panel.LETRA) { nav.alternar(Panel.LETRA) }
                BotonIcono(Iconos.ColaMusica, "Cola", activo = nav.panel == Panel.COLA) { nav.alternar(Panel.COLA) }
                BotonIcono(if (destino == Destino.MOVIL) Iconos.Movil else Iconos.Aparatos, "Aparatos", activo = nav.panel == Panel.APARATOS || destino == Destino.MOVIL) { nav.alternar(Panel.APARATOS) }
                Volumen()
                BotonIcono(Iconos.Ampliar, "Reproductor grande", habilitado = c != null) { nav.reproductor = true }
            }
        }
        // Dónde suena, cuando no es solo aquí: como el aviso verde de Spotify.
        if (destino == Destino.MOVIL && conexion == Conexion.CONECTADO) Row(
            Modifier.fillMaxWidth().height(26.dp).then(if (esCristal) Modifier.padding(horizontal = 24.dp) else Modifier.background(Paleta.Primario)).clickable { nav.panel = Panel.APARATOS }.padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically,
        ) {
            val color = if (esCristal) Paleta.Primario else Paleta.SobrePrimario
            Icon(Iconos.VolAlto, null, Modifier.size(15.dp), tint = color); Spacer(Modifier.width(6.dp))
            Text("Escuchando en ${movil?.nombre ?: "el móvil"}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = color)
        }
    }
}

@Composable
fun BotonFavorita(c: Cancion, tamano: Dp = 34.dp) {
    val app = LocalApp.current
    val f by app.biblioteca.favoritas.collectAsState()
    val es = f.any { it.id == c.id }
    val ambito = rememberCoroutineScope()
    BotonIcono(if (es) Iconos.Corazon else Iconos.CorazonVacio, if (es) "Quitar de favoritas" else "Añadir a favoritas", tamano = tamano, lado = tamano * 0.55f, color = if (es) Paleta.Primario else Paleta.TextoSec) { ambito.launchSeguro { app.biblioteca.alternarFavorita(c) } }
}
