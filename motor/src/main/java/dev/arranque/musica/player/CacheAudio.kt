package dev.arranque.musica.player

import dev.arranque.musica.domain.AudioEnLinea
import dev.arranque.musica.domain.ReglasCache
import dev.arranque.musica.domain.TrozosBajados
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

/**
 * El audio de YouTube Music que ya se ha oído (o bajado por adelantado), en la caché de la app: vuelve a sonar sin gastar datos y
 * sin conexión. Una canción solo se da por guardada cuando está **entera**; mientras llega, sus trozos se aprovechan (al volver
 * atrás, o para el final que retoma el segundo reproductor en una mezcla), pero se tiran al cerrar la app. Se sabe que dos
 * trozos son del mismo archivo por su tamaño y su tipo: los enlaces caducan y no sirven para eso.
 *
 * Al pasar del espacio elegido se borran las que hace más que no suenan. Android también puede vaciarla si le falta sitio.
 */
object CacheAudio {
    @Volatile private var dir: File? = null
    /** Bytes que puede ocupar; 0 = no guardar nada. */
    @Volatile private var limite: () -> Long = { 0 }

    private val _guardadas = MutableStateFlow<Set<String>>(emptySet())
    /** Ids de los vídeos cuyo audio está entero: suenan sin conexión. */
    val guardadas: StateFlow<Set<String>> = _guardadas.asStateFlow()

    /** Prepara la carpeta. Lee el disco: llamar desde un hilo de fondo. */
    fun iniciar(carpeta: File, limite: () -> Long) {
        this.limite = limite
        carpeta.mkdirs()
        carpeta.listFiles { f -> f.name.endsWith(PARTE) }?.forEach { it.delete() }   // lo que quedó a medias la otra vez
        dir = carpeta
        recortar()
    }

    private const val PARTE = ".parte"
    private fun archivo(d: File, id: String, ahorro: Boolean) = File(d, if (ahorro) "$id.poco" else "$id.audio")
    private fun enteras() = dir?.listFiles { f -> f.name.endsWith(".audio") || f.name.endsWith(".poco") }.orEmpty().toList()

    fun tiene(id: String): Boolean = id in _guardadas.value

    /** El archivo de la canción si está entera y vale con la calidad y la red de ahora. */
    fun entera(id: String): File? {
        val d = dir ?: return null
        val p = FuentesEnLinea.politica
        val f = listOf(false, true).firstNotNullOfOrNull { a -> archivo(d, id, a).takeIf { it.exists() && ReglasCache.sirve(a, p?.ahorro == true, p?.disponible() != false) } } ?: return null
        f.setLastModified(System.currentTimeMillis())   // para saber cuál hace más que no suena
        return f
    }

    fun quitar(id: String) {
        val d = dir ?: return
        archivo(d, id, false).delete(); archivo(d, id, true).delete()
        _guardadas.value -= id
    }

    fun ocupado(): Long = enteras().sumOf { it.length() }

    fun vaciar() {
        enteras().forEach { it.delete() }
        recortar()
    }

    /** Borra lo que no cabe y pone al día la lista. */
    @Synchronized fun recortar() {
        val todas = enteras()
        val fuera = ReglasCache.sobran(todas.map { Triple(it.name, it.length(), it.lastModified()) }, limite()).toSet()
        todas.forEach { if (it.name in fuera) it.delete() }
        _guardadas.value = todas.filter { it.name !in fuera }.mapTo(HashSet()) { it.name.substringBeforeLast('.') }
    }

    // ---------- Mientras llega ----------

    /**
     * Las que se están bajando; las que hace más que no se usan se van. Con este cerrojo echado no se toca ningún [Parcial] (que
     * tiene el suyo, y al completarse viene aquí): así no se pueden esperar el uno al otro.
     */
    private const val A_LA_VEZ = 4
    private val parciales = LinkedHashMap<String, Parcial>(8, 0.75f, true)
    /** Ya enteras, pero alguien puede estar leyéndolas aún: se cierran más tarde. */
    private val acabadas = ArrayDeque<Parcial>()

