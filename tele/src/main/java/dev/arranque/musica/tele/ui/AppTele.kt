package dev.arranque.musica.tele.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.player.MotorMusica
import dev.arranque.musica.tele.red.BuscadorMoviles
import dev.arranque.musica.tele.red.Movil
import kotlinx.coroutines.delay

/** Las secciones del rail lateral. */
enum class Seccion(val titulo: String) { BIBLIOTECA("Biblioteca"), EXPLORAR("Explorar"), SONANDO("Reproduciendo"), AJUSTES("Ajustes") }

/** Pantallas de detalle, una encima de otra: «atrás» quita la de arriba. */
sealed interface Detalle {
    data class Album(val nombre: String) : Detalle
    data class Artista(val nombre: String) : Detalle
    data class Lista(val id: Long, val nombre: String) : Detalle
}

/** Lo que las pantallas necesitan para reproducir y navegar. */
class Navegacion(
    val motor: MotorMusica,
    val reproducir: (List<Cancion>, Int) -> Unit,
    val abrir: (Detalle) -> Unit,
    val irA: (Seccion) -> Unit,
)

@Composable
fun AppTele(motor: MotorMusica) {
    val ctx = LocalContext.current
    var seccion by rememberSaveable { mutableStateOf(Seccion.BIBLIOTECA) }
    val pila = remember { mutableStateListOf<Detalle>() }
    val estado by motor.estado.collectAsState()

    // Busca el móvil por NSD mientras la app está abierta (para emparejar y por si cambia de IP).
    val buscador = remember { BuscadorMoviles(ctx) }
    DisposableEffect(buscador) { buscador.empezar(); onDispose { buscador.parar() } }
    val vistos by buscador.vistos.collectAsState()
    LaunchedEffect(vistos) { Movil.relocalizar(vistos) }
    // Sincroniza al abrir y cada pocos minutos: lo que cambie en el móvil aparece solo.
    LaunchedEffect(Unit) { while (true) { Movil.sincronizar(); delay(180_000) } }

    val nav = remember(motor) {
        Navegacion(
            motor = motor,
            reproducir = { l, i -> if (l.isNotEmpty()) { motor.reproducir(l, i); seccion = Seccion.SONANDO; pila.clear() } },
            abrir = { pila.add(it) },
            irA = { seccion = it; pila.clear() },
        )
    }
    BackHandler(enabled = pila.isNotEmpty()) { pila.removeAt(pila.lastIndex) }
    BackHandler(enabled = pila.isEmpty() && seccion != Seccion.BIBLIOTECA) { seccion = Seccion.BIBLIOTECA }

    Row(Modifier.fillMaxSize().background(ColoresTele.Fondo)) {
        Column(
            Modifier.fillMaxHeight().width(220.dp).background(ColoresTele.Superficie).padding(vertical = 28.dp, horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Ignis Tube", Modifier.padding(start = 12.dp, bottom = 18.dp), color = ColoresTele.Primario, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            ItemRail(IconosTele.Biblioteca, Seccion.BIBLIOTECA.titulo, seccion == Seccion.BIBLIOTECA) { nav.irA(Seccion.BIBLIOTECA) }
            ItemRail(IconosTele.Explorar, Seccion.EXPLORAR.titulo, seccion == Seccion.EXPLORAR) { nav.irA(Seccion.EXPLORAR) }
            ItemRail(IconosTele.Nota, Seccion.SONANDO.titulo, seccion == Seccion.SONANDO) { nav.irA(Seccion.SONANDO) }
            ItemRail(Icons.Filled.Settings, Seccion.AJUSTES.titulo, seccion == Seccion.AJUSTES) { nav.irA(Seccion.AJUSTES) }
            Spacer(Modifier.weight(1f))
            // Lo que suena, siempre a la vista: pulsarlo abre el reproductor.
            estado.actual?.let { c ->
                Column(Modifier.fillMaxWidth().enfocable { nav.irA(Seccion.SONANDO) }.padding(10.dp)) {
                    PortadaTele(c, 64.dp, RoundedCornerShape(8.dp), lado = 200)
                    Spacer(Modifier.height(8.dp))
                    Text(c.titulo, color = ColoresTele.Texto, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(c.artista, color = ColoresTele.TextoSec, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight()) {
            val detalle = pila.lastOrNull()
            when {
                detalle != null -> PantallaDetalle(detalle, nav)
                seccion == Seccion.BIBLIOTECA -> PantallaBiblioteca(nav)
                seccion == Seccion.EXPLORAR -> PantallaExplorarTele(nav)
                seccion == Seccion.SONANDO -> PantallaReproduciendo(nav)
                else -> PantallaAjustesTele(nav)
            }
        }
    }
}

@Composable
private fun ItemRail(icono: ImageVector, titulo: String, elegido: Boolean, alPulsar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().enfocable(RoundedCornerShape(50), if (elegido) ColoresTele.Primario.copy(alpha = 0.25f) else androidx.compose.ui.graphics.Color.Transparent, alPulsar)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icono, null, Modifier.size(24.dp), tint = if (elegido) ColoresTele.Primario else ColoresTele.TextoSec)
        Spacer(Modifier.width(14.dp))
        Text(titulo, color = if (elegido) ColoresTele.Texto else ColoresTele.TextoSec, fontSize = 18.sp, fontWeight = if (elegido) FontWeight.Bold else FontWeight.Normal)
    }
}
