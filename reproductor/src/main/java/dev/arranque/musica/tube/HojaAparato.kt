package dev.arranque.musica.tube

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.compartir.MandoTeles
import dev.arranque.musica.domain.Repetir
import dev.arranque.musica.domain.UriEnLinea
import dev.arranque.musica.presentation.BotonPlay
import dev.arranque.musica.presentation.BotonTonal
import dev.arranque.musica.presentation.Deslizador
import dev.arranque.musica.presentation.Hoja
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.Manrope
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.Portada
import dev.arranque.musica.domain.formatearTiempo
import dev.arranque.musica.red.CancionMando
import dev.arranque.musica.red.EstadoTeleRed
import dev.arranque.musica.red.MandoReproductor
import dev.arranque.musica.red.OrdenRed
import dev.arranque.musica.red.TipoOrden
import kotlinx.coroutines.delay

/** Icono del aparato: la tele o el PC. */
internal fun iconoAparato(e: EstadoTeleRed?) = if (e?.aparato == EstadoTeleRed.APARATO_PC) IconosTube.Pc else IconosTube.Tele

/**
 * El mando completo de lo que suena en el PC (o en la tele): la canción, por dónde va, el volumen y su cola, en la que se puede
 * saltar o quitar. Con «Poner aquí la música», lo que se elija en el móvil suena allí.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HojaAparato(id: String, alCerrar: () -> Unit) {
    val teles by MandoTeles.teles.collectAsState()
    val elegido by EnTele.tele.collectAsState()
    val t = teles[id] ?: return alCerrar()
    val e = t.estado
    val c = e.cancion
    fun ordenar(o: OrdenRed) = MandoTeles.ordenar(id, o)
    fun ordenar(tipo: TipoOrden) = ordenar(OrdenRed(0, tipo.name))
    // Entre aviso y aviso, la posición la lleva el móvil.
    val pos by produceState(e.posicionMs, t.avisoMs, e.reproduciendo) {
        while (true) { value = e.posicionMs + if (e.reproduciendo) System.currentTimeMillis() - t.avisoMs else 0; delay(500) }
    }
    var arrastre by remember { mutableStateOf<Float?>(null) }
    var volumen by remember(e.volumen) { mutableStateOf(e.volumen?.toFloat()) }

    Hoja(onDismissRequest = alCerrar, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(iconoAparato(e), null, Modifier.size(20.dp), tint = Paleta.Primario)
                Spacer(Modifier.width(8.dp))
                Text(e.nombre, Modifier.weight(1f), color = Paleta.Primario, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                BotonTonal(onClick = { if (elegido == id) EnTele.soltar() else EnTele.manejar(id) }) { Text(if (elegido == id) "Dejar de poner música aquí" else "Poner aquí la música", fontSize = 12.sp) }
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PortadaMando(c, 72)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(c?.titulo ?: "Nada sonando", fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(c?.artista.orEmpty(), color = Paleta.TextoSec, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (c != null) {
                val dur = e.duracionMs.coerceAtLeast(1).toFloat()
                Deslizador((arrastre ?: (pos / dur)).coerceIn(0f, 1f), { arrastre = it }, onValueChangeFinished = { arrastre?.let { ordenar(OrdenRed(0, TipoOrden.BUSCAR.name, ms = (it * dur).toLong())) }; arrastre = null })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatearTiempo(arrastre?.let { (it * dur).toLong() } ?: pos.coerceAtMost(e.duracionMs)), fontSize = 12.sp, color = Paleta.TextoSec)
                    Text(formatearTiempo(e.duracionMs), fontSize = 12.sp, color = Paleta.TextoSec)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { ordenar(OrdenRed(0, TipoOrden.ALEATORIO.name, valor = if (e.aleatorio) 0 else 1)) }) { Icon(Iconos.Aleatorio, "Aleatorio", tint = if (e.aleatorio) Paleta.Primario else Paleta.TextoSec) }
                    IconButton(onClick = { ordenar(TipoOrden.ANTERIOR) }) { Icon(Iconos.Anterior, "Anterior", Modifier.size(32.dp)) }
                    BotonPlay(e.reproduciendo, 60) { ordenar(TipoOrden.ALTERNAR) }
                    IconButton(onClick = { ordenar(TipoOrden.SIGUIENTE) }) { Icon(Iconos.Siguiente, "Siguiente", Modifier.size(32.dp)) }
                    val r = MandoReproductor.repetirDe(e.repetir)
                    IconButton(onClick = { ordenar(OrdenRed(0, TipoOrden.REPETIR.name, texto = when (r) { Repetir.NO -> Repetir.TODO; Repetir.TODO -> Repetir.UNA; Repetir.UNA -> Repetir.NO }.name)) }) {
                        Icon(if (r == Repetir.UNA) Iconos.RepetirUna else Iconos.Repetir, "Repetir", tint = if (r != Repetir.NO) Paleta.Primario else Paleta.TextoSec)
                    }
                }
            }
            volumen?.let { v ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Iconos.VolBajo, "Volumen de ${e.nombre}", Modifier.size(20.dp), tint = Paleta.TextoSec)
                    Spacer(Modifier.width(10.dp))
                    Deslizador(v, { volumen = it }, Modifier.weight(1f), valueRange = 0f..100f, onValueChangeFinished = { ordenar(OrdenRed(0, TipoOrden.VOLUMEN.name, valor = (volumen ?: v).toInt())) })
                    Spacer(Modifier.width(10.dp))
                    Icon(Iconos.VolAlto, null, Modifier.size(20.dp), tint = Paleta.TextoSec)
                }
            }
            if (t.cola.size > 1) {
                Text("Su cola", Modifier.padding(top = 12.dp, bottom = 4.dp), fontWeight = FontWeight.Bold, fontFamily = Manrope, fontSize = 17.sp)
                val lista = rememberLazyListState()
                LaunchedEffect(e.indiceCola) { if (e.indiceCola > 0) lista.scrollToItem(e.indiceCola - 1) }
                LazyColumn(Modifier.weight(1f, fill = false), lista) {
                    itemsIndexed(t.cola) { i, x ->
                        val actual = i == e.indiceCola
                        fun enCola(tipo: TipoOrden) = ordenar(OrdenRed(0, tipo.name, indice = e.desdeCola + i, cancionId = x.id))
                        Row(
                            Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(12.dp)).background(if (actual) Paleta.Tonal else Color.Transparent).clickable { enCola(TipoOrden.SALTAR) }.padding(start = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PortadaMando(x, 42)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(x.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (actual) Paleta.Primario else Paleta.Texto, fontWeight = if (actual) FontWeight.SemiBold else FontWeight.Normal)
                                Text(x.artista, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = Paleta.TextoSec)
                            }
                            if (!actual) IconButton(onClick = { enCola(TipoOrden.QUITAR) }) { Icon(Iconos.Cerrar, "Quitar ${x.titulo} de la cola", tint = Paleta.TextoSec) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** La portada de una canción de otro aparato: la de YouTube Music, o una nota si es un archivo de allí. */
@Composable
private fun PortadaMando(c: CancionMando?, lado: Int) {
    val v = c?.videoId
    if (v != null && UriEnLinea.videoId(UriEnLinea.ESQUEMA + v) != null) Portada(UriEnLinea.de(v), lado.dp, lado = lado * 3, esquina = 8.dp)
    else Row(Modifier.size(lado.dp).clip(RoundedCornerShape(8.dp)).background(Paleta.Tonal), Arrangement.Center, Alignment.CenterVertically) { Icon(Iconos.Nota, null, tint = Paleta.TextoSec) }
}
