package dev.arranque.musica.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
private fun Seccion(texto: String) =
    if (esPrisma) Text(texto, Modifier.fillMaxWidth().resaltable(texto).padding(start = Rejilla.s, top = Rejilla.l, bottom = Rejilla.xs), fontSize = 13.sp, color = Paleta.TextoSec, fontWeight = FontWeight.SemiBold)
    else if (esCristal) Text(texto, Modifier.fillMaxWidth().resaltable(texto).padding(start = 16.dp, top = 22.dp, bottom = 6.dp), fontSize = 15.sp, color = Paleta.TextoSec)
    else if (esEscena) Text(texto, Modifier.fillMaxWidth().resaltable(texto).padding(start = 16.dp, top = 26.dp, bottom = 8.dp), fontSize = 19.sp, color = Paleta.Texto, fontWeight = FontWeight.ExtraBold, fontFamily = Manrope)
    else Text(texto, Modifier.fillMaxWidth().resaltable(texto).padding(start = 8.dp, top = 18.dp, bottom = 6.dp), fontSize = 13.sp, color = Paleta.Secundario, fontWeight = FontWeight.SemiBold)

/**
 * Tarjeta de ajustes. En Cristal, sin borde y más redondeada; las filas llevan una separación fina debajo y una tira del
 * color de la tarjeta tapa la de la última, como en las listas agrupadas de iOS. En Escena no hay tarjeta: las filas van
 * directamente sobre el fondo.
 */
@Composable
private fun Tarjeta(modifier: Modifier = Modifier, contenido: @Composable ColumnScope.() -> Unit) {
    if (esCristal) Box(modifier.fillMaxWidth().clip(RoundedCornerShape(if (esPrisma) 24.dp else 22.dp)).background(Paleta.Superficie)) {
        Column(Modifier.fillMaxWidth(), content = contenido)
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(1.dp).background(Paleta.Superficie))
    }
    else if (esEscena) Column(modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)), content = contenido)
    else Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Paleta.Superficie).border(1.dp, Paleta.Borde.copy(alpha = 0.5f), RoundedCornerShape(20.dp)), content = contenido)
}

/** Separación de Cristal bajo las filas con icono (empieza en el texto) y color de sus iconos (el acento). */
private val separacion: Modifier get() = if (esCristal) Modifier.separacionCristal(56.dp) else Modifier
private val tinteIcono get() = if (esCristal && !esPrisma) Paleta.Primario else Paleta.TextoSec

@Composable
private fun FilaAjuste(icono: ImageVector, titulo: String, detalle: String?, alPulsar: () -> Unit) {
    Row(Modifier.fillMaxWidth().then(separacion).resaltable(titulo).clickable(onClick = alPulsar).padding(horizontal = 16.dp, vertical = if (esPrisma) 16.dp else 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icono, null, tint = tinteIcono)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(titulo, fontSize = 16.sp)
            if (detalle != null) Text(detalle, fontSize = 13.sp, color = Paleta.TextoSec)
        }
        Icon(Iconos.Chevron, null, Modifier.size(if (esCristal) 20.dp else 24.dp), tint = Paleta.TextoSec)
    }
}

@Composable
internal fun FilaInterruptor(icono: ImageVector, titulo: String, detalle: String?, valor: Boolean, alCambiar: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().then(separacion).resaltable(titulo).clickable { alCambiar(!valor) }.padding(horizontal = 16.dp, vertical = if (esPrisma) 16.dp else 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icono, null, tint = tinteIcono)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(titulo, fontSize = 16.sp)
            if (detalle != null) Text(detalle, fontSize = 13.sp, color = Paleta.TextoSec)
        }
        Spacer(Modifier.width(8.dp))
        Switch(valor, alCambiar, colors = coloresInterruptor())
    }
}

@Composable
private fun FilaDeslizador(titulo: String, valorTexto: String, valor: Float, rango: ClosedFloatingPointRange<Float>, pasos: Int, alCambiar: (Float) -> Unit, alRestablecer: () -> Unit) {
    Column(Modifier.fillMaxWidth().resaltable(titulo).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(titulo, Modifier.weight(1f), fontSize = 16.sp)
            Text(valorTexto, Modifier.clip(RoundedCornerShape(50)).background(Paleta.Elevada).padding(horizontal = 12.dp, vertical = 4.dp), fontSize = 13.sp)
            TextButton(onClick = alRestablecer) { Text("Restablecer", color = Paleta.Secundario, fontSize = 12.sp) }
        }
        Deslizador(
            valor, alCambiar, valueRange = rango, steps = pasos,
            colors = SliderDefaults.colors(thumbColor = Paleta.Primario, activeTrackColor = Paleta.Primario, inactiveTrackColor = Paleta.Borde),
        )
    }
}

