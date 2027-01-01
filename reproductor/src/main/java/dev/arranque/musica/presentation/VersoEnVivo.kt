package dev.arranque.musica.presentation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.Letra
import dev.arranque.musica.domain.LineaLetra

/** El verso con lo ya cantado en `claro` y lo que falta en `apagado` (`sonadas` palabras). */
internal fun versoPorPalabras(linea: LineaLetra, sonadas: Int, claro: Color, apagado: Color): AnnotatedString = buildAnnotatedString {
    linea.palabras.forEachIndexed { k, p ->
        pushStyle(SpanStyle(color = if (k < sonadas) claro else apagado))
        append(p.texto)
        pop()
    }
}

/** Los versos van directamente sobre la imagen, en blanco y con sombra. */
private val versosSueltos get() = esEscena || Ajustes.controlesTransparentes || Ajustes.letraSinFondo

/** La letra que va sobre una imagen sin nada detrás: una sombra ancha la separa de lo que haya. */
internal val sombraLetra = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 1f), 16f))

/** La letra entera va suelta sobre el vídeo o la portada («Letra sin fondo»): en blanco y con sombra. */
internal val LocalLetraSuelta = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Lo que se le pide a la letra del reproductor. */
enum class PasoLetra { SIGUIENTE, ABRIR, CERRAR }

/**
 * Las formas de la letra en el reproductor: sin letra, los versos ([VersoEnVivo], si están activados y la letra está
 * sincronizada) y la letra entera. El botón pasa de una a otra en ese orden y vuelve a empezar. Tocar los versos también
 * abre la entera; al cerrarla se vuelve a ellos, salvo que se abriera con el botón: entonces ya tocaba quitarla.
 */
class FormasLetra(abierta: Boolean = false, private var conBoton: Boolean = false) {
    var abierta by mutableStateOf(abierta)
        private set

    fun dar(paso: PasoLetra, hayVersos: Boolean) {
        when (paso) {
            PasoLetra.ABRIR -> { conBoton = false; abierta = true }
            PasoLetra.CERRAR -> { abierta = false; if (conBoton && hayVersos) Ajustes.fijarVersosVisibles(false) }
            PasoLetra.SIGUIENTE -> when {
                abierta -> { conBoton = true; dar(PasoLetra.CERRAR, hayVersos) }
                hayVersos && !Ajustes.versosVisibles -> Ajustes.fijarVersosVisibles(true)
                else -> { conBoton = true; abierta = true }
            }
        }
    }

    companion object {
        val Guardar = listSaver<FormasLetra, Boolean>({ listOf(it.abierta, it.conBoton) }, { FormasLetra(it[0], it[1]) })
    }
}

/** Si esta canción puede enseñar los versos, estén ahora a la vista o no. */
@Composable
internal fun puedeHaberVersos(rep: ReproductorViewModel): Boolean {
    val letra by rep.letra.collectAsState()
    return Ajustes.versoEnVivo && letra?.let { it.sincronizada && it.lineas.isNotEmpty() } == true
}

/** Lo que hará el botón de la letra, para quien usa TalkBack. */
@Composable
internal fun textoBotonLetra(rep: ReproductorViewModel, entera: Boolean): String {
    val versos = puedeHaberVersos(rep)
    return when { entera -> "Quitar la letra"; versos && !Ajustes.versosVisibles -> "Ver los versos"; else -> "Ver la letra entera" }
}

/** Si toca enseñar los versos: están activados y la canción tiene letra sincronizada. */
@Composable
internal fun hayVersoEnVivo(rep: ReproductorViewModel): Boolean = puedeHaberVersos(rep) && Ajustes.versosVisibles

/**
 * Experimental: el verso que suena, con el anterior y el siguiente, sobre el vídeo o la portada del reproductor. Solo con
 * letra sincronizada; tocarlo abre la letra entera. Cada estilo a su manera: en Escena, suelto a la izquierda; en Cristal,
 * centrado sobre vidrio; en Material, en una tarjeta con el siguiente debajo. Con «Controles transparentes» o «Letra sin fondo», sin vidrio ni tarjeta en los tres. `compacto`: solo el verso que suena.
 */
