package dev.arranque.musica.escritorio.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.GeneroEnLinea
import dev.arranque.musica.domain.ListaEnLinea
import dev.arranque.musica.escritorio.Contenedor
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Las pantallas de la zona central. */
sealed interface Pantalla {
    data object Inicio : Pantalla
    data object Explorar : Pantalla
    data object Biblioteca : Pantalla
    data object Ajustes : Pantalla
    data object Historial : Pantalla
    data object Estadisticas : Pantalla
    data object Ecualizador : Pantalla
    data object Favoritas : Pantalla
    data class Artista(val nombre: String) : Pantalla
    data class Disco(val id: String) : Pantalla
    data class ListaYouTube(val lista: ListaEnLinea) : Pantalla
    data class Genero(val genero: GeneroEnLinea) : Pantalla
    data class ListaPropia(val id: Long) : Pantalla
    data class ListaMovil(val id: Long) : Pantalla
    data class Radio(val artista: String) : Pantalla
    /** Un álbum o artista de los archivos, un mix…: canciones que ya se tienen. */
    class Coleccion(val tipo: String, val titulo: String, val subtitulo: String, val canciones: List<Cancion>, val artista: String? = null) : Pantalla
}

enum class Panel { COLA, LETRA, APARATOS }

/** Dónde está la interfaz: la pila de pantallas, el panel de la derecha y el reproductor grande. */
class Navegador {
    private val pila = mutableStateListOf<Pantalla>(Pantalla.Inicio)
    private val adelante = mutableStateListOf<Pantalla>()
    val actual: Pantalla get() = pila.last()
    val puedeAtras get() = pila.size > 1
    val puedeAdelante get() = adelante.isNotEmpty()

    var panel by mutableStateOf<Panel?>(null)
    var reproductor by mutableStateOf(false)
    var pantallaCompleta by mutableStateOf(false)
    /** Lo que se busca en Explorar; sobrevive al ir y volver. */
    var consulta by mutableStateOf("")
    /** Cambia para pedir el foco del buscador (Ctrl+F). */
    var pedirBuscar by mutableStateOf(0)
    /** Canciones para las que se elige lista en la ventana «Añadir a una lista». */
    var paraLista by mutableStateOf<List<Cancion>?>(null)
    /** Hay un campo de texto con el foco: los atajos de una tecla no actúan. */
    var escribiendo = false
    var nuevaLista by mutableStateOf(false)
    var pestanaBiblioteca by mutableStateOf(0)

    fun ir(p: Pantalla) {
        reproductor = false; pantallaCompleta = false
        if (p == actual) return
        pila += p; adelante.clear()
        if (pila.size > 60) pila.removeAt(0)
    }
    fun atras(): Boolean {
        if (reproductor) { reproductor = false; pantallaCompleta = false; return true }
        if (pila.size <= 1) return false
        adelante += pila.removeAt(pila.lastIndex)
        return true
    }
    fun alante() { if (adelante.isNotEmpty()) pila += adelante.removeAt(adelante.lastIndex) }
    fun alternar(p: Panel) { panel = if (panel == p) null else p }
    fun buscar() { ir(Pantalla.Explorar); pedirBuscar++ }
}

val LocalApp = staticCompositionLocalOf<Contenedor> { error("Sin app") }
val LocalNav = staticCompositionLocalOf<Navegador> { error("Sin navegador") }

/** Lanza algo que no debe perderse si la pantalla se cierra a la mitad (guardar una favorita, por ejemplo). */
fun kotlinx.coroutines.CoroutineScope.launchSeguro(f: suspend () -> Unit) {
    launch { withContext(NonCancellable) { f() } }
}

fun kotlinx.coroutines.CoroutineScope.launchDirecto(f: suspend () -> Unit) { launch { f() } }
