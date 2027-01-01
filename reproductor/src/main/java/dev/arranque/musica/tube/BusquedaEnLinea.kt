package dev.arranque.musica.tube

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import dev.arranque.musica.presentation.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.AlbumEnLinea
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.ResultadosEnLinea
import dev.arranque.musica.domain.RedNoPermitida
import dev.arranque.musica.enlinea.YouTubeMusic
import dev.arranque.musica.presentation.FilaCancion
import dev.arranque.musica.presentation.Paleta
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Estado de la búsqueda en YouTube Music para lo que se ha escrito. */
sealed interface BusquedaEnLinea {
    /** Nada que buscar (menos de dos letras). */
    data object Inactiva : BusquedaEnLinea
    data object Cargando : BusquedaEnLinea
    /** `canciones`, ya ordenadas (las de tus artistas primero); `resultados`, todo (resultado principal, artistas, discos). */
    data class Lista(val canciones: List<Cancion>, val resultados: ResultadosEnLinea = ResultadosEnLinea(canciones)) : BusquedaEnLinea
    data object Fallo : BusquedaEnLinea
    /** «Solo con Wi-Fi» y la red es de datos móviles: no se busca. */
    data object SinRed : BusquedaEnLinea
}

/**
 * Las últimas búsquedas hechas mientras la app está abierta (como mucho 20, de menos de diez minutos): al volver a
 * Explorar o escribir otra vez lo mismo no se piden de nuevo. Los fallos no se guardan, así «Reintentar» sí pide.
 */
private object BusquedasHechas {
    private const val MAX = 20
    private const val VIGENCIA_MS = 10 * 60_000L
    private class Hecha(val resultados: ResultadosEnLinea, val cuando: Long)
    private val guardadas = object : LinkedHashMap<String, Hecha>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Hecha>?) = size > MAX
    }

    private fun clave(q: String) = q.trim().lowercase()

    @Synchronized
    fun guardada(q: String): ResultadosEnLinea? {
        val h = guardadas[clave(q)] ?: return null
        if (System.currentTimeMillis() - h.cuando > VIGENCIA_MS) { guardadas.remove(clave(q)); return null }
        return h.resultados
    }

    @Synchronized
    fun guardar(q: String, r: ResultadosEnLinea) { guardadas[clave(q)] = Hecha(r, System.currentTimeMillis()) }
}

/** Lo de los artistas que sigues va primero (los de modo fan, antes aún); se ordena al enseñarlo, por si sigues a otro. */
private fun comoLista(r: ResultadosEnLinea): BusquedaEnLinea.Lista {
    val canciones = dev.arranque.musica.domain.Seguidos.priorizar(r.canciones, ArtistasSeguidos.lista.value)
    return BusquedaEnLinea.Lista(canciones, r.copy(canciones = canciones))
}

/** Busca en YouTube Music medio segundo después de la última letra; `reintento` vuelve a pedirlo tras un fallo. */
@Composable
fun rememberBusquedaEnLinea(consulta: String, reintento: Int = 0): BusquedaEnLinea {
    val permitido = rememberYouTubePermitido()
    // Si ya se buscó, sale desde el primer fotograma: volver atrás desde un artista o un disco no enseña la rueda.
    val hecha = remember { if (permitido) BusquedasHechas.guardada(consulta)?.let(::comoLista) else null }
    val estado by produceState<BusquedaEnLinea>(hecha ?: BusquedaEnLinea.Inactiva, consulta, reintento, permitido) {
        val q = consulta.trim()
        if (q.length < 2) {
            value = BusquedaEnLinea.Inactiva
            return@produceState
        }
        if (!permitido) {
            value = BusquedaEnLinea.SinRed
            return@produceState
        }
        BusquedasHechas.guardada(q)?.let {
            value = comoLista(it)
            return@produceState
        }
        delay(500)
        value = BusquedaEnLinea.Cargando
        value = try {
            val r = withContext(Dispatchers.IO) { YouTubeMusic.buscar(q) }
            BusquedasHechas.guardar(q, r)
            comoLista(r)
        } catch (e: CancellationException) {
            throw e
        } catch (_: RedNoPermitida) {
            BusquedaEnLinea.SinRed
        } catch (_: Exception) {
            BusquedaEnLinea.Fallo
        }
    }
    return estado
}