    private fun acabada(id: String, p: Parcial) {
        val vieja = synchronized(parciales) {
            if (parciales[id] === p) parciales.remove(id)
            acabadas += p
            if (acabadas.size > A_LA_VEZ) acabadas.removeFirst() else null
        }
        vieja?.cerrar()
    }

    /** Lo que ya haya llegado de esta canción con la calidad de ahora (o con cualquiera, si no hay red). */
    internal fun parcial(id: String): Parcial? {
        val p = FuentesEnLinea.politica
        return synchronized(parciales) { parciales[id] }?.takeIf { !it.cerrado && (it.ahorro == (p?.ahorro == true) || p?.disponible() == false) }
    }

    /** Dónde guardar este audio. Si lo que había era de otro archivo (otra calidad), se empieza de nuevo. Null si no se guarda. */
    internal fun parcial(a: AudioEnLinea): Parcial? {
        val d = dir ?: return null
        val tamano = a.tamano ?: return null
        if (limite() < tamano) return null
        val ahorro = FuentesEnLinea.politica?.ahorro == true
        val sobra = ArrayList<Parcial>()
        try {
            synchronized(parciales) {
                parciales[a.videoId]?.let { p ->
                    if (!p.cerrado && p.tamano == tamano && p.mime == a.mime && p.ahorro == ahorro) return p
                    sobra += p
                }
                val nuevo = Parcial(a.videoId, tamano, a.mime, ahorro, File.createTempFile(a.videoId + "-", PARTE, d))
                parciales[a.videoId] = nuevo
                if (parciales.size > A_LA_VEZ) sobra += parciales.remove(parciales.keys.first())!!
                return nuevo
            }
        } catch (_: IOException) {
            return null   // sin sitio en el móvil: suena igual, sin guardarse
        } finally {
            sobra.forEach { it.cerrar() }
        }
    }

    /** Un audio a medio llegar. Lo leen y lo escriben a la vez los dos reproductores y lo que se baja por adelantado. */
    internal class Parcial(private val id: String, val tamano: Long, val mime: String?, val ahorro: Boolean, private val f: File) {
        private val disco = RandomAccessFile(f, "rw")
        private val trozos = TrozosBajados(tamano)
        @Volatile var cerrado = false
            private set
        private var guardado = false

        @Synchronized fun seguidos(pos: Long): Long = if (cerrado) 0 else trozos.seguidos(pos)
        @Synchronized fun siguiente(pos: Long): Long = if (cerrado) tamano else trozos.siguiente(pos)
        val entero: Boolean @Synchronized get() = guardado

        /** Lee lo que haya seguido desde `pos`, hasta `largo` bytes; 0 si ahí no hay nada. */
        @Synchronized fun leer(pos: Long, b: ByteArray, en: Int, largo: Int): Int {
            val n = minOf(seguidos(pos), largo.toLong()).toInt()
            if (n <= 0) return 0
            return try { disco.seek(pos); disco.readFully(b, en, n); n } catch (_: IOException) { cerrar(); 0 }
        }

        @Synchronized fun escribir(pos: Long, b: ByteArray, en: Int, largo: Int) {
            if (cerrado || guardado || largo <= 0 || pos + largo > tamano) return
            try {
                disco.seek(pos); disco.write(b, en, largo)
                trozos.anadir(pos, pos + largo)
                if (trozos.entero) guardar()
            } catch (_: IOException) {
                cerrar()   // sin sitio: se deja de guardar, no de sonar
            }
        }

        /** Ya está entera: pasa a las guardadas. El archivo sigue abierto para quien lo esté leyendo. */
        private fun guardar() {
            val d = dir ?: return
            guardado = true
            acabada(id, this)
            if (!f.renameTo(archivo(d, id, ahorro))) { cerrar(); return }
            if (!ahorro) archivo(d, id, true).delete()
            recortar()
        }

        @Synchronized fun cerrar() {
            if (cerrado) return
            cerrado = true
            try { disco.close() } catch (_: IOException) {}
            if (!guardado) f.delete()
        }
    }
}
