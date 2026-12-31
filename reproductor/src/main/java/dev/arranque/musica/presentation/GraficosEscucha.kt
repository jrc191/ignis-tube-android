package dev.arranque.musica.presentation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import dev.arranque.musica.presentation.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.formatearDuracionLarga
import dev.arranque.musica.domain.inicialDiaSemana
import dev.arranque.musica.domain.nombreDiaSemana
import dev.arranque.musica.domain.nombreMesCorto
import java.time.YearMonth

/**
 * Mapa de calor de 7 días × 24 horas: cuanto más intensa la celda, más escuchaste a esa hora ese día de la semana.
 * Para TalkBack se resume en una frase (la hora y el día de más escucha), no celda a celda.
 */
@Composable
fun MapaCalor(mapa: LongArray, color: Color, colorTexto: Color, horaPico: Int, diaPico: Int, modifier: Modifier = Modifier) {
    val maximo = (mapa.maxOrNull() ?: 0L).coerceAtLeast(1L)
    Column(modifier.semantics(mergeDescendants = true) {
        contentDescription = "Mapa de escucha por día y hora. Escuchas más los ${nombreDiaSemana(diaPico)} y hacia las $horaPico:00."
    }) {
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.width(18.dp)) {
                repeat(7) { d -> Box(Modifier.height(14.dp).padding(bottom = 2.dp), contentAlignment = Alignment.CenterStart) { Text(inicialDiaSemana(d), fontSize = 10.sp, color = colorTexto, lineHeight = 10.sp) } }
            }
            Canvas(Modifier.weight(1f).height(98.dp)) {
                val hueco = 2.dp.toPx()
                val celdaAncho = (size.width - hueco * 23) / 24
                val celdaAlto = (size.height - hueco * 6) / 7
                for (d in 0 until 7) for (h in 0 until 24) {
                    val v = mapa[d * 24 + h]
                    val t = if (v <= 0) 0f else 0.18f + 0.82f * (v.toFloat() / maximo)
                    drawRoundRect(
                        color = if (v <= 0) colorTexto.copy(alpha = 0.08f) else color.copy(alpha = t),
                        topLeft = Offset(h * (celdaAncho + hueco), d * (celdaAlto + hueco)),
                        size = Size(celdaAncho, celdaAlto), cornerRadius = CornerRadius(2.dp.toPx()),
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, top = 2.dp)) {
            listOf("0 h", "6 h", "12 h", "18 h").forEach { Text(it, Modifier.weight(1f), fontSize = 10.sp, color = colorTexto) }
        }
    }
}

/** Barras horizontales con nombre y valor; la más larga ocupa todo el ancho. Se rellenan con una animación corta. */
@Composable
fun BarrasHorizontales(
    datos: List<Pair<String, Long>>, color: Color, colorTexto: Color, colorSec: Color, modifier: Modifier = Modifier,
    etiqueta: (Long) -> String = { formatearDuracionLarga(it) },
) {
    if (datos.isEmpty()) return
    val maximo = datos.maxOf { it.second }.coerceAtLeast(1L)
    val avance = remember(datos) { Animatable(0f) }
    LaunchedEffect(datos) { avance.animateTo(1f, tween(ms(700), easing = FastOutSlowInEasing)) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        datos.forEach { (nombre, v) ->
            Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "$nombre: ${etiqueta(v)}" }) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(nombre, Modifier.weight(1f), color = colorTexto, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(etiqueta(v), color = colorSec, fontSize = 12.sp)
                }
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(colorTexto.copy(alpha = 0.10f))) {
                    Box(Modifier.fillMaxWidth((v.toFloat() / maximo) * avance.value).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(color))
                }
            }
        }
    }
}

/** Columnas por mes (escucha mes a mes). Se resalta el mes con más escucha. */
@Composable
fun BarrasMeses(meses: List<Pair<YearMonth, Long>>, color: Color, colorTexto: Color, modifier: Modifier = Modifier) {
    if (meses.isEmpty()) return
    val maximo = meses.maxOf { it.second }.coerceAtLeast(1L)
    val pico = meses.maxByOrNull { it.second }?.first
    val avance = remember(meses) { Animatable(0f) }
    LaunchedEffect(meses) { avance.animateTo(1f, tween(ms(800), easing = FastOutSlowInEasing)) }
    // Con más de 12 meses solo se ven los 12 últimos: el gráfico no cabe y lo antiguo se lee en «Todo».
    val vista = meses.takeLast(12)
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) {
        contentDescription = "Escucha por meses. El mes con más escucha fue ${pico?.let { "${dev.arranque.musica.domain.nombreMes(it.monthValue)} de ${it.year}" } ?: "ninguno"}."
    }) {
        Row(Modifier.fillMaxWidth().height(110.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
            vista.forEach { (mes, v) ->
                val f = (v.toFloat() / maximo * avance.value).coerceAtLeast(if (v > 0) 0.03f else 0f)
                Box(
                    Modifier.weight(1f).fillMaxHeight(f).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                        .background(if (mes == pico) color else color.copy(alpha = 0.45f)),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            vista.forEach { (mes, _) ->
                Text(
                    nombreMesCorto(mes.monthValue).take(if (vista.size > 8) 1 else 3).uppercase(), Modifier.weight(1f),
                    fontSize = 10.sp, color = colorTexto, maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}
