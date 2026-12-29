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
        biblioteca.conflate().map(::VersionesLocales).flowOn(Dispatchers.Default).collect { indice = it }
    }

    fun suena(c: Cancion, actual: String?): Boolean = indice.suena(c, actual)
}
