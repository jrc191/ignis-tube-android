package dev.arranque.musica.presentation

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import dev.arranque.musica.presentation.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.arranque.musica.domain.BuscadorAjustes
import dev.arranque.musica.domain.SeccionInicio
import dev.arranque.musica.tele.Tele
import kotlinx.coroutines.delay

/** Dónde está cada ajuste. */
enum class PantallaAjuste(val titulo: String) {
    APARIENCIA("Apariencia"), ANIMACIONES("Apariencia · Animaciones"), LIBRERIA("Librería local"), LETRA("Letra"), SONIDO("Sonido"),
    FLOTANTE("Mini controlador flotante"), ECUALIZADOR("Ecualizador"), ESTADISTICAS("Estadísticas de escucha"), TELE("Tele y PC"),
    YOUTUBE("YouTube Music"), NOVEDADES("Novedades"), TUTORIAL("Ayuda"),
}

/** Un ajuste para el buscador. `titulo` es el mismo que lleva en su pantalla: con él se encuentra al abrirla. */
class AjusteBuscable(val pantalla: PantallaAjuste, val titulo: String, val detalle: String, val visible: () -> Boolean = { true }) {
    /** Al abrir su pantalla hay que ir hasta él (las que son un solo ajuste no lo necesitan). */
    val enPantalla get() = pantalla != PantallaAjuste.ECUALIZADOR && pantalla != PantallaAjuste.ESTADISTICAS && pantalla != PantallaAjuste.NOVEDADES &&
        pantalla != PantallaAjuste.TUTORIAL
}

