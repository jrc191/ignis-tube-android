package dev.arranque.musica.presentation

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import dev.arranque.musica.presentation.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Ventanas del reproductor (salida de audio, temporizador, velocidad, transición…) con la forma de cada estilo: en
 * Material, diálogos y filas en tarjetas; en Cristal, listas agrupadas con separaciones finas y la ✓ del acento; en
 * Escena, hojas que suben desde abajo con filas planas y lo elegido en verde.
 */

/** Título de una hoja: a la izquierda en Material; centrado en Cristal y Escena. */
@Composable
fun TituloHoja(titulo: String, detalle: String? = null) {
    val centrado = esCristal || esEscena
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = if (centrado) 2.dp else 8.dp, bottom = if (centrado) 14.dp else 8.dp),
        horizontalAlignment = if (centrado) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Text(
            titulo, fontSize = if (esEscena) 18.sp else if (esCristal) 17.sp else 20.sp, fontFamily = Manrope, color = Paleta.Texto,
            fontWeight = if (esEscena) FontWeight.ExtraBold else FontWeight.SemiBold, textAlign = if (centrado) TextAlign.Center else TextAlign.Start,
        )
        if (detalle != null) Text(detalle, fontSize = 13.sp, color = Paleta.TextoSec, textAlign = if (centrado) TextAlign.Center else TextAlign.Start, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Ventana corta del reproductor: un diálogo en Material y Cristal (y en la tele) y una hoja en Escena. `botones` van
 * abajo a la derecha, como en los diálogos.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Ventana(titulo: String, alCerrar: () -> Unit, detalle: String? = null, botones: @Composable RowScope.() -> Unit, contenido: @Composable ColumnScope.() -> Unit) {
    if (!esEscena || dev.arranque.musica.tele.Tele.activa) {
        Dialogo(
            onDismissRequest = alCerrar, containerColor = Paleta.Elevada,
            title = { Text(titulo) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (detalle != null) Text(detalle, Modifier.padding(bottom = 8.dp), fontSize = 13.sp, color = Paleta.TextoSec)
                    contenido()
                }
            },
            confirmButton = { Row(content = botones) },
        )
        return
    }
    Hoja(onDismissRequest = alCerrar, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        TituloHoja(titulo, detalle)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), content = contenido)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically, content = botones)
    }
}

/** Las filas de una elección juntas: en Cristal, en una tarjeta redondeada; en los demás, sueltas. */
@Composable
fun GrupoEleccion(margen: Boolean = true, contenido: @Composable ColumnScope.() -> Unit) {
    val lados = if (margen && !esEscena) Modifier.padding(horizontal = 16.dp) else Modifier
    if (esCristal) Column(
        lados.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paleta.Texto.copy(alpha = if (Paleta.datos.oscuro) 0.08f else 0.05f)), content = contenido,
    )
    else Column(lados.fillMaxWidth(), content = contenido)
}

/** Una opción de un [GrupoEleccion]. `ultima` quita la separación de debajo en Cristal; `lados`, el margen propio en Escena. */
@Composable
fun FilaEleccion(titulo: String, detalle: String?, elegida: Boolean, icono: ImageVector? = null, ultima: Boolean = false, lados: Boolean = true, alPulsar: () -> Unit) {
    val base = Modifier.fillMaxWidth()
    val pulsable = Modifier.selectable(elegida, role = Role.RadioButton, onClick = alPulsar)
    val modifier = when {
        esCristal -> base.then(if (ultima) Modifier else Modifier.separacionCristal(if (icono != null) 52.dp else 16.dp)).then(pulsable).heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 9.dp)
        esEscena -> base.then(pulsable).heightIn(min = 56.dp).padding(horizontal = if (lados) 24.dp else 0.dp, vertical = 8.dp)
        // En Material, las que llevan detalle o icono son tarjetas; las de una sola línea, filas sencillas.
        detalle != null || icono != null -> base.padding(vertical = 3.dp).clip(RoundedCornerShape(16.dp)).background(if (elegida) Paleta.ContenedorPrimario else Paleta.Tonal.copy(alpha = 0.5f)).then(pulsable).padding(16.dp)
        else -> base.then(pulsable).padding(vertical = 14.dp)
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (icono != null) {
            Icon(
                icono, null, Modifier.size(if (esCristal) 20.dp else 24.dp),
                tint = when { esEscena -> if (elegida) Paleta.Primario else Paleta.TextoSec; esCristal -> Paleta.Texto.copy(alpha = 0.7f); else -> Paleta.Secundario },
            )
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                titulo, fontSize = 16.sp, fontWeight = if (esEscena) FontWeight.SemiBold else FontWeight.Normal,
                color = if (elegida && !esCristal && (esEscena || (detalle == null && icono == null))) Paleta.Primario else Paleta.Texto,
            )
            if (detalle != null) Text(detalle, fontSize = 13.sp, color = Paleta.TextoSec)
        }
        if (elegida) Icon(Iconos.Check, "Elegida", Modifier.size(22.dp), tint = Paleta.Primario)
    }
}