/** Un resultado del buscador: el ajuste, su descripción y en qué pantalla está. */
@Composable
private fun FilaResultado(a: AjusteBuscable, alPulsar: () -> Unit) {
    Column(Modifier.fillMaxWidth().then(separacion).clickable(onClick = alPulsar).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(a.titulo, fontSize = 16.sp)
        if (a.detalle.isNotEmpty()) Text(a.detalle, fontSize = 13.sp, color = Paleta.TextoSec, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Text(a.pantalla.titulo, Modifier.padding(top = 2.dp), fontSize = 12.sp, color = Paleta.Primario)
    }
}

/** Desde qué Android funciona; en el PC no viene a cuento. */
internal fun notaAndroid(v: String) = if (dev.arranque.musica.tele.Tele.enPc) "" else " ($v)"

/** Menú principal de Ajustes. */
@Composable
fun PantallaAjustes(alApariencia: () -> Unit, alLibreria: () -> Unit, alLetra: () -> Unit, alEstadisticas: () -> Unit, alEcualizador: () -> Unit, alSonido: () -> Unit, alTele: () -> Unit, alOverlay: (() -> Unit)? = null, alYouTube: (() -> Unit)? = null, alAnimaciones: (() -> Unit)? = null, cabecera: (@Composable () -> Unit)? = null) {
    // En la tele no hay buscador: con el mando se llega antes recorriendo la lista que escribiendo.
    val conBuscador = !dev.arranque.musica.tele.Tele.activa
    var consulta by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val lista = androidx.compose.foundation.lazy.rememberLazyListState()
    val ambitoLista = rememberCoroutineScope()
    val resultados = if (consulta.isBlank()) emptyList() else buscarAjustes(consulta, conFlotante = alOverlay != null)
    androidx.activity.compose.BackHandler(consulta.isNotEmpty()) { consulta = "" }
    LazyColumn(Modifier.fillMaxSize(), state = lista, contentPadding = conInferior(margenAjustes())) {
        if (cabecera != null) item(key = "cabecera") { cabecera() }
        if (conBuscador) item(key = "buscador") { CampoBuscarAjustes(consulta) { consulta = it } }
        if (consulta.isNotBlank()) {
            if (resultados.isEmpty()) item { Text("Ningún ajuste con «${consulta.trim()}»", Modifier.padding(horizontal = 16.dp, vertical = 24.dp), color = Paleta.TextoSec) }
            else item {
                Spacer(Modifier.height(12.dp))
                Tarjeta {
                    resultados.forEach { a ->
                        FilaResultado(a) {
                            AjusteElegido.titulo = a.titulo.takeIf { a.enPantalla }
                            when (a.pantalla) {
                                PantallaAjuste.APARIENCIA -> alApariencia()
                                PantallaAjuste.ANIMACIONES -> (alAnimaciones ?: alApariencia)()
                                PantallaAjuste.LIBRERIA -> alLibreria()
                                PantallaAjuste.LETRA -> alLetra()
                                PantallaAjuste.SONIDO -> alSonido()
                                PantallaAjuste.FLOTANTE -> alOverlay?.invoke()
                                PantallaAjuste.ECUALIZADOR -> alEcualizador()
                                PantallaAjuste.ESTADISTICAS -> alEstadisticas()
                                PantallaAjuste.TELE -> alTele()
                                PantallaAjuste.YOUTUBE -> alYouTube?.invoke()
                                PantallaAjuste.TUTORIAL -> dev.arranque.musica.intro.Tutorial.abrir()
                                // Está en esta misma pantalla, al final.
                                PantallaAjuste.NOVEDADES -> { consulta = ""; ambitoLista.launch { androidx.compose.runtime.withFrameNanos { }; lista.animateScrollToItem(lista.layoutInfo.totalItemsCount - 1) } }
                            }
                        }
                    }
                }
            }
            return@LazyColumn
        }
        // Ignis Tube: ajustes de YouTube Music, en su propia sección.
        if (alYouTube != null) {
            item { Seccion("YouTube Music") }
            item {
                Tarjeta {
                    FilaAjuste(dev.arranque.musica.tube.IconosTube.Explorar, "YouTube Music", if (dev.arranque.musica.tube.AjustesTube.enTele) "Artistas que sigues y radio al acabar la cola" else "Ahorro de datos y «Solo con Wi-Fi»", alYouTube)
                }
            }
            item { Seccion("Ignis") }
        }
        item {
            Tarjeta {
                FilaAjuste(Iconos.Paleta, "Apariencia", "Tema, colores, fuente, tamaño y animaciones", alApariencia)
                // Ignis Tube TV: la biblioteca es la del móvil emparejado.
                if (dev.arranque.musica.tele.Tele.activa) FilaAjuste(Iconos.Biblioteca, "Tu móvil", "Emparejar, sincronizar y olvidar", alLibreria)
                else FilaAjuste(Iconos.Carpeta, "Librería local", "Carpetas, escaneo y limpieza", alLibreria)
                FilaAjuste(Iconos.Letra, "Letra", "Tamaño, desfase y pantalla encendida", alLetra)
                FilaAjuste(Iconos.Altavoz, "Sonido", "Normalización, fundido, silencios, velocidad y salida USB", alSonido)
                if (alOverlay != null) FilaAjuste(Iconos.Siguiente, "Mini controlador flotante", "Anterior, pausa y siguiente sobre Waze, Google Maps…", alOverlay)
                FilaAjuste(Iconos.Ecualizador, "Ecualizador", "Presets y ajuste por bandas", alEcualizador)
                FilaAjuste(Iconos.Estadisticas, "Estadísticas de escucha", when { dev.arranque.musica.tele.Tele.activa -> "Lo que más escuchas en esta tele"; dev.arranque.musica.tele.Tele.enPc -> "Lo que más escuchas en este PC"; else -> "Lo que más escuchas, solo en este móvil" }, alEstadisticas)
                if (dev.arranque.musica.tele.Tele.enPc) FilaAjuste(Iconos.Compartir, "Tu móvil", "Su música, sus listas y manejar uno desde el otro", alTele)
                else if (!dev.arranque.musica.tele.Tele.activa) FilaAjuste(Iconos.Compartir, "Tele y PC", "Oír tu biblioteca en Google TV y manejar la música del PC, y al revés", alTele)
            }
        }
        // En la tele no hay gestos que enseñar.
        if (!dev.arranque.musica.tele.Tele.activa) {
            item { Seccion("Ayuda") }
            item { Tarjeta { FilaAjuste(Iconos.Info, "Ver el tutorial", if (dev.arranque.musica.tele.Tele.enPc) "Lo principal, con el ratón y el teclado" else "Lo principal del reproductor y sus gestos") { dev.arranque.musica.intro.Tutorial.abrir() } } }
        }
        item { Seccion("Novedades") }
        item {
            val ctx = LocalContext.current
            val ambito = rememberCoroutineScope()
            Tarjeta {
                FilaInterruptor(
                    Iconos.Info, "Avisar de nuevas versiones",
                    if (dev.arranque.musica.tele.Tele.activa) "Al volver a la app, mira cada pocas horas si hay una versión publicada en GitHub y te enseña sus novedades. No envía ningún dato tuyo"
                    else "Mira cada pocas horas si hay una versión publicada en GitHub: te la enseña al volver a la app o te manda una notificación. No envía ningún dato tuyo",
                    Ajustes.avisarVersiones,
                ) { v -> Ajustes.fijarAvisarVersiones(v); dev.arranque.musica.trabajo.AvisoVersiones.programar(ctx, v); if (v) ambito.launch { Actualizaciones.comprobar(ctx, aMano = true) } }
                FilaAjuste(
                    Iconos.Refrescar, if (Actualizaciones.comprobando) "Comprobando…" else "Comprobar ahora",
                    Actualizaciones.estado ?: "Tienes la ${Actualizaciones.versionInstalada(ctx)}",
                ) { ambito.launch { Actualizaciones.comprobar(ctx, aMano = true) } }
            }
        }
        item {
            Text(
                "Ignis Tube reproduce tu música local y la de YouTube Music. No usa cuentas ni envía datos tuyos; Internet se usa para buscar y reproducir en YouTube Music, para buscar letras (automático, desactivable, o con «Buscar letra»), para las fotos del podio de artistas (se puede desactivar en Librería local) y, si lo activas, para avisarte de nuevas versiones.",
                Modifier.padding(16.dp), fontSize = 12.sp, color = Paleta.TextoSec,
            )
        }
    }
}

@Composable
fun PantallaApariencia(alAnimaciones: () -> Unit = {}) {
    ListaAjustes {
        item { Seccion("Estilo de la aplicación") }
        item {
            Tarjeta {
                EstiloApp.entries.forEach { e ->
                    Row(
                        Modifier.fillMaxWidth().then(separacion).clickable { Ajustes.fijarEstilo(e) }.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MuestraEstilo(e)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(e.etiqueta, fontSize = 16.sp)
                            Text(e.descripcion, fontSize = 13.sp, color = Paleta.TextoSec)
                        }
                        if (Ajustes.estilo == e) Icon(Iconos.Check, "Elegido", tint = Paleta.Primario)
                    }
                }
            }
        }
        // Escena es siempre oscuro y con sus colores: ni tema claro, ni AMOLED, ni color según la canción o el fondo de pantalla.
        if (!esEscena) item { Seccion("Tema") }
        if (!esEscena) item {
            Tarjeta {
                if (esCristal) SelectorSegmentado(
                    listOf(ModoTema.SISTEMA to "Sistema", ModoTema.CLARO to "Claro", ModoTema.OSCURO to "Oscuro"), Ajustes.tema,
                    Modifier.padding(12.dp), Ajustes::fijarTema,
                )
                else Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChipFiltro("Sistema", Ajustes.tema == ModoTema.SISTEMA) { Ajustes.fijarTema(ModoTema.SISTEMA) }
                    ChipFiltro("Claro", Ajustes.tema == ModoTema.CLARO) { Ajustes.fijarTema(ModoTema.CLARO) }
                    ChipFiltro("Oscuro", Ajustes.tema == ModoTema.OSCURO) { Ajustes.fijarTema(ModoTema.OSCURO) }
                }
                // Cristal ya es negro puro en oscuro y usa sus propios colores: AMOLED y color dinámico no aplican.
                if (!esCristal) FilaInterruptor(Iconos.Luna, "Oscuro AMOLED", "Fondo negro puro (en tema oscuro)", Ajustes.amoled, Ajustes::fijarAmoled)
                // Prisma tiene un solo acento: no cambia con cada portada.
                if (!esPrisma) FilaInterruptor(Iconos.Paleta, "Color según la canción", "El color de acento sigue la portada de lo que suena", Ajustes.colorSegunCancion, Ajustes::fijarColorSegunCancion)
                if (!esCristal && android.os.Build.VERSION.SDK_INT >= 31)
                    FilaInterruptor(Iconos.Paleta, "Color dinámico", if (dev.arranque.musica.tele.Tele.enPc) "Usar el color de acento ${dev.arranque.musica.tele.Tele.delSistema}" else "Usar los colores de tu fondo de pantalla", Ajustes.colorDinamico, Ajustes::fijarColorDinamico)
            }
        }
        item { Seccion("Color de acento") }
        item {
            Tarjeta {
                Row(
                    Modifier.fillMaxWidth().deslizableEnFila().padding(horizontal = 12.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CirculoAcento(Acentos.delEstilo, "Predeterminado", Ajustes.acento !in Acentos.lista.indices) { Ajustes.fijarAcento(-1) }
                    Acentos.lista.forEachIndexed { i, (nombre, color) -> CirculoAcento(color, nombre, Ajustes.acento == i) { Ajustes.fijarAcento(i) } }
                }
                if (!esCristal && !esEscena && Ajustes.colorDinamico && android.os.Build.VERSION.SDK_INT >= 31 && Ajustes.acento !in Acentos.lista.indices)
                    Text("Con el color dinámico, «Predeterminado» usa el de tu fondo de pantalla.", Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), fontSize = 12.sp, color = Paleta.TextoSec)
                if (!esEscena && !esPrisma && Ajustes.colorSegunCancion)
                    Text("En el reproductor manda el color de la portada («Color según la canción»).", Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), fontSize = 12.sp, color = Paleta.TextoSec)
            }
        }
        if (esCristal) {
            item { Seccion("Vidrio") }
            item {
                Tarjeta {
                    FilaDeslizador(
                        "Transparencia del vidrio", "${(Ajustes.transparenciaVidrio * 100).roundToInt()} %", Ajustes.transparenciaVidrio, 0f..1f, 9,
                        { Ajustes.fijarTransparenciaVidrio((it * 10).roundToInt() / 10f) }, { Ajustes.fijarTransparenciaVidrio(0.6f) },
                    )
                    Text(
                        "Cuánto se ve lo que pasa por detrás de la barra de pestañas. ${if (dev.arranque.musica.tele.Tele.enPc) "" else "El desenfoque necesita Android 12 o posterior."}",
                        Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp), fontSize = 12.sp, color = Paleta.TextoSec,
                    )
                    // Los bordes difuminados son de Cristal: en Prisma nada tapa las listas por arriba.
                    if (!esPrisma) FilaInterruptor(
                        Iconos.Desenfoque, "Borde superior desenfocado",
                        "Las listas se difuminan poco a poco al pasar bajo la barra de arriba${notaAndroid("Android 12+")}",
                        Ajustes.desenfoqueArriba, Ajustes::fijarDesenfoqueArriba,
                    )
                    if (!esPrisma) FilaInterruptor(
                        Iconos.Desenfoque, "Borde inferior desenfocado",
                        "Las listas se difuminan poco a poco al pasar bajo la barra de pestañas${notaAndroid("Android 12+")}",
                        Ajustes.desenfoqueAbajo, Ajustes::fijarDesenfoqueAbajo,
                    )
                }
            }
        }
        item { Seccion("Texto y aspecto") }
        item {
            Tarjeta {
                FilaInterruptor(Iconos.Texto, "Usar la fuente del sistema", "En vez de Manrope e Inter", Ajustes.fuenteSistema, Ajustes::fijarFuenteSistema)
                FilaInterruptor(Iconos.Desenfoque, "Fondo desenfocado en el reproductor", "Difumina la portada detrás de los controles${notaAndroid("Android 12+")}", Ajustes.desenfoque, Ajustes::fijarDesenfoque)
                FilaDeslizador("Tamaño de la interfaz", "${(Ajustes.tamanoUi * 100).roundToInt()} %", Ajustes.tamanoUi, 0.8f..1.3f, 9, { Ajustes.fijarTamanoUi((it * 20).roundToInt() / 20f) }, { Ajustes.fijarTamanoUi(1f) })
            }
        }
        if (!dev.arranque.musica.tele.Tele.enPc) item { Seccion("Widgets") }
        if (!dev.arranque.musica.tele.Tele.enPc) item {
            val ctx = androidx.compose.ui.platform.LocalContext.current.applicationContext
            var estilo by remember(Ajustes.estilo) { mutableStateOf(dev.arranque.musica.widget.ActualizadorWidgets.estilo(ctx)) }
            Tarjeta {
                Row(Modifier.padding(12.dp).deslizableEnFila(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    dev.arranque.musica.widget.EstiloWidget.entries.forEach { e ->
                        ChipFiltro(e.etiqueta, estilo == e) { estilo = e; dev.arranque.musica.widget.ActualizadorWidgets.fijarEstilo(ctx, e) }
                    }
                }
                Text(estilo.descripcion, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp), fontSize = 13.sp, color = Paleta.TextoSec)
            }
        }
        item { Seccion("Movimiento") }
        item {
            Tarjeta {
                val apagadas = Ajustes.animacionesApagadas.size
                FilaAjuste(
                    Iconos.Aleatorio, "Animaciones",
                    when {
                        !Ajustes.animaciones -> "Todas desactivadas"
                        apagadas == 0 -> "Todas activadas · velocidad ${(Ajustes.velocidadAnim * 100).roundToInt()} %"
                        else -> "$apagadas de ${Animacion.entries.size} desactivadas"
                    },
                    alAnimaciones,
                )
                if (!dev.arranque.musica.tele.Tele.activa) FilaInterruptor(
                    Iconos.Ampliar, "Controles transparentes",
                    "Los botones del reproductor y los versos van sin panel, sin fondo y sin oscurecer la imagen, para que se vea mejor el vídeo",
                    Ajustes.controlesTransparentes, Ajustes::fijarControlesTransparentes,
                )
                if (!dev.arranque.musica.tele.Tele.enPc) FilaInterruptor(
                    Iconos.Vibracion, "Vibración",
                    "Un toque suave al pasar el punto de un gesto, al reordenar la cola y al recorrer el índice",
                    Ajustes.vibracion, Ajustes::fijarVibracion,
                )
            }
        }
        item { Seccion("Inicio") }
        item {
            Tarjeta {
                dev.arranque.musica.domain.SeccionInicio.entries.forEach { s ->
                    FilaInterruptor(iconoDe(s), s.titulo, s.detalle, s !in Ajustes.inicioOcultas) { Ajustes.fijarEnInicio(s, it) }
                }
            }
        }
    }
}

