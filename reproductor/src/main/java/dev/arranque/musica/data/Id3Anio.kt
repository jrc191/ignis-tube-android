package dev.arranque.musica.data

import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream

/**
 * Saca el año de la etiqueta ID3v2 del principio de un fichero (MP3 y otros que la llevan).
 * Hace falta porque el lector de Android no devuelve el año de ID3v2.4 (marco TDRC), que es lo que escriben ffmpeg, foobar2000, etc.
 * Lee el flujo de forma secuencial y se salta los marcos que no interesan (portadas incluidas) sin cargarlos en memoria.
 * Devuelve 0 si no hay etiqueta o no tiene un año válido. Nunca lanza.
 */
object Id3Anio {
    /** Marcos de fecha por orden de preferencia: fecha de grabación/año y, si no, la fecha original. */
    private val preferidos = listOf("TDRC", "TYER", "TYE", "TDRL", "TDOR", "TORY", "TOR")
    private const val MAX_MARCO_TEXTO = 256
    private const val MAX_ETIQUETA = 64L * 1024 * 1024

    fun leer(entrada: InputStream): Int = try {
        leerInterno(DataInputStream(entrada.buffered()))
    } catch (_: Exception) {
        0
    }

    private fun leerInterno(e: DataInputStream): Int {
        val cab = ByteArray(10)
        e.readFully(cab)
        if (cab[0] != 'I'.code.toByte() || cab[1] != 'D'.code.toByte() || cab[2] != '3'.code.toByte()) return 0
        val version = cab[3].toInt()
        if (version !in 2..4) return 0
        val banderas = cab[5].toInt()
        val tamano = sincronizado(cab, 6)
        if (tamano <= 0 || tamano > MAX_ETIQUETA) return 0
        // ID3v2.2/2.3 con «unsynchronisation» en toda la etiqueta: hay que quitar los 0x00 de relleno tras cada 0xFF.
        val cuerpo: DataInputStream = if (version < 4 && banderas and 0x80 != 0) DataInputStream(SinRelleno(LimitadoA(e, tamano))) else DataInputStream(LimitadoA(e, tamano))
        var restante = tamano
        if (banderas and 0x40 != 0 && version >= 3) {
            // Cabecera extendida: en 2.3 su tamaño no se cuenta a sí mismo; en 2.4 sí y va en formato sincronizado.
            val b = ByteArray(4); cuerpo.readFully(b)
            val ext = if (version == 4) sincronizado(b, 0) - 4 else entero(b, 0)
            if (ext < 0 || ext > restante) return 0
            saltar(cuerpo, ext); restante -= 4 + ext
        }
        val largoId = if (version == 2) 3 else 4
        val largoCab = if (version == 2) 6 else 10
        val encontrados = HashMap<String, Int>()
        while (restante >= largoCab) {
            val c = ByteArray(largoCab)
            cuerpo.readFully(c)
            restante -= largoCab
            if (c[0].toInt() == 0) break // relleno: se acabaron los marcos
            val id = String(c, 0, largoId, Charsets.ISO_8859_1)
            val largo = when (version) {
                2 -> ((c[3].toLong() and 0xFF) shl 16) or ((c[4].toLong() and 0xFF) shl 8) or (c[5].toLong() and 0xFF)
                3 -> entero(c, 4)
                else -> sincronizado(c, 4)
            }
            if (largo < 0 || largo > restante) break
            if (id in preferidos && largo in 1..MAX_MARCO_TEXTO) {
                val datos = ByteArray(largo.toInt()); cuerpo.readFully(datos)
                anioDeTexto(datos).takeIf { it > 0 }?.let { encontrados[id] = it }
                if (id == "TDRC" || id == "TYER" || id == "TYE") break
            } else {
                saltar(cuerpo, largo)
            }
            restante -= largo
        }
        return preferidos.firstNotNullOfOrNull { encontrados[it] } ?: 0
    }

    /** Texto de un marco ID3 (primer byte = codificación) → primer año de 4 cifras razonable. */
    internal fun anioDeTexto(datos: ByteArray): Int {
        if (datos.isEmpty()) return 0
        val texto = when (datos[0].toInt()) {
            1 -> String(datos, 1, datos.size - 1, Charsets.UTF_16)
            2 -> String(datos, 1, datos.size - 1, Charsets.UTF_16BE)
            3 -> String(datos, 1, datos.size - 1, Charsets.UTF_8)
            else -> String(datos, 1, datos.size - 1, Charsets.ISO_8859_1)
        }
        val m = Regex("""(?<!\d)(\d{4})(?!\d)""").find(texto) ?: return 0
        return m.value.toInt().takeIf { it in 1800..2200 } ?: 0
    }

    private fun sincronizado(b: ByteArray, i: Int): Long =
        ((b[i].toLong() and 0x7F) shl 21) or ((b[i + 1].toLong() and 0x7F) shl 14) or ((b[i + 2].toLong() and 0x7F) shl 7) or (b[i + 3].toLong() and 0x7F)

    private fun entero(b: ByteArray, i: Int): Long =
        ((b[i].toLong() and 0xFF) shl 24) or ((b[i + 1].toLong() and 0xFF) shl 16) or ((b[i + 2].toLong() and 0xFF) shl 8) or (b[i + 3].toLong() and 0xFF)

    private fun saltar(e: InputStream, n: Long) {
        var falta = n
        while (falta > 0) {
            val s = e.skip(falta)
            if (s <= 0) { if (e.read() < 0) throw EOFException(); falta-- } else falta -= s
        }
    }

    /** No deja leer más allá de la etiqueta. */
    private class LimitadoA(private val base: InputStream, private var quedan: Long) : InputStream() {
        override fun read(): Int = if (quedan <= 0) -1 else base.read().also { if (it >= 0) quedan-- }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (quedan <= 0) return -1
            val n = base.read(b, off, minOf(len.toLong(), quedan).toInt())
            if (n > 0) quedan -= n
            return n
        }
        override fun skip(n: Long): Long = base.skip(minOf(n, quedan)).also { if (it > 0) quedan -= it }
    }

    /** Deshace el «unsynchronisation» de ID3v2.2/2.3: cada 0xFF 0x00 se lee como 0xFF. */
    private class SinRelleno(private val base: InputStream) : InputStream() {
        private var previoFF = false
        override fun read(): Int {
            var b = base.read()
            if (previoFF && b == 0) b = base.read()
            previoFF = b == 0xFF
            return b
        }
    }
}
