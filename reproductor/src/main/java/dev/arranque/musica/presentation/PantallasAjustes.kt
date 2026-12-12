package dev.arranque.musica.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
    Text(texto, Modifier.padding(start = 8.dp, top = 18.dp, bottom = 6.dp), fontSize = 13.sp, color = Paleta.Secundario, fontWeight = FontWeight.SemiBold)

@Composable
private fun Tarjeta(modifier: Modifier = Modifier, contenido: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Paleta.Superficie).border(1.dp, Paleta.Borde.copy(alpha = 0.5f), RoundedCornerShape(20.dp)), content = contenido)

@Composable
private fun FilaAjuste(icono: ImageVector, titulo: String, detalle: String?, alPulsar: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = alPulsar).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icono, null, tint = Paleta.TextoSec)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(titulo, fontSize = 16.sp)
            if (detalle != null) Text(detalle, fontSize = 13.sp, color = Paleta.TextoSec)
        }
        Icon(Iconos.Chevron, null, Modifier.size(24.dp), tint = Paleta.TextoSec)
    }
}

@Composable
private fun FilaInterruptor(icono: ImageVector, titulo: String, detalle: String?, valor: Boolean, alCambiar: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { alCambiar(!valor) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icono, null, tint = Paleta.TextoSec)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(titulo, fontSize = 16.sp)
            if (detalle != null) Text(detalle, fontSize = 13.sp, color = Paleta.TextoSec)
        }
        Spacer(Modifier.width(8.dp))
        Switch(valor, alCambiar, colors = SwitchDefaults.colors(checkedTrackColor = Paleta.Primario, checkedThumbColor = Paleta.SobrePrimario))
    }
}

@Composable
private fun FilaDeslizador(titulo: String, valorTexto: String, valor: Float, rango: ClosedFloatingPointRange<Float>, pasos: Int, alCambiar: (Float) -> Unit, alRestablecer: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(titulo, Modifier.weight(1f), fontSize = 16.sp)
            Text(valorTexto, Modifier.clip(RoundedCornerShape(50)).background(Paleta.Elevada).padding(horizontal = 12.dp, vertical = 4.dp), fontSize = 13.sp)
            TextButton(onClick = alRestablecer) { Text("Restablecer", color = Paleta.Secundario, fontSize = 12.sp) }
        }
        Slider(
            valor, alCambiar, valueRange = rango, steps = pasos,
            colors = SliderDefaults.colors(thumbColor = Paleta.Primario, activeTrackColor = Paleta.Primario, inactiveTrackColor = Paleta.Borde),
        )
    }
}

/** Menú principal de Ajustes. */
@Composable
fun PantallaAjustes(alApariencia: () -> Unit, alLibreria: () -> Unit, alLetra: () -> Unit, alEstadisticas: () -> Unit, alEcualizador: () -> Unit, alSonido: () -> Unit, alTele: () -> Unit, alOverlay: (() -> Unit)? = null) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = conInferior(PaddingValues(16.dp))) {
        item {
            Tarjeta {
                FilaAjuste(Iconos.Paleta, "Apariencia", "Tema, colores, fuente, tamaño y animaciones", alApariencia)
                FilaAjuste(Iconos.Carpeta, "Librería local", "Carpetas, escaneo y limpieza", alLibreria)
                FilaAjuste(Iconos.Letra, "Letra", "Tamaño, desfase y pantalla encendida", alLetra)
                FilaAjuste(Iconos.Altavoz, "Sonido", "Normalización, fundido, silencios, velocidad y salida USB", alSonido)
                if (alOverlay != null) FilaAjuste(Iconos.Siguiente, "Mini controlador flotante", "Anterior, pausa y siguiente sobre Waze, Google Maps…", alOverlay)
                FilaAjuste(Iconos.Ecualizador, "Ecualizador", "Presets y ajuste por bandas", alEcualizador)
                FilaAjuste(Iconos.Estadisticas, "Estadísticas de escucha", "Lo que más escuchas, solo en este móvil", alEstadisticas)
                FilaAjuste(Iconos.Compartir, "Compartir con la tele", "Tu biblioteca en Google TV por la red de casa", alTele)
            }
        }
        item {
            Text(
                "Ignis Música reproduce solo tu música local. No usa cuentas ni envía datos; Internet solo se usa para buscar letras (automático, desactivable, o con «Buscar letra») y para las fotos del podio de artistas (se puede desactivar en Librería local).",
                Modifier.padding(16.dp), fontSize = 12.sp, color = Paleta.TextoSec,
            )
        }
    }
}