private fun iconoDe(s: dev.arranque.musica.domain.SeccionInicio): ImageVector = when (s) {
    dev.arranque.musica.domain.SeccionInicio.ACCESOS -> Iconos.Biblioteca
    dev.arranque.musica.domain.SeccionInicio.SEGUIR -> Iconos.Reproducir
    dev.arranque.musica.domain.SeccionInicio.RECIENTES -> Iconos.Historial
    dev.arranque.musica.domain.SeccionInicio.MIXES -> Iconos.Aleatorio
    dev.arranque.musica.domain.SeccionInicio.ANIMOS -> Iconos.Corazon
    dev.arranque.musica.domain.SeccionInicio.NOVEDADES -> Iconos.Disco
    dev.arranque.musica.domain.SeccionInicio.RADIOS -> dev.arranque.musica.tube.IconosTube.Radio
    dev.arranque.musica.domain.SeccionInicio.LISTAS -> Iconos.ColaMusica
    dev.arranque.musica.domain.SeccionInicio.PARECIDOS -> Iconos.Persona
    dev.arranque.musica.domain.SeccionInicio.ALBUMES -> Iconos.Mas
    dev.arranque.musica.domain.SeccionInicio.CIFRAS -> Iconos.Estadisticas
}

/** Miniatura de cada estilo: Material con su barra de siempre; Cristal, negro con la píldora flotante. */
@Composable
private fun MuestraEstilo(e: EstiloApp) {
    if (e == EstiloApp.ESCENA) { MuestraEscena(); return }
    if (e == EstiloApp.PRISMA) { MuestraPrisma(); return }
    val cristal = e == EstiloApp.CRISTAL
    val fondo = if (cristal) androidx.compose.ui.graphics.Color.Black else androidx.compose.ui.graphics.Color(0xFF121412)
    val acento = if (cristal) androidx.compose.ui.graphics.Color(0xFF0A84FF) else androidx.compose.ui.graphics.Color(0xFF76F265)
    Box(Modifier.size(width = 40.dp, height = 56.dp).clip(RoundedCornerShape(8.dp)).background(fondo).border(1.dp, Paleta.Borde, RoundedCornerShape(8.dp))) {
        // Título: grande en Cristal, normal en Material.
        Box(Modifier.padding(start = 5.dp, top = 6.dp).size(width = if (cristal) 20.dp else 14.dp, height = if (cristal) 5.dp else 3.dp).clip(RoundedCornerShape(2.dp)).background(androidx.compose.ui.graphics.Color.White))
        if (cristal) Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp, start = 4.dp, end = 4.dp).fillMaxWidth().height(9.dp)
                .clip(RoundedCornerShape(50)).background(androidx.compose.ui.graphics.Color(0xFF2C2C2E)),
        ) { Box(Modifier.padding(2.dp).size(width = 9.dp, height = 5.dp).clip(RoundedCornerShape(50)).background(acento)) }
        else Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(10.dp).background(androidx.compose.ui.graphics.Color(0xFF1E211E))) {
            Box(Modifier.padding(start = 6.dp, top = 3.dp).size(4.dp).clip(RoundedCornerShape(50)).background(acento))
        }
    }
}

/** Miniatura de Escena: negro, una portada grande con su título y el botón verde de reproducir. */
@Composable
private fun MuestraEscena() {
    fun c(v: Long) = androidx.compose.ui.graphics.Color(v)
    val blanco = androidx.compose.ui.graphics.Color.White
    Box(Modifier.size(width = 40.dp, height = 56.dp).clip(RoundedCornerShape(8.dp)).background(c(0xFF121212)).border(1.dp, Paleta.Borde, RoundedCornerShape(8.dp))) {
        Box(Modifier.padding(start = 5.dp, top = 6.dp).size(30.dp, 22.dp).clip(RoundedCornerShape(3.dp)).background(c(0xFF3A3A3A)))
        Box(Modifier.padding(start = 5.dp, top = 32.dp).size(width = 18.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(blanco))
        Box(Modifier.align(Alignment.BottomEnd).padding(end = 5.dp, bottom = 5.dp).size(11.dp).clip(RoundedCornerShape(50)).background(c(0xFF1ED760)))
    }
}

/** Miniatura de Prisma: gris neutro, la portada, el botón principal en el acento y el muelle que flota. */
@Composable
private fun MuestraPrisma() {
    val d = paletaPrismaOscura
    Box(Modifier.size(width = 40.dp, height = 56.dp).clip(RoundedCornerShape(8.dp)).background(d.lienzo).border(1.dp, Paleta.Borde, RoundedCornerShape(8.dp))) {
        Box(Modifier.padding(start = 4.dp, top = 4.dp).size(32.dp, 24.dp).clip(RoundedCornerShape(4.dp)).background(d.borde))
        Box(Modifier.padding(start = 4.dp, top = 32.dp).size(12.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(d.texto))
        Box(Modifier.align(Alignment.TopEnd).padding(end = 4.dp, top = 31.dp).size(12.dp, 6.dp).clip(RoundedCornerShape(50)).background(d.primario))
        Box(Modifier.align(Alignment.BottomCenter).padding(4.dp).fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(d.contenedorPrimario).border(0.5.dp, d.texto.copy(alpha = 0.3f), RoundedCornerShape(5.dp)))
    }
}

/** Círculo de un color de acento; el elegido lleva un anillo alrededor. */
@Composable
private fun CirculoAcento(color: androidx.compose.ui.graphics.Color, nombre: String, elegido: Boolean, alPulsar: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(50))
            .then(if (elegido) Modifier.border(2.dp, color, RoundedCornerShape(50)) else Modifier)
            .clickable(onClickLabel = "Acento $nombre", role = androidx.compose.ui.semantics.Role.RadioButton, onClick = alPulsar)
            .padding(if (elegido) 5.dp else 2.dp).clip(RoundedCornerShape(50)).background(color),
        contentAlignment = Alignment.Center,
    ) { if (elegido) Icon(Iconos.Check, "$nombre, elegido", Modifier.size(18.dp), tint = androidx.compose.ui.graphics.Color.White) }
}

