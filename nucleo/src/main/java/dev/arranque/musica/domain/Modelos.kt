package dev.arranque.musica.domain

import java.util.Locale

/** Una canción de la biblioteca. `id` es un hash corto del URI: nunca se envía la ruta a otro dispositivo. */
data class Cancion(
    val id: String,
    val uri: String,
    val titulo: String,
    val artista: String,
    val album: String,
    val duracionMs: Long,
    val pista: Int,
    val formato: String,
    val carpeta: String,
    val lrcUri: String?,
    /** Fecha de modificación del fichero (para «Recientes»). */
    val anadida: Long = 0,
    /** Año de la etiqueta (0 si no consta). */
    val anio: Int = 0,
    /** Género de la etiqueta (vacío si no consta). */
    val genero: String = "",
) {
    /** Etiqueta corta del formato: FLAC, MP3, DSD… */
    val etiquetaFormato: String get() = if (formato == "dsf" || formato == "dff") "DSD" else formato.uppercase(Locale.ROOT)
    val sinPerdida: Boolean get() = formato in Formatos.sinPerdida
    val esDsd: Boolean get() = formato == "dsf" || formato == "dff"
    /** Archivo del móvil o YouTube Music: se deduce de la uri, así que no ocupa columna en la base. */
    val origen: Origen get() = UriEnLinea.origen(uri)
    /** Artistas por separado («Xiyo, Fernandezz, dn.aire» → 3). Se calcula al pedirlo: no ocupa memoria por canción. */
    val artistas: List<String> get() = Artistas.separar(artista)
}

enum class Repetir { NO, TODO, UNA }

/** `portada` es la ruta de la foto elegida por el usuario (null si no tiene). */
data class ListaReproduccion(val id: Long, val nombre: String, val canciones: Int, val duracionMs: Long = 0, val descripcion: String = "", val portada: String? = null,
    /** Canción cuya portada se usa si no hay foto propia: la elegida por el usuario o, si no, la primera de la lista. */
    val portadaUri: String? = null, val portadaCancionId: String? = null,
)

/** Palabra con su momento de entrada, para la letra palabra a palabra (LRC mejorado: `<mm:ss.xx>palabra`). */
data class PalabraLetra(val ms: Long, val texto: String)

/** Verso de una letra. `palabras` solo se rellena si el LRC trae tiempos por palabra; si no, está vacía. */
data class LineaLetra(val ms: Long, val texto: String, val palabras: List<PalabraLetra> = emptyList())

/** Letra de una canción; `sincronizada` es falso si no tiene tiempos. */
class Letra(val lineas: List<LineaLetra>, val sincronizada: Boolean) {
    /** Trae tiempos por palabra (en algún verso): se puede resaltar palabra a palabra. */
    val porPalabras: Boolean = sincronizada && lineas.any { it.palabras.isNotEmpty() }

    /** Cuántas palabras del verso `linea` han empezado ya en `posicionMs` (0 si aún ninguna o el verso no tiene). */
    fun palabrasSonadas(linea: LineaLetra, posicionMs: Long): Int {
        var n = 0
        for (p in linea.palabras) if (p.ms <= posicionMs) n++ else break
        return n
    }

    /** Índice de la línea que suena en `posicionMs` (-1 antes de la primera). */
    fun indiceEn(posicionMs: Long): Int {
        if (!sincronizada || lineas.isEmpty()) return -1
        var lo = 0
        var hi = lineas.size - 1
        var res = -1
        while (lo <= hi) {
            val m = (lo + hi) ushr 1
            if (lineas[m].ms <= posicionMs) { res = m; lo = m + 1 } else hi = m - 1
        }
        return res
    }
}

/** Estado completo del reproductor, tal como lo ve la interfaz. */
data class EstadoReproductor(
    val cola: List<Cancion> = emptyList(),
    val indice: Int = -1,
    val reproduciendo: Boolean = false,
    /** La que sonará después en la cola, contando el aleatorio y la repetición (-1 si es la última). */
    val siguiente: Int = -1,
    val posicionMs: Long = 0,
    val duracionMs: Long = 0,
    val aleatorio: Boolean = false,
    val repetir: Repetir = Repetir.NO,
    val temporizadorRestanteMs: Long = 0,
    /** El temporizador está en «fin de la pista actual». */
    val temporizadorFinPista: Boolean = false,
    /** Canciones que quedan, contando la que suena, con el temporizador por canciones (0 = no está puesto). */
    val temporizadorCanciones: Int = 0,
    val error: String? = null,
    /** Formato real que suena, p. ej. «FLAC · 44,1 kHz · 1011 kbps». */
    val infoAudio: String? = null,
    /** Id del dispositivo de salida elegido (null = automático). */
    val salidaId: Int? = null,
    /** Velocidad de reproducción (el tono se conserva). */
    val velocidad: Float = 1f,
    /** Bucle A-B: -1 si no está marcado. */
    val puntoA: Long = -1L,
    val puntoB: Long = -1L,
    /** Ajuste de volumen que se está aplicando por ReplayGain (null = ninguno). */
    val normalizacionDb: Float? = null,
) {
    val actual: Cancion? get() = cola.getOrNull(indice)
}

object Formatos {
    /** Mismos formatos que Mornye (ver plan-reproductor-ignis.md §3.2). */
    val extensiones: Set<String> = setOf(
        "flac", "alac", "wav", "aiff", "aif", "aifc", "opus", "ogg", "oga", "mp3", "aac", "m4a", "mp4",
        "wv", "ape", "dsf", "dff", "mka", "wma", "webm", "tta", "tak", "mpc",
    )

    val sinPerdida: Set<String> = setOf("flac", "alac", "wav", "aiff", "aif", "aifc", "ape", "wv", "dsf", "dff", "tta", "tak")

    fun extensionDe(nombre: String): String = nombre.substringAfterLast('.', "").lowercase(Locale.ROOT)
    fun esAudio(nombre: String) = extensionDe(nombre) in extensiones
}

/** «1 h 22 min» / «58 min» / «45 s». */
fun formatearDuracionLarga(ms: Long): String {
    val seg = (ms / 1000).toInt()
    val min = seg / 60
    return when {
        min >= 60 -> "${min / 60} h ${min % 60} min"
        min >= 1 -> "$min min"
        else -> "$seg s"
    }
}

fun formatearTiempo(ms: Long): String {
    val s = (ms.coerceAtLeast(0) / 1000).toInt()
    return if (s >= 3600) String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
    else String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60)
}

/** Un mix automático: lo tuyo y, con YouTube Music a mano, algo de su catálogo ([GeneradorMixes], [ListasAutomaticas]). */
class Mix(val clave: String, val titulo: String, val subtitulo: String, val canciones: List<Cancion>) {
    val portadaUri: String? get() = canciones.firstOrNull()?.uri
}

/** Resumen del historial de escucha (solo en este dispositivo). */
class ResumenEscucha(
    val totalMs: Long = 0,
    val reproducciones: Int = 0,
    val topCanciones: List<Pair<Cancion, Int>> = emptyList(),
    val topArtistas: List<Pair<String, Long>> = emptyList(),
    val recientes: List<Cancion> = emptyList(),
)
