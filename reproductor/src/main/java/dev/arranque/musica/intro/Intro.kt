package dev.arranque.musica.intro

import android.animation.ValueAnimator
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import dev.arranque.musica.presentation.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.presentation.Ajustes
import dev.arranque.musica.presentation.Animacion
import dev.arranque.musica.presentation.Paleta
import dev.arranque.musica.presentation.vibrar
import dev.arranque.musica.tele.Tele
import dev.arranque.musica.tube.Aperturas
import kotlinx.coroutines.launch

/**
 * La intro de la app. En la tele sale cada vez que arranca y acaba entrando en la app; en el móvil, solo la primera vez
 * que se abre, y acaba en la bienvenida y el [Tutorial].
 */
object Intro {
    /** Está en pantalla (o a punto de salir). */
    var visible by mutableStateOf(false)
        private set
    /** Se ha pedido saltarla. */
    internal var saltada by mutableStateOf(false)
        private set
    /** Sin animación: directamente la bienvenida. */
    internal var quieta = false
        private set
    private var decidida = false

    /**
     * Decide si toca. `recreada`: la actividad vuelve de girar o de que Android la cerrara. `conDestino`: se abre desde una
     * notificación, para ir a algo concreto.
     */
    fun preparar(recreada: Boolean, conDestino: Boolean) {
        val primera = !decidida
        decidida = true
        val animada = Animacion.INTRO.activa && ValueAnimator.areAnimatorsEnabled()
        saltada = false
        if (Tele.activa) {
            // Una vez por proceso: al volver a la app con la música sonando, no.
            visible = primera && !recreada && !conDestino && animada
        } else {
            visible = Ajustes.introPendiente && !conDestino
            quieta = recreada || !animada
        }
    }

    /** Cualquier botón del mando la salta y no llega a la app, que ya está debajo. El volumen funciona como siempre. */
    fun tecla(e: KeyEvent): Boolean {
        if (!visible || !Tele.activa || e.keyCode in VOLUMEN) return false
        if (e.action == KeyEvent.ACTION_DOWN) saltar()
        return true
    }

    internal fun saltar() { saltada = true }

    internal fun terminar() {
        visible = false
        if (!Tele.activa) Ajustes.introVista()
    }

    private val VOLUMEN = setOf(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE)
}

/**
 * La app con la intro encima mientras dure. La app no se compone hasta que el nombre está quieto en pantalla: montarla
 * es lo más pesado del arranque y ahí no se nota. `alTerminar`: ya se ha visto todo lo de la primera vez.
 */
@Composable
fun ConIntro(alTerminar: () -> Unit, app: @Composable () -> Unit) {
    var montada by remember { mutableStateOf(!Intro.visible) }
    Box(Modifier.fillMaxSize()) {
        // Debajo de la intro o del tutorial, TalkBack no la lee.
        if (montada) Box(if (Intro.visible || Tutorial.visible) Modifier.fillMaxSize().clearAndSetSemantics {} else Modifier.fillMaxSize()) { app() }
        if (Tutorial.visible) PantallaTutorial { Tutorial.cerrar(); if (Tutorial.primeraVez) alTerminar() }
        if (Intro.visible) PantallaIntro({ montada = true }) { Intro.terminar(); if (!Tutorial.visible) alTerminar() }
    }
}

