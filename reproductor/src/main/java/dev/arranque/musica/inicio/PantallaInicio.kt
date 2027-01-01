package dev.arranque.musica.inicio

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import dev.arranque.musica.domain.AccesoInicio
import dev.arranque.musica.domain.AccesosInicio
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.FiltroInicio
import dev.arranque.musica.domain.ListaReproduccion
import dev.arranque.musica.domain.Mix
import dev.arranque.musica.domain.Rango
import dev.arranque.musica.domain.ResumenEscucha
import dev.arranque.musica.domain.SeccionInicio
import dev.arranque.musica.presentation.Ajustes
import dev.arranque.musica.presentation.BannerRecap
import dev.arranque.musica.presentation.Iconos
import dev.arranque.musica.presentation.ReproductorViewModel
import dev.arranque.musica.presentation.conInferior
import dev.arranque.musica.presentation.esCristal
import dev.arranque.musica.presentation.esEscena
import dev.arranque.musica.presentation.esPrisma
import dev.arranque.musica.presentation.mezclar
import dev.arranque.musica.tube.Bienvenida

/** El saludo según la hora: es el título de Inicio. */
fun saludo(): String = when (java.time.LocalTime.now().hour) {
    in 0..4 -> "De madrugada"
    in 5..12 -> "Buenos días"
    in 13..20 -> "Buenas tardes"
    else -> "Buenas noches"
}

/**
 * Inicio del móvil. Lo que hay es igual en todos los estilos ([SeccionInicio]); cambian el orden y cómo se dibuja:
 * - Escena: como las apps de música, con los accesos en rejilla arriba y filas de portadas grandes.
 * - Cristal: como Apple Music, con lo destacado en tarjetas altas y los atajos en botones redondos.
 * - Prisma: una sola pieza grande con la acción principal, los accesos y las filas; las herramientas, al final.
 * - Material: expresivo, con lo que suena en grande, los mixes en carrusel y lo reciente en columnas.
 * En una ventana ancha (el PC o una tableta), lo de arriba se junta en [PortadaAnchaInicio] y las tarjetas llenan el ancho.
 */
