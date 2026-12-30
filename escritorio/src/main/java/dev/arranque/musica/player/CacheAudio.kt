package dev.arranque.musica.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import dev.arranque.musica.escritorio.motor.CacheAudio as CacheDelMotor

/** El audio de YouTube Music ya oído, como en el móvil; por dentro es la caché del motor del PC, que guarda también lo del móvil. */
object CacheAudio {
    internal const val CLAVE_YT = "yt-"
    /** La que se guardó con «Ahorro de datos». */
    internal const val LIGERA = "-ahorro"

    internal lateinit var cache: CacheDelMotor
        private set
    private val _guardadas = MutableStateFlow<Set<String>>(emptySet())
    /** Los ids de las de YouTube que están enteras. */
    val guardadas: StateFlow<Set<String>> = _guardadas

    @Synchronized
    fun iniciar(dir: File, limite: () -> Long) {
        if (::cache.isInitialized) return
        cache = CacheDelMotor(dir, limite)
        CoroutineScope(Dispatchers.Default).launch { cache.guardadas.collect { l -> _guardadas.value = l.filter { it.startsWith(CLAVE_YT) }.mapTo(HashSet()) { it.removePrefix(CLAVE_YT).removeSuffix(LIGERA) } } }
    }

    fun ocupado(): Long = if (::cache.isInitialized) cache.ocupado() else 0
    fun vaciar() { if (::cache.isInitialized) cache.vaciar() }
    fun recortar() { if (::cache.isInitialized) cache.recortar() }
}
