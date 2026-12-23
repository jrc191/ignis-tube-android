package dev.arranque.musica.escritorio.datos

import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.Formatos
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import java.io.File
import java.security.MessageDigest
import java.util.logging.Level
import java.util.logging.Logger

/** Lee las carpetas de música: qué archivos hay y qué dicen sus etiquetas. */
object Escaner {
    // En una propiedad: Java olvida la configuración de un registro que nadie guarda.
    private val registro = Logger.getLogger("org.jaudiotagger").apply { level = Level.OFF }

    fun archivos(raiz: File): Sequence<File> =
        raiz.walkTopDown().onEnter { !it.name.startsWith(".") && it.name != "\$RECYCLE.BIN" }.filter { it.isFile && Formatos.esAudio(it.name) }

    /** Hash corto de la ruta, como en el móvil: es lo único que se manda a otros aparatos. */
    fun idDe(ruta: String): String = MessageDigest.getInstance("SHA-1").digest(ruta.toByteArray()).take(8).joinToString("") { "%02x".format(it) }

    /** La canción de un archivo. Si no se pueden leer sus etiquetas, sale del nombre («Artista - Título»). */
    fun leer(f: File, carpeta: String): Cancion {
        var titulo = ""; var artista = ""; var album = ""; var genero = ""; var pista = 0; var anio = 0; var duracion = 0L
        var formato = Formatos.extensionDe(f.name)
        try {
            val a = AudioFileIO.read(f)
            duracion = (a.audioHeader.preciseTrackLength * 1000).toLong()
            if (a.audioHeader.encodingType.orEmpty().contains("ALAC", ignoreCase = true) || a.audioHeader.encodingType.orEmpty().contains("Apple Lossless", ignoreCase = true)) formato = "alac"
            a.tag?.let { t ->
                fun campo(k: FieldKey) = try { t.getFirst(k).orEmpty().trim() } catch (_: Exception) { "" }
                titulo = campo(FieldKey.TITLE); artista = campo(FieldKey.ARTIST).ifEmpty { campo(FieldKey.ALBUM_ARTIST) }; album = campo(FieldKey.ALBUM); genero = campo(FieldKey.GENRE)
                pista = campo(FieldKey.TRACK).substringBefore('/').toIntOrNull() ?: 0
                anio = Regex("\\d{4}").find(campo(FieldKey.YEAR))?.value?.toIntOrNull() ?: 0
            }
        } catch (_: Exception) {
            // Sin etiquetas o en un formato que no se sabe leer (Opus, APE…): mpv lo reproduce igual.
        }
        val nombre = f.nameWithoutExtension
        if (titulo.isEmpty()) {
            val partes = nombre.split(" - ", limit = 2)
            if (partes.size == 2 && artista.isEmpty()) { artista = partes[0].trim(); titulo = partes[1].trim() } else titulo = nombre
        }
        val lrc = File(f.parentFile, "$nombre.lrc").takeIf { it.isFile }?.path
        return Cancion(idDe(f.path), f.path, titulo, artista.ifEmpty { "Artista desconocido" }, album, duracion, pista, formato, carpeta, lrc, f.lastModified(), anio, genero)
    }

    /** La portada incrustada, o la imagen que haya en su carpeta (cover, folder…). */
    fun portada(ruta: String): ByteArray? {
        val f = File(ruta)
        try { AudioFileIO.read(f).tag?.firstArtwork?.binaryData?.let { return it } } catch (_: Exception) {}
        val nombres = listOf("cover", "folder", "front", "portada", "album")
        return f.parentFile?.listFiles { x -> x.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp") && x.nameWithoutExtension.lowercase() in nombres && x.length() < 15_000_000 }
            ?.minByOrNull { nombres.indexOf(it.nameWithoutExtension.lowercase()) }?.readBytes()
    }
}