/** Todos los ajustes. Al añadir, quitar o renombrar uno en `PantallasAjustes.kt`, hay que hacerlo también aquí. */
private val INDICE = listOf(
    AjusteBuscable(PantallaAjuste.APARIENCIA, "Estilo de la aplicación", "Escena, Material, Cristal o Prisma"),
    AjusteBuscable(PantallaAjuste.APARIENCIA, "Tema", "Claro, oscuro o el del sistema") { !esEscena },
    AjusteBuscable(PantallaAjuste.APARIENCIA, "Oscuro AMOLED", "Fondo negro puro (en tema oscuro)") { !esEscena && !esCristal },
    AjusteBuscable(PantallaAjuste.APARIENCIA, "Color según la canción", "El color de acento sigue la portada de lo que suena") { !esEscena && !esPrisma },
    AjusteBuscable(PantallaAjuste.APARIENCIA, "Color dinámico", "Usar los colores de tu fondo de pantalla") { !esEscena && !esCristal && Build.VERSION.SDK_INT >= 31 },
    AjusteBuscable(PantallaAjuste.APARIENCIA, "Color de acento", "El color de los botones y de lo activo"),
    AjusteBuscable(PantallaAjuste.APARIENCIA, "Transparencia del vidrio", "Cuánto se ve lo que pasa por detrás de la barra de pestañas") { esCristal },
    AjusteBuscable(PantallaAjuste.APARIENCIA, "Borde superior desenfocado", "Las listas se difuminan poco a poco al pasar bajo la barra de arriba") { esCristal && !esPrisma },
    AjusteBuscable(PantallaAjuste.APARIENCIA, "Borde inferior desenfocado", "Las listas se difuminan poco a poco al pasar bajo la barra de pestañas") { esCristal && !esPrisma },
    AjusteBuscable(PantallaAjuste.APARIENCIA, "Controles transparentes", "Los botones del reproductor y los versos van sin panel, sin fondo y sin oscurecer la imagen, para que se vea mejor el vídeo. Transparencia, videoclip, letra"),
    AjusteBuscable(PantallaAjuste.APARIENCIA, "Usar la fuente del sistema", "En vez de Manrope e Inter"),
    AjusteBuscable(PantallaAjuste.APARIENCIA, "Fondo desenfocado en el reproductor", "Difumina la portada detrás de los controles"),
    AjusteBuscable(PantallaAjuste.APARIENCIA, "Tamaño de la interfaz", "Más grande o más pequeña: textos y botones"),
    AjusteBuscable(PantallaAjuste.APARIENCIA, "Widgets", "El estilo de los widgets de la pantalla de inicio") { !Tele.enPc },
    AjusteBuscable(PantallaAjuste.APARIENCIA, "Vibración", "Un toque suave al pasar el punto de un gesto, al reordenar la cola y al recorrer el índice") { !Tele.enPc },
    AjusteBuscable(PantallaAjuste.ANIMACIONES, "Animaciones", "Activarlas o apagarlas todas, una a una o por apartados"),
    AjusteBuscable(PantallaAjuste.ANIMACIONES, "Velocidad", "Lo rápido que van las animaciones") { Ajustes.animaciones },
    AjusteBuscable(PantallaAjuste.LIBRERIA, "Carpetas de la biblioteca", "Añadir, quitar y ver su estado"),
    AjusteBuscable(PantallaAjuste.LIBRERIA, "Escaneo automático", "Al abrir la app y cada pocos minutos"),
    AjusteBuscable(PantallaAjuste.LIBRERIA, "Ignorar audios menores de 30 s", "Omite notas de voz, ringtones y fragmentos breves"),
    AjusteBuscable(PantallaAjuste.LIBRERIA, "Analizar para mezclar", "Calcula tempo, tonalidad y final del sonido de las canciones"),
    AjusteBuscable(PantallaAjuste.LIBRERIA, "Analizar ahora", "Empieza ya el análisis, sin esperar a cargar"),
    AjusteBuscable(PantallaAjuste.LIBRERIA, "Crear copia de seguridad", "Listas y sus mezclas, transiciones, favoritas, etiquetas, estadísticas y letras en un archivo"),
    AjusteBuscable(PantallaAjuste.LIBRERIA, "Restaurar copia", "Se fusiona con lo que ya tienes: no borra ni duplica"),
    AjusteBuscable(PantallaAjuste.LIBRERIA, "Aleatorio inteligente", "Evita dos canciones seguidas del mismo artista"),
    AjusteBuscable(PantallaAjuste.LIBRERIA, "Buscar duplicados", "Canciones repetidas. Tú decides qué se quita"),
    AjusteBuscable(PantallaAjuste.LIBRERIA, "Descargar fotos de artistas", "Para el podio de estadísticas (Deezer)"),
    AjusteBuscable(PantallaAjuste.LIBRERIA, "Borrar fotos descargadas", "Libera espacio; se vuelven a bajar si hace falta"),
    AjusteBuscable(PantallaAjuste.LIBRERIA, "Escanear librería", "Busca canciones nuevas o cambiadas"),
    AjusteBuscable(PantallaAjuste.LIBRERIA, "Forzar análisis completo", "Vuelve a leer todas las etiquetas"),
    AjusteBuscable(PantallaAjuste.LIBRERIA, "Limpiar archivos faltantes", "Quita las canciones cuyo fichero ya no existe"),
    AjusteBuscable(PantallaAjuste.LIBRERIA, "Limpiar librería", "Quita todas las canciones de la lista (no borra ficheros)"),
    AjusteBuscable(PantallaAjuste.LETRA, "Tamaño del texto de la letra", "Más grande o más pequeño"),
    AjusteBuscable(PantallaAjuste.LETRA, "Sincronía de la letra", "Adelanta o retrasa la letra, por ejemplo si el audio Bluetooth llega tarde. Desfase"),
    AjusteBuscable(PantallaAjuste.LETRA, "Buscar letras automáticamente", "La primera vez que suena cada canción: LRCLIB, NetEase y lyrics.ovh"),
    AjusteBuscable(PantallaAjuste.LETRA, "Buscar también en NetEase", "Si LRCLIB no tiene la letra con tiempos"),
    AjusteBuscable(PantallaAjuste.LETRA, "Mantener la pantalla encendida", "Con el reproductor abierto mientras suena, y con la letra entera aunque esté en pausa"),
    AjusteBuscable(PantallaAjuste.LETRA, "Palabra a palabra", "Se iluminan una a una mientras se cantan"),
    AjusteBuscable(PantallaAjuste.LETRA, "Letra en la notificación y el widget", "El verso que suena, también en la pantalla de bloqueo") { !Tele.enPc },
    AjusteBuscable(PantallaAjuste.LETRA, "Letra en el título de la ventana", "El verso que suena, en la barra de título y en la de tareas") { Tele.enPc },
    AjusteBuscable(PantallaAjuste.LETRA, "Alineación de la letra", "Izquierda, centrada, derecha o justificada. Justificado, posición"),
    AjusteBuscable(PantallaAjuste.LETRA, "Letra sobre el vídeo", "Encima del videoclip o la portada, en vez de en una hoja aparte"),
    AjusteBuscable(PantallaAjuste.LETRA, "Letra sin fondo", "Los versos y la letra entera, directamente sobre el videoclip o la portada, sin caja y sin oscurecerlos. Transparente"),
    AjusteBuscable(PantallaAjuste.LETRA, "Versos en el reproductor (experimental)", "El verso que suena sobre el videoclip o la portada"),
    AjusteBuscable(PantallaAjuste.SONIDO, "Normalización de volumen (ReplayGain)", "Iguala el volumen entre canciones"),
    AjusteBuscable(PantallaAjuste.SONIDO, "Fundido entre canciones", "La siguiente entra mientras la anterior se apaga. Crossfade, gapless"),
    AjusteBuscable(PantallaAjuste.SONIDO, "Quitar el silencio del final", "Pasa a la siguiente en cuanto la canción deja de sonar"),
    AjusteBuscable(PantallaAjuste.SONIDO, "Igualar el tempo en las mezclas", "Los golpes de las dos canciones coinciden"),
    AjusteBuscable(PantallaAjuste.SONIDO, "Apagado suave del temporizador", "El último medio minuto baja el volumen en vez de cortar de golpe"),
    AjusteBuscable(PantallaAjuste.SONIDO, "Saltar silencios", "Se salta los silencios largos dentro de las pistas"),
    AjusteBuscable(PantallaAjuste.SONIDO, "Recordar la posición en pistas largas", "Audiolibros y sesiones continúan por donde los dejaste"),
    AjusteBuscable(PantallaAjuste.SONIDO, "Velocidad de reproducción", "Muestra «Velocidad» en el menú del reproductor (0,5× a 2×)"),
    AjusteBuscable(PantallaAjuste.SONIDO, "Bucle A-B", "Para repetir un pasaje"),
    AjusteBuscable(PantallaAjuste.SONIDO, "Parar al quitar la app de recientes", "Al deslizar Ignis fuera de la lista de apps recientes, la música se para") { !Tele.enPc },
    AjusteBuscable(PantallaAjuste.SONIDO, "Parar al cerrar la ventana", "O seguir sonando junto al reloj. Bandeja, segundo plano") { Tele.enPc },
    AjusteBuscable(PantallaAjuste.SONIDO, "Seguir con la app cerrada", "Reproducir desde los auriculares, el coche o el reloj. Bluetooth, reanudar") { !Tele.activa && !Tele.enPc },
    AjusteBuscable(PantallaAjuste.SONIDO, "Varias pulsaciones", "Qué hace el botón de los auriculares al pulsarlo una, dos o tres veces"),
    AjusteBuscable(PantallaAjuste.SONIDO, "Alta resolución", "Los archivos de 24 bits suenan sin bajarlos a 16. Hi-res, sin pérdida, FLAC, ALAC"),
    AjusteBuscable(PantallaAjuste.SONIDO, "USB bit-perfect (experimental)", "Manda el audio sin tocar a un DAC USB") { Build.VERSION.SDK_INT >= 34 },
    AjusteBuscable(PantallaAjuste.SONIDO, "Salida exclusiva (bit-perfect)", "Directo a la tarjeta de sonido, sin el mezclador ${Tele.delSistema}. WASAPI, DAC, USB") { Tele.enPc },
    AjusteBuscable(PantallaAjuste.FLOTANTE, "Mostrar el mini controlador", "Anterior, pausa y siguiente sobre Waze, Google Maps…"),
    AjusteBuscable(PantallaAjuste.FLOTANTE, "Mostrar sobre otras apps", "Permiso de Android"),
    AjusteBuscable(PantallaAjuste.FLOTANTE, "Acceso al uso", "Permiso de Android"),
    AjusteBuscable(PantallaAjuste.FLOTANTE, "Mostrar sobre cualquier app", "En vez de solo las de navegación"),
    AjusteBuscable(PantallaAjuste.FLOTANTE, "Opacidad", "Lo transparente que es el mini controlador"),
    AjusteBuscable(PantallaAjuste.FLOTANTE, "Restablecer la posición", "Del mini controlador"),
    AjusteBuscable(PantallaAjuste.ECUALIZADOR, "Ecualizador", "Presets, ajuste por bandas, graves y balance"),
    AjusteBuscable(PantallaAjuste.TUTORIAL, "Ver el tutorial", "Lo principal del reproductor y sus gestos. Ayuda, cómo se usa"),
    AjusteBuscable(PantallaAjuste.ESTADISTICAS, "Estadísticas de escucha", "Lo que más escuchas en este aparato"),
    AjusteBuscable(PantallaAjuste.TELE, "Compartir con la tele y el PC", "Tu biblioteca en la tele y el mando del PC, por tu Wi-Fi") { !Tele.enPc },
    AjusteBuscable(PantallaAjuste.TELE, "Tu móvil", "Emparejar, sincronizar y olvidar") { Tele.enPc },
    AjusteBuscable(PantallaAjuste.TELE, "Las mismas canciones en los dos", "Copiar la música del móvil en el PC y al revés. Sincronizar biblioteca, sin conexión, descargar") { Tele.enPc },
    AjusteBuscable(PantallaAjuste.TELE, "Guardar aquí la música del PC", "Copiar, sincronizar la biblioteca") { !Tele.enPc },
    AjusteBuscable(PantallaAjuste.TELE, "Conectar al abrir la app", "Sin tener que activarlo cada vez") { !Tele.enPc },
    AjusteBuscable(PantallaAjuste.TELE, "Aparatos emparejados", "Ver y quitar las teles y los PC") { !Tele.enPc },
    AjusteBuscable(PantallaAjuste.YOUTUBE, "Artistas que sigues", "Seguidores y fans, con avisos de sus novedades"),
    AjusteBuscable(PantallaAjuste.YOUTUBE, "Ahorro de datos", "Audio de menor calidad y miniaturas pequeñas"),
    AjusteBuscable(PantallaAjuste.YOUTUBE, "Solo con Wi-Fi", "Con datos móviles no se busca ni suena nada de YouTube Music"),
    AjusteBuscable(PantallaAjuste.YOUTUBE, "Vídeo en el reproductor", "El videoclip de la canción, sin sonido: nunca, solo con Wi-Fi o siempre"),
    AjusteBuscable(PantallaAjuste.YOUTUBE, "Resolución del vídeo", "Calidad del videoclip: automática, 480p, 720p o 1080p"),
    AjusteBuscable(PantallaAjuste.YOUTUBE, "Solo si va al compás", "El videoclip solo se ve sincronizado con la canción; si no encaja, queda la portada"),
    AjusteBuscable(PantallaAjuste.YOUTUBE, "Ajuste fino del vídeo", "Adelantar o retrasar el videoclip: sincronizar, desfase, labios, auriculares Bluetooth"),
    AjusteBuscable(PantallaAjuste.YOUTUBE, "Guardar lo que ya ha sonado", "Caché de audio: espacio que ocupa, vaciarla, oír sin conexión, offline"),
    AjusteBuscable(PantallaAjuste.YOUTUBE, "Bajar por adelantado", "La siguiente canción, para que no se corte: precarga, túneles, metro, cobertura"),
    AjusteBuscable(PantallaAjuste.YOUTUBE, "Radio al acabar la cola", "Cuando suena la última canción, se añaden otras parecidas"),
    AjusteBuscable(PantallaAjuste.NOVEDADES, "Avisar de nuevas versiones", "Actualizaciones de la app: al volver a ella o con una notificación"),
    AjusteBuscable(PantallaAjuste.NOVEDADES, "Comprobar ahora", "Si hay una versión nueva de la app. Actualizar"),
) + SeccionInicio.entries.map { AjusteBuscable(PantallaAjuste.APARIENCIA, it.titulo, "Mostrar u ocultar en Inicio. ${it.detalle}") } +
    Animacion.entries.map { AjusteBuscable(PantallaAjuste.ANIMACIONES, it.titulo, it.detalle) }