/** Ajustes → Apariencia → Animaciones: interruptor general, velocidad y cada animación por apartados. */
@Composable
fun PantallaAjustesAnimaciones() {
    ListaAjustes {
        item {
            Tarjeta {
                FilaInterruptor(
                    Iconos.Aleatorio, "Animaciones",
                    if (Ajustes.animaciones) "Activadas. Abajo puedes apagar las que quieras, una a una o por apartados"
                    else "Desactivadas: todo cambia al instante, también las transiciones básicas",
                    Ajustes.animaciones, Ajustes::fijarAnimaciones,
                )
                AparecePlegado(Ajustes.animaciones) {
                    FilaDeslizador("Velocidad", "${(Ajustes.velocidadAnim * 100).roundToInt()} %", Ajustes.velocidadAnim, 0.5f..2f, 5, { Ajustes.fijarVelocidadAnim((it * 4).roundToInt() / 4f) }, { Ajustes.fijarVelocidadAnim(1f) })
                }
            }
        }
        GrupoAnimacion.entries.forEach { g ->
            val del = Animacion.entries.filter { it.grupo == g }
            item(key = "g-${g.name}") {
                Row(Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Seccion(g.titulo) }
                    val todas = del.none { it in Ajustes.animacionesApagadas }
                    TextButton(onClick = { Ajustes.fijarGrupo(g, !todas) }, enabled = Ajustes.animaciones, modifier = Modifier.padding(top = 10.dp)) {
                        Text(if (todas) "Ninguna" else "Todas", color = Paleta.Secundario, fontSize = 12.sp)
                    }
                }
            }
            item(key = "t-${g.name}") {
                Tarjeta(Modifier.alpha(if (Ajustes.animaciones) 1f else 0.45f)) {
                    del.forEach { a ->
                        FilaInterruptorSimple(a.titulo, a.detalle, a !in Ajustes.animacionesApagadas, Ajustes.animaciones) { Ajustes.fijarAnimacion(a, it) }
                    }
                }
            }
        }
    }
}

/** Opción que aparece desplegándose (y se pliega al ocultarse) en vez de empujar el resto de golpe. */
@Composable
private fun AparecePlegado(visible: Boolean, contenido: @Composable () -> Unit) {
    val a = Animacion.AJUSTES_TEMA
    androidx.compose.animation.AnimatedVisibility(
        visible,
        enter = androidx.compose.animation.expandVertically(a.specFinita(androidx.compose.animation.core.tween(ms(200)))) + androidx.compose.animation.fadeIn(a.specFinita(androidx.compose.animation.core.tween(ms(160)))),
        exit = androidx.compose.animation.shrinkVertically(a.specFinita(androidx.compose.animation.core.tween(ms(160)))) + androidx.compose.animation.fadeOut(a.specFinita(androidx.compose.animation.core.tween(ms(120)))),
    ) { contenido() }
}

/** Fila con un valor elegido de una lista: al tocarla se despliega un menú con las opciones. */
@Composable
private fun <T> FilaEleccion(titulo: String, valor: String, opciones: List<Pair<T, String>>, alElegir: (T) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth().then(separacion).clickable { abierto = true }.padding(start = 56.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(titulo, Modifier.weight(1f), fontSize = 16.sp)
            Text(valor, fontSize = 14.sp, color = Paleta.Primario)
            Icon(Iconos.Abajo, null, Modifier.size(20.dp), tint = Paleta.TextoSec)
        }
        Menu(abierto, { abierto = false }, Modifier.align(Alignment.TopEnd), shape = Flotantes.FormaMenu, containerColor = Flotantes.Fondo) {
            opciones.forEach { (v, t) -> OpcionMenu(t, t == valor) { alElegir(v); abierto = false } }
        }
    }
}

@Composable
private fun FilaInterruptorSimple(titulo: String, detalle: String, valor: Boolean, habilitado: Boolean, alCambiar: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().resaltable(titulo).clickable(enabled = habilitado) { alCambiar(!valor) }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(titulo, fontSize = 15.sp)
            Text(detalle, fontSize = 12.sp, color = Paleta.TextoSec)
        }
        Spacer(Modifier.width(8.dp))
        Switch(valor, alCambiar, enabled = habilitado, colors = coloresInterruptor())
    }
}

@Composable
fun PantallaAjustesLibreria(bib: BibliotecaViewModel, alCarpetas: () -> Unit, alDuplicados: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val ambito = rememberCoroutineScope()
    val crearCopia = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")) { uri -> if (uri != null) bib.exportarCopia(uri.toString()) }
    val restaurarCopia = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) bib.importarCopia(uri.toString()) }
    val todas by bib.canciones.collectAsState()
    val ignorar by bib.ignorarCortas.collectAsState()
    val ultimo by bib.ultimoEscaneo.collectAsState()
    var confirmar by remember { mutableStateOf(false) }
    ListaAjustes {
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Paleta.Tonal).padding(20.dp)) {
                Text("${todas.size}", fontSize = 40.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope)
                Text("pistas", color = Paleta.TextoSec)
                Spacer(Modifier.height(4.dp))
                Text("Último escaneo: ${if (ultimo == 0L) "nunca" else hace(ultimo)}", fontSize = 12.sp, color = Paleta.TextoSec)
            }
        }
        item { Seccion("Configuración de escaneo") }
        item {
            Tarjeta {
                FilaAjuste(Iconos.Carpeta, "Carpetas de la biblioteca", "Añadir, quitar y ver su estado", alCarpetas)
                FilaInterruptor(Iconos.Refrescar, "Escaneo automático", "Al abrir la app y cada pocos minutos", Ajustes.escaneoAutomatico, Ajustes::fijarEscaneoAutomatico)
                FilaInterruptor(Iconos.Reloj, "Ignorar audios menores de 30 s", "Omite notas de voz, ringtones y fragmentos breves", ignorar, bib::ignorarCortas)
            }
        }
        item { Seccion("Análisis para mezclar") }
        item {
            val analizadas by bib.analizadas.collectAsState()
            // Se recuenta al entrar y cada pocos segundos mientras la pantalla está abierta.
            LaunchedEffect(Unit) { while (true) { bib.contarAnalizadas(); kotlinx.coroutines.delay(5000) } }
            Tarjeta {
                FilaInterruptor(
                    Iconos.Orden, "Analizar para mezclar",
                    "Calcula tempo, tonalidad y final del sonido de las canciones nuevas al añadirlas, y del resto ${if (dev.arranque.musica.tele.Tele.enPc) "poco a poco" else "con el móvil cargando"}, para que «Mezclar» no espere. ${analizadas.coerceAtMost(todas.size)} de ${todas.size} analizadas",
                    Ajustes.analisisAlCargar,
                ) { v -> Ajustes.fijarAnalisisAlCargar(ctx, v) }
                FilaAjuste(Iconos.Refrescar, "Analizar ahora", "Empieza ya, sin esperar a cargar (unos minutos cada vez; no se repite lo ya hecho)") {
                    dev.arranque.musica.trabajo.AnalisisBiblioteca.analizarAhora(ctx)
                }
            }
        }
        item { Seccion("Copia de seguridad") }
        item {
            Tarjeta {
                FilaAjuste(Iconos.Check, "Crear copia de seguridad", "Listas y sus mezclas, transiciones, favoritas, etiquetas, estadísticas y letras en un archivo que guardas tú") {
                    crearCopia.launch("ignis-musica-${java.time.LocalDate.now()}.json")
                }
                FilaAjuste(Iconos.Refrescar, "Restaurar copia", "Se fusiona con lo que ya tienes: no borra ni duplica") { restaurarCopia.launch(arrayOf("*/*")) }
            }
        }
        item { Seccion("Reproducción") }
        item {
            Tarjeta {
                FilaInterruptor(Iconos.Aleatorio, "Aleatorio inteligente", "Evita dos canciones seguidas del mismo artista", Ajustes.aleatorioInteligente, Ajustes::fijarAleatorioInteligente)
            }
        }
        item { Seccion("Duplicados") }
        item {
            Tarjeta {
                FilaAjuste(Iconos.Limpiar, "Buscar duplicados", "Canciones repetidas, p. ej. bajadas de cada artista que participa. Tú decides qué se quita", alDuplicados)
            }
        }

        item { Seccion("Fotos de artistas") }
        item {
            Tarjeta {
                FilaInterruptor(
                    Iconos.Persona, "Descargar fotos de artistas", "Para el podio de estadísticas (Deezer). Solo se envía el nombre del artista",
                    Ajustes.fotosArtistas, Ajustes::fijarFotosArtistas,
                )
                FilaAjuste(Iconos.Borrar, "Borrar fotos descargadas", "Libera espacio; se vuelven a bajar si hace falta") {
                    ambito.launch { dev.arranque.musica.data.FotosArtistas.borrarTodas(ctx) }
                }
            }
        }
        item { Seccion("Acciones") }
        item {
            Tarjeta {
                FilaAjuste(Iconos.Refrescar, "Escanear librería", "Busca canciones nuevas o cambiadas") { bib.sincronizar() }
                FilaAjuste(Iconos.Refrescar, "Forzar análisis completo", "Vuelve a leer todas las etiquetas") { bib.forzarAnalisis() }
                FilaAjuste(Iconos.Limpiar, "Limpiar archivos faltantes", "Quita las canciones cuyo fichero ya no existe") { bib.limpiarFaltantes() }
                FilaAjuste(Iconos.Borrar, "Limpiar librería", "Quita todas las canciones de la lista (no borra ficheros)") { confirmar = true }
            }
        }
    }
    if (confirmar) Dialogo(
        onDismissRequest = { confirmar = false }, containerColor = Paleta.Elevada, title = { Text("¿Limpiar la librería?") },
        text = { Text("Se quitan todas las canciones de Ignis Música. Tus ficheros no se borran y las listas se conservan; vuelve a escanear para recuperarlas.") },
        confirmButton = { TextButton(onClick = { bib.limpiarBiblioteca(); confirmar = false }) { Text("Limpiar", color = Paleta.Error) } },
        dismissButton = { TextButton(onClick = { confirmar = false }) { Text("Cancelar") } },
    )
}