@Composable
private fun PantallaIntro(montar: () -> Unit, alTerminar: () -> Unit) {
    val ctx = LocalContext.current
    val haptica = LocalHapticFeedback.current
    val ambito = rememberCoroutineScope()
    val tele = Tele.activa
    val tiempos = remember { TiemposIntro(tele) }
    val dibujo = remember { DibujoIntro(ctx, tiempos) }
    val sonido = remember { if (Intro.quieta) null else SonidoIntro(ctx, tele) }
    // Solo se lee al dibujar: cada fotograma repinta, sin recomponer nada.
    val t = remember { mutableFloatStateOf(if (Intro.quieta) tiempos.fin else tiempos.inicio) }
    val opacidad = remember { Animatable(1f) }
    var bienvenida by remember { mutableStateOf(Intro.quieta && !tele) }

    // Los últimos sonidos acaban un poco después que la imagen.
    DisposableEffect(Unit) { onDispose { android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ sonido?.soltar() }, 1500) } }

    LaunchedEffect(Unit) {
        if (t.floatValue < tiempos.fin) {
            sonido?.preparar()
            sonido?.sonarMarca()
            var antes = withFrameNanos { it }
            var fotogramasMontada = 0
            var golpeado = false
            var finalSonado = false
            while (t.floatValue < tiempos.fin && !Intro.saltada) {
                val ahora = withFrameNanos { it }
                var paso = (ahora - antes) / 1e9f
                antes = ahora
                // Con el nombre quieto se monta la app: si eso para la imagen un momento, la intro espera en vez de dar un salto.
                if (t.floatValue > tiempos.nombreFin) paso = paso.coerceAtMost(1 / 30f)
                var nuevo = t.floatValue + paso
                if (tele && nuevo > tiempos.nombreFin + 0.15f) {
                    montar()
                    if (++fotogramasMontada < 4) nuevo = nuevo.coerceAtMost(tiempos.salida - 0.25f)
                }
                if (!golpeado && nuevo >= tiempos.golpe) { golpeado = true; if (!tele) haptica.vibrar(HapticFeedbackType.LongPress) }
                if (!finalSonado && nuevo >= tiempos.salida - (if (tele) 0.2f else 0.05f)) { finalSonado = true; sonido?.sonarFinal() }
                if (!tele && nuevo >= tiempos.salida) bienvenida = true
                t.floatValue = nuevo.coerceAtMost(tiempos.fin)
            }
        }
        montar()
        if (Intro.saltada) sonido?.parar()
        if (tele) {
            if (Intro.saltada) {
                // Que la app esté colocada antes de descubrirla.
                repeat(3) { withFrameNanos { } }
                opacidad.animateTo(0f, tween(200))
            }
            alTerminar()
        } else {
            t.floatValue = tiempos.fin
            bienvenida = true
        }
    }

    fun cerrar(a: Aperturas.Pantalla?) {
        if (opacidad.isRunning) return
        Aperturas.pantalla.value = a
        // Queda debajo: la intro se funde con él.
        Tutorial.abrir(primeraVez = true)
        ambito.launch { opacidad.animateTo(0f, tween(260)); alTerminar() }
    }
    BackHandler { if (tele || !bienvenida) Intro.saltar() else cerrar(null) }

    BoxWithConstraints(
        Modifier.fillMaxSize().graphicsLayer { alpha = opacidad.value }
            .pointerInput(Unit) { detectTapGestures { Intro.saltar() } },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val lienzo = Paleta.Lienzo.toArgb()
            drawIntoCanvas { dibujo.dibujar(it.nativeCanvas, size.width, size.height, t.floatValue, lienzo) }
        }
        if (bienvenida) {
            val arriba = with(LocalDensity.current) { DibujoIntro.bajoElNombre(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()).toDp() }
            Bienvenida(Modifier.padding(top = arriba), { retraso -> tiempos.entrada(t.floatValue, retraso) }, ::cerrar)
        }
    }
}

/** Lo que queda bajo el logo en el móvil: por dónde empezar. Cada pieza entra subiendo, una detrás de otra. */
@Composable
private fun Bienvenida(modifier: Modifier, entrada: (Float) -> Float, alElegir: (Aperturas.Pantalla) -> Unit) {
    fun Modifier.entra(retraso: Float) = graphicsLayer {
        val q = entrada(retraso)
        alpha = q
        translationY = (1 - q) * 24.dp.toPx()
    }
    BoxWithConstraints(modifier.fillMaxSize().navigationBarsPadding()) {
        // Con la letra muy grande o el móvil en horizontal puede no caber: entonces se desliza.
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = 32.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "Busca cualquier canción o artista de YouTube Music y escúchalo, sin cuenta.",
                Modifier.widthIn(max = 420.dp).padding(top = 8.dp, bottom = 16.dp).entra(0f),
                color = Paleta.TextoSec, fontSize = 16.sp, lineHeight = 24.sp, textAlign = TextAlign.Center,
            )
            Column(Modifier.widthIn(max = 420.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Button(
                    { alElegir(Aperturas.Pantalla.EXPLORAR) }, Modifier.fillMaxWidth().heightIn(min = 54.dp).entra(0.16f),
                    colors = ButtonDefaults.buttonColors(containerColor = Paleta.Primario, contentColor = Paleta.SobrePrimario),
                ) { Text("Ir a Explorar", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                TextButton({ alElegir(Aperturas.Pantalla.CARPETAS) }, Modifier.heightIn(min = 48.dp).padding(top = 8.dp).entra(0.24f)) {
                    Text(if (Tele.enPc) "Tengo música en el PC: elegir carpeta" else "Tengo música en el móvil: elegir carpeta", color = Paleta.Texto, fontSize = 15.sp, textAlign = TextAlign.Center)
                }
            }
        }
    }
}
