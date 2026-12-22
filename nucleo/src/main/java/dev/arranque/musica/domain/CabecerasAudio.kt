package dev.arranque.musica.domain

/** Lectura a saltos de un archivo, para mirar su cabecera sin cargarlo entero. */
interface LectorSaltos {
    val tamano: Long
    /** Hasta `n` bytes desde `pos`; menos (o ninguno) si se acaba el archivo. */
    fun leer(pos: Long, n: Int): ByteArray
}

private fun ByteArray.u8(i: Int) = this[i].toInt() and 0xFF
private fun ByteArray.u16(i: Int) = (u8(i) shl 8) or u8(i + 1)
private fun ByteArray.u32(i: Int): Long = (u16(i).toLong() shl 16) or u16(i + 2).toLong()
private fun ByteArray.texto(i: Int, n: Int) = String(this, i, n, Charsets.ISO_8859_1)

/** El códec de un `.m4a` o `.mp4`: por la extensión no se distingue ALAC (sin pérdida) de AAC. */
object CabeceraM4a {
    private val CAMINO = listOf("moov", "trak", "mdia", "minf", "stbl", "stsd")

    /** El código de la primera pista de sonido («alac», «mp4a»…), o null si no se encuentra. */
    fun codec(l: LectorSaltos): String? = try { buscar(l, 0, l.tamano, 0) } catch (_: Exception) { null }

    fun esAlac(l: LectorSaltos): Boolean = codec(l) == "alac"

    private fun buscar(l: LectorSaltos, desde: Long, hasta: Long, nivel: Int): String? {
        var pos = desde
        while (pos + 8 <= hasta) {
            val c = l.leer(pos, 16)
            if (c.size < 8) return null
            var largo = c.u32(0); var cabecera = 8L
            if (largo == 1L) { if (c.size < 16) return null; largo = (c.u32(8) shl 32) or c.u32(12); cabecera = 16 }
            if (largo == 0L) largo = hasta - pos
            if (largo < cabecera) return null
            if (c.texto(4, 4) == CAMINO[nivel]) {
                if (nivel == CAMINO.lastIndex) {
                    // stsd: versión y número de entradas (8 bytes) y, en cada entrada, su tamaño y su código.
                    val e = l.leer(pos + cabecera, 16)
                    return if (e.size == 16 && e.u32(4) > 0) e.texto(12, 4).takeIf { it in SONIDO } else null
                }
                // Puede haber varias pistas (la portada en vídeo, capítulos…): se sigue hasta dar con la de sonido.
                buscar(l, pos + cabecera, minOf(pos + largo, hasta), nivel + 1)?.let { return it }
            }
            pos += largo
        }
        return null
    }

    private val SONIDO = setOf("alac", "mp4a", "fLaC", "Opus", "ac-3", "ec-3", ".mp3")
}

/** Cabecera de un AIFF o AIFF-C: Android no lee ni su duración ni sus etiquetas. */
object CabeceraAiff {
    /** Lo que dice el bloque COMM. `compresion`: «NONE» (AIFF) u otro código (AIFF-C). */
    class Audio(val canales: Int, val tramas: Long, val bits: Int, val frecuencia: Int, val compresion: String) {
        val duracionMs: Long get() = if (frecuencia > 0) tramas * 1000 / frecuencia else 0
        /** Bytes de cada muestra en el archivo: siempre enteros, con los bits útiles delante. */
        val bytesMuestra: Int get() = (bits + 7) / 8
        val enteroGrande: Boolean get() = compresion in setOf("NONE", "twos", "in24", "in32")
        val enteroPequeno: Boolean get() = compresion == "sowt"
        val flotante: Boolean get() = compresion.lowercase() in setOf("fl32", "fl64")
        /** Sin comprimir y con un tamaño de muestra que sabemos leer. */
        val seLee: Boolean get() = canales in 1..8 && frecuencia > 0 &&
            ((enteroGrande || enteroPequeno) && bytesMuestra in 1..4 || flotante && bytesMuestra in setOf(4, 8))
    }

    /** `id3`: dónde está la etiqueta ID3 (posición y tamaño), si la hay. */
    class Datos(val audio: Audio, val nombre: String?, val autor: String?, val id3: Pair<Long, Int>?)

    fun esAiff(inicio: ByteArray): Boolean = inicio.size >= 12 && inicio.texto(0, 4) == "FORM" && inicio.texto(8, 4).let { it == "AIFF" || it == "AIFC" }

    /** Interpreta el contenido del bloque COMM; null si está incompleto. */
    fun comm(b: ByteArray): Audio? {
        if (b.size < 18) return null
        return Audio(b.u16(0), b.u32(2), b.u16(6), extendido(b, 8), if (b.size >= 22) b.texto(18, 4) else "NONE")
    }

    /** Frecuencia en coma flotante de 80 bits (la del formato original de Apple). */
    private fun extendido(b: ByteArray, i: Int): Int {
        val exponente = (b.u16(i) and 0x7FFF) - 16383
        if (exponente !in 0..30) return 0
        return (b.u32(i + 2) ushr (31 - exponente)).toInt()
    }

    fun leer(l: LectorSaltos): Datos? = try {
        if (!esAiff(l.leer(0, 12))) null else {
            var pos = 12L; var audio: Audio? = null; var nombre: String? = null; var autor: String? = null; var id3: Pair<Long, Int>? = null
            while (pos + 8 <= l.tamano) {
                val c = l.leer(pos, 8)
                if (c.size < 8) break
                val largo = c.u32(4)
                fun texto() = String(l.leer(pos + 8, largo.coerceAtMost(500).toInt()), Charsets.UTF_8).trim('\u0000', ' ').takeIf { it.isNotEmpty() }
                when (c.texto(0, 4)) {
                    "COMM" -> audio = comm(l.leer(pos + 8, largo.coerceAtMost(64).toInt()))
                    "NAME" -> nombre = texto()
                    "AUTH" -> autor = texto()
                    "ID3 ", "id3 " -> if (largo in 10..MAX_ID3) id3 = (pos + 8) to largo.toInt()
                }
                pos += 8 + largo + (largo and 1)   // los bloques van alineados a dos bytes
            }
            audio?.let { Datos(it, nombre, autor, id3) }
        }
    } catch (_: Exception) {
        null
    }

    private const val MAX_ID3 = 32L * 1024 * 1024
}
