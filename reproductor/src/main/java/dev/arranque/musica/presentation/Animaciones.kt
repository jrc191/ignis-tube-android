package dev.arranque.musica.presentation

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp

/** Apartados de Ajustes → Animaciones. */
enum class GrupoAnimacion(val titulo: String) {
    REPRODUCTOR("Reproductor y mini reproductor"),
    NAVEGACION("Navegación y pantallas"),
    LISTAS("Listas y componentes"),
    OTRAS("Ecualizador, estadísticas, ajustes y mini controlador"),
}

/**
 * Cada animación opcional de la app. Se apagan una a una o todas a la vez con el interruptor general.
 * El nombre del valor se guarda en preferencias: no renombrar sin migrar.
 */
enum class Animacion(val grupo: GrupoAnimacion, val titulo: String, val detalle: String) {
    GESTOS_REPRODUCTOR(GrupoAnimacion.REPRODUCTOR, "Gestos que siguen al dedo", "El reproductor y el mini reproductor se mueven con el arrastre y rebotan al soltar"),
    CAMBIO_CANCION(GrupoAnimacion.REPRODUCTOR, "Cambio de canción", "Portada, fondo, color, título y artista se funden con suavidad"),
    MINI_A_COMPLETO(GrupoAnimacion.REPRODUCTOR, "Abrir el reproductor", "La portada viaja del mini reproductor al reproductor completo"),
    CONTROLES(GrupoAnimacion.REPRODUCTOR, "Botones del reproductor", "Reproducir/pausa, favorito, aleatorio, repetir y letra"),
    FONDO_REPRODUCTOR(GrupoAnimacion.REPRODUCTOR, "Fondo en movimiento", "La portada difuminada del fondo se mueve despacio y, en Android 13+, ondula como a través de una lente"),
    LETRA(GrupoAnimacion.REPRODUCTOR, "Verso activo de la letra", "El verso que suena se ilumina y crece un poco"),
    COLA(GrupoAnimacion.REPRODUCTOR, "Cola", "Las filas se recolocan al reordenar o quitar canciones"),
    ATRAS_PREDICTIVO(GrupoAnimacion.NAVEGACION, "Gesto de atrás", "Al deslizar desde un lateral, la pantalla sigue al dedo y puedes arrepentirte antes de soltar"),
    MARCA_PESTANAS(GrupoAnimacion.NAVEGACION, "Marca de la pestaña", "Al deslizar entre pestañas, la marca de la barra inferior acompaña al dedo y se queda a medio camino entre dos"),
    SUBSECCIONES(GrupoAnimacion.NAVEGACION, "Secciones de Biblioteca", "Deslizamiento entre Álbumes, Artistas y Listas"),
    VISTAS_CANCIONES(GrupoAnimacion.NAVEGACION, "Vistas y grupos", "Fundido al cambiar de vista y grupos que se pliegan con suavidad"),
    BANNERS(GrupoAnimacion.NAVEGACION, "Avisos superiores", "Escaneo, notificaciones y sincronización aparecen sin empujar la lista"),
    BUSQUEDA(GrupoAnimacion.NAVEGACION, "Resultados de búsqueda", "Fundido y recolocación al filtrar"),
    ENTRADAS_DESENFOCADAS(GrupoAnimacion.NAVEGACION, "Entradas desenfocadas (Cristal)", "Títulos, canción y letra aparecen saliendo de un ligero desenfoque (Android 12+)"),
    INTRO(GrupoAnimacion.NAVEGACION, "Intro al abrir la app", "En la tele, cada vez que arranca; en el móvil, solo la primera. Un toque o cualquier botón del mando la salta"),
    MUELLES(GrupoAnimacion.NAVEGACION, "Hojas y diálogos con muelle (Cristal)", "Se abren con un rebote corto y elástico"),
    // Ignis Tube: tarjetas de géneros (y de listas y discos de YouTube Music) y la página del género que crece desde ella.
    TARJETAS(GrupoAnimacion.LISTAS, "Tarjetas", "Se hunden un poco al pulsarlas, las de géneros aparecen escalonadas y su página crece desde la tarjeta"),
    PORTADAS(GrupoAnimacion.LISTAS, "Aparición de portadas y fotos", "Las imágenes que tardan en cargar aparecen con un fundido corto"),
    FILA_ACTIVA(GrupoAnimacion.LISTAS, "Canción que suena y selección", "Color animado, barritas de audio y casillas que entran deslizándose"),
    CHIPS(GrupoAnimacion.LISTAS, "Chips de filtro", "Color animado al activar y desactivar"),
    BURBUJA_INDICE(GrupoAnimacion.LISTAS, "Burbuja del índice alfabético", "Muestra la letra junto al dedo al recorrer el índice"),
    ECUALIZADOR(GrupoAnimacion.OTRAS, "Ecualizador", "Curva y bandas animadas al cambiar de preset o de modo"),
    AJUSTES_TEMA(GrupoAnimacion.OTRAS, "Ajustes y cambio de tema", "Opciones que aparecen con suavidad y colores que se funden al cambiar de tema"),
    ESTADISTICAS(GrupoAnimacion.OTRAS, "Estadísticas y duplicados", "Podio, mapa de calor y periodo animados; grupos de duplicados que se recolocan"),
    OVERLAY(GrupoAnimacion.OTRAS, "Mini controlador flotante", "Entrada, salida y respuesta al pulsar sobre las apps de navegación");