internal fun buscarAjustes(consulta: String, conFlotante: Boolean): List<AjusteBuscable> =
    BuscadorAjustes.buscar(consulta, INDICE.filter { it.visible() && (conFlotante || it.pantalla != PantallaAjuste.FLOTANTE) }, { it.titulo }, { "${it.detalle} ${it.pantalla.titulo}" })

/** El ajuste elegido en el buscador, hasta que su pantalla lo recoge. */
internal object AjusteElegido {
    var titulo: String? = null
    fun recoger(): String? = titulo.also { titulo = null }
}

private class Busqueda(val titulo: String) { var encontrado = false }
private val LocalBusqueda = compositionLocalOf<Busqueda?> { null }

/** La lista de una pantalla de ajustes. Si se llega desde el buscador, baja hasta el ajuste elegido. */
@Composable
internal fun ListaAjustes(contenido: LazyListScope.() -> Unit) {
    val busqueda = remember { AjusteElegido.recoger()?.let(::Busqueda) }
    val estado = rememberLazyListState()
    if (busqueda != null) LaunchedEffect(busqueda) {
        // Las filas de más abajo no existen hasta que se llega a ellas: se va bajando hasta que aparece.
        withFrameNanos { }
        while (!busqueda.encontrado && estado.canScrollForward) {
            estado.scrollBy(estado.layoutInfo.viewportSize.height * 0.7f)
            repeat(2) { withFrameNanos { } }
        }
    }
    CompositionLocalProvider(LocalBusqueda provides busqueda) {
        LazyColumn(Modifier.fillMaxSize(), state = estado, contentPadding = conInferior(margenAjustes()), content = contenido)
    }
}