// ---------- Salida de audio ----------

/** Por dónde suena ahora. `externa`: no es el altavoz del móvil (auriculares, Bluetooth, USB…). */
data class SalidaAudio(val id: Int?, val nombre: String, val tipo: Int, val externa: Boolean)

private val TIPOS_SALIDA: Map<Int, String> = buildMap {
    put(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, if (dev.arranque.musica.tele.Tele.enPc) "Altavoces" else "Altavoz del móvil")
    put(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, "Auriculares con cable"); put(AudioDeviceInfo.TYPE_WIRED_HEADSET, "Auriculares con cable")
    put(AudioDeviceInfo.TYPE_USB_DEVICE, "Dispositivo USB"); put(AudioDeviceInfo.TYPE_USB_HEADSET, "Auriculares USB")
    put(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, "Bluetooth"); put(AudioDeviceInfo.TYPE_HDMI, "HDMI")
    put(AudioDeviceInfo.TYPE_LINE_ANALOG, "Salida de línea"); put(AudioDeviceInfo.TYPE_HEARING_AID, "Audífono")
    // Bluetooth LE Audio (Android 12+): los auriculares nuevos salen por aquí y antes no aparecían.
    put(26, "Bluetooth"); put(27, "Altavoz Bluetooth")
}

private fun AudioDeviceInfo.nombreVisible(): String =
    productName?.toString()?.trim()?.takeIf { it.isNotEmpty() && type != AudioDeviceInfo.TYPE_BUILTIN_SPEAKER } ?: TIPOS_SALIDA[type] ?: "Otra salida"

internal fun iconoSalida(tipo: Int): ImageVector = when (tipo) {
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_HDMI, AudioDeviceInfo.TYPE_LINE_ANALOG, 27 -> Iconos.Altavoz
    else -> Iconos.Auriculares
}

private fun salidas(audio: AudioManager): List<AudioDeviceInfo> =
    audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { it.type in TIPOS_SALIDA }.distinctBy { it.type to it.nombreVisible() }

/** La salida elegida en la app o, en automático, la que usa Android para la música. */
private fun salidaActual(audio: AudioManager, elegida: Int?): SalidaAudio? {
    val todas = salidas(audio)
    val d = todas.firstOrNull { it.id == elegida }
        ?: (if (Build.VERSION.SDK_INT >= 33) {
            val musica = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            runCatching { audio.getAudioDevicesForAttributes(musica) }.getOrNull()?.firstOrNull { it.type in TIPOS_SALIDA }
        } else null)
        // Antes de Android 13 no se puede preguntar: Android prefiere lo que se conecta al altavoz.
        ?: todas.firstOrNull { it.type != AudioDeviceInfo.TYPE_BUILTIN_SPEAKER } ?: todas.firstOrNull() ?: return null
    return SalidaAudio(d.id, d.nombreVisible(), d.type, d.type != AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
}

/** [salidaActual] que se actualiza al conectar o desconectar algo. */
@Composable
fun rememberSalidaActual(elegida: Int?): SalidaAudio? {
    val ctx = LocalContext.current
    val audio = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    var actual by remember(elegida) { mutableStateOf(salidaActual(audio, elegida)) }
    DisposableEffect(elegida) {
        val aviso = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(nuevos: Array<out AudioDeviceInfo>?) { actual = salidaActual(audio, elegida) }
            override fun onAudioDevicesRemoved(quitados: Array<out AudioDeviceInfo>?) { actual = salidaActual(audio, elegida) }
        }
        audio.registerAudioDeviceCallback(aviso, Handler(Looper.getMainLooper()))
        onDispose { audio.unregisterAudioDeviceCallback(aviso) }
    }
    return actual
}