private fun hace(ms: Long): String {
    val min = ((System.currentTimeMillis() - ms) / 60_000).coerceAtLeast(0)
    return when {
        min < 1 -> "hace un momento"
        min < 60 -> "hace $min min"
        min < 24 * 60 -> "hace ${min / 60} h"
        else -> "hace ${min / (24 * 60)} días"
    }
}

@Composable
fun PantallaAjustesLetra() {
    ListaAjustes {
        item { Seccion("Letras") }
        item {
            Tarjeta {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("Sigue cada verso de tu canción favorita", fontSize = (20 * Ajustes.letraTamano).sp, fontWeight = FontWeight.Bold, lineHeight = (26 * Ajustes.letraTamano).sp)
                }
                FilaDeslizador("Tamaño del texto de la letra", "${(Ajustes.letraTamano * 100).roundToInt()} %", Ajustes.letraTamano, 0.8f..1.8f, 9, { Ajustes.fijarLetraTamano((it * 10).roundToInt() / 10f) }, { Ajustes.fijarLetraTamano(1f) })
                FilaDeslizador(
                    "Sincronía de la letra", if (Ajustes.letraDesfaseMs == 0L) "En sincronía" else "${"%+.1f".format(Ajustes.letraDesfaseMs / 1000f)} s",
                    Ajustes.letraDesfaseMs / 1000f, -5f..5f, 99, { Ajustes.fijarLetraDesfase((it * 10).roundToInt() * 100L) }, { Ajustes.fijarLetraDesfase(0) },
                )
                Text("Adelanta o retrasa la letra sincronizada, por ejemplo si el audio Bluetooth llega tarde.", Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp), fontSize = 12.sp, color = Paleta.TextoSec)
                FilaInterruptor(Iconos.Letra, "Buscar letras automáticamente", "La primera vez que suena cada canción se busca su letra en LRCLIB, NetEase y lyrics.ovh (se envían título y artista; LRCLIB también álbum y duración)", Ajustes.letraAutomatica, Ajustes::fijarLetraAutomatica)
                FilaInterruptor(Iconos.Buscar, "Buscar también en NetEase", "Si LRCLIB no tiene la letra con tiempos, se prueba en NetEase Cloud Music, que tiene mucha música latina y urbana sincronizada (se envían título y artista)", Ajustes.letraNetease, Ajustes::fijarLetraNetease)
                FilaInterruptor(Iconos.Sol, "Mantener la pantalla encendida", "Con el reproductor abierto mientras suena, y con la letra entera aunque esté en pausa", Ajustes.pantallaEncendidaLetra, Ajustes::fijarPantallaEncendidaLetra)
                FilaInterruptor(Iconos.Letra, "Palabra a palabra", "Si la letra trae el tiempo de cada palabra (LRC mejorado), se iluminan una a una mientras se cantan", Ajustes.letraPorPalabras, Ajustes::fijarLetraPorPalabras)
                if (dev.arranque.musica.tele.Tele.enPc) FilaInterruptor(Iconos.ColaMusica, "Letra en el título de la ventana", "El verso que suena sale en la barra de título y en la barra de tareas, en lugar de la canción", Ajustes.letraFuera, Ajustes::fijarLetraFuera)
                else FilaInterruptor(Iconos.ColaMusica, "Letra en la notificación y el widget", "El verso que suena sale en la notificación (y en los controles de la pantalla de bloqueo) y en el widget grande, en lugar del álbum", Ajustes.letraFuera, Ajustes::fijarLetraFuera)
                Column(Modifier.fillMaxWidth().resaltable("Alineación de la letra").padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("Alineación de la letra", fontSize = 16.sp)
                    Text(
                        if (dev.arranque.musica.tele.Tele.activa) "Justificada solo se nota en los versos de varias líneas"
                        else "Justificada solo se nota en los versos de varias líneas. Para cambiarla de sitio, ${if (dev.arranque.musica.tele.Tele.enPc) "arrástrala en el reproductor" else "mantenla pulsada en el reproductor y arrástrala"}",
                        fontSize = 13.sp, color = Paleta.TextoSec,
                    )
                    Row(Modifier.padding(top = 10.dp).deslizableEnFila(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AlineacionLetra.entries.forEach { a -> ChipFiltro(a.etiqueta, Ajustes.letraAlineacion == a) { Ajustes.fijarLetraAlineacion(a) } }
                    }
                }
                if (!dev.arranque.musica.tele.Tele.activa) FilaInterruptor(
                    Iconos.Ampliar, "Letra sobre el vídeo",
                    "La letra entera se abre encima del videoclip o la portada, con los botones a la vista, en vez de en una hoja aparte. También se cambia desde la propia letra",
                    Ajustes.letraSobreVideo, Ajustes::fijarLetraSobreVideo,
                )
                if (!dev.arranque.musica.tele.Tele.activa) FilaInterruptor(
                    Iconos.Desenfoque, "Letra sin fondo",
                    "Los versos y la letra entera van directamente sobre el videoclip o la portada, sin caja y sin oscurecerlos, con una sombra para que se lean",
                    Ajustes.letraSinFondo, Ajustes::fijarLetraSinFondo,
                )
                if (!dev.arranque.musica.tele.Tele.activa) FilaInterruptor(
                    Iconos.Letra, "Versos en el reproductor (experimental)",
                    "El verso que suena, con el anterior y el siguiente, sobre el videoclip o la portada. Solo con letra sincronizada. Con el botón de la letra se pasa de los versos a la letra entera y, después, a no ver ninguna",
                    Ajustes.versoEnVivo, Ajustes::fijarVersoEnVivo,
                )
            }
        }
        item {
            Text(
                "La búsqueda de letras prueba LRCLIB, NetEase (si está activado) y lyrics.ovh, y se queda con la primera sincronizada: sola la primera vez que suena cada canción (se puede desactivar arriba) o cuando pulsas «Buscar». Genius y la búsqueda web se abren en el navegador.",
                Modifier.padding(16.dp), fontSize = 12.sp, color = Paleta.TextoSec,
            )
        }
    }
}