    /** Está encendida si lo están ella y el interruptor general (y, en la tele, si no es de las que allí sobran). */
    val activa: Boolean get() = Ajustes.animaciones && this !in Ajustes.animacionesApagadas && !(dev.arranque.musica.tele.Tele.activa && this in SIN_TELE)

    private companion object {
        /**
         * Ignis Tube TV: apagadas siempre. Unas siguen al dedo y con el mando no hacen nada; otras desenfocan, ondulan o
         * recolocan la pantalla entera, y el procesador gráfico de una tele no llega (se notaba en el foco). Las barritas
         * de la canción que suena repintaban la lista sin parar mientras se veía, y los fundidos de portadas, chips y
         * avisos se sumaban al recorrer las listas con el mando: en la tele aparecen sin más.
         */
        val SIN_TELE = setOf(
            GESTOS_REPRODUCTOR, FONDO_REPRODUCTOR, ATRAS_PREDICTIVO, MARCA_PESTANAS, SUBSECCIONES, VISTAS_CANCIONES,
            BUSQUEDA, ENTRADAS_DESENFOCADAS, MUELLES, BURBUJA_INDICE, MINI_A_COMPLETO, FILA_ACTIVA, PORTADAS, CHIPS,
            BANNERS, AJUSTES_TEMA,
            // Ignis Tube: el zoom de la página del género y la entrada escalonada de sus tarjetas.
            TARJETAS,
        )
    }
}

/** La especificación indicada si la animación está activa; si no, un cambio instantáneo. */
fun <T> Animacion.spec(s: AnimationSpec<T>): AnimationSpec<T> = if (activa) s else snap()
fun <T> Animacion.specFinita(s: FiniteAnimationSpec<T>): FiniteAnimationSpec<T> = if (activa) s else snap()

/**
 * Bucle infinito que respeta Ajustes → Animaciones: sigue la velocidad elegida y, con las animaciones apagadas,
 * se queda quieto en `reposo` (no se llama a `animateFloat`, así que no se pide ningún fotograma).
 */
@androidx.compose.runtime.Composable
fun InfiniteTransition.bucle(
    desde: Float, hasta: Float, duracion: Int, label: String,
    easing: Easing = FastOutSlowInEasing, modo: RepeatMode = RepeatMode.Restart, reposo: Float = desde,
): State<Float> =
    if (Ajustes.animaciones) animateFloat(desde, hasta, infiniteRepeatable(tween(ms(duracion), easing = easing), modo), label)
    else androidx.compose.runtime.remember(reposo) { mutableFloatStateOf(reposo) }

/**
 * Cristal: el contenido aparece saliendo de un ligero desenfoque, sube unos píxeles y gana opacidad. Se repite cada
 * vez que cambia `clave` (el título de la pantalla, la canción, la letra). El desenfoque necesita Android 12+; antes,
 * solo el fundido y el desplazamiento.
 */
@androidx.compose.runtime.Composable
fun Modifier.entradaDesenfocada(clave: Any?): Modifier {
    if (!esCristal || !Animacion.ENTRADAS_DESENFOCADAS.activa) return this
    val p = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(clave) {
        p.snapTo(0f)
        p.animateTo(1f, tween(ms(480), easing = FastOutSlowInEasing))
    }
    return graphicsLayer {
        val q = p.value
        alpha = 0.2f + 0.8f * q
        translationY = (1f - q) * 8.dp.toPx()
        val r = (1f - q) * 12.dp.toPx()
        renderEffect = if (android.os.Build.VERSION.SDK_INT >= 31 && r > 0.5f) {
            androidx.compose.ui.graphics.BlurEffect(r, r, androidx.compose.ui.graphics.TileMode.Decal)
        } else null
    }
}

/** Cristal: al aparecer, la pieza crece desde algo más pequeña con un muelle elástico (rebota un poco y se asienta). */
@androidx.compose.runtime.Composable
fun Modifier.entradaMuelle(origenArriba: Boolean): Modifier {
    if (!esCristal || !Animacion.MUELLES.activa) return this
    val p = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        p.animateTo(1f, spring(dampingRatio = 0.52f, stiffness = 340f * Ajustes.velocidadAnim * Ajustes.velocidadAnim))
    }
    return graphicsLayer {
        val q = p.value
        val e = 0.92f + 0.08f * q
        scaleX = e; scaleY = e
        if (origenArriba) {
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
            translationY = (1f - q) * 18.dp.toPx()
        }
    }
}