@Composable
fun PantallaInicio(
    todas: List<Cancion>, mixes: List<Mix>, listas: List<ListaReproduccion>, resumen: ResumenEscucha, escaneando: Boolean,
    estado: EstadoReproductor, rep: ReproductorViewModel, acciones: AccionesInicio,
    alEcualizador: () -> Unit, alEstadisticas: () -> Unit, alHistorial: () -> Unit, alCarpetas: () -> Unit, alExplorar: () -> Unit, alRecap: (Rango) -> Unit,
) {
    val yt = rememberInicioDeYouTube(remember(resumen) { resumen.topArtistas.map { it.first } })
    var filtro by rememberSaveable { mutableStateOf(FiltroInicio.TODO) }
    // Sin una de las dos mitades, no hay nada que filtrar.
    val conFiltro = yt.permitido && todas.isNotEmpty()
    val f = if (conFiltro) filtro else FiltroInicio.TODO
    val ocultas = Ajustes.inicioOcultas
    fun visible(s: SeccionInicio) = s !in ocultas && f.deja(s)

    val automaticas = remember(mixes) { mixes.filter { it.clave.startsWith("auto:") } }
    val accesos = remember(automaticas, listas, resumen, todas) { AccesosInicio.elegir(automaticas, listas, resumen, todas) }
    val filas = remember(todas, mixes, listas, resumen, yt, f, ocultas, accesos) {
        val yaEstan = if (visible(SeccionInicio.ACCESOS)) accesos.mapNotNullTo(HashSet()) { (it as? AccesoInicio.DeMix)?.mix?.clave } else emptySet()
        filasInicio(InicioPropio(todas, mixes, listas, resumen), yt, acciones, rep, ::visible, yaEstan).associateBy { it.seccion }
    }
    val atajos = listOf(
        Atajo("Aleatorio", Iconos.Aleatorio) { rep.reproducir(mezclar(todas), 0) }.takeIf { todas.isNotEmpty() },
        Atajo("Historial", Iconos.Historial, alHistorial),
        Atajo("Estadísticas", Iconos.Estadisticas, alEstadisticas),
        Atajo("Ecualizador", Iconos.Ecualizador, alEcualizador),
        Atajo("Carpetas", Iconos.Carpeta, alCarpetas),
    ).filterNotNull()
    // Con la barra de abajo enseñando ya la canción, en Escena y en Prisma sería repetirla justo encima.
    val seguir = (estado.actual ?: resumen.recientes.firstOrNull())?.takeIf { visible(SeccionInicio.SEGUIR) && !((esEscena || esPrisma) && estado.actual != null) }
    val alSeguir = { if (estado.actual != null) rep.abrirReproductor(true) else rep.reproducir(resumen.recientes, 0) }
    val alReproducir = { if (estado.actual != null) rep.alternar() else rep.reproducir(resumen.recientes, 0) }
    val sonando = estado.actual != null && estado.reproduciendo
    val conAtajos = f != FiltroInicio.DESCUBRIR

    val config = LocalConfiguration.current
    val ancha = config.screenWidthDp >= 840 && config.screenHeightDp >= 560
    // Junto a lo destacado: los mixes y los accesos rápidos. Lo que no cabe baja a sus filas de siempre.
    val mixesArriba = remember(mixes, ocultas, f) { if (visible(SeccionInicio.MIXES)) mixes.filterNot { it.clave.startsWith(dev.arranque.musica.domain.Animo.PREFIJO) } else emptyList() }
    val grande = if (seguir == null) mixesArriba.firstOrNull() else null
    val losetas = remember(mixesArriba, grande, accesos, ocultas, f) {
        val rapidos = if (visible(SeccionInicio.ACCESOS)) accesos else emptyList()
        val clavesRapidas = rapidos.mapNotNullTo(HashSet()) { (it as? AccesoInicio.DeMix)?.mix?.clave }
        val todos = mixesArriba.filter { it !== grande && it.clave !in clavesRapidas }.map { AccesoInicio.DeMix(it) } + rapidos.filterNot { it is AccesoInicio.DeMix && it.mix.clave == grande?.clave }
        // Hasta seis, y que la última fila no quede coja.
        todos.take(if (todos.size == 5) 4 else 6)
    }

    val yaArriba = remember(losetas, grande) { (losetas.mapNotNull { (it as? AccesoInicio.DeMix)?.mix } + listOfNotNull(grande)).mapTo(HashSet()) { "mix-${it.clave}" } }

    // Lo de arriba puede llegar un momento después que el resto; estando al principio, la lista no se queda a mitad.
    val lista = rememberLazyListState()
    remember(accesos, filas, seguir, conFiltro) {
        Snapshot.withoutReadObservation { if (lista.firstVisibleItemIndex == 0 && lista.firstVisibleItemScrollOffset == 0) lista.requestScrollToItem(0) }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
    CompositionLocalProvider(LocalAnchoInicio provides if (ancha) maxWidth else null) {
    LazyColumn(Modifier.fillMaxSize(), state = lista, contentPadding = conInferior(PaddingValues(bottom = 24.dp))) {
        if (ancha) item(key = "filtro") { FiltroYAtajos(filtro.takeIf { conFiltro }, if (conAtajos) atajos else emptyList()) { filtro = it } }
        else if (conFiltro) item(key = "filtro") { FiltrosInicio(filtro) { filtro = it } }
        if (todas.isEmpty() && !escaneando) item(key = "bienvenida") { Bienvenida(alExplorar, alCarpetas) }

        // Lo de arriba es lo que más distingue a cada estilo; las filas de después van en el mismo orden.
        val mix = filas[SeccionInicio.MIXES]
        when {
            ancha -> {
                if (seguir != null || grande != null || losetas.isNotEmpty()) item(key = "destacado") {
                    PortadaAnchaInicio(seguir, sonando, grande, losetas, estado.actual?.let { { ProgresoActual(rep) } }, alSeguir, alReproducir, acciones)
                }
            }
            esPrisma -> {
                // Una acción principal: seguir con lo último o, si ya está en el muelle, el mix de ahora.
                if (seguir != null) item(key = "destacado") { DestacadoPrisma("Seguir escuchando", seguir.titulo, seguir.artista, seguir.uri, alSeguir, alReproducir) }
                else if (grande != null) item(key = "destacado") {
                    DestacadoPrisma("Para ti", grande.titulo, grande.subtitulo, grande.portadaUri, { acciones.abrirMix(grande) }) {
                        rep.reproducir(grande.canciones, 0, dev.arranque.musica.domain.OrigenCola(dev.arranque.musica.domain.TipoOrigen.MIX, grande.titulo))
                    }
                }
                if (visible(SeccionInicio.ACCESOS) && accesos.isNotEmpty()) item(key = "accesos") { RejillaAccesos(accesos, acciones) }
            }
            esCristal -> {
                if (seguir != null || mix != null) item(key = "destacado") {
                    DestacadoCristal(seguir, sonando, mix?.tarjetas.orEmpty(), estado.actual?.let { { ProgresoActual(rep) } }, alSeguir, alReproducir)
                }
                if (conAtajos) item(key = "atajos") { AtajosInicio(atajos) }
                if (visible(SeccionInicio.ACCESOS) && accesos.isNotEmpty()) item(key = "accesos") { RejillaAccesos(accesos, acciones) }
            }
            esEscena -> {
                if (visible(SeccionInicio.ACCESOS) && accesos.isNotEmpty()) item(key = "accesos") { RejillaAccesos(accesos, acciones) }
                if (conAtajos) item(key = "atajos") { AtajosInicio(atajos) }
                if (seguir != null) item(key = "seguir") { SeguirEscena(seguir, alSeguir) }
            }
            else -> {
                if (seguir != null) item(key = "seguir") { SeguirMaterial(seguir, sonando, estado.actual?.let { { ProgresoActual(rep) } }, alSeguir, alReproducir) }
                if (conAtajos) item(key = "atajos") { AtajosInicio(atajos) }
                if (visible(SeccionInicio.ACCESOS) && accesos.isNotEmpty()) item(key = "accesos") { RejillaAccesos(accesos, acciones) }
                if (mix != null) item(key = "mixes") { Column { TituloInicio(mix.titulo); CarruselMaterial(mix.tarjetas) } }
            }
        }
        for (s in SeccionInicio.entries) {
            if (s == SeccionInicio.MIXES && !ancha && !esEscena && !esPrisma) continue
            if (s == SeccionInicio.CIFRAS) {
                if (visible(s) && resumen.reproducciones > 0) item(key = "cifras") {
                    Column {
                        TituloInicio(s.titulo)
                        CifrasInicio(resumen, alEstadisticas)
                        // El año en música apetece cuando se acaba: en diciembre y enero.
                        if (java.time.LocalDate.now().monthValue in setOf(12, 1)) Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) { BannerRecap(alRecap) }
                    }
                }
                continue
            }
            var fila = filas[s] ?: continue
            if (s == SeccionInicio.MIXES && (ancha || esPrisma)) {
                // El que ya va en grande no se repite.
                val arriba = if (ancha) yaArriba else setOfNotNull(grande?.let { "mix-${it.clave}" })
                fila = fila.copy(tarjetas = fila.tarjetas.filterNot { it.clave in arriba })
                if (fila.tarjetas.isEmpty()) continue
            }
            item(key = "fila-${s.name}") {
                Column {
                    TituloInicio(fila.titulo)
                    if (s == SeccionInicio.RECIENTES && !ancha && !esCristal && !esEscena) ColumnasMaterial(fila.tarjetas) else FilaTarjetas(fila.tarjetas)
                }
            }
        }
        if (esPrisma && !ancha && conAtajos) item(key = "atajos") { Column { TituloInicio("Herramientas"); HerramientasPrisma(atajos) } }
    }
    }
    }
}