/** Todo lo «de audiófilo» se activa y desactiva aquí; lo que está apagado no actúa ni aparece. */
@Composable
fun PantallaAjustesSonido(rep: ReproductorViewModel) {
    val a by rep.audio.collectAsState()
    val e by rep.estadoSinPosicion.collectAsState()
    ListaAjustes {
        item { Seccion("Volumen") }
        item {
            Tarjeta {
                Column(Modifier.padding(16.dp)) {
                    Text("Normalización de volumen (ReplayGain)", Modifier.fillMaxWidth().resaltable("Normalización de volumen (ReplayGain)"), fontSize = 16.sp)
                    Text("Iguala el volumen entre canciones con la etiqueta ReplayGain del propio archivo. Si un archivo no la trae, no se toca.", fontSize = 13.sp, color = Paleta.TextoSec)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        dev.arranque.musica.domain.Normalizacion.entries.forEach { n -> ChipFiltro(n.etiqueta, a.normalizacion == n) { rep.cambiarAudio { it.copy(normalizacion = n) } } }
                    }
                    AparecePlegado(a.normalizacion != dev.arranque.musica.domain.Normalizacion.NO) {
                        Text(
                            e.normalizacionDb?.let { "Aplicando ${"%+.1f".format(it)} dB a la canción que suena" } ?: "La canción que suena no trae ReplayGain: suena tal cual",
                            Modifier.padding(top = 8.dp), fontSize = 12.sp, color = Paleta.Secundario,
                        )
                    }
                }
            }
        }
        item { Seccion("Transiciones") }
        item {
            Tarjeta {
                FilaInterruptor(Iconos.Reloj, "Fundido entre canciones", "La siguiente canción entra mientras la anterior se apaga, como en una mezcla de DJ. Apagado = sin cortes (gapless)", a.fundidoSeg > 0) { v ->
                    rep.cambiarAudio { it.copy(fundidoSeg = if (v) 4 else 0) }
                }
                AparecePlegado(a.fundidoSeg > 0) {
                    FilaDeslizador(
                        "Duración del fundido", "${a.fundidoSeg.coerceAtLeast(1)} s", a.fundidoSeg.coerceAtLeast(1).toFloat(), 1f..12f, 10,
                        { v -> rep.cambiarAudio { it.copy(fundidoSeg = v.roundToInt().coerceIn(1, 12)) } }, { rep.cambiarAudio { it.copy(fundidoSeg = 4) } },
                    )
                }
                FilaInterruptor(
                    Iconos.Siguiente, "Quitar el silencio del final",
                    "Pasa a la siguiente (o empieza la mezcla) en cuanto la canción deja de sonar. Los silencios de en medio no se tocan. No funciona con AIFF, APE, WavPack ni DSD",
                    a.quitarSilencioFinal,
                ) { v -> rep.cambiarAudio { it.copy(quitarSilencioFinal = v) } }
                FilaInterruptor(
                    Iconos.Orden, "Igualar el tempo en las mezclas",
                    "Mientras dos canciones suenan juntas en una mezcla, van al mismo tempo para que los golpes coincidan (hasta un 8 % de diferencia, sin cambiar el tono)",
                    a.igualarTempo,
                ) { v -> rep.cambiarAudio { it.copy(igualarTempo = v) } }
                FilaInterruptor(Iconos.Reloj, "Apagado suave del temporizador", "El último medio minuto baja el volumen en vez de cortar de golpe", a.apagadoSuave) { v -> rep.cambiarAudio { it.copy(apagadoSuave = v) } }
                // Como en el videoclip: discreto, para buscar el fallo si una transición no suena.
                val motor = remember { dev.arranque.musica.player.MotorMusica.existente() }
                motor?.detalleMezcla?.collectAsState()?.value?.let {
                    Text("Detalle técnico de la última transición: $it", Modifier.padding(horizontal = 16.dp, vertical = 8.dp).alpha(0.7f), fontSize = 11.sp, color = Paleta.TextoSec)
                }
            }
        }
        item { Seccion("Reproducción") }
        item {
            Tarjeta {
                FilaInterruptor(Iconos.Siguiente, "Saltar silencios", "Se salta los silencios largos dentro de las pistas", a.saltarSilencios) { v -> rep.cambiarAudio { it.copy(saltarSilencios = v) } }
                FilaInterruptor(Iconos.Refrescar, "Recordar la posición en pistas largas", "Audiolibros y sesiones (20 min o más) continúan por donde los dejaste", a.recordarPosicion) { v -> rep.cambiarAudio { it.copy(recordarPosicion = v) } }
                FilaInterruptor(Iconos.Reloj, "Velocidad de reproducción", "Muestra «Velocidad» en el menú del reproductor (0,5× a 2×, sin cambiar el tono)", Ajustes.mostrarVelocidad) { v ->
                    Ajustes.fijarMostrarVelocidad(v); if (!v) rep.fijarVelocidad(1f)
                }
                FilaInterruptor(Iconos.Repetir, "Bucle A-B", "Muestra «Bucle A-B» en el menú del reproductor para repetir un pasaje", Ajustes.mostrarBucle) { v ->
                    Ajustes.fijarMostrarBucle(v); if (!v) rep.quitarBucle()
                }
                if (dev.arranque.musica.tele.Tele.enPc) FilaInterruptor(
                    Iconos.Cerrar, "Parar al cerrar la ventana", "Al cerrar la ventana, la app se cierra. Apagado, la música sigue y la app se queda junto al reloj", Ajustes.pararAlQuitar,
                ) { v -> Ajustes.fijarPararAlQuitar(v) }
                else FilaInterruptor(
                    Iconos.Cerrar, "Parar al quitar la app de recientes",
                    "Al deslizar Ignis fuera de la lista de apps recientes, la música se para. Apagado, sigue sonando con la notificación",
                    Ajustes.pararAlQuitar,
                ) { v -> Ajustes.fijarPararAlQuitar(v) }
            }
        }
        item { Seccion("Botón de los auriculares") }
        item {
            Tarjeta {
                if (!dev.arranque.musica.tele.Tele.activa) FilaInterruptor(
                    Iconos.Refrescar, "Seguir con la app cerrada",
                    "Al darle a reproducir en los auriculares, el coche o el reloj, la música sigue donde la dejaste aunque la app esté cerrada. Apágalo si tu coche la pone solo y no quieres",
                    Ajustes.seguirCerrada, Ajustes::fijarSeguirCerrada,
                )
                FilaInterruptor(
                    Iconos.Auriculares, "Varias pulsaciones",
                    "Cuenta las pulsaciones seguidas del botón de los auriculares (con cable o Bluetooth) y hace lo que elijas abajo. Apagado, el botón solo pausa y reanuda",
                    Ajustes.botonAuriculares, Ajustes::fijarBotonAuriculares,
                )
                AparecePlegado(Ajustes.botonAuriculares) {
                    Column {
                        listOf(1 to "Una pulsación", 2 to "Dos pulsaciones", 3 to "Tres pulsaciones").forEach { (n, titulo) ->
                            FilaEleccion(titulo, Ajustes.accionAuriculares(n).etiqueta, PulsacionAuriculares.entries.map { it to it.etiqueta }) {
                                Ajustes.fijarAccionAuriculares(n, it)
                            }
                        }
                    }
                }
            }
        }
        item { Seccion("Salida") }
        item {
            Tarjeta {
                FilaInterruptor(
                    Iconos.Orden, "Alta resolución",
                    if (dev.arranque.musica.tele.Tele.enPc) "Los archivos de 24 bits suenan sin bajarlos a 16, también con el ecualizador, y luego depende de tu tarjeta de sonido y tus auriculares (el Bluetooth comprime)"
                    else "Los archivos de 24 bits suenan sin bajarlos a 16, también con el ecualizador, y luego depende de tu móvil y tus auriculares (el Bluetooth comprime). Se nota al cambiar de canción. No se usa con USB bit-perfect",
                    a.altaResolucion,
                ) { v -> rep.cambiarAudio { it.copy(altaResolucion = v) } }
            }
        }
        if (dev.arranque.musica.tele.Tele.enPc) item {
            Tarjeta {
                FilaInterruptor(
                    Iconos.Altavoz, "Salida exclusiva (bit-perfect)",
                    "El audio va directo a la tarjeta de sonido o al DAC, sin pasar por el mezclador ${dev.arranque.musica.tele.Tele.delSistema} y a su frecuencia original. Mientras suena, las demás apps se quedan sin sonido",
                    a.bitPerfectUsb,
                ) { v -> rep.cambiarAudio { it.copy(bitPerfectUsb = v) } }
            }
        }
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            item {
                Tarjeta {
                    FilaInterruptor(
                        Iconos.Altavoz, "USB bit-perfect (experimental)",
                        "Manda el audio sin tocar a un DAC USB si lo admite. Con ecualizador, balance, mono o normalización deja de serlo. Se ve «BIT-PERFECT» junto al formato.",
                        a.bitPerfectUsb,
                    ) { v -> rep.cambiarAudio { it.copy(bitPerfectUsb = v) } }
                }
            }
        }
    }
}

/**
 * Mini controlador flotante. Apagado por defecto: al activarlo la app explica y pide dos permisos especiales de Android
 * (los concede el usuario en los ajustes del sistema). Sin ellos, no se activa.
 */