/** Sugerencias de YouTube Music para lo escrito, un cuarto de segundo después de la última letra; vacías si fallan. */
@Composable
fun rememberSugerencias(texto: String, activas: Boolean): List<String> {
    val permitido = rememberYouTubePermitido()
    val lista by produceState(emptyList<String>(), texto, activas, permitido) {
        val q = texto.trim()
        if (!activas || !permitido || q.length < 2) {
            value = emptyList()
            return@produceState
        }
        delay(250)
        value = try {
            withContext(Dispatchers.IO) { YouTubeMusic.sugerencias(q) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }
    return lista
}

/**
 * Canciones de YouTube Music de una búsqueda. `resumen`: en «Todo» solo las primeras. Al pulsar una canción suena la
 * lista de resultados desde ella; `alMenu` abre sus acciones (cola, artista, compartir). `cabecera`: el rótulo «En
 * YouTube Music», que sobra en Explorar.
 */
fun LazyListScope.resultadosEnLinea(
    estado: BusquedaEnLinea,
    resumen: Boolean,
    actual: String?,
    reproducir: (List<Cancion>, Int) -> Unit,
    reintentar: () -> Unit,
    alMenu: ((Cancion) -> Unit)? = null,
    cabecera: Boolean = true,
    /** Con estos dos (Explorar), también el resultado principal, artistas y discos encima de las canciones. */
    abrirArtista: ((String) -> Unit)? = null,
    abrirDisco: ((AlbumEnLinea) -> Unit)? = null,
) {
    if (estado == BusquedaEnLinea.Inactiva) return
    val canciones = (estado as? BusquedaEnLinea.Lista)?.canciones.orEmpty()
    if (cabecera) item(key = "cab-youtube") {
        Text(
            if (estado is BusquedaEnLinea.Lista) "EN YOUTUBE MUSIC (${canciones.size})" else "EN YOUTUBE MUSIC",
            Modifier.padding(horizontal = 16.dp, vertical = 6.dp), color = Paleta.TextoSec, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        )
    }
    when (estado) {
        BusquedaEnLinea.Cargando -> item(key = "yt-cargando") {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.Center) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            }
        }
        BusquedaEnLinea.Fallo -> item(key = "yt-fallo") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("No se pudo buscar en YouTube Music. ¿Hay conexión?", Modifier.weight(1f), color = Paleta.TextoSec, fontSize = 14.sp)
                Spacer(Modifier.width(8.dp))
                TextButton(reintentar) { Text("Reintentar") }
            }
        }
        is BusquedaEnLinea.Lista -> {
            if (!resumen && abrirArtista != null && abrirDisco != null) resultadosCompletos(estado.resultados, reproducir, abrirArtista, abrirDisco)
            val r = estado.resultados
            if (canciones.isEmpty() && r.principal == null && r.artistas.isEmpty() && r.albumes.isEmpty()) item(key = "yt-vacio") {
                Text("Nada en YouTube Music.", Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = Paleta.TextoSec, fontSize = 14.sp)
            }
            itemsIndexed(canciones.take(if (resumen) 6 else canciones.size), key = { _, c -> "yt-" + c.id }, contentType = { _, _ -> "cancion-yt" }) { i, c ->
                FilaCancion(c, CopiasLocales.suena(c, actual), { reproducir(canciones, i) }, alMenu?.let { { it(c) } })
            }
        }
        BusquedaEnLinea.SinRed -> item(key = "yt-sin-red") {
            Text(
                "Sin Wi-Fi: «Solo con Wi-Fi» está activado, así que no se busca en YouTube Music con datos móviles.",
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = Paleta.TextoSec, fontSize = 14.sp,
            )
        }
        BusquedaEnLinea.Inactiva -> Unit
    }
}