/** Ignis Tube: el otro aparato en el que se está escuchando, o null si es este. */
@Composable
internal fun rememberOtroAparato(): dev.arranque.musica.red.AparatoRed? {
    val vista by dev.arranque.musica.tube.Aparatos.vista.collectAsState()
    return dev.arranque.musica.tube.Aparatos.otro(vista)
}

/** Hoja para elegir por dónde suena. Arriba, por dónde suena ahora, y abajo el volumen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HojaSalida(seleccion: Int?, alElegir: (Int?) -> Unit, alCerrar: () -> Unit) {
    val ctx = LocalContext.current
    val audio = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val actual = rememberSalidaActual(seleccion)
    val enOtro = rememberOtroAparato() != null
    // Se vuelve a leer cuando cambia la actual: al conectar unos auriculares con la hoja abierta, aparecen.
    val dispositivos = remember(actual) { salidas(audio) }
    fun masOpciones() {
        alCerrar()
        try { ctx.startActivity(Intent("android.settings.panel.action.VOLUME").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (_: Exception) { try { ctx.startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {} }
    }
    Hoja(onDismissRequest = alCerrar, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        TituloHoja(if (esEscena) "Conectar" else "Salida de audio")
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            // Ignis Tube: los demás aparatos van primero. Si suena en otro, lo de por dónde sale aquí no viene al caso.
            dev.arranque.musica.tube.FilasAparatos(alCerrar)
            if (enOtro) { Spacer(Modifier.height(24.dp)); return@Column }
            if (actual != null) Row(
                Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp).fillMaxWidth().clip(RoundedCornerShape(if (esEscena) 8.dp else 20.dp)).background(Paleta.Texto.copy(alpha = 0.07f)).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(iconoSalida(actual.tipo), null, Modifier.size(34.dp), tint = Paleta.Primario)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Escuchando en", fontSize = 13.sp, color = Paleta.TextoSec)
                    Text(actual.nombre, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope, color = Paleta.Primario, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            GrupoEleccion {
                FilaEleccion("Automático", if (dev.arranque.musica.tele.Tele.enPc) "La que tenga elegida ${dev.arranque.musica.tele.Tele.sistemaPc}" else "Como decida Android al conectar algo", seleccion == null, Iconos.Altavoz) { alElegir(null); alCerrar() }
                dispositivos.forEach { d ->
                    val nombre = d.nombreVisible()
                    FilaEleccion(nombre, TIPOS_SALIDA[d.type]?.takeIf { it != nombre }, seleccion == d.id, iconoSalida(d.type)) { alElegir(d.id); alCerrar() }
                }
                FilaEleccion("Más opciones del sistema", if (dev.arranque.musica.tele.Tele.enPc) "Los ajustes de sonido ${dev.arranque.musica.tele.Tele.delSistema}" else "Bluetooth, Cast y otros altavoces", false, Iconos.Ajustes, ultima = true) { masOpciones() }
            }
            ControlVolumen(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 12.dp))
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Por dónde suena, bajo los botones del reproductor de Escena: el icono y, si no es el altavoz del móvil, su nombre en verde. */
@Composable
internal fun BotonSalidaEscena(elegida: Int?, modifier: Modifier = Modifier, alPulsar: () -> Unit) {
    val s = rememberSalidaActual(elegida)
    val otro = rememberOtroAparato()
    val externa = otro != null || s?.externa == true
    Row(
        modifier.height(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Salida de audio", onClick = alPulsar).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (otro != null) dev.arranque.musica.tube.iconoAparato(otro.aparato) else if (s != null) iconoSalida(s.tipo) else Iconos.Altavoz, "Salida de audio", Modifier.size(24.dp), tint = if (externa) Paleta.Primario else Color.White)
        if (externa) Text(otro?.nombre ?: s!!.nombre, Modifier.padding(start = 10.dp).weight(1f, fill = false), fontSize = 13.sp, color = Paleta.Primario, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