@Composable
fun PantallaAjustesOverlay() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val nav = remember { dev.arranque.musica.overlay.AppsNavegacion.instaladas(ctx) }
    var activo by remember { mutableStateOf(dev.arranque.musica.overlay.ConfigOverlay.activo(ctx)) }
    var cualquiera by remember { mutableStateOf(dev.arranque.musica.overlay.ConfigOverlay.cualquierApp(ctx)) }
    var opacidad by remember { mutableFloatStateOf(dev.arranque.musica.overlay.ConfigOverlay.opacidad(ctx)) }
    var apps by remember { mutableStateOf(dev.arranque.musica.overlay.ConfigOverlay.apps(ctx)) }
    var dibuja by remember { mutableStateOf(dev.arranque.musica.overlay.ConfigOverlay.puedeDibujar(ctx)) }
    var uso by remember { mutableStateOf(dev.arranque.musica.overlay.ConfigOverlay.usoConcedido(ctx)) }
    var pendiente by remember { mutableStateOf(false) }
    var explicar by remember { mutableStateOf(false) }

    fun activar() {
        dev.arranque.musica.overlay.ConfigOverlay.fijarActivo(ctx, true); activo = true
        // Por defecto, sobre todas las apps de conducción que haya instaladas.
        if (apps.isEmpty() && !cualquiera) { apps = nav.map { it.first }.toSet(); dev.arranque.musica.overlay.ConfigOverlay.fijarApps(ctx, apps) }
    }
    fun pedirSiguiente() {
        val intent = if (!dibuja) android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${ctx.packageName}"))
        else android.content.Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)
        try { ctx.startActivity(intent) } catch (_: Exception) {}
    }

    // Al volver de los ajustes del sistema se comprueba qué permisos hay; si ya están los dos y se estaba activando, se activa.
    val ciclo = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(ciclo) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, ev ->
            if (ev == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                dibuja = dev.arranque.musica.overlay.ConfigOverlay.puedeDibujar(ctx); uso = dev.arranque.musica.overlay.ConfigOverlay.usoConcedido(ctx)
                if (pendiente) { if (dibuja && uso) { pendiente = false; explicar = false; activar() } else explicar = true }
            }
        }
        ciclo.addObserver(o)
        onDispose { ciclo.removeObserver(o) }
    }
    val operativo = activo && dibuja && uso

    ListaAjustes {
        item {
            Text(
                "Muestra tres botones translúcidos (anterior, pausa y siguiente) encima de Waze, Google Maps u otra app de navegación mientras tienes música cargada, para controlarla sin salir del mapa.",
                Modifier.padding(horizontal = 8.dp, vertical = 4.dp), fontSize = 13.sp, color = Paleta.TextoSec,
            )
        }
        item { Seccion("Activación") }
        item {
            Tarjeta {
                FilaInterruptor(Iconos.Siguiente, "Mostrar el mini controlador", if (activo && !(dibuja && uso)) "Faltan permisos: no se mostrará hasta concederlos" else "Apagado por defecto", operativo) { v ->
                    if (!v) { dev.arranque.musica.overlay.ConfigOverlay.fijarActivo(ctx, false); activo = false; pendiente = false }
                    else if (dibuja && uso) activar()
                    else { pendiente = true; explicar = true }
                }
                FilaAjuste(Iconos.Info, "Mostrar sobre otras apps", if (dibuja) "Concedido" else "Falta: toca para concederlo") {
                    try { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${ctx.packageName}"))) } catch (_: Exception) {}
                }
                FilaAjuste(Iconos.Info, "Acceso al uso", if (uso) "Concedido" else "Falta: toca para concederlo") {
                    try { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)) } catch (_: Exception) {}
                }
            }
        }
        item {
            Text(
                "Si Android muestra «Se ha denegado el acceso a la aplicación» al conceder un permiso, es la protección de ajustes restringidos: " +
                    "en «Ajustes de la app» toca ⋮ (arriba a la derecha) y elige «Permitir ajustes restringidos».",
                Modifier.padding(horizontal = 8.dp, vertical = 6.dp), fontSize = 12.sp, color = Paleta.TextoSec,
            )
            TextButton(onClick = {
                try { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}"))) } catch (_: Exception) {}
            }) { Text("Abrir los ajustes de la app", color = Paleta.Secundario) }
        }
        item { Seccion("Dónde se muestra") }
        item {
            Tarjeta {
                if (nav.isEmpty()) Text("No hay ninguna app de navegación conocida instalada.", Modifier.padding(16.dp), fontSize = 14.sp, color = Paleta.TextoSec)
                nav.forEach { (paquete, nombre) ->
                    FilaInterruptor(Iconos.Carpeta, nombre, null, paquete in apps) { v ->
                        apps = if (v) apps + paquete else apps - paquete
                        dev.arranque.musica.overlay.ConfigOverlay.fijarApps(ctx, apps)
                    }
                }
                FilaInterruptor(Iconos.Aviso, "Mostrar sobre cualquier app", "En vez de solo las de navegación (menos el escritorio y esta app)", cualquiera) { v ->
                    cualquiera = v; dev.arranque.musica.overlay.ConfigOverlay.fijarCualquierApp(ctx, v)
                }
            }
        }
        item { Seccion("Aspecto") }
        item {
            Tarjeta {
                FilaDeslizador(
                    "Opacidad", "${(opacidad * 100).roundToInt()} %", opacidad, 0.3f..0.8f, 4,
                    { opacidad = it; dev.arranque.musica.overlay.ConfigOverlay.fijarOpacidad(ctx, it) },
                    { opacidad = 0.7f; dev.arranque.musica.overlay.ConfigOverlay.fijarOpacidad(ctx, 0.7f) },
                )
                FilaAjuste(Iconos.Refrescar, "Restablecer la posición", "Arrastra el controlador desde el asa ⋮ para moverlo") { dev.arranque.musica.overlay.ConfigOverlay.restablecerPosicion(ctx) }
            }
        }
        item {
            Text(
                "Para saber cuándo abres una app de navegación, Android solo permite ver cuál está en primer plano (permiso «Acceso al uso»). " +
                    "Ese dato se usa en el momento para mostrar u ocultar los botones: no se guarda ni se envía a ningún sitio.",
                Modifier.padding(16.dp), fontSize = 12.sp, color = Paleta.TextoSec,
            )
        }
    }
    if (explicar) Dialogo(
        onDismissRequest = { explicar = false; pendiente = false }, containerColor = Paleta.Elevada, title = { Text("Dos permisos de Android") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Para mostrar los botones sobre Waze o Google Maps, Android necesita que lo autorices tú en sus ajustes:")
                Permiso(dibuja, "Mostrar sobre otras apps: dibujar estos tres botones encima de otras apps.")
                Permiso(uso, "Acceso al uso: saber cuándo abres una app de navegación.")
                Text("Se abrirán los ajustes del sistema. Si no quieres, pulsa «Ahora no» y la opción seguirá apagada.", fontSize = 12.sp, color = Paleta.TextoSec)
                HorizontalDivider(color = Paleta.Borde)
                Text("¿Android dice «Se ha denegado el acceso a la aplicación»?", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(
                    "Es la protección de «ajustes restringidos» de Android para apps instaladas por APK. Se quita una sola vez: " +
                        "abre los ajustes de la app, toca los tres puntos ⋮ de arriba a la derecha y elige «Permitir ajustes restringidos». " +
                        "Luego vuelve aquí y concede el permiso.",
                    fontSize = 12.sp, color = Paleta.TextoSec,
                )
                BotonContorno(onClick = {
                    try { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}"))) } catch (_: Exception) {}
                }, Modifier.fillMaxWidth()) { Text("Abrir los ajustes de la app") }
            }
        },
        confirmButton = { TextButton(onClick = { explicar = false; pedirSiguiente() }) { Text("Conceder", color = Paleta.Secundario) } },
        dismissButton = { TextButton(onClick = { explicar = false; pendiente = false }) { Text("Ahora no") } },
    )
}

/**
 * Ajustes → Tele y PC: activa el servidor del móvil, enseña el código de emparejamiento y la dirección, y
 * los aparatos emparejados (se pueden quitar).
 */
@Composable
fun PantallaAjustesTele() {
    val ctx = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val estado by dev.arranque.musica.compartir.EstadoCompartir.estado.collectAsState()
    val emparejamiento = remember { dev.arranque.musica.compartir.Emparejamiento(ctx) }
    var teles by remember { mutableStateOf(emparejamiento.dispositivos()) }
    // Tras emparejar una tele el código cambia: es el momento de releer la lista.
    LaunchedEffect(estado.codigo) { teles = emparejamiento.dispositivos() }
    ListaAjustes {
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Paleta.Tonal).padding(20.dp)) {
                if (estado.activo) {
                    Text("Código para la tele o el PC", color = Paleta.TextoSec)
                    Text(estado.codigo.orEmpty().chunked(3).joinToString(" "), fontSize = 40.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope)
                    Spacer(Modifier.height(4.dp))
                    Text(estado.direccion?.let { "En la red de casa: $it" } ?: "Conéctate a una red Wi-Fi para compartir", fontSize = 12.sp, color = Paleta.TextoSec)
                } else {
                    Text("Sin compartir", fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope)
                    Text("Activa «Compartir con la tele y el PC» y escribe allí el código que aparecerá aquí", fontSize = 12.sp, color = Paleta.TextoSec)
                }
            }
        }
        item { Seccion("Compartir") }
        item {
            Tarjeta {
                FilaInterruptor(
                    Iconos.Compartir, "Compartir con la tele y el PC",
                    "Reproducen tu biblioteca desde este móvil y se manejan entre sí, solo en tu Wi-Fi y solo si están emparejados. Se para solo tras 30 min sin usarse",
                    estado.activo,
                ) { v -> if (v) dev.arranque.musica.compartir.EstadoCompartir.iniciar(ctx) else dev.arranque.musica.compartir.EstadoCompartir.parar(ctx) }
                FilaInterruptor(
                    Iconos.Refrescar, "Conectar al abrir la app",
                    "Si hay algún aparato emparejado, se activa solo cada vez que abres Ignis Tube",
                    Ajustes.conectarSolo, Ajustes::fijarConectarSolo,
                )
                FilaInterruptor(
                    Iconos.Descargar, "Guardar aquí la música del PC",
                    "Si en el PC activas «Las mismas canciones en los dos», las suyas se copian en Música → ${dev.arranque.musica.red.Copias.EN_MOVIL}",
                    Ajustes.aceptarCopias, Ajustes::fijarAceptarCopias,
                )
                val copia = remember { ContenedorMusica.obtener(ctx) }
                val biblioteca by copia.biblioteca.canciones.collectAsState(emptyList())
                val copiadas = remember(biblioteca) { biblioteca.count { it.carpeta == dev.arranque.musica.red.Copias.CARPETA } }
                val ambitoCopias = rememberCoroutineScope()
                var quitar by remember { mutableStateOf(false) }
                if (copiadas > 0) FilaAjuste(Iconos.Borrar, "Quitar la música copiada del PC", "$copiadas ${if (copiadas == 1) "canción" else "canciones"}. En el PC no cambia nada") { quitar = true }
                if (quitar) Dialogo(
                    onDismissRequest = { quitar = false }, title = { Text("¿Quitar la música copiada?", fontWeight = FontWeight.Bold) },
                    text = { Text("Se borran de este móvil las $copiadas canciones que vinieron del PC y se dejan de recibir.") },
                    confirmButton = { TextButton({ quitar = false; Ajustes.fijarAceptarCopias(false); ambitoCopias.launch { copia.copia.quitar() } }) { Text("Quitarlas", color = Paleta.Error, fontWeight = FontWeight.SemiBold) } },
                    dismissButton = { TextButton({ quitar = false }) { Text("Cancelar", color = Paleta.TextoSec) } },
                )
            }
            estado.error?.let { Text(it, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), fontSize = 12.sp, color = Paleta.Error) }
        }
        item { Seccion("Aparatos emparejados") }
        item {
            Tarjeta {
                if (teles.isEmpty()) Text("Ninguno todavía", Modifier.padding(16.dp), color = Paleta.TextoSec)
                teles.forEach { t ->
                    FilaAjuste(Iconos.Borrar, t.nombre, "Emparejado ${hace(t.desde)} · toca para quitarlo") {
                        emparejamiento.olvidar(t.clave)
                        teles = emparejamiento.dispositivos()
                    }
                }
            }
        }
        item {
            Text(
                "Mientras compartes, el móvil mantiene el Wi-Fi despierto y gasta algo más de batería. La música no sale de tu red: la tele y el PC la reproducen directamente desde el móvil, sin cuentas ni Internet.",
                Modifier.padding(16.dp), fontSize = 12.sp, color = Paleta.TextoSec,
            )
        }
    }
}

