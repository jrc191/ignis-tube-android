package dev.arranque.musica.presentation

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import dev.arranque.musica.presentation.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import dev.arranque.musica.domain.Versiones
import dev.arranque.musica.tele.Tele
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Lo que se enseña de una versión nueva. `bytes`: lo que pesa el APK, o 0 si no hay y solo se puede ver en GitHub. */
internal class DatosActualizacion(val tienes: String, val nueva: String, val bytes: Long, val clase: String?, val notas: String)

/**
 * Ventana con la versión nueva: cuál tienes, cuál llega, las novedades y la descarga, que se hace aquí y abre el instalador de
 * Android (sin pasar el APK a mano, también en la tele); en el PC se instala sola. Cada estilo la enseña a su manera; todos hacen lo mismo.
 */
@Composable
fun AvisoActualizacion() {
    val p = Actualizaciones.disponible ?: return
    val ctx = LocalContext.current
    val ambito = rememberCoroutineScope()
    val apk = Actualizaciones.apk ?: if (Tele.enPc) Versiones.instalador(p, Tele.enLinux) else Versiones.apk(p)
    var aviso by remember { mutableStateOf<String?>(null) }
    var trabajo by remember { mutableStateOf<Job?>(null) }
    val datos = remember(p, apk) {
        val prueba = Actualizaciones.dePrueba(ctx)
        val numero = apk?.takeIf { prueba }?.let { Versiones.numeroPrueba(it.nombre) }
        DatosActualizacion(
            // Las de prueba comparten versión: lo que cambia es el número de compilación.
            tienes = if (numero != null) "Nº ${Actualizaciones.codigoInstalado(ctx)}" else Actualizaciones.versionInstalada(ctx),
            nueva = if (numero != null) "Nº $numero" else (p.version?.toString() ?: p.etiqueta),
            bytes = apk?.bytes ?: 0,
            clase = if (prueba) "Versión de prueba" else if (p.previa) "Versión beta" else null,
            notas = (if (prueba) Versiones.origenPrueba(p.notas) else null) ?: Versiones.notasLegibles(p.notas),
        )
    }
    VentanaActualizacion(
        datos, Instalador.progreso, listo = apk != null && Instalador.listo == apk.nombre, aviso = aviso,
        alInstalar = {
            if (apk == null) {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(p.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                Actualizaciones.cerrar()
            } else { aviso = null; trabajo = ambito.launch { aviso = Instalador.instalar(ctx, apk) } }
        },
        alCancelar = { trabajo?.cancel() },
        alOmitir = { Actualizaciones.omitir() }, alCerrar = { Actualizaciones.cerrar() },
    )
}

@Composable
internal fun VentanaActualizacion(
    d: DatosActualizacion, progreso: Float?, listo: Boolean, aviso: String?,
    alInstalar: () -> Unit, alCancelar: () -> Unit, alOmitir: () -> Unit, alCerrar: () -> Unit,
) {
    val bajando = progreso != null
    val avance by animateFloatAsState(progreso ?: 0f, tween(ms(250)), label = "descarga")
    Dialogo(
        // Un toque fuera no tira la descarga: para eso está «Cancelar».
        onDismissRequest = { if (!bajando) alCerrar() },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).animateContentSize(tween(ms(220)))) {
                when {
                    esEscena -> ContenidoEscena(d, avance, bajando, listo)
                    esCristal -> ContenidoCristal(d, avance, bajando, listo)
                    else -> ContenidoMaterial(d, avance, bajando, listo)
                }
                if (Tele.enPc && d.bytes > 0) Text("Ignis Tube se cierra unos segundos y se vuelve a abrir sola, ya actualizada.", Modifier.fillMaxWidth().padding(top = 14.dp), fontSize = 13.sp, lineHeight = 18.sp, color = Paleta.TextoSec)
                aviso?.let {
                    Text(it, Modifier.fillMaxWidth().padding(top = 14.dp).semantics { liveRegion = LiveRegionMode.Polite }, fontSize = 13.sp, lineHeight = 18.sp, color = Paleta.Error)
                }
            }
        },
        confirmButton = {
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                if (bajando) BotonTonal(alCancelar, Modifier.fillMaxWidth().height(50.dp).conFoco(true)) { Text("Cancelar", fontWeight = FontWeight.SemiBold) }
                else {
                    Button(
                        onClick = alInstalar, modifier = Modifier.fillMaxWidth().height(50.dp).conFoco(true), shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = Paleta.Primario, contentColor = Paleta.SobrePrimario), elevation = null,
                    ) { Text(if (d.bytes <= 0) "Ver en GitHub" else if (Tele.enPc) "Actualizar" else if (listo) "Instalar" else "Descargar e instalar", fontWeight = FontWeight.Bold) }
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                        TextButton(alOmitir, Modifier.conFoco(false)) { Text("Omitir esta versión", color = Paleta.TextoSec) }
                        TextButton(alCerrar, Modifier.conFoco(false)) { Text("Ahora no", color = Paleta.Texto) }
                    }
                }
            }
        },
    )
}

