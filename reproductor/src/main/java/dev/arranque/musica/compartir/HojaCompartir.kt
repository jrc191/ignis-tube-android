package dev.arranque.musica.compartir

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import dev.arranque.musica.presentation.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import dev.arranque.musica.presentation.deslizableEnFila
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.Letra
import dev.arranque.musica.domain.LetraEnVideo
import dev.arranque.musica.domain.ReglasVideo
import dev.arranque.musica.domain.SincroniaVideo
import dev.arranque.musica.domain.TramoVideo
import dev.arranque.musica.domain.Trozo
import dev.arranque.musica.domain.TrozoVideo
import dev.arranque.musica.domain.formatearTiempo
import dev.arranque.musica.escena.EncajeVideo
import dev.arranque.musica.presentation.Ajustes
import dev.arranque.musica.presentation.BarraProgreso
import dev.arranque.musica.presentation.BotonSobreImagen
import dev.arranque.musica.presentation.ChipFiltro
import dev.arranque.musica.presentation.CachePortadas
import dev.arranque.musica.presentation.ColorPortada
import dev.arranque.musica.presentation.ContenedorMusica
import dev.arranque.musica.presentation.Hoja
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.SelectorSegmentado
import dev.arranque.musica.presentation.TituloHoja
import dev.arranque.musica.tube.imagenApaisada
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Compartir una canción como en las apps de música: arriba la tarjeta tal como saldrá (la canción o su videoclip) con
 * varios fondos para elegir, también una foto propia; abajo, a dónde mandarla: copiar el enlace, WhatsApp, Instagram
 * Stories, SMS, la galería o cualquier otra app. Solo salen las apps instaladas. El vídeo lleva debajo la letra, a su tiempo;
 * `desfaseLetraMs` es lo que se ha adelantado a mano en el reproductor. `sonandoEn`: por dónde va la canción, o null si no es la
 * que suena; el vídeo empieza justo ahí.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HojaCompartir(c: Cancion, videoclip: String?, desfaseLetraMs: Long = 0, sonandoEn: () -> Long? = { null }, alCerrar: () -> Unit) {
    // El momento en que se le dio a compartir: la música sigue mientras se elige.
    val momento = remember { sonandoEn() }
    val ctx = LocalContext.current
    val ambito = rememberCoroutineScope()
    val envio = remember { EnviarCancion(ctx) }
    var esVideo by remember { mutableStateOf(false) }
    var fondo by remember { mutableStateOf(FondoTarjeta.DIFUMINADO) }
    var propia by remember { mutableStateOf<Bitmap?>(null) }
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) ambito.launch { leerFoto(ctx, uri)?.let { propia = it; fondo = FondoTarjeta.PROPIA } }
    }
    // Las imágenes de la tarjeta: la portada y, para la del vídeo musical, la miniatura del videoclip.
    val datos by produceState<DatosTarjeta?>(null, c.id, videoclip, propia) {
        val portada = CachePortadas.obtener(ctx, c.uri, 900)
        val color = withContext(Dispatchers.Default) { portada?.let { ColorPortada.principal(it) } }?.toArgb() ?: android.graphics.Color.rgb(0x3A, 0x3A, 0x3A)
        val logo = ContextCompat.getDrawable(ctx, dev.arranque.musica.R.mipmap.ic_launcher)
        fun con(imagen: Bitmap?) = DatosTarjeta(c.titulo, c.artistas.joinToString(", ").ifEmpty { c.artista }, portada, imagen, propia, color, "Ignis Tube", logo)
        // Primero con lo que ya hay, para no esperar a la red.
        if (value == null) value = con(null)
        value = con(videoclip?.let { imagenApaisada(ReglasVideo.miniatura(it)) } ?: value?.imagen)
    }
    val pie = Ajustes.pieTarjeta
    val tarjeta by produceState<Bitmap?>(null, datos, fondo, esVideo, pie) {
        val d = datos ?: return@produceState
        value = withContext(Dispatchers.Default) { if (esVideo) TarjetaCancion.video(ctx, d, pie) else TarjetaCancion.cancion(ctx, d, fondo, pie) }
    }
    // El vídeo se prepara al elegir «Vídeo musical», para que al pulsar un destino ya esté; al cerrar la hoja se deja.
    var pedido by remember { mutableStateOf(false) }
    if (esVideo) pedido = true
    val hayDatos = datos != null
    val descarga = remember(videoclip, pedido) { if (videoclip != null && pedido) DescargaTarjeta(ctx, videoclip) else null }
    DisposableEffect(descarga) { onDispose { descarga?.close() } }
    LaunchedEffect(descarga) { descarga?.descargar() }
    // El trozo del vídeo que se comparte y lo que dura el vídeo (0 = aún no se sabe).
    var elegido by remember(videoclip) { mutableStateOf<Trozo?>(null) }
    var total by remember(videoclip) { mutableLongStateOf(0L) }
    // La letra y cómo encaja el vídeo con la canción: si suena, suele estar ya calculado (null = aún no se sabe).
    val letraVideo by produceState<LetraVideo?>(null, c.id, videoclip, pedido) {
        value = null
        if (videoclip != null && pedido) value = buscarLetra(ctx, c, videoclip)
    }
    val tramos = letraVideo?.tramos.orEmpty()
    // El segundo de la canción no es el del videoclip si este lleva introducción o cortes. Sin saberlo, el mismo.
    val trozo = elegido?.let { TrozoVideo.dentro(it, total) }
        ?: TrozoVideo.desde(if (momento == null) TrozoVideo.INICIO_MS else SincroniaVideo.posicion(tramos, momento, 0) ?: momento, total)
    val desde = trozo.inicioMs
    val conLetra = if (pie.letra) letraVideo else LetraVideo.NINGUNA
    val versosVista = remember(conLetra, trozo, desfaseLetraMs) { conLetra?.trozo(desde, trozo.finMs, desfaseLetraMs)?.let { LetraTarjeta(ctx, it) } }
    /** A qué parte de la canción corresponde el trozo, si se sabe. */
    val enCancion = SincroniaVideo.enCancion(tramos, desde)
    // Se monta al dejar quieta la barra un momento: así al pulsar un destino suele estar ya.
    val clip by produceState(EstadoVideoTarjeta(), c.id, descarga, hayDatos, trozo, pie, conLetra, letraVideo == null) {
        value = EstadoVideoTarjeta()
        val d = datos
        // Hasta saber si lleva letra y qué parte del vídeo es no se monta: habría que hacerlo dos veces.
        if (descarga == null || d == null || conLetra == null || letraVideo == null) return@produceState
        delay(900)
        value = try {
            val marco = withContext(Dispatchers.Default) { TarjetaCancion.marcoVideo(ctx, d, pie) }
            EstadoVideoTarjeta(1f, VideoTarjeta.crear(ctx, descarga, trozo, marco, { i, f ->
                LetraTarjeta(ctx, conLetra.trozo(i, f, desfaseLetraMs)).takeIf { !it.vacia }?.let { CapaLetra(it, TarjetaCancion.arribaLetra(pie)) }
            }) { value = EstadoVideoTarjeta(it) })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            EstadoVideoTarjeta(fallo = e.message ?: e.javaClass.simpleName)
        }
    }
    val clipActual by rememberUpdatedState(clip)
    var esperando by remember { mutableStateOf(false) }
    fun aviso(t: String) = Toast.makeText(ctx, t, Toast.LENGTH_SHORT).show()
    val enlace = envio.enlace(c, videoclip, esVideo, desde)
    /** El vídeo cuando esté; null si no se ha podido hacer (y se avisa de que va la imagen). */
    suspend fun esperarVideo(): File? {
        esperando = true
        try { snapshotFlow { clipActual }.first { it.acabado } } finally { esperando = false }
        return clipActual.archivo.also { if (it == null) aviso("No se pudo preparar el vídeo: va la imagen") }
    }
    /** Guarda la tarjeta (o espera al vídeo) y la manda; si la app no la abre, lo dice. */
    fun mandar(accion: (File) -> Boolean) {
        val b = tarjeta ?: return
        if (esperando) return
        ambito.launch {
            val f = (if (esVideo) esperarVideo() else null) ?: withContext(Dispatchers.IO) { runCatching { TarjetaCancion.guardar(ctx, b) }.getOrNull() }
            if (f != null && accion(f)) alCerrar() else aviso("No se pudo compartir")
        }
    }

    var ampliada by remember { mutableStateOf(false) }
    /** Por dónde va la vista previa dentro del trozo. */
    var enTrozo by remember { mutableLongStateOf(0L) }
    /** La tarjeta tal como saldrá, con el vídeo en marcha en su hueco. */
    val vista: @Composable () -> Unit = {
        val b = tarjeta
        if (b == null) BarraProgreso(Modifier.width(90.dp))
        else Crossfade(b, label = "tarjeta") { Image(it.asImageBitmap(), "Así se verá al compartir", Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
        if (esVideo && descarga != null && b != null) BoxWithConstraints(Modifier.fillMaxSize()) {
            // En el mismo sitio en el que irá al montarlo.
            val h = TarjetaCancion.HUECO_VIDEO; val e = maxWidth / TarjetaCancion.ANCHO
            VistaTrozo(descarga, trozo, Modifier.offset(e * h.left, e * h.top).size(e * h.width(), e * h.height()).clip(RoundedCornerShape(e * 22f)), { enTrozo = it }) { total = it }
            if (versosVista != null && !versosVista.vacia) Canvas(Modifier.offset(y = e * TarjetaCancion.arribaLetra(pie)).size(maxWidth, e * LetraTarjeta.ALTO.toFloat())) {
                scale(size.width / TarjetaCancion.ANCHO, Offset.Zero) { versosVista.pintar(drawContext.canvas.nativeCanvas, enTrozo) }
            }
        }
    }
    if (ampliada) TarjetaAmpliada(if (esVideo) TarjetaCancion.HUECO_VIDEO else TarjetaCancion.CAJA_CANCION, { ampliada = false }, vista)

    Hoja(onDismissRequest = alCerrar, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            TituloHoja("Compartir")
            val alto = (LocalConfiguration.current.screenHeightDp * 0.46f).dp
            Box(Modifier.fillMaxWidth().height(alto), contentAlignment = Alignment.Center) {
                Box(Modifier.height(alto).aspectRatio(9f / 16f).clip(RoundedCornerShape(16.dp)).background(Paleta.Tonal).clickable(onClickLabel = "Ampliar") { ampliada = true }, contentAlignment = Alignment.Center) {
                    // Ampliada, el vídeo solo se decodifica una vez.
                    if (!ampliada) vista()
                    BotonSobreImagen(Iconos.Ampliar, "Ampliar", Modifier.align(Alignment.TopEnd).padding(8.dp)) { ampliada = true }
                }
            }
            Spacer(Modifier.height(16.dp))
            if (videoclip != null) SelectorSegmentado(
                listOf(false to "Canción", true to "Vídeo musical"), esVideo, Modifier.padding(horizontal = 48.dp),
            ) { esVideo = it }
            if (esVideo && clip.fallo == null) SelectorTrozo(trozo, total, tramos, { enTrozo }, Modifier.padding(horizontal = 20.dp).padding(top = 16.dp)) { elegido = it }
            // El vídeo va sin sonido: para que la letra cuadre, en el sticker de música hay que elegir esta misma parte.
            val sticker = if (esVideo) enCancion else momento
            if (sticker != null) Text("El sticker de música, desde ${formatearTiempo(sticker)} de la canción", Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = if (esVideo) 4.dp else 14.dp), fontSize = 12.sp, color = Paleta.TextoSec, textAlign = TextAlign.Center)
            // El alto no cambia al acabar: la barra no se mueve bajo el dedo.
            if (esVideo) Column(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (clip.archivo != null) Text("Listo para compartir", Modifier.padding(top = 8.dp), fontSize = 13.sp, color = Paleta.TextoSec)
                else if (clip.fallo == null) {
                    BarraProgreso({ clip.progreso }, Modifier.width(180.dp))
                    Text(if (letraVideo == null) "Encajando la canción con el vídeo…" else if (esperando) "En cuanto esté el vídeo, se envía…" else "Preparando el vídeo…", Modifier.padding(top = 8.dp), fontSize = 13.sp, color = Paleta.TextoSec)
                } else Text("No se pudo preparar el vídeo: se compartirá la imagen\n(${clip.fallo})", fontSize = 13.sp, color = Paleta.TextoSec, textAlign = TextAlign.Center)
            }
            if (!esVideo) Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)) {
                val color = datos?.let { Color(it.color) } ?: Paleta.Tonal
                MuestraFondo(FondoTarjeta.DIFUMINADO, fondo, datos?.portada, Brush.linearGradient(listOf(color, color))) { fondo = it }
                MuestraFondo(FondoTarjeta.COLOR, fondo, null, Brush.linearGradient(listOf(color, color))) { fondo = it }
                MuestraFondo(FondoTarjeta.DEGRADADO, fondo, null, Brush.verticalGradient(listOf(color, Color(0xFF121212)))) { fondo = it }
                MuestraFondo(FondoTarjeta.PROPIA, fondo, propia, Brush.linearGradient(listOf(Paleta.Tonal, Paleta.Tonal)), if (propia == null) Iconos.Mas else null) {
                    // Ya elegida, tocarla otra vez deja cambiarla.
                    if (propia == null || fondo == FondoTarjeta.PROPIA) galeria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    else fondo = it
                }
            }
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MarcaTarjeta.entries.forEach { m -> ChipFiltro(m.etiqueta, pie.marca == m) { Ajustes.fijarPieTarjeta(pie.copy(marca = m)) } }
                if (esVideo) ChipFiltro("Texto «Vídeo musical»", pie.rotulo) { Ajustes.fijarPieTarjeta(pie.copy(rotulo = !pie.rotulo)) }
                if (esVideo && letraVideo?.motivo == null) ChipFiltro("Letra", pie.letra) { Ajustes.fijarPieTarjeta(pie.copy(letra = !pie.letra)) }
            }
            if (esVideo && pie.letra) letraVideo?.motivo?.let {
                Text("Va sin letra: $it", Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 8.dp), fontSize = 12.sp, color = Paleta.TextoSec, textAlign = TextAlign.Center)
            }
            HorizontalDivider(Modifier.padding(top = 18.dp), color = Paleta.Borde.copy(alpha = 0.6f))
            Row(
                Modifier.fillMaxWidth().deslizableEnFila().padding(horizontal = 12.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                DestinoEnvio("Copiar enlace", Iconos.Enlace) { envio.copiar(enlace); if (Build.VERSION.SDK_INT < 33) aviso("Enlace copiado"); alCerrar() }
                envio.instagram?.let { p ->
                    DestinoEnvio("Stories", null, p) { mandar { f -> envio.copiar(enlace); envio.aStories(f).also { if (it) aviso(if (f.extension == "mp4") "Enlace copiado. Añade la canción con el sticker de música" + (enCancion?.let { t -> ", desde ${formatearTiempo(t)}" } ?: "") else "Enlace copiado: pégalo con el sticker de enlace") } } }
                }
                envio.whatsapp?.let { p -> DestinoEnvio("WhatsApp", Iconos.Mensaje, p) { mandar { envio.aWhatsApp(it, envio.texto(c, enlace)) } } }
                DestinoEnvio("SMS", Iconos.Mensaje) { if (envio.porSms(envio.texto(c, enlace))) alCerrar() else aviso("No hay app de mensajes") }
                if (Build.VERSION.SDK_INT >= 29) DestinoEnvio(if (esVideo) "Guardar vídeo" else "Guardar imagen", Iconos.Descargar) {
                    val b = tarjeta ?: return@DestinoEnvio
                    if (esperando) return@DestinoEnvio
                    ambito.launch {
                        val f = if (esVideo) esperarVideo() else null
                        val nombre = "${c.titulo} - ${c.artista}"
                        aviso(if (withContext(Dispatchers.IO) { if (f != null) envio.videoAGaleria(f, nombre) else envio.aGaleria(b, nombre) }) "Guardado en tu galería" else "No se pudo guardar")
                    }
                }
                DestinoEnvio("Más", Iconos.Mas3) { mandar { envio.aOtras(it, envio.texto(c, enlace)) } }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** La letra de la canción y los tramos en que encaja con el vídeo (se buscan aunque no haya letra); `motivo` dice por qué no se puede poner. */
private class LetraVideo(val letra: Letra?, val tramos: List<TramoVideo>, val motivo: String?) {
    fun trozo(inicioMs: Long, finMs: Long, desfaseMs: Long) = if (letra == null) emptyList() else LetraEnVideo.versos(letra, tramos, inicioMs, finMs, desfaseMs)

    companion object { val NINGUNA = LetraVideo(null, emptyList(), null) }
}

private suspend fun buscarLetra(ctx: android.content.Context, c: Cancion, videoclip: String): LetraVideo {
    val tramos = try {
        EncajeVideo.obtener(ctx, c, videoclip)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
    fun sin(motivo: String) = LetraVideo(null, tramos.orEmpty(), motivo)
    val letra = ContenedorMusica.obtener(ctx).letraLista(c) ?: return sin("esta canción no tiene letra guardada")
    if (!letra.sincronizada) return sin("la letra de esta canción no está sincronizada")
    if (tramos == null) return sin("no se ha podido encajar con el vídeo")
    return if (tramos.isEmpty()) sin("este vídeo lleva otra versión de la canción") else LetraVideo(letra, tramos, null)
}

/** Una foto de la galería, reducida a lo que cabe en la tarjeta y girada como toca. */
private suspend fun leerFoto(ctx: android.content.Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
    try {
        if (Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val e = maxOf(TarjetaCancion.ANCHO.toFloat() / info.size.width, TarjetaCancion.ALTO.toFloat() / info.size.height).coerceAtMost(1f)
            d.setTargetSize((info.size.width * e).toInt().coerceAtLeast(1), (info.size.height * e).toInt().coerceAtLeast(1))
        } else ctx.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 }) }
    } catch (_: Exception) {
        null
    }
}