/** Muelle que, con las animaciones apagadas, llega al destino al instante en vez de rebotar. */
fun <T> resorte(amortiguacion: Float = Spring.DampingRatioNoBouncy, rigidez: Float = Spring.StiffnessMedium): AnimationSpec<T> =
    if (Ajustes.animaciones) spring(amortiguacion, rigidez) else snap()

/** Si el reproductor está sonando (no en pausa). Lo sirve la pantalla principal; solo cambia al pausar o reanudar. */
val LocalReproduciendo = androidx.compose.runtime.compositionLocalOf { false }

/**
 * Imagen que, si llega tarde (tras ver el marcador), aparece con un fundido corto. Si ya estaba en memoria al
 * dibujarse la fila (`inmediata`), sale al instante: así el desplazamiento rápido no paga nada.
 */
@androidx.compose.runtime.Composable
fun ImagenQueAparece(bmp: android.graphics.Bitmap, inmediata: Boolean, descripcion: String?, modifier: Modifier) {
    val a = androidx.compose.runtime.remember(bmp) { androidx.compose.animation.core.Animatable(if (inmediata || !Animacion.PORTADAS.activa) 1f else 0f) }
    androidx.compose.runtime.LaunchedEffect(bmp) { if (a.value < 1f) a.animateTo(1f, androidx.compose.animation.core.tween(ms(140))) }
    androidx.compose.foundation.Image(
        androidx.compose.runtime.remember(bmp) { bmp.asImageBitmap() }, descripcion, modifier.graphicsLayer { alpha = a.value },
        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
    )
}

/**
 * Icono de reproducir/pausa que se transforma: las dos barras de la pausa se estiran hasta ser las dos mitades del
 * triángulo de reproducir (y al revés). Dibujado a mano sobre la rejilla de 24 de Material, sin Lottie ni
 * AnimatedVectorDrawable; respeta el interruptor «Botones del reproductor» y la velocidad de las animaciones.
 */
@androidx.compose.runtime.Composable
fun IconoPlayPausa(reproduciendo: Boolean, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    // En Prisma son de línea, como los demás: se funde uno con otro.
    if (esPrisma) {
        androidx.compose.animation.Crossfade(reproduciendo, modifier, Animacion.CONTROLES.specFinita(tween(ms(160))), label = "play-pausa-prisma") { suena ->
            androidx.compose.material3.Icon(if (suena) Iconos.Pausa else Iconos.Reproducir, null, Modifier.fillMaxSize(), tint = color)
        }
        return
    }
    val p by androidx.compose.animation.core.animateFloatAsState(
        if (reproduciendo) 1f else 0f, Animacion.CONTROLES.spec(tween(ms(220), easing = FastOutSlowInEasing)), label = "play-pausa",
    )
    val camino = androidx.compose.runtime.remember { androidx.compose.ui.graphics.Path() }
    androidx.compose.foundation.Canvas(modifier) {
        val k = size.minDimension / 24f
        val x0 = (size.width - 24f * k) / 2f
        val y0 = (size.height - 24f * k) / 2f
        // Cada vértice va de su sitio en el triángulo (p = 0) a su sitio en la barra (p = 1).
        fun x(play: Float, pausa: Float) = x0 + (play + (pausa - play) * p) * k
        fun y(play: Float, pausa: Float) = y0 + (play + (pausa - play) * p) * k
        camino.reset()
        // Mitad izquierda del triángulo ↔ barra izquierda. Llega un poco más allá del centro (13.9) para que las
        // dos mitades se solapen y no quede una raya del suavizado entre ellas.
        camino.moveTo(x(8f, 6f), y(5f, 5f))
        camino.lineTo(x(13.9f, 10f), y(8.75f, 5f))
        camino.lineTo(x(13.9f, 10f), y(15.25f, 19f))
        camino.lineTo(x(8f, 6f), y(19f, 19f))
        camino.close()
        // Mitad derecha (la punta) ↔ barra derecha.
        camino.moveTo(x(13.5f, 14f), y(8.5f, 5f))
        camino.lineTo(x(19f, 18f), y(12f, 5f))
        camino.lineTo(x(19f, 18f), y(12f, 19f))
        camino.lineTo(x(13.5f, 14f), y(15.5f, 19f))
        camino.close()
        drawPath(camino, color)
    }
}

/** Encoge un pelo el elemento mientras se pulsa (respuesta táctil). Solo si la animación indicada está activa. */
@androidx.compose.runtime.Composable
fun Modifier.encogerAlPulsar(interaccion: androidx.compose.foundation.interaction.InteractionSource, a: Animacion, escala: Float = 0.94f): Modifier {
    val pulsado by interaccion.collectIsPressedAsState()
    val s by androidx.compose.animation.core.animateFloatAsState(if (pulsado && a.activa) escala else 1f, androidx.compose.animation.core.tween(ms(110)), label = "encoger")
    return this.graphicsLayer { scaleX = s; scaleY = s }
}