/** En la tele, un aro en lo elegido con el mando; el botón `primero` lo está ya al abrir. En el móvil, nada. */
@Composable
private fun Modifier.conFoco(primero: Boolean): Modifier {
    if (!Tele.activa) return this
    var foco by remember { mutableStateOf(false) }
    val pedir = remember { FocusRequester() }
    if (primero) LaunchedEffect(Unit) { runCatching { pedir.requestFocus() } }
    return focusRequester(pedir).onFocusChanged { foco = it.hasFocus }.then(if (foco) Modifier.border(2.dp, Paleta.Texto, CircleShape).padding(4.dp) else Modifier)
}

// ---------- Lo que comparten ----------

@Composable
private fun LogoApp(lado: Dp, modifier: Modifier = Modifier, esquina: Dp = lado / 4) {
    val ctx = LocalContext.current
    val logo = remember { ContextCompat.getDrawable(ctx, dev.arranque.musica.R.mipmap.ic_launcher)?.toBitmap(192, 192)?.asImageBitmap() } ?: return
    Image(logo, null, modifier.size(lado).clip(RoundedCornerShape(esquina)))
}

private fun lema(listo: Boolean, bajando: Boolean) = if (bajando) "Bajando la versión nueva" else if (listo) "Descargada: falta instalarla" else "Hay una versión nueva"

private fun pesoYClase(d: DatosActualizacion) = listOfNotNull(d.clase, Versiones.tamano(d.bytes).ifEmpty { null }).joinToString(" · ")

/** «9,5 MB de 18,6 MB». */
private fun bajado(d: DatosActualizacion, avance: Float) = "${Versiones.tamano((d.bytes * avance).toLong()).ifEmpty { "0 MB" }} de ${Versiones.tamano(d.bytes)}"

private fun porciento(avance: Float) = "${(avance * 100).toInt()} %"

@Composable
private fun Notas(texto: String, modifier: Modifier = Modifier, color: Color = Paleta.TextoSec) {
    if (texto.isNotEmpty()) Text(texto, modifier, fontSize = 13.sp, lineHeight = 19.sp, color = color)
}

// ---------- Cristal: tarjetas de vidrio dentro de la ventana ----------

@Composable
private fun Vidrio(modifier: Modifier = Modifier, contenido: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background((if (Paleta.datos.oscuro) Color.White else Color.Black).copy(alpha = 0.07f)).padding(16.dp),
    content = contenido,
)