@Composable
fun VersoEnVivo(rep: ReproductorViewModel, modifier: Modifier = Modifier, compacto: Boolean = false, alAbrir: () -> Unit) {
    val letra by rep.letra.collectAsState()
    val l = letra?.takeIf { it.sincronizada && it.lineas.isNotEmpty() } ?: return
    val manual by rep.desfaseMs.collectAsState()
    val desfase = manual + Ajustes.letraDesfaseMs
    val posicion = rep.posicion.collectAsState()
    val actual by remember(l, desfase) { derivedStateOf { l.indiceEn(posicion.value + desfase) } }
    val caja = when {
        esEscena -> Modifier
        // A la altura del título.
        versosSueltos -> Modifier.padding(horizontal = 16.dp)
        esCristal -> Modifier.vidrio(RoundedCornerShape(if (esPrisma) 24.dp else 28.dp)).padding(horizontal = if (esPrisma) 16.dp else 18.dp, vertical = if (esPrisma) 16.dp else 14.dp)
        else -> Modifier.clip(RoundedCornerShape(20.dp)).background(Paleta.Superficie.copy(alpha = 0.92f)).padding(horizontal = 18.dp, vertical = 14.dp)
    }
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(if (versosSueltos) 8.dp else 28.dp)).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, if (versosSueltos) null else androidx.compose.foundation.LocalIndication.current, onClickLabel = "Abrir la letra", onClick = alAbrir).then(caja)) {
        AnimatedContent(
            actual, Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomStart, label = "verso-en-vivo",
            transitionSpec = {
                val sube = if (targetState >= initialState) 1 else -1
                val t = if (Animacion.LETRA.activa) ms(280) else 0
                (slideInVertically(tween(t, easing = FastOutSlowInEasing)) { sube * it / 3 } + fadeIn(tween(t))) togetherWith
                    (slideOutVertically(tween(t, easing = FastOutSlowInEasing)) { -sube * it / 3 } + fadeOut(tween(t / 2))) using SizeTransform(clip = false)
            },
        ) { i -> Versos(l, i, compacto) { posicion.value + desfase } }
    }
}

@Composable
private fun Versos(l: Letra, i: Int, compacto: Boolean, momento: () -> Long) {
    // Sin caja detrás, en blanco.
    val suelto = versosSueltos
    val claro = if (suelto) Color.White else Paleta.Texto
    val apagado = claro.copy(alpha = if (Ajustes.controlesTransparentes || Ajustes.letraSinFondo) 0.7f else if (esEscena) 0.55f else 0.5f)
    // Sueltos van directos sobre la imagen: la sombra los separa de lo que haya detrás.
    val sombra = if (suelto) (if (Ajustes.letraSinFondo) sombraLetra else TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 2f), 14f))) else TextStyle.Default
    val alinear = Ajustes.letraAlineacion.texto(if (esCristal) TextAlign.Center else TextAlign.Start)
    // En una ventana grande se mira de más lejos y sobra sitio.
    val escala = Ajustes.letraTamano.coerceAtMost(1.3f) * if (ventanaAlta() && LocalConfiguration.current.screenWidthDp >= 840) 1.35f else 1f
    @Composable fun vecino(linea: LineaLetra?) {
        // El hueco se guarda aunque no haya verso: si no, lo demás saltaría.
        Text(
            linea?.texto?.ifBlank { "♪" } ?: "", Modifier.fillMaxWidth(), color = apagado, fontSize = (17 * escala).sp, lineHeight = (23 * escala).sp,
            fontWeight = if (esEscena) FontWeight.Bold else FontWeight.Medium, fontFamily = Manrope, textAlign = alinear, maxLines = 1, overflow = TextOverflow.Ellipsis, style = sombra,
        )
    }
    val linea = l.lineas.getOrNull(i)
    val porPalabras = linea != null && linea.palabras.isNotEmpty() && Ajustes.letraPorPalabras
    val texto = if (porPalabras) {
        val sonadas by remember(l, i) { derivedStateOf { l.palabrasSonadas(linea!!, momento()) } }
        versoPorPalabras(linea!!, sonadas, claro, apagado)
    } else AnnotatedString(linea?.texto?.ifBlank { "♪" } ?: "♪")
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!compacto && (esEscena || esCristal)) vecino(l.lineas.getOrNull(i - 1))
        Text(
            texto, Modifier.fillMaxWidth(), color = if (suelto || esCristal) claro else Paleta.Secundario, fontSize = (23 * escala).sp, lineHeight = (29 * escala).sp,
            fontWeight = if (esCristal) FontWeight.Bold else FontWeight.ExtraBold, fontFamily = Manrope, textAlign = alinear, maxLines = 2, overflow = TextOverflow.Ellipsis, style = sombra,
        )
        if (!compacto) vecino(l.lineas.getOrNull(i + 1))
    }
}
