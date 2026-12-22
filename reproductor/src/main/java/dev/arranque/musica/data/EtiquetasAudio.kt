package dev.arranque.musica.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import dev.arranque.musica.domain.CabeceraM4a

class Etiquetas(val titulo: String?, val artista: String?, val album: String?, val duracionMs: Long, val pista: Int, val anio: Int = 0, val genero: String = "")

/** Lee etiquetas y portada con los servicios del sistema (sin dependencias). */
object EtiquetasAudio {
    private val AIFF = setOf("aiff", "aif", "aifc")

    /**
     * El formato con que se guarda una canción: su extensión, salvo en los `.m4a` y `.mp4` con ALAC, que por el nombre no se
     * distinguen de los que llevan AAC.
     */
    fun formato(contexto: Context, uri: Uri, extension: String): String =
        if ((extension == "m4a" || extension == "mp4") && LectorUri.usar(contexto, uri) { CabeceraM4a.esAlac(it) } == true) "alac" else extension

    fun leer(contexto: Context, uri: Uri, extension: String = ""): Etiquetas? {
        if (extension in AIFF) EtiquetasAiff.leer(contexto, uri)?.let { return it }
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(contexto, uri)
            fun t(clave: Int) = r.extractMetadata(clave)?.trim()?.takeIf { it.isNotEmpty() }
            Etiquetas(
                titulo = t(MediaMetadataRetriever.METADATA_KEY_TITLE),
                artista = t(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: t(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST),
                album = t(MediaMetadataRetriever.METADATA_KEY_ALBUM),
                duracionMs = t(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L,
                pista = t(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)?.substringBefore('/')?.toIntOrNull() ?: 0,
                genero = t(MediaMetadataRetriever.METADATA_KEY_GENRE)?.take(60) ?: "",
                anio = (t(MediaMetadataRetriever.METADATA_KEY_YEAR) ?: t(MediaMetadataRetriever.METADATA_KEY_DATE))?.take(4)?.toIntOrNull()?.takeIf { it > 0 }
                    // Android no da el año de ID3v2.4 (TDRC): se lee directamente de la etiqueta.
                    ?: anioId3(contexto, uri),
            )
        } catch (_: Exception) {
            null
        } finally {
            try { r.release() } catch (_: Exception) {}
        }
    }

    private fun anioId3(contexto: Context, uri: Uri): Int = try {
        contexto.contentResolver.openInputStream(uri)?.use { Id3Anio.leer(it) } ?: 0
    } catch (_: Exception) {
        0
    }

    /** Datos técnicos del archivo para la ficha: códec, frecuencia, canales y tasa de bits media. */
    fun tecnica(contexto: Context, uri: Uri, duracionMs: Long): List<Pair<String, String>> {
        val salida = ArrayList<Pair<String, String>>()
        val ex = android.media.MediaExtractor()
        try {
            ex.setDataSource(contexto, uri, null)
            val f = (0 until ex.trackCount).map { ex.getTrackFormat(it) }.firstOrNull { it.getString(android.media.MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
            if (f != null) {
                f.getString(android.media.MediaFormat.KEY_MIME)?.let { salida += "Códec" to it.removePrefix("audio/") }
                if (f.containsKey(android.media.MediaFormat.KEY_SAMPLE_RATE)) salida += "Frecuencia" to "${f.getInteger(android.media.MediaFormat.KEY_SAMPLE_RATE)} Hz"
                if (f.containsKey(android.media.MediaFormat.KEY_CHANNEL_COUNT)) salida += "Canales" to f.getInteger(android.media.MediaFormat.KEY_CHANNEL_COUNT).toString()
                if (f.containsKey(android.media.MediaFormat.KEY_BIT_RATE)) salida += "Tasa de bits" to "${f.getInteger(android.media.MediaFormat.KEY_BIT_RATE) / 1000} kbps"
            }
        } catch (_: Exception) {
        } finally {
            try { ex.release() } catch (_: Exception) {}
        }
        if (salida.isEmpty()) EtiquetasAiff.audio(contexto, uri)?.let { a ->
            salida += "Códec" to "PCM (AIFF)"; salida += "Frecuencia" to "${a.frecuencia} Hz"; salida += "Bits" to "${a.bits}"; salida += "Canales" to "${a.canales}"
        }
        try {
            contexto.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) {
                    val bytes = c.getLong(0)
                    salida += "Tamaño" to String.format(java.util.Locale.ROOT, "%.1f MB", bytes / 1048576.0)
                    if (duracionMs > 0 && salida.none { it.first == "Tasa de bits" }) salida += "Tasa de bits media" to "${bytes * 8 / duracionMs} kbps"
                }
            }
        } catch (_: Exception) {}
        return salida
    }

    /** Número de canales de la primera pista de audio del fichero (1 = mono, 2 = estéreo), o 0 si no se puede leer. */
    fun canales(contexto: Context, uri: Uri): Int {
        val ex = android.media.MediaExtractor()
        return try {
            ex.setDataSource(contexto, uri, null)
            (0 until ex.trackCount).map { ex.getTrackFormat(it) }
                .firstOrNull { it.getString(android.media.MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
                ?.takeIf { it.containsKey(android.media.MediaFormat.KEY_CHANNEL_COUNT) }
                ?.getInteger(android.media.MediaFormat.KEY_CHANNEL_COUNT) ?: 0
        } catch (_: Exception) {
            0
        } finally {
            try { ex.release() } catch (_: Exception) {}
        }.let { if (it > 0) it else EtiquetasAiff.audio(contexto, uri)?.canales ?: 0 }
    }

    /** Portada incrustada reducida a `maxLado` píxeles, o null. */
    fun portada(contexto: Context, uri: Uri, maxLado: Int): Bitmap? {
        // Ignis Tube: las canciones de YouTube no tienen archivo; su portada es la miniatura.
        if (uri.scheme == "yt") return dev.arranque.musica.tube.MiniaturasEnLinea.cargar(uri.toString(), maxLado)
        // Ignis Tube TV: las del móvil emparejado, se piden al móvil.
        if (uri.scheme == "http") return FuenteRemota.actual?.portada(uri.toString(), maxLado)
        val r = MediaMetadataRetriever()
        return try {
            // Con un AIFF, Android falla o no encuentra nada: se mira aparte.
            val bytes = (try { r.setDataSource(contexto, uri); r.embeddedPicture } catch (_: Exception) { null }) ?: EtiquetasAiff.portada(contexto, uri) ?: return null
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
            var muestra = 1
            while (o.outWidth / (muestra * 2) >= maxLado && o.outHeight / (muestra * 2) >= maxLado) muestra *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, dev.arranque.musica.tele.opcionesImagen(muestra))
        } catch (_: Exception) {
            null
        } finally {
            try { r.release() } catch (_: Exception) {}
        }
    }
}
