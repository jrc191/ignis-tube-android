package dev.arranque.musica.tele.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.Letra
import dev.arranque.musica.domain.Repetir
import dev.arranque.musica.tele.red.Movil
import kotlinx.coroutines.delay

/**
 * Lo que suena: portada grande, controles para el mando y, al lado, la letra sincronizada (de las canciones del móvil)
 * o lo que viene después en la cola.
 */
@Composable
fun PantallaReproduciendo(nav: Navegacion) {
    val motor = nav.motor
    val estado by motor.estado.collectAsState()
    // La posición solo se actualiza al pedirla: cuatro veces por segundo mientras esta pantalla está a la vista.
    LaunchedEffect(motor) { while (true) { motor.refrescarPosicion(); delay(250) } }
    val c = estado.actual
    if (c == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No suena nada. Elige algo en la biblioteca o en Explorar.", color = ColoresTele.TextoSec, fontSize = 20.sp)
        }
        return
    }
    val letra by produceState<Letra?>(null, c.id) { value = Movil.letra(c) }

    Row(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 40.dp)) {
        Column(Modifier.width(440.dp).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
            PortadaTele(c, 360.dp, RoundedCornerShape(20.dp), lado = 720)
            Spacer(Modifier.height(24.dp))
            Text(c.titulo, color = ColoresTele.Texto, fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOf(c.artista, c.album).filter { it.isNotBlank() }.joinToString(" · "), color = ColoresTele.TextoSec, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(20.dp))
            Progreso(estado.posicionMs, estado.duracionMs)
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                BotonIcono(IconosTele.Aleatorio, "Aleatorio", activo = estado.aleatorio) { motor.aleatorio(!estado.aleatorio) }
                BotonIcono(IconosTele.Anterior, "Anterior") { motor.anterior() }
                BotonIcono(if (estado.reproduciendo) IconosTele.Pausa else IconosTele.Reproducir, if (estado.reproduciendo) "Pausa" else "Reproducir", grande = true) { motor.alternar() }
                BotonIcono(IconosTele.Siguiente, "Siguiente") { motor.siguiente() }
                BotonIcono(if (estado.repetir == Repetir.UNA) IconosTele.RepetirUna else IconosTele.Repetir, "Repetir", activo = estado.repetir != Repetir.NO) {
                    motor.repetir(when (estado.repetir) { Repetir.NO -> Repetir.TODO; Repetir.TODO -> Repetir.UNA; Repetir.UNA -> Repetir.NO })
                }
            }
            estado.error?.let {
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(it, Modifier.weight(1f), color = ColoresTele.Primario, fontSize = 16.sp)
                    BotonTele("Saltar") { motor.saltarError() }
                }
            }
        }
        Spacer(Modifier.width(48.dp))
        Box(Modifier.weight(1f).fillMaxHeight()) {
            val l = letra
            if (l != null && l.lineas.isNotEmpty()) LetraTele(l, estado.posicionMs)
            else Cola(nav)
        }
    }
}

@Composable
private fun Progreso(pos: Long, dur: Long) {
    Column {
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(ColoresTele.Elevada)) {
            val f = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
            Box(Modifier.fillMaxWidth(f).height(6.dp).background(ColoresTele.Primario))
        }
        Spacer(Modifier.height(6.dp))
        Row {
            Text(duracion(pos), color = ColoresTele.TextoSec, fontSize = 14.sp)
            Spacer(Modifier.weight(1f))
            if (dur > 0) Text(duracion(dur), color = ColoresTele.TextoSec, fontSize = 14.sp)
        }
    }
}

/** La letra: con tiempos, el verso que suena se resalta y queda en el centro; sin tiempos, se lee tal cual. */
@Composable
private fun LetraTele(l: Letra, posMs: Long) {
    val lista = rememberLazyListState()
    val actual = if (l.sincronizada) l.lineas.indexOfLast { it.ms <= posMs } else -1
    LaunchedEffect(actual) { if (actual >= 0) lista.animateScrollToItem((actual - 2).coerceAtLeast(0)) }
    LazyColumn(Modifier.fillMaxSize(), state = lista, contentPadding = PaddingValues(vertical = 120.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        itemsIndexed(l.lineas) { i, linea ->
            Text(
                linea.texto.ifBlank { "♪" },
                color = when { !l.sincronizada -> ColoresTele.Texto; i == actual -> ColoresTele.Texto; else -> ColoresTele.TextoSec.copy(alpha = 0.6f) },
                fontSize = if (i == actual) 34.sp else 28.sp, fontWeight = if (i == actual) FontWeight.Bold else FontWeight.Normal,
                textAlign = TextAlign.Start,
            )
        }
    }
}

@Composable
private fun Cola(nav: Navegacion) {
    val estado by nav.motor.estado.collectAsState()
    val siguientes = estado.cola.drop(estado.indice + 1).take(40)
    Column {
        Rotulo(if (siguientes.isEmpty()) "NO HAY MÁS EN LA COLA" else "A CONTINUACIÓN")
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            itemsIndexed(siguientes, key = { i, c -> "$i-${c.id}" }) { i, c ->
                FilaCancionTele(c, false) { nav.motor.saltarA(estado.indice + 1 + i) }
            }
        }
    }
}