@Composable
fun PantallaApariencia(alAnimaciones: () -> Unit = {}) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = conInferior(PaddingValues(16.dp))) {
        item { Seccion("Tema") }
        item {
            Tarjeta {
                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChipFiltro("Sistema", Ajustes.tema == ModoTema.SISTEMA) { Ajustes.fijarTema(ModoTema.SISTEMA) }
                    ChipFiltro("Claro", Ajustes.tema == ModoTema.CLARO) { Ajustes.fijarTema(ModoTema.CLARO) }
                    ChipFiltro("Oscuro", Ajustes.tema == ModoTema.OSCURO) { Ajustes.fijarTema(ModoTema.OSCURO) }
                }
                FilaInterruptor(Iconos.Luna, "Oscuro AMOLED", "Fondo negro puro (en tema oscuro)", Ajustes.amoled, Ajustes::fijarAmoled)
                FilaInterruptor(Iconos.Paleta, "Color según la canción", "El color de acento sigue la portada de lo que suena", Ajustes.colorSegunCancion, Ajustes::fijarColorSegunCancion)
                if (android.os.Build.VERSION.SDK_INT >= 31)
                    FilaInterruptor(Iconos.Paleta, "Color dinámico", "Usar los colores de tu fondo de pantalla", Ajustes.colorDinamico, Ajustes::fijarColorDinamico)
            }
        }
        item { Seccion("Texto y aspecto") }
        item {
            Tarjeta {
                FilaInterruptor(Iconos.Texto, "Usar la fuente del sistema", "En vez de Manrope e Inter", Ajustes.fuenteSistema, Ajustes::fijarFuenteSistema)
                FilaInterruptor(Iconos.Desenfoque, "Fondo desenfocado en el reproductor", "Difumina la portada detrás de los controles (Android 12+)", Ajustes.desenfoque, Ajustes::fijarDesenfoque)
                FilaDeslizador("Tamaño de la interfaz", "${(Ajustes.tamanoUi * 100).roundToInt()} %", Ajustes.tamanoUi, 0.8f..1.3f, 9, { Ajustes.fijarTamanoUi((it * 20).roundToInt() / 20f) }, { Ajustes.fijarTamanoUi(1f) })
            }
        }
        item { Seccion("Widgets") }
        item {
            val ctx = androidx.compose.ui.platform.LocalContext.current.applicationContext
            var estilo by remember { mutableStateOf(dev.arranque.musica.widget.ActualizadorWidgets.estilo(ctx)) }
            Tarjeta {
                Row(Modifier.padding(12.dp).horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                FilaInterruptor(
                    Iconos.Vibracion, "Vibración",
                    "Un toque suave al pasar el punto de un gesto, al reordenar la cola y al recorrer el índice",
                    Ajustes.vibracion, Ajustes::fijarVibracion,
                )
            }
        }
        item { Seccion("Inicio") }
        item {
            Tarjeta {
                FilaInterruptor(Iconos.Reproducir, "Seguir escuchando", "Muestra la última canción en Inicio", Ajustes.seguirEscuchando, Ajustes::fijarSeguirEscuchando)
                FilaInterruptor(Iconos.Aleatorio, "Mixes para ti", "Mixes por artista y género hechos con tu biblioteca", Ajustes.mixesEnInicio, Ajustes::fijarMixesEnInicio)
            }
        }
    }
}

