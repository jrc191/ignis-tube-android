package dev.arranque.musica.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import dev.arranque.musica.domain.Formatos
import dev.arranque.musica.escritorio.motor.Decodificador
import dev.arranque.musica.escritorio.red.Fuentes
import org.jaudiotagger.audio.AudioFile
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import java.io.File
import java.util.logging.Level
import java.util.logging.Logger

/** Un fichero de audio encontrado en una carpeta. */
class Hallazgo(val uri: String, val nombre: String, val modificado: Long, val tamano: Long, val lrcUri: String?)

/** Recorre una carpeta del PC buscando audio y letras `.lrc` hermanas. Lanza excepción si no está. */
class EscanerSaf(@Suppress("UNUSED_PARAMETER") contexto: Context) {
    fun escanear(arbol: Uri): List<Hallazgo> {
        val raiz = arbol.archivo?.takeIf { it.isDirectory } ?: throw IllegalStateException("Carpeta no disponible")
        return raiz.walkTopDown().onEnter { !it.name.startsWith(".") && it.name != "\$RECYCLE.BIN" }.filter { it.isFile && Formatos.esAudio(it.name) }.map { f ->
            val lrc = File(f.parentFile, f.nameWithoutExtension + ".lrc").takeIf { it.isFile }?.let { Uri.fromFile(it).toString() }
            Hallazgo(Uri.fromFile(f).toString(), f.name, f.lastModified(), f.length(), lrc)
        }.toList()
    }
}

class Etiquetas(val titulo: String?, val artista: String?, val album: String?, val duracionMs: Long, val pista: Int, val anio: Int = 0, val genero: String = "")

/** Etiquetas y portadas de los archivos del PC. Lo que no se sepa leer (Opus, APE…) se queda con el nombre: mpv lo reproduce igual. */
object EtiquetasAudio {
    // En una propiedad: Java olvida la configuración de un registro que nadie guarda.
    private val registro = Logger.getLogger("org.jaudiotagger").apply { level = Level.OFF }

    private fun abrir(uri: Uri): AudioFile? = try { registro.level; uri.archivo?.let(AudioFileIO::read) } catch (_: Exception) { null }

    @Suppress("UNUSED_PARAMETER")
    fun formato(contexto: Context, uri: Uri, extension: String): String =
        if ((extension == "m4a" || extension == "mp4") && abrir(uri)?.audioHeader?.encodingType.orEmpty().let { "ALAC" in it.uppercase() || "Apple Lossless" in it }) "alac" else extension

    @Suppress("UNUSED_PARAMETER")
    fun leer(contexto: Context, uri: Uri, extension: String = ""): Etiquetas? {
        val a = abrir(uri)
        fun campo(k: FieldKey) = try { a?.tag?.getFirst(k)?.trim()?.takeIf { it.isNotEmpty() } } catch (_: Exception) { null }
        val partes = uri.archivo?.nameWithoutExtension?.split(" - ", limit = 2)?.takeIf { it.size == 2 }
        val titulo = campo(FieldKey.TITLE)
        return Etiquetas(
            // Sin título, sale del nombre del archivo («Artista - Título»).
            titulo ?: partes?.get(1)?.trim(), campo(FieldKey.ARTIST) ?: campo(FieldKey.ALBUM_ARTIST) ?: partes?.get(0)?.trim()?.takeIf { titulo == null }, campo(FieldKey.ALBUM),
            a?.audioHeader?.let { (it.preciseTrackLength * 1000).toLong() } ?: 0L, campo(FieldKey.TRACK)?.substringBefore('/')?.toIntOrNull() ?: 0,
            campo(FieldKey.YEAR)?.let { Regex("\\d{4}").find(it)?.value?.toIntOrNull() } ?: 0, campo(FieldKey.GENRE)?.take(60).orEmpty(),
        )
    }

    /** Datos técnicos del archivo para la ficha. */
    @Suppress("UNUSED_PARAMETER")
    fun tecnica(contexto: Context, uri: Uri, duracionMs: Long): List<Pair<String, String>> = buildList {
        val h = abrir(uri)?.audioHeader
        if (h != null) {
            add("Códec" to h.encodingType.orEmpty()); add("Frecuencia" to "${h.sampleRateAsNumber} Hz")
            if (h.bitsPerSample > 0) add("Bits" to "${h.bitsPerSample}")
            add("Canales" to h.channels.orEmpty()); add("Tasa de bits" to "${h.bitRateAsNumber} kbps")
        }
        uri.archivo?.length()?.takeIf { it > 0 }?.let { add("Tamaño" to String.format(java.util.Locale.ROOT, "%.1f MB", it / 1048576.0)) }
    }

    @Suppress("UNUSED_PARAMETER")
    fun canales(contexto: Context, uri: Uri): Int = abrir(uri)?.audioHeader?.channels.orEmpty().let { c -> c.toIntOrNull() ?: if ("mono" in c.lowercase()) 1 else if ("stereo" in c.lowercase()) 2 else 0 }

    private val NOMBRES = listOf("cover", "folder", "front", "portada", "album")

    /** La portada incrustada o la imagen de su carpeta (cover, folder…), reducida; la miniatura si es de YouTube, y la del móvil si es suya. */
    @Suppress("UNUSED_PARAMETER")
    fun portada(contexto: Context, uri: Uri, maxLado: Int): Bitmap? {
        if (uri.scheme == "yt") return dev.arranque.musica.tube.MiniaturasEnLinea.cargar(uri.toString(), maxLado)
        if (uri.scheme == "http") return FuenteRemota.actual?.portada(uri.toString(), maxLado)
        val f = uri.archivo ?: return null
        val b = try { abrir(uri)?.tag?.firstArtwork?.binaryData } catch (_: Exception) { null }
            ?: f.parentFile?.listFiles { x -> x.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp") && x.nameWithoutExtension.lowercase() in NOMBRES && x.length() < 15_000_000 }
                ?.minByOrNull { NOMBRES.indexOf(it.nameWithoutExtension.lowercase()) }?.readBytes()
            ?: return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(b, 0, b.size, o)
        var muestra = 1
        while (o.outWidth / (muestra * 2) >= maxLado && o.outHeight / (muestra * 2) >= maxLado) muestra *= 2
        return BitmapFactory.decodeByteArray(b, 0, b.size, dev.arranque.musica.tele.opcionesImagen(muestra))
    }
}

/** Un tramo de una canción en muestras mono, para analizarlo. Con mpv se puede con todos los formatos que suenan. */
object DecodificadorAudio {
    class Tramo(val muestras: FloatArray, val fs: Int, val inicioMs: Long)

    /** Bloquea. */
    fun decodificar(contexto: Context, uri: Uri, desdeMs: Long, duracionMs: Long): Tramo? = try {
        Decodificador.muestras(Fuentes.direccion(uri.toString()), contexto.cacheDir, desdeMs.coerceAtLeast(0), duracionMs).takeIf { it.isNotEmpty() }?.let { Tramo(it, Decodificador.HZ, desdeMs.coerceAtLeast(0)) }
    } catch (_: Exception) { null }
}