@Composable
private fun ContenidoCristal(d: DatosActualizacion, avance: Float, bajando: Boolean, listo: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        LogoApp(56.dp)
        Spacer(Modifier.width(14.dp))
        Column {
            Text("Ignis Tube", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Paleta.Texto)
            Text(lema(listo, bajando), fontSize = 14.sp, color = Paleta.TextoSec)
        }
    }
    Spacer(Modifier.height(18.dp))
    Vidrio {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Version("Tienes", d.tienes, Paleta.TextoSec, Modifier.weight(1f))
            Icon(Iconos.Arriba, null, Modifier.size(20.dp).rotate(90f), tint = Paleta.Primario)
            Version("Nueva", d.nueva, Paleta.Primario, Modifier.weight(1f))
        }
    }
    Spacer(Modifier.height(10.dp))
    Vidrio {
        if (bajando) {
            Row { Text("Descargando…", Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Paleta.Texto); Text(porciento(avance), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Paleta.Primario) }
            BarraProgreso({ avance }, Modifier.fillMaxWidth().padding(vertical = 10.dp).height(6.dp))
            Text(bajado(d, avance), fontSize = 13.sp, color = Paleta.TextoSec)
        } else {
            Text(pesoYClase(d), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Paleta.Texto)
            Notas(d.notas, Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun Version(rotulo: String, valor: String, color: Color, modifier: Modifier) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Text(rotulo, fontSize = 12.sp, color = Paleta.TextoSec)
    Text(valor, Modifier.padding(top = 4.dp), fontSize = if (valor.length > 9) 14.sp else 18.sp, fontWeight = FontWeight.SemiBold, color = color, textAlign = TextAlign.Center, maxLines = 2)
}

// ---------- Material: el logo en el centro, con el avance alrededor ----------

@Composable
private fun ContenidoMaterial(d: DatosActualizacion, avance: Float, bajando: Boolean, listo: Boolean) = Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
        if (bajando) CircularProgressIndicator({ avance }, Modifier.size(96.dp), color = Paleta.Primario, trackColor = Paleta.Borde, strokeWidth = 5.dp)
        LogoApp(64.dp, esquina = 32.dp)
    }
    Text(if (bajando) porciento(avance) else "Ignis Tube", Modifier.padding(top = 12.dp), fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = Paleta.Texto)
    Text(if (bajando) bajado(d, avance) else lema(listo, false), Modifier.padding(top = 2.dp), fontSize = 14.sp, color = Paleta.TextoSec)
    Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Ficha(d.tienes, Paleta.Borde.copy(alpha = 0.45f), Paleta.TextoSec, Modifier.weight(1f, fill = false))
        Icon(Iconos.Arriba, null, Modifier.size(18.dp).rotate(90f), tint = Paleta.TextoSec)
        Ficha(d.nueva, Paleta.Primario.copy(alpha = 0.2f), Paleta.Primario, Modifier.weight(1f, fill = false))
    }
    if (!bajando) {
        Text(pesoYClase(d), Modifier.padding(top = 12.dp), fontSize = 13.sp, color = Paleta.TextoSec)
        if (d.notas.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(16.dp)).background(Paleta.Superficie).padding(14.dp)) { Notas(d.notas) }
    }
}

@Composable
private fun Ficha(texto: String, fondo: Color, color: Color, modifier: Modifier) = Text(
    texto, modifier.clip(RoundedCornerShape(10.dp)).background(fondo).padding(horizontal = 12.dp, vertical = 6.dp),
    fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis,
)

// ---------- Escena: todo a lo grande, sin cajas ----------

@Composable
private fun ContenidoEscena(d: DatosActualizacion, avance: Float, bajando: Boolean, listo: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        LogoApp(32.dp, esquina = 6.dp)
        Text("Ignis Tube", Modifier.padding(start = 10.dp), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Paleta.Texto)
    }
    Text(
        if (bajando) porciento(avance) else if (listo) "Lista para instalar" else "Versión nueva",
        Modifier.padding(top = 16.dp), fontSize = if (bajando) 56.sp else 32.sp, lineHeight = if (bajando) 60.sp else 36.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope,
        letterSpacing = (-1).sp, color = Paleta.Texto,
    )
    if (bajando) {
        BarraProgreso({ avance }, Modifier.fillMaxWidth().padding(top = 12.dp).height(4.dp))
        Text(bajado(d, avance), Modifier.padding(top = 10.dp), fontSize = 14.sp, color = Paleta.TextoSec)
    }
    Row(Modifier.padding(top = if (bajando) 4.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(d.tienes, Modifier.weight(1f, fill = false), fontSize = 14.sp, color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Icon(Iconos.Arriba, null, Modifier.padding(horizontal = 8.dp).size(16.dp).rotate(90f), tint = Paleta.TextoSec)
        Text(d.nueva, Modifier.weight(1f, fill = false), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Paleta.Primario, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (!bajando) {
        Text(pesoYClase(d), Modifier.padding(top = 4.dp), fontSize = 14.sp, color = Paleta.TextoSec)
        Notas(d.notas, Modifier.padding(top = 16.dp), Paleta.Texto)
    }
}