/** Ajustes → Apariencia → Animaciones: interruptor general, velocidad y cada animación por apartados. */
@Composable
fun PantallaAjustesAnimaciones() {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = conInferior(PaddingValues(16.dp))) {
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

@Composable
private fun FilaInterruptorSimple(titulo: String, detalle: String, valor: Boolean, habilitado: Boolean, alCambiar: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = habilitado) { alCambiar(!valor) }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(titulo, fontSize = 15.sp)
            Text(detalle, fontSize = 12.sp, color = Paleta.TextoSec)
        }
        Spacer(Modifier.width(8.dp))
        Switch(valor, alCambiar, enabled = habilitado, colors = SwitchDefaults.colors(checkedTrackColor = Paleta.Primario, checkedThumbColor = Paleta.SobrePrimario))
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
    LazyColumn(Modifier.fillMaxSize(), contentPadding = conInferior(PaddingValues(16.dp))) {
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
                    "Calcula tempo, tonalidad y final del sonido de las canciones nuevas al añadirlas, y del resto con el móvil cargando, para que «Mezclar» no espere. ${analizadas.coerceAtMost(todas.size)} de ${todas.size} analizadas",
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
    if (confirmar) AlertDialog(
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
    LazyColumn(Modifier.fillMaxSize(), contentPadding = conInferior(PaddingValues(16.dp))) {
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
                FilaInterruptor(Iconos.Letra, "Buscar letras automáticamente", "La primera vez que suena cada canción se busca su letra en LRCLIB y, si falla, en lyrics.ovh (se envían título y artista; LRCLIB también álbum y duración)", Ajustes.letraAutomatica, Ajustes::fijarLetraAutomatica)
                FilaInterruptor(Iconos.Sol, "Mantener la pantalla encendida", "Mientras se ven las letras, incluso en pausa", Ajustes.pantallaEncendidaLetra, Ajustes::fijarPantallaEncendidaLetra)
                FilaInterruptor(Iconos.Letra, "Palabra a palabra", "Si la letra trae el tiempo de cada palabra (LRC mejorado), se iluminan una a una mientras se cantan", Ajustes.letraPorPalabras, Ajustes::fijarLetraPorPalabras)
                FilaInterruptor(Iconos.ColaMusica, "Letra en la notificación y el widget", "El verso que suena sale en la notificación (y en los controles de la pantalla de bloqueo) y en el widget grande, en lugar del álbum", Ajustes.letraFuera, Ajustes::fijarLetraFuera)
            }
        }
        item {
            Text(
                "La búsqueda de letras prueba LRCLIB y, si no la tiene, lyrics.ovh: sola la primera vez que suena cada canción (se puede desactivar arriba) o cuando pulsas «Buscar». Genius y la búsqueda web se abren en el navegador.",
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
    LazyColumn(Modifier.fillMaxSize(), contentPadding = conInferior(PaddingValues(16.dp))) {
        item { Seccion("Volumen") }
        item {
            Tarjeta {
                Column(Modifier.padding(16.dp)) {
                    Text("Normalización de volumen (ReplayGain)", fontSize = 16.sp)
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
                    "Pasa a la siguiente (o empieza la mezcla) en cuanto la canción deja de sonar. Los silencios de en medio no se tocan. No funciona con APE, WavPack ni DSD",
                    a.quitarSilencioFinal,
                ) { v -> rep.cambiarAudio { it.copy(quitarSilencioFinal = v) } }
                FilaInterruptor(
                    Iconos.Orden, "Igualar el tempo en las mezclas",
                    "Mientras dos canciones suenan juntas en una mezcla, van al mismo tempo para que los golpes coincidan (hasta un 8 % de diferencia, sin cambiar el tono)",
                    a.igualarTempo,
                ) { v -> rep.cambiarAudio { it.copy(igualarTempo = v) } }
                FilaInterruptor(Iconos.Reloj, "Apagado suave del temporizador", "El último medio minuto baja el volumen en vez de cortar de golpe", a.apagadoSuave) { v -> rep.cambiarAudio { it.copy(apagadoSuave = v) } }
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
                FilaInterruptor(
                    Iconos.Cerrar, "Parar al quitar la app de recientes",
                    "Al deslizar Ignis fuera de la lista de apps recientes, la música se para. Apagado, sigue sonando con la notificación",
                    Ajustes.pararAlQuitar,
                ) { v -> Ajustes.fijarPararAlQuitar(v) }
            }
        }
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            item { Seccion("Salida") }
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

    LazyColumn(Modifier.fillMaxSize(), contentPadding = conInferior(PaddingValues(16.dp))) {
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
    if (explicar) AlertDialog(
        onDismissRequest = { explicar = false; pendiente = false }, containerColor = Paleta.Elevada, title = { Text("Dos permisos de Android") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Para mostrar los botones sobre Waze o Google Maps, Android necesita que lo autorices tú en sus ajustes:")
                Text((if (dibuja) "✔" else "•") + " Mostrar sobre otras apps: dibujar estos tres botones encima de otras apps.")
                Text((if (uso) "✔" else "•") + " Acceso al uso: saber cuándo abres una app de navegación.")
                Text("Se abrirán los ajustes del sistema. Si no quieres, pulsa «Ahora no» y la opción seguirá apagada.", fontSize = 12.sp, color = Paleta.TextoSec)
                HorizontalDivider(color = Paleta.Borde)
                Text("¿Android dice «Se ha denegado el acceso a la aplicación»?", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(
                    "Es la protección de «ajustes restringidos» de Android para apps instaladas por APK. Se quita una sola vez: " +
                        "abre los ajustes de la app, toca los tres puntos ⋮ de arriba a la derecha y elige «Permitir ajustes restringidos». " +
                        "Luego vuelve aquí y concede el permiso.",
                    fontSize = 12.sp, color = Paleta.TextoSec,
                )
                OutlinedButton(onClick = {
                    try { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}"))) } catch (_: Exception) {}
                }, Modifier.fillMaxWidth()) { Text("Abrir los ajustes de la app") }
            }
        },
        confirmButton = { TextButton(onClick = { explicar = false; pedirSiguiente() }) { Text("Conceder", color = Paleta.Secundario) } },
        dismissButton = { TextButton(onClick = { explicar = false; pendiente = false }) { Text("Ahora no") } },
    )
}

/**
 * Ajustes → Compartir con la tele: activa el servidor del móvil, enseña el código de emparejamiento y la dirección, y
 * las teles emparejadas (se pueden quitar).
 */
@Composable
fun PantallaAjustesTele() {
    val ctx = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val estado by dev.arranque.musica.compartir.EstadoCompartir.estado.collectAsState()
    val emparejamiento = remember { dev.arranque.musica.compartir.Emparejamiento(ctx) }
    var teles by remember { mutableStateOf(emparejamiento.dispositivos()) }
    // Tras emparejar una tele el código cambia: es el momento de releer la lista.
    LaunchedEffect(estado.codigo) { teles = emparejamiento.dispositivos() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = conInferior(PaddingValues(16.dp))) {
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Paleta.Tonal).padding(20.dp)) {
                if (estado.activo) {
                    Text("Código para la tele", color = Paleta.TextoSec)
                    Text(estado.codigo.orEmpty().chunked(3).joinToString(" "), fontSize = 40.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope)
                    Spacer(Modifier.height(4.dp))
                    Text(estado.direccion?.let { "En la red de casa: $it" } ?: "Conéctate a una red Wi-Fi para compartir", fontSize = 12.sp, color = Paleta.TextoSec)
                } else {
                    Text("Sin compartir", fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope)
                    Text("Activa «Compartir con la tele» y escribe en la tele el código que aparecerá aquí", fontSize = 12.sp, color = Paleta.TextoSec)
                }
            }
        }
        item { Seccion("Compartir") }
        item {
            Tarjeta {
                FilaInterruptor(
                    Iconos.Compartir, "Compartir con la tele",
                    "La tele reproduce tu biblioteca desde este móvil, solo en tu Wi-Fi y solo si está emparejada. Se para sola tras 30 min sin usarse",
                    estado.activo,
                ) { v -> if (v) dev.arranque.musica.compartir.EstadoCompartir.iniciar(ctx) else dev.arranque.musica.compartir.EstadoCompartir.parar(ctx) }
            }
            estado.error?.let { Text(it, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), fontSize = 12.sp, color = Paleta.Error) }
        }
        item { Seccion("Teles emparejadas") }
        item {
            Tarjeta {
                if (teles.isEmpty()) Text("Ninguna todavía", Modifier.padding(16.dp), color = Paleta.TextoSec)
                teles.forEach { t ->
                    FilaAjuste(Iconos.Borrar, t.nombre, "Emparejada ${hace(t.desde)} · toca para quitarla") {
                        emparejamiento.olvidar(t.clave)
                        teles = emparejamiento.dispositivos()
                    }
                }
            }
        }
        item {
            Text(
                "Mientras compartes, el móvil mantiene el Wi-Fi despierto y gasta algo más de batería. La música no sale de tu red: la tele la reproduce directamente desde el móvil, sin cuentas ni Internet.",
                Modifier.padding(16.dp), fontSize = 12.sp, color = Paleta.TextoSec,
            )
        }
    }
}