/** Ignis Tube: «Ahorro de datos» y «Solo con Wi-Fi», independientes y apagados de serie. */
@Composable
fun PantallaAjustesYouTube(abrirArtista: (String) -> Unit = {}) {
    val t = dev.arranque.musica.tube.AjustesTube
    val seguidos by dev.arranque.musica.tube.ArtistasSeguidos.lista.collectAsState()
    ListaAjustes {
        // Se siguen desde la estrella de la página de cada artista; aquí se ven todos y se abre su página.
        item { Seccion("Artistas que sigues") }
        item {
            Tarjeta {
                if (seguidos.isEmpty()) Text(
                    "Ninguno todavía. Pulsa la estrella en la página de un artista: como seguidor, lo suyo sale antes en las búsquedas y en Explorar; como fan, además te avisa de sus novedades.",
                    Modifier.padding(16.dp), fontSize = 13.sp, color = Paleta.TextoSec,
                )
                seguidos.forEach { s ->
                    FilaAjuste(
                        if (s.modo == dev.arranque.musica.domain.ModoSeguir.FAN) dev.arranque.musica.tube.IconosTube.Campana else dev.arranque.musica.tube.IconosTube.EstrellaLlena,
                        s.nombre, if (s.modo == dev.arranque.musica.domain.ModoSeguir.FAN) "Fan: te avisa de sus novedades" else "Seguidor",
                    ) { abrirArtista(s.nombre) }
                }
            }
        }
        // En la tele no hay datos que ahorrar: siempre en la red de casa.
        if (!t.enTele) item { Seccion("Datos") }
        if (!t.enTele) item {
            Tarjeta {
                FilaInterruptor(
                    Iconos.Altavoz, "Ahorro de datos",
                    "Audio de menor calidad, miniaturas pequeñas y sin cargar por adelantado la siguiente canción de YouTube. El fundido sigue funcionando",
                    t.ahorroDatos, t::fijarAhorroDatos,
                )
                FilaInterruptor(
                    dev.arranque.musica.tube.IconosTube.Explorar, "Solo con Wi-Fi",
                    "Con datos móviles o un punto de acceso no se busca ni suena nada de YouTube Music: las canciones de YouTube de la cola se saltan. Tu música local suena siempre",
                    t.soloWifi, t::fijarSoloWifi,
                )
            }
        }
        // El videoclip detrás del reproductor, sin sonido.
        if (!t.enTele) item { Seccion("Vídeo en el reproductor") }
        if (!t.enTele) item {
            Tarjeta {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "El videoclip de la canción va sin sonido en el reproductor: a pantalla completa en Escena y Cristal, y en el sitio de la portada en Material. Si no hay o YouTube no lo da, queda la portada. Con «Ahorro de datos» no se pone nunca.",
                        fontSize = 13.sp, color = Paleta.TextoSec,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        dev.arranque.musica.domain.ModoVideo.entries.forEach { m -> ChipFiltro(m.etiqueta, t.modoVideo == m) { t.fijarModoVideo(m) } }
                    }
                    // Qué pasó la última vez: así se sabe si no sale por la red, por los ajustes o porque YouTube no lo da.
                    val motivo = when {
                        t.modoVideo == dev.arranque.musica.domain.ModoVideo.NUNCA -> null
                        t.ahorroDatos -> "Con «Ahorro de datos» activado no se pone"
                        else -> dev.arranque.musica.escena.EstadoVideo.texto
                    }
                    motivo?.let { Text(it, Modifier.padding(top = 10.dp), fontSize = 12.sp, color = Paleta.TextoSec) }
                    // El motivo técnico, aparte y más discreto: sirve para buscar el fallo, no para entender qué pasa.
                    dev.arranque.musica.escena.EstadoVideo.detalle?.takeIf { motivo != null && !t.ahorroDatos }?.let {
                        Text("Detalle técnico: $it", Modifier.padding(top = 4.dp).alpha(0.7f), fontSize = 11.sp, color = Paleta.TextoSec)
                    }
                }
                if (t.modoVideo != dev.arranque.musica.domain.ModoVideo.NUNCA) Column(Modifier.fillMaxWidth().resaltable("Resolución del vídeo").padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text("Resolución del vídeo", fontSize = 15.sp)
                    Text(
                        (if (dev.arranque.musica.tele.Tele.enPc) "La automática empieza en 1080p y baja si el PC o la red no pueden." else "La automática llega a 1080p con Wi-Fi si el móvil puede, y se queda en 480p con datos móviles.") +
                            " A 1080p gasta de 3 a 5 veces más que a 480p. Si YouTube no la tiene, va la mayor que haya",
                        fontSize = 12.sp, color = Paleta.TextoSec,
                    )
                    Spacer(Modifier.height(12.dp))
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        dev.arranque.musica.domain.CalidadVideo.entries.forEach { q -> ChipFiltro(q.etiqueta, t.calidadVideo == q) { t.fijarCalidadVideo(q) } }
                    }
                }
                FilaInterruptorSimple(
                    "Solo si va al compás", "Si el vídeo no encaja con la canción, queda la portada. Desactivado, se ve igualmente por su cuenta",
                    t.soloAlCompas, t.modoVideo != dev.arranque.musica.domain.ModoVideo.NUNCA, t::fijarSoloAlCompas,
                )
                FilaDeslizador(
                    "Ajuste fino del vídeo",
                    when { t.ajusteVideoMs == 0 -> "Sin ajuste"; t.ajusteVideoMs > 0 -> "${t.ajusteVideoMs} ms antes"; else -> "${-t.ajusteVideoMs} ms después" },
                    t.ajusteVideoMs.toFloat(), -1_000f..1_000f, 39, { t.fijarAjusteVideo((it / 50).roundToInt() * 50) }, { t.fijarAjusteVideo(0) },
                )
            }
        }
        item { Seccion("Reproducción") }
        item {
            Tarjeta {
                FilaInterruptor(
                    Iconos.Aleatorio, "Radio al acabar la cola",
                    "Cuando suena la última canción, se añaden otras parecidas a la última de YouTube Music de la cola",
                    t.radioAutomatica, t::fijarRadioAutomatica,
                )
            }
        }
        item { Seccion("Sin conexión") }
        item {
            Tarjeta {
                val guardadas = dev.arranque.musica.tube.rememberGuardadas()
                val ocupado by androidx.compose.runtime.produceState(0L, guardadas) {
                    value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { dev.arranque.musica.player.CacheAudio.ocupado() }
                }
                Column(Modifier.fillMaxWidth().resaltable("Guardar lo que ya ha sonado").padding(16.dp)) {
                    Text("Guardar lo que ya ha sonado", fontSize = 15.sp)
                    Text(
                        "Las canciones de YouTube Music que oyes enteras vuelven a sonar sin gastar datos y sin conexión. Al llenarse, se borran las que hace más que no suenan",
                        fontSize = 12.sp, color = Paleta.TextoSec,
                    )
                    Spacer(Modifier.height(12.dp))
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        dev.arranque.musica.domain.ReglasCache.ESPACIOS.forEach { mb ->
                            ChipFiltro(if (mb == 0) "No guardar" else if (mb < 1024) "$mb MB" else "${mb / 1024} GB", t.espacioCacheMb == mb) { t.fijarEspacioCache(mb) }
                        }
                    }
                }
                if (guardadas.isNotEmpty()) FilaAjuste(Iconos.Borrar, "Vaciar", "${guardadas.size} ${if (guardadas.size == 1) "canción" else "canciones"} · ${(ocupado + 524_288) / 1_048_576} MB") {
                    kotlin.concurrent.thread { dev.arranque.musica.player.CacheAudio.vaciar() }
                }
                Column(Modifier.fillMaxWidth().resaltable("Bajar por adelantado").padding(16.dp)) {
                    Text("Bajar por adelantado", fontSize = 15.sp)
                    Text(
                        "Baja enteras la que suena y la siguiente, para que un corte de red no pare la música. Gasta lo mismo, salvo que te saltes la siguiente" +
                            if (t.ahorroDatos) ". Con «Ahorro de datos» activado no se hace" else "",
                        fontSize = 12.sp, color = Paleta.TextoSec,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        dev.arranque.musica.domain.ModoAdelanto.entries.filter { !t.enTele || it != dev.arranque.musica.domain.ModoAdelanto.CON_WIFI }.forEach { m ->
                            ChipFiltro(m.etiqueta, t.adelanto == m) { t.fijarAdelanto(m) }
                        }
                    }
                }
            }
        }
        item {
            Text(
                "Si se pierde el Wi-Fi a mitad de una canción de YouTube, suena lo que ya se ha descargado y luego se pausa con un aviso. Las que están guardadas enteras suenan siempre.",
                Modifier.padding(16.dp), fontSize = 12.sp, color = Paleta.TextoSec,
            )
        }
    }
}

/** Un permiso de los que hacen falta, con su marca cuando ya está dado. */
@Composable
private fun Permiso(dado: Boolean, texto: String) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    if (dado) Icon(Iconos.Check, "Concedido", Modifier.size(20.dp), tint = Paleta.Primario) else Text("•", Modifier.width(20.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    Text(texto, Modifier.weight(1f))
}
