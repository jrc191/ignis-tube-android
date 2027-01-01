package dev.arranque.musica.compartir

import android.content.Context
import android.net.Uri
import dev.arranque.musica.domain.Letra
import dev.arranque.musica.escritorio.motor.MotorEscritorio
import dev.arranque.musica.red.CancionRed
import dev.arranque.musica.red.Copias
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.TimeUnit

/** Los archivos que el PC copia del móvil: en su carpeta de Música, ordenados por artista y disco. */
internal object AlmacenCopias {
    val carpeta: File by lazy { File(System.getProperty("ignis.datos")?.let { File(it, "musica") } ?: musicaDeWindows() ?: dev.arranque.musica.escritorio.linux.Linux.carpeta("MUSIC", "Music"), Copias.EN_PC) }

    /** La carpeta Música puede estar en otro disco o en OneDrive: lo dice el registro. */
    private fun musicaDeWindows(): File? {
        if (!MotorEscritorio.esWindows) return null
        return try {
            val p = ProcessBuilder("reg", "query", "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Explorer\\User Shell Folders", "/v", "My Music").redirectErrorStream(true).start()
            val texto = String(p.inputStream.readBytes(), java.nio.charset.Charset.forName(System.getProperty("native.encoding") ?: "UTF-8"))
            p.waitFor(3, TimeUnit.SECONDS)
            Regex("REG_(?:EXPAND_)?SZ\\s+(.+)").find(texto)?.groupValues?.get(1)?.trim()
                ?.replace(Regex("%([^%]+)%")) { System.getenv(it.groupValues[1])?.let(Regex::escapeReplacement) ?: it.value }?.let(::File)?.takeIf { it.isDirectory }
        } catch (_: Exception) { null }
    }

    private fun sitio(c: CancionRed): File { val (artista, disco, archivo) = Copias.lugar(c); return File(carpeta, "$artista/$disco/$archivo") }

    /** Si el archivo ya estaba (se vació la biblioteca, por ejemplo), no hace falta volver a traerlo. */
    fun yaEsta(c: CancionRed): String? = sitio(c).takeIf { c.bytes > 0 && it.length() == c.bytes }?.let { Uri.fromFile(it).toString() }

    fun guardar(ctx: Context, c: CancionRed, escribir: (OutputStream) -> Unit): String {
        val f = synchronized(this) {
            val s = sitio(c).also { it.parentFile.mkdirs() }
            // Dos canciones con el mismo nombre en el mismo disco.
            generateSequence(1) { it + 1 }.map { n -> if (n == 1) s else File(s.parentFile, "${s.nameWithoutExtension} ($n).${s.extension}") }.first { it.createNewFile() }
        }
        val parcial = File(f.path + ".parcial")
        try {
            parcial.outputStream().use(escribir)
            java.nio.file.Files.move(parcial.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            return Uri.fromFile(f).toString()
        } catch (e: Throwable) { parcial.delete(); f.delete(); throw e }
    }

    /** Su letra al lado, en un `.lrc`: la leen Ignis y los demás reproductores. */
    fun guardarLetra(uri: String, l: Letra): String? {
        val f = Uri.parse(uri).archivo ?: return null
        val texto = l.lineas.joinToString("\n") { if (l.sincronizada) "[%02d:%02d.%02d]%s".format(it.ms / 60_000, it.ms / 1000 % 60, it.ms / 10 % 100, it.texto) else it.texto }
        return try { File(f.parentFile, f.nameWithoutExtension + ".lrc").let { it.writeText(texto); Uri.fromFile(it).toString() } } catch (_: IOException) { null }
    }

    fun existe(ctx: Context, uri: String): Boolean = Uri.parse(uri).archivo?.isFile == true

    fun borrar(ctx: Context, uri: String) {
        val f = Uri.parse(uri).archivo ?: return
        f.delete(); File(f.parentFile, f.nameWithoutExtension + ".lrc").delete()
        // Las carpetas que se queden vacías, también.
        generateSequence(f.parentFile) { it.parentFile }.takeWhile { it != carpeta.parentFile }.forEach { it.delete() }
    }

    fun libre(ctx: Context): Long = generateSequence(carpeta) { it.parentFile }.first { it.exists() }.usableSpace
}
