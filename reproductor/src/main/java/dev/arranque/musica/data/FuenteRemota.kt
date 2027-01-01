package dev.arranque.musica.data

import android.graphics.Bitmap
import dev.arranque.musica.domain.AnalisisCancion
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.Letra
import dev.arranque.musica.domain.ListasRepositorio
import dev.arranque.musica.domain.TransicionesRepositorio

/**
 * Ignis Tube TV: la biblioteca no sale de carpetas del aparato sino del móvil emparejado. [RepositorioSqlite] la guarda
 * en su base como si fuera local (así toda la interfaz funciona igual) y pide aquí lo que en el móvil lee de los
 * archivos. Solo la pone la app de la tele ([dev.arranque.musica.tele.Tele]); en el móvil es null.
 */
interface FuenteRemota {
    /** Carpeta con que se guardan sus canciones (no es una carpeta del aparato). */
    val carpeta: String get() = CARPETA

    /** Si este aparato tiene además carpetas propias (el PC): se leen las dos cosas. */
    val conCarpetas: Boolean get() = false

    /** La biblioteca entera si cambió; null si no cambió o el móvil no responde (se conserva la guardada). */
    suspend fun canciones(): List<Cancion>?
    /** Que la próxima vez [canciones] venga entera aunque no haya cambiado. */
    fun olvidarRevision() {}
    /** Tras guardar las canciones: listas, transiciones y versiones elegidas del móvil. */
    suspend fun despuesDeSincronizar(listas: ListasRepositorio, transiciones: TransicionesRepositorio, versiones: dev.arranque.musica.domain.VersionesRepositorio)
    suspend fun letra(c: Cancion): Letra?
    /** Las suyas cuya letra lleva esa frase; vacía si no responde o aún no sabe buscarlas. */
    suspend fun buscarEnLetras(frase: String): List<dev.arranque.musica.red.LetraHalladaRed> = emptyList()
    suspend fun analisis(c: Cancion): AnalisisCancion?
    /** Portada de una de sus canciones (por la uri del audio), o null. Bloquea: desde un hilo de fondo. */
    fun portada(uri: String, lado: Int): Bitmap?
    /**
     * Si que [portada] diera null para `uri` es definitivo (la canción no tiene portada). Si no lo es (no respondió), no
     * se recuerda como «sin portada» y se vuelve a pedir más adelante.
     */
    fun sinPortada(uri: String): Boolean = true
    /** Si la canción es suya (su audio está en el móvil). */
    fun esSuya(c: Cancion): Boolean = c.carpeta == carpeta

    companion object {
        const val CARPETA = "movil:"
        @Volatile var actual: FuenteRemota? = null
    }
}