/** En una ventana muy ancha, los ajustes van en una columna centrada: si no, cada interruptor quedaba lejísimos de su nombre. */
@Composable
internal fun margenAjustes(): PaddingValues {
    val sobra = LocalConfiguration.current.screenWidthDp - RIEL - ANCHO_AJUSTES
    return PaddingValues(horizontal = maxOf(16, sobra / 2).dp, vertical = 16.dp)
}
private const val RIEL = 100
private const val ANCHO_AJUSTES = 900

/** Si es el ajuste que se buscaba, se coloca a la vista y se ilumina un momento. */
@Composable
internal fun Modifier.resaltable(titulo: String): Modifier {
    val busqueda = LocalBusqueda.current
    if (busqueda == null || busqueda.titulo != titulo) return this
    val traer = remember { BringIntoViewRequester() }
    val luz = remember { Animatable(0f) }
    LaunchedEffect(busqueda) {
        if (busqueda.encontrado) return@LaunchedEffect
        busqueda.encontrado = true
        repeat(3) { withFrameNanos { } }
        traer.bringIntoView()
        luz.animateTo(1f, tween(250))
        delay(900)
        luz.animateTo(0f, tween(700))
    }
    return bringIntoViewRequester(traer).drawBehind { if (luz.value > 0f) drawRoundRect(Paleta.Primario, alpha = 0.22f * luz.value, cornerRadius = CornerRadius(10.dp.toPx())) }
}

@Composable
internal fun CampoBuscarAjustes(consulta: String, alCambiar: (String) -> Unit) {
    val foco = LocalFocusManager.current
    CampoTexto(
        consulta, alCambiar, Modifier.fillMaxWidth(), placeholder = { Text("Buscar en los ajustes") },
        leadingIcon = { Icon(Iconos.Buscar, null, tint = Paleta.TextoSec) },
        trailingIcon = if (consulta.isEmpty()) null else ({ IconButton({ alCambiar(""); foco.clearFocus() }) { Icon(Iconos.Cerrar, "Borrar la búsqueda", tint = Paleta.TextoSec) } }),
        singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { foco.clearFocus() }),
    )
}
