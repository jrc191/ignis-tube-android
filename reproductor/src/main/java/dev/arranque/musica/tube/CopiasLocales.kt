package dev.arranque.musica.tube

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.VersionesLocales
import dev.arranque.musica.player.FuentesEnLinea
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/**
 * Qué canciones de YouTube Music ya tienes en la biblioteca. Lo consultan el reproductor (suena tu archivo) y las listas
 * (dicen cuáles tienes y marcan la que suena); se rehace solo al cambiar la biblioteca.
 */
object CopiasLocales {
    var indice by mutableStateOf(VersionesLocales())
        private set

    suspend fun seguir(biblioteca: Flow<List<Cancion>>) {
        FuentesEnLinea.copiaLocal = { indice.de(it) }
        biblioteca.conflate().map { VersionesLocales(it) }.flowOn(Dispatchers.Default).collect { indice = it.con(indice.elegidas) }
    }

    /** Lo corregido a mano. */
    suspend fun seguirElegidas(elegidas: Flow<Map<String, String?>>) = elegidas.collect { indice = indice.con(it) }

    /** Lo recién elegido vale ya, sin esperar a la base. */
    fun poner(elegidas: Map<String, String?>) { indice = indice.con(elegidas) }

    fun suena(c: Cancion, actual: String?): Boolean = indice.suena(c, actual)
}