@Composable
private fun MuestraFondo(f: FondoTarjeta, elegido: FondoTarjeta, imagen: Bitmap?, relleno: Brush, icono: ImageVector? = null, alElegir: (FondoTarjeta) -> Unit) {
    Box(
        Modifier.size(40.dp).border(2.dp, if (f == elegido) Paleta.Texto else Paleta.Texto.copy(alpha = 0.25f), CircleShape).padding(4.dp).clip(CircleShape).background(relleno)
            .clickable(role = Role.RadioButton, onClickLabel = f.etiqueta) { alElegir(f) },
        contentAlignment = Alignment.Center,
    ) {
        if (imagen != null) Image(imagen.asImageBitmap(), f.etiqueta, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        if (icono != null) Icon(icono, f.etiqueta, Modifier.size(20.dp), tint = Paleta.Texto)
    }
}

/** Un destino: su icono en un círculo (el de la propia app si es de otra) y el nombre debajo. */
@Composable
private fun DestinoEnvio(nombre: String, icono: ImageVector?, paquete: String? = null, alPulsar: () -> Unit) {
    val ctx = LocalContext.current
    Column(
        Modifier.width(80.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = alPulsar).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(54.dp).clip(CircleShape).background(Paleta.Tonal), contentAlignment = Alignment.Center) {
            val deApp = remember(paquete) { paquete?.let { runCatching { ctx.packageManager.getApplicationIcon(it).toBitmap(160, 160).asImageBitmap() }.getOrNull() } }
            if (deApp != null) Image(deApp, null, Modifier.fillMaxSize()) else if (icono != null) Icon(icono, null, Modifier.size(24.dp), tint = Paleta.Texto)
        }
        Spacer(Modifier.height(8.dp))
        Text(nombre, fontSize = 12.sp, color = Paleta.Texto, textAlign = TextAlign.Center, maxLines = 2, lineHeight = 15.sp)
    }
}
