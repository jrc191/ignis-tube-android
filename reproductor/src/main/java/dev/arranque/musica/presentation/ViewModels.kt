package dev.arranque.musica.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.arranque.musica.domain.OrigenCola
import dev.arranque.musica.domain.OrigenElegido
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.arranque.musica.data.BaseMusica
import dev.arranque.musica.data.LrcLib
import dev.arranque.musica.data.RepositorioSqlite
import dev.arranque.musica.domain.BibliotecaRepositorio
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.Decision
import dev.arranque.musica.domain.Descubridor
import dev.arranque.musica.domain.Sugerencia
import dev.arranque.musica.domain.DetectorDuplicados
import dev.arranque.musica.domain.GrupoDuplicados
import dev.arranque.musica.domain.BuscarLetraEnLinea
import dev.arranque.musica.domain.CargarLetra
import dev.arranque.musica.domain.EstadisticasRepositorio
import dev.arranque.musica.domain.EstadoReproductor
import dev.arranque.musica.domain.GeneradorMixes
import dev.arranque.musica.domain.Mix
import dev.arranque.musica.domain.ResumenEscucha
import dev.arranque.musica.domain.GuardarLetraPropia
import dev.arranque.musica.domain.GestionarListas
import dev.arranque.musica.domain.Letra
import dev.arranque.musica.domain.ListaReproduccion
import dev.arranque.musica.domain.ListasRepositorio
import dev.arranque.musica.domain.Repetir
import dev.arranque.musica.domain.ReproducirCanciones
import dev.arranque.musica.domain.ReproductorControl
import dev.arranque.musica.domain.SincronizarBiblioteca
import dev.arranque.musica.player.MotorMusica
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Composición manual de dependencias (sin framework): el dominio solo ve interfaces. */
class ContenedorMusica private constructor(private val contexto: Context) {
    internal val repo = RepositorioSqlite(contexto, BaseMusica(contexto))
    val biblioteca: BibliotecaRepositorio = repo
    val listas: ListasRepositorio = repo
    private val ambito = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)
    /** El reproductor de este aparato. */
    val motor: MotorMusica = MotorMusica.obtener(contexto)
    /** El que usan las pantallas. Ignis Tube: si se escucha en otro aparato (la tele, el PC, el móvil), enseña y maneja el de allí. */
    val reproductor = dev.arranque.musica.red.ReproductorConectado(motor, dev.arranque.musica.tube.Aparatos, ambito)
    val sincronizar = SincronizarBiblioteca(biblioteca)
    val cargarLetra = CargarLetra(biblioteca)
    val buscarLetraEnLinea = BuscarLetraEnLinea(biblioteca, dev.arranque.musica.data.LetrasEnCadena(listOf(LrcLib(), dev.arranque.musica.data.NetEase(), dev.arranque.musica.data.LyricsOvh())))
    val guardarLetra = GuardarLetraPropia(biblioteca)
    private val buscandoLetras = kotlinx.coroutines.sync.Mutex()

    /**
     * La letra guardada o, si se buscan solas, la que haya en línea (una vez por canción): la mezcla la necesita antes de que
     * suene la canción, y así ya está al llegar a ella.
     */
    suspend fun letraLista(c: Cancion): dev.arranque.musica.domain.Letra? {
        cargarLetra(c)?.let { return it }
        if (!Ajustes.letraAutomatica) return null
        return buscandoLetras.withLock {
            cargarLetra(c) ?: run {
                if (biblioteca.letraYaBuscada(c.id)) return@withLock null
                val hay = try { buscarLetraEnLinea(c) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { return@withLock null }
                biblioteca.marcarLetraBuscada(c.id)
                if (hay) cargarLetra(c) else null
            }
        }
    }
    /** Las listas y favoritas, las mismas en todos los aparatos. */
    val sincronia = dev.arranque.musica.compartir.SincroniaListas(contexto, repo, ambito)
    /** En el PC, la misma música que en el móvil, copiada en los dos. */
    val copia = dev.arranque.musica.compartir.CopiaBiblioteca(contexto, repo, ambito)
    val reproducir = ReproducirCanciones(reproductor)
    val gestionarListas = GestionarListas(listas)
    val estadisticas: EstadisticasRepositorio = repo
    val analisis: dev.arranque.musica.domain.AnalisisRepositorio = repo
    val transiciones: dev.arranque.musica.domain.TransicionesRepositorio = repo
    val versiones: dev.arranque.musica.domain.VersionesRepositorio = repo
    val reglas: dev.arranque.musica.domain.ReglasRepositorio = repo
    val ordenarParaMezclar = dev.arranque.musica.domain.OrdenarParaMezclar(motor, analisis)
    /** Una tanda de análisis ahora (si la batería no está baja), tras añadir canciones. */
    fun analizarNuevas() = dev.arranque.musica.trabajo.AnalisisBiblioteca.analizarNuevas(contexto)
    val mezclas: dev.arranque.musica.domain.MezclasRepositorio = repo
    val descartes: dev.arranque.musica.domain.DescartesRepositorio = repo
    val mezclaDeLista = dev.arranque.musica.domain.MezclaDeLista(mezclas, analisis)

    /** Ondas por bandas ya calculadas para el editor de transiciones (por canción y tramo): decodificar cuesta un par de segundos. */
    private val ondas = android.util.LruCache<String, dev.arranque.musica.domain.FormaDeOnda.Bandas>(24)
    /** Las que se están calculando: si el editor pide una que ya se prepara por adelantado, espera a esa. */
    private val ondasEnCurso = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Deferred<dev.arranque.musica.domain.FormaDeOnda.Bandas?>>()

    private fun claveOnda(c: Cancion, desdeMs: Long, duracionMs: Long, porSegundo: Int) = "${c.id}_${desdeMs}_${duracionMs}_$porSegundo"

    /** La onda si ya está en memoria; null si no (sin leer ni decodificar nada). */
    fun ondaEnMemoria(c: Cancion, desdeMs: Long, duracionMs: Long, porSegundo: Int): dev.arranque.musica.domain.FormaDeOnda.Bandas? =
        ondas.get(claveOnda(c, desdeMs, duracionMs, porSegundo))

    /**
     * Onda por bandas (graves, medios, agudos) de un tramo de la canción, con `porSegundo` trozos por segundo; null si
     * el formato no se puede decodificar fuera del reproductor (APE, WavPack, DSD). Se guarda también en el móvil
     * ([dev.arranque.musica.data.CacheOndas]): la segunda vez sale al momento, aunque se haya cerrado la app.
     */
    suspend fun ondaPorBandas(c: Cancion, desdeMs: Long, duracionMs: Long, porSegundo: Int): dev.arranque.musica.domain.FormaDeOnda.Bandas? {
        val clave = claveOnda(c, desdeMs, duracionMs, porSegundo)
        ondas.get(clave)?.let { return it }
        // En el ámbito del contenedor: si se sale del editor a medias, se termina igual y queda guardada. Empieza solo
        // si nadie la estaba calculando ya.
        val nueva = ambito.async(kotlinx.coroutines.Dispatchers.IO, start = kotlinx.coroutines.CoroutineStart.LAZY) {
            try {
                dev.arranque.musica.data.CacheOndas.leer(contexto, clave) ?: run {
                    val t0 = android.os.SystemClock.elapsedRealtime()
                    val barras = (duracionMs * porSegundo / 1000L).toInt().coerceAtLeast(1)
                    dev.arranque.musica.data.DecodificadorAudio.decodificar(contexto, android.net.Uri.parse(c.uri), desdeMs, duracionMs)
                        ?.let { dev.arranque.musica.domain.FormaDeOnda.bandas(it.muestras, it.fs, barras) }
                        ?.also {
                            dev.arranque.musica.data.Tiempos.anotar("onda «${c.titulo}» ${duracionMs / 1000} s (${c.formato})", t0)
                            dev.arranque.musica.data.CacheOndas.guardar(contexto, clave, it)
                        }
                }?.also { ondas.put(clave, it) }
            } finally {
                ondasEnCurso.remove(clave)
            }
        }
        val tarea = ondasEnCurso.putIfAbsent(clave, nueva)?.also { nueva.cancel() } ?: nueva.also { it.start() }
        return tarea.await()
    }

    init {
        motor.registro = repo
        motor.analisis = repo
        motor.transiciones = repo
        motor.letras = ::letraLista
        // Lo que suena (cola, mini reproductor, notificación) refleja siempre las etiquetas actuales de la biblioteca.
        // Tras poner la cola guardada, para que también ella se ponga al día.
        motor.conLaCola { ambito.launch { kotlinx.coroutines.flow.combine(biblioteca.canciones, repo.lasGemelas) { l, g -> l to g }.collect { (l, g) -> dev.arranque.musica.tube.Aparatos.biblioteca = l.associateBy(Cancion::id) + g; motor.actualizarCanciones(l) } } }
        // Ignis Tube: de las canciones de YouTube que ya están en la biblioteca suena tu archivo.
        ambito.launch { dev.arranque.musica.tube.CopiasLocales.seguir(biblioteca.canciones) }
        ambito.launch { dev.arranque.musica.tube.CopiasLocales.seguirElegidas(versiones.elegidas) }
        // Ignis Tube: las de YouTube que suenan se guardan (sin salir en la biblioteca) para que cuenten en las
        // estadísticas: más escuchados, recientes y las radios de Inicio.
        ambito.launch {
            reproductor.estado.map { it.actual }.distinctUntilChanged { a, b -> a?.id == b?.id }.collect { c ->
                if (c != null && c.origen == dev.arranque.musica.domain.Origen.YOUTUBE) repo.guardarEnLinea(listOf(c))
            }
        }
    }

    companion object {
        @Volatile private var instancia: ContenedorMusica? = null
        /** El contenedor si la app ya lo creó (las tareas en segundo plano no deben crearlo: arrancaría el reproductor). */
        fun existente(): ContenedorMusica? = instancia
        fun obtener(contexto: Context): ContenedorMusica =
            instancia ?: synchronized(this) { instancia ?: ContenedorMusica(contexto.applicationContext).also { instancia = it } }

        fun fabrica(contexto: Context): ViewModelProvider.Factory {
            val c = obtener(contexto)
            return viewModelFactory {
                initializer { BibliotecaViewModel(c) }
                initializer { ReproductorViewModel(c) }
            }
        }
    }
}

enum class Orden(val etiqueta: String) { NOMBRE("Título"), ARTISTA("Artista"), ALBUM("Álbum"), DURACION("Duración"), RECIENTES("Recientes") }
enum class FiltroFormato { TODOS, SIN_PERDIDA, CON_PERDIDA, DSD }

fun FiltroFormato.admite(c: Cancion) = when (this) {
    FiltroFormato.TODOS -> true
    FiltroFormato.SIN_PERDIDA -> c.sinPerdida
    FiltroFormato.CON_PERDIDA -> !c.sinPerdida
    FiltroFormato.DSD -> c.esDsd
}

data class Aviso(val texto: String)

/** De dónde salen las canciones de las listas por reglas, y lo que se sabe de cada una. */
class MateriaReglas(val canciones: List<Cancion>, val escuchas: Map<String, dev.arranque.musica.domain.Escucha>, val favoritas: Set<String>) {
    fun rellenar(l: dev.arranque.musica.domain.ListaPorReglas): List<Cancion> = l.canciones(canciones, escuchas, favoritas, System.currentTimeMillis(), java.time.LocalDate.now().toEpochDay())
}

/** Una lista por reglas y sus canciones; `mix` es la misma, para la ficha y la mezcla, que son las de los mixes. */
class ListaRellena(val lista: dev.arranque.musica.domain.ListaPorReglas, canciones: List<Cancion>) {
    val mix = Mix(lista.clave, lista.nombre, lista.resumen, canciones)
}

/** Biblioteca, carpetas y listas de reproducción. */
class BibliotecaViewModel(private val c: ContenedorMusica) : ViewModel() {
    // Ignis Tube TV: sin el móvil conectado, lo suyo no carga (ni audio ni portadas), así que no se enseña: ni sus
    // canciones (ni los mixes y álbumes que salen de ellas) ni sus listas. Vuelve solo en cuanto conecta.
    private val movilAlAlcance = dev.arranque.musica.tele.Tele.estado.map { dev.arranque.musica.tele.Tele.movilAlAlcance(it) }.distinctUntilChanged()
    val canciones: StateFlow<List<Cancion>> = combine(c.biblioteca.canciones, movilAlAlcance) { lista, alAlcance ->
        if (alAlcance) lista else lista.filterNot { it.carpeta == dev.arranque.musica.data.FuenteRemota.CARPETA }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val carpetas: StateFlow<List<String>> = c.biblioteca.carpetas.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val listas: StateFlow<List<ListaReproduccion>> = combine(c.listas.listas, movilAlAlcance) { l, alAlcance ->
        if (alAlcance) l else dev.arranque.musica.tele.Tele.listasDelMovil().let { delMovil -> l.filterNot { it.id in delMovil } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val escaneando: StateFlow<Boolean> = c.biblioteca.escaneando
    val ignorarCortas: StateFlow<Boolean> = c.biblioteca.ignorarCortas
    val ultimoEscaneo: StateFlow<Long> = c.biblioteca.ultimoEscaneo
    val resumen: StateFlow<ResumenEscucha> = c.estadisticas.resumen.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ResumenEscucha())

    /** Historial por días compartido por los mixes, el recap y las estadísticas ampliadas. */
    private val historial = c.estadisticas.historial.shareIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 1)
    // Con las de YouTube Music, que no son de la biblioteca: sin ellas, lo escuchado de YouTube no salía.
    private val porId = c.estadisticas.escuchables.map { l -> l.associateBy { it.id } }.flowOn(kotlinx.coroutines.Dispatchers.Default)
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 1)

    private val gustos = combine(historial, porId, c.biblioteca.favoritos, dev.arranque.musica.tube.ArtistasSeguidos.lista) { filas, ids, favs, seguidos ->
        dev.arranque.musica.domain.GustosMusicales.calcular(filas, ids, favs, seguidos, java.time.LocalDate.now().toEpochDay())
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).shareIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 1)
    /** Los artistas que más escuchas últimamente (y los que sigues), para pedir a YouTube la música de los mixes; null hasta saberlo. */
    val artistasDeMixes: StateFlow<List<String>?> = gustos.map { it.topArtistas.take(dev.arranque.musica.tube.MixesEnLinea.MAX_ENTORNO) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val deYouTube = porId.map { ids -> ids.values.filter { it.origen == dev.arranque.musica.domain.Origen.YOUTUBE } }.distinctUntilChanged()
    private val automaticos = combine(canciones, deYouTube, c.estadisticas.escuchas, c.biblioteca.favoritos) { lista, yt, esc, favs ->
        dev.arranque.musica.domain.ListasAutomaticas.generar(
            lista, esc, favs, java.time.LocalTime.now().hour, System.currentTimeMillis(), java.time.LocalDate.now().toEpochDay(), yt,
        )
    }
    private val generados = combine(canciones, deYouTube, gustos, dev.arranque.musica.tube.MixesEnLinea.catalogo) { lista, yt, g, catalogo ->
        GeneradorMixes.generar(lista + yt, java.time.LocalDate.now().toEpochDay(), g, c.analisis.todosGuardados(), catalogo)
    }
    /** Los mixes de Inicio, según lo que más escuchas; salen igual durante todo el día. */
    val mixes: StateFlow<List<Mix>> = combine(generados, automaticos) { base, autos ->
        // «Tu mix» y los de tus artistas primero, luego las listas que se arman con lo que escuchas y los demás.
        val (delante, detras) = base.partition { it.clave == "todo" || it.clave.startsWith("artista:") }
        delante + autos + detras
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    /** Solo las listas automáticas (favoritas, más escuchadas…), para mostrarlas en Listas. */
    val automaticas: StateFlow<List<Mix>> = mixes.map { l -> l.filter { it.clave.startsWith("auto:") } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Con qué se rellenan las listas por reglas: tu biblioteca, lo que ha sonado de YouTube Music y cuánto escuchas cada una. */
    val materiaReglas: StateFlow<MateriaReglas?> = combine(canciones, deYouTube, c.estadisticas.escuchas, c.biblioteca.favoritos) { lista, yt, esc, favs ->
        MateriaReglas(lista + yt, esc, favs)
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Las listas por reglas, con sus canciones de ahora. */
    val porReglas: StateFlow<List<ListaRellena>> = combine(c.reglas.porReglas, materiaReglas) { l, m -> if (m == null) emptyList() else l.map { ListaRellena(it, m.rellenar(it)) } }
        .flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun guardarReglas(l: dev.arranque.musica.domain.ListaPorReglas) = viewModelScope.launch { c.reglas.guardarReglas(l) }
    fun borrarReglas(l: dev.arranque.musica.domain.ListaPorReglas) = viewModelScope.launch { c.reglas.borrarReglas(l.id) }

    /** Canciones repetidas (misma canción bajada de varios artistas, formatos distintos...). Solo se calcula con la pantalla abierta. */
    val duplicados: StateFlow<List<GrupoDuplicados>> = canciones.map { DetectorDuplicados.detectar(it) }
        .flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val ocultas: StateFlow<Int> = c.biblioteca.cantidadOcultas.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val favoritos: StateFlow<Set<String>> = c.biblioteca.favoritos.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())
    fun alternarFavorito(id: String) = viewModelScope.launch { c.biblioteca.alternarFavorito(id) }
    /** Estadísticas del periodo elegido (la pantalla de estadísticas). */
    val periodo = MutableStateFlow(dev.arranque.musica.domain.Periodo.TODO)
    @OptIn(ExperimentalCoroutinesApi::class)
    val resumenPeriodo: StateFlow<ResumenEscucha> = periodo.flatMapLatest { c.estadisticas.resumenDe(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ResumenEscucha())

    /** Estadísticas ampliadas (géneros, horas, meses…) del periodo elegido en Estadísticas. */
    val recapPeriodo: StateFlow<dev.arranque.musica.domain.Recap?> = combine(historial, porId, periodo) { f, ids, p ->
        val hoy = java.time.LocalDate.now()
        val rango = if (p == dev.arranque.musica.domain.Periodo.TODO)
            dev.arranque.musica.domain.Rango(f.minOfOrNull { it.dia } ?: hoy.toEpochDay(), hoy.toEpochDay(), "Todo el tiempo")
        else dev.arranque.musica.domain.Rango.ultimosDias(p.dias, hoy)
        dev.arranque.musica.domain.CalculadoraRecap.calcular(f, ids, rango)
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** El historial de escucha agrupado por días («Hoy», «Ayer», «Esta semana»…), para la pantalla Historial. */
    val historialAgrupado: StateFlow<List<dev.arranque.musica.domain.GrupoHistorial>> = combine(historial, porId) { f, ids ->
        dev.arranque.musica.domain.HistorialPorDias.agrupar(f, ids)
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Tramo de «Tu año en música» (o de un mes) que se está viendo en formato historias. */
    val rangoRecap = MutableStateFlow(dev.arranque.musica.domain.Rango.anio(java.time.LocalDate.now().year))
    val recap: StateFlow<dev.arranque.musica.domain.Recap?> = combine(historial, porId, rangoRecap) { f, ids, r ->
        dev.arranque.musica.domain.CalculadoraRecap.calcular(f, ids, r)
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val aviso = MutableStateFlow<Aviso?>(null)
    val busqueda = MutableStateFlow("")
    val orden = MutableStateFlow(Orden.NOMBRE)
    val filtro = MutableStateFlow(FiltroFormato.TODOS)
    /** Carpetas que la última sincronización no pudo leer (se conserva lo guardado). */
    val noDisponibles = MutableStateFlow<Set<String>>(emptySet())

    /**
     * La búsqueda que se aplica: espera a que se deje de escribir un momento (150 ms) para no filtrar la biblioteca
     * entera con cada letra. Al borrarla se aplica al instante. El campo de texto sigue usando `busqueda`.
     */
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    val busquedaAplicada: StateFlow<String> = busqueda.debounce { if (it.isBlank()) 0L else 150L }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    /** Las que tienen lo escrito en su letra guardada. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val enLetras: StateFlow<List<dev.arranque.musica.domain.LetraEncontrada>> = busquedaAplicada
        .flatMapLatest { q -> if (q.isBlank()) kotlinx.coroutines.flow.flowOf(emptyList()) else c.biblioteca.buscarEnLetras(q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(1_000), emptyList())

    /**
     * Canciones tras aplicar búsqueda, filtro de formato y orden. Se calcula fuera del hilo principal, y los órdenes
     * por texto comparan sin mayúsculas sin crear una cadena nueva en cada comparación.
     */
    val filtradas: StateFlow<List<Cancion>> = combine(canciones, busquedaAplicada, orden, filtro) { lista, q, o, f ->
        val t = q.trim()
        val base = lista.filter { f.admite(it) && (t.isEmpty() || it.titulo.contains(t, true) || it.artista.contains(t, true) || it.album.contains(t, true)) }
        when (o) {
            Orden.NOMBRE -> base
            Orden.RECIENTES -> base.sortedByDescending { it.anadida }
            Orden.ARTISTA -> base.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { c: Cancion -> c.artista }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.album }.thenBy { it.pista })
            Orden.ALBUM -> base.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { c: Cancion -> c.album }.thenBy { it.pista })
            Orden.DURACION -> base.sortedByDescending { it.duracionMs }
        }
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun cancionesDeLista(id: Long): Flow<List<Cancion>> = c.listas.cancionesDe(id)
    fun listasDeCancion(id: String): Flow<Set<Long>> = c.listas.listasDe(id)

    fun sincronizar() {
        viewModelScope.launch {
            try {
                val r = c.sincronizar()
                noDisponibles.value = r.filter { !it.carpetaDisponible }.map { it.carpeta }.toSet()
                val nuevas = r.sumOf { it.nuevas }
                val quitadas = r.sumOf { it.quitadas }
                // Las nuevas (o cambiadas) se analizan ya, sin esperar a cargar: así «Mezclar» no tiene que esperar.
                if (nuevas > 0 && Ajustes.analisisAlCargar) c.analizarNuevas()
                val partes = buildList {
                    if (nuevas > 0) add("$nuevas nuevas")
                    if (quitadas > 0) add("$quitadas quitadas")
                }
                if (partes.isNotEmpty()) aviso.value = Aviso(partes.joinToString(" · "))
            } catch (e: Exception) {
                aviso.value = Aviso("No se pudo sincronizar la biblioteca")
            }
        }
    }

    fun anadirCarpeta(uri: String) = viewModelScope.launch { c.biblioteca.anadirCarpeta(uri); sincronizar() }
    fun quitarCarpeta(uri: String) = viewModelScope.launch { c.biblioteca.quitarCarpeta(uri) }
    fun ignorarCortas(activo: Boolean) = c.biblioteca.fijarIgnorarCortas(activo)
    /** Canciones ya analizadas para mezclar (tempo, tonalidad y final del sonido). */
    val analizadas = MutableStateFlow(0)
    fun contarAnalizadas() = viewModelScope.launch { analizadas.value = c.analisis.cuantasAnalizadas() }
    fun crearLista(nombre: String, alCrear: (Long) -> Unit = {}) = viewModelScope.launch { c.gestionarListas.crear(nombre)?.let(alCrear) }
    fun renombrarLista(id: Long, nombre: String) = viewModelScope.launch { c.gestionarListas.renombrar(id, nombre) }
    fun editarLista(id: Long, nombre: String, descripcion: String) = viewModelScope.launch { c.gestionarListas.editar(id, nombre, descripcion) }
    fun fijarPortadaLista(id: Long, imagenUri: String?) = viewModelScope.launch { c.gestionarListas.fijarPortada(id, imagenUri) }
    fun fijarPortadaDeCancion(id: Long, cancionId: String?) = viewModelScope.launch { c.gestionarListas.fijarPortadaCancion(id, cancionId) }
    /** Añade varias canciones de golpe a una lista (las que ya estaban se ignoran). */
    fun anadirCancionesALista(listaId: Long, ids: List<String>) = viewModelScope.launch {
        for (id in ids) c.gestionarListas.fijarPertenencia(id, emptySet(), setOf(listaId))
        aviso.value = Aviso(if (ids.size == 1) "1 canción añadida a la lista" else "${ids.size} canciones añadidas a la lista")
    }
    fun eliminarLista(id: Long) = viewModelScope.launch { c.gestionarListas.eliminar(id) }
    fun fijarListas(cancionId: String, actuales: Set<Long>, deseadas: Set<Long>) =
        viewModelScope.launch { c.gestionarListas.fijarPertenencia(cancionId, actuales, deseadas) }
    /** Añade varias canciones a las listas indicadas, sin quitarlas de otras. */
    fun anadirVariasAListas(ids: List<String>, listas: Set<Long>) = viewModelScope.launch {
        for (id in ids) c.gestionarListas.fijarPertenencia(id, emptySet(), listas)
    }
    fun quitarDeLista(listaId: Long, cancionId: String) = viewModelScope.launch { c.gestionarListas.quitar(listaId, cancionId) }
    fun moverEnLista(listaId: Long, desde: Int, hasta: Int) = viewModelScope.launch { c.gestionarListas.mover(listaId, desde, hasta) }
    fun descartarAviso() { aviso.value = null }
    /** Corrige título, artista o álbum de varias canciones a la vez (solo en la app, el archivo no se toca). */
    fun editarEtiquetas(ids: List<String>, titulo: String?, artista: String?, album: String?) = viewModelScope.launch {
        c.biblioteca.guardarEtiquetas(ids, titulo, artista, album)
        aviso.value = Aviso(if (ids.size == 1) "Etiquetas guardadas" else "Etiquetas de ${ids.size} canciones guardadas")
    }
    fun restaurarEtiquetas(ids: List<String>) = viewModelScope.launch {
        c.biblioteca.restaurarEtiquetas(ids)
        aviso.value = Aviso("Etiquetas originales restauradas")
    }
    fun exportarCopia(uri: String) = viewModelScope.launch {
        aviso.value = Aviso(if (c.biblioteca.exportarCopia(uri)) "Copia de seguridad guardada" else "No se pudo guardar la copia")
    }
    fun importarCopia(uri: String) = viewModelScope.launch { aviso.value = Aviso(c.biblioteca.importarCopia(uri)) }
    fun exportarM3u(listaId: Long, uri: String) = viewModelScope.launch {
        aviso.value = Aviso(if (c.biblioteca.exportarM3u(listaId, uri)) "Lista exportada" else "No se pudo exportar la lista")
    }
    fun importarM3u(uri: String, nombre: String) = viewModelScope.launch { aviso.value = Aviso(c.biblioteca.importarM3u(uri, nombre)) }
    fun ocultarCopias(ids: List<String>) = viewModelScope.launch {
        c.biblioteca.ocultar(ids)
        aviso.value = Aviso("${ids.size} ${if (ids.size == 1) "copia oculta" else "copias ocultas"}")
    }
    fun restaurarOcultas() = viewModelScope.launch { aviso.value = Aviso("${c.biblioteca.restaurarOcultas()} canciones restauradas") }
    fun borrarCopias(ids: List<String>) = viewModelScope.launch {
        val n = c.biblioteca.eliminarArchivos(ids)
        aviso.value = Aviso(
            when {
                n == ids.size -> "$n ${if (n == 1) "archivo borrado" else "archivos borrados"}"
                n == 0 -> "No se pudo borrar: añade de nuevo la carpeta para dar permiso de escritura"
                else -> "$n de ${ids.size} archivos borrados; el resto no se pudo"
            },
        )
    }
    fun borrarEstadisticas() = viewModelScope.launch { c.estadisticas.borrar() }
    /** Crea una lista nueva con esas canciones (p. ej. «Top 2026» desde el recap) y avisa. */
    fun crearListaCon(nombre: String, canciones: List<Cancion>) = viewModelScope.launch {
        val id = c.gestionarListas.crear(nombre) ?: return@launch
        for (cancion in canciones) c.listas.anadir(id, cancion.id)
        aviso.value = Aviso("Lista «$nombre» creada con ${canciones.size} canciones")
    }
    fun forzarAnalisis() = viewModelScope.launch { c.biblioteca.forzarAnalisis(); sincronizar() }
    fun limpiarFaltantes() = viewModelScope.launch {
        val n = c.biblioteca.limpiarFaltantes()
        aviso.value = Aviso(if (n == 0) "No hay archivos faltantes" else "$n canciones quitadas")
    }
    fun limpiarBiblioteca() = viewModelScope.launch { c.biblioteca.limpiarBiblioteca(); aviso.value = Aviso("Biblioteca vaciada") }

    // ---------- Descubrir: llenar una lista deslizando tarjetas ----------

    /**
     * Lo que enseña «Descubrir»: la tarjeta de arriba (`actual`, null si ya no queda nada que sugerir) y la de detrás.
     * `cargando` mientras se prepara la primera.
     */
    data class EstadoDescubrir(
        val listaId: Long,
        val actual: Sugerencia? = null,
        val detras: Sugerencia? = null,
        val anadidas: Int = 0,
        val hayDeshacer: Boolean = false,
        /** Cuántas hay descartadas para esta lista (de antes y de ahora): se ofrece olvidarlas cuando no queda nada. */
        val descartadas: Int = 0,
        val cargando: Boolean = true,
    )

    val descubrir = MutableStateFlow<EstadoDescubrir?>(null)
    private var descubridor: Descubridor? = null
    private var semillaDescubrir: String? = null
    /** Añadidas antes de olvidar los descartes (el recomendador empieza de nuevo, el contador no). */
    private var anadidasAntes = 0
    private val turnoDescubrir = kotlinx.coroutines.sync.Mutex()
    private var trozo: kotlinx.coroutines.Job? = null

    /**
     * Abre «Descubrir» para la lista. `semillaId`: la canción recién añadida desde «Añadir a listas», que marca por
     * dónde empezar.
     */
    fun abrirDescubrir(listaId: Long, semillaId: String?) {
        if (descubrir.value?.listaId == listaId && descubridor != null) { sonarActual(); return }
        descubrir.value = EstadoDescubrir(listaId)
        semillaDescubrir = semillaId
        anadidasAntes = 0
        prepararDescubrir(listaId)
    }

    private fun prepararDescubrir(listaId: Long) = viewModelScope.launch {
        turnoDescubrir.withLock {
            try {
                val t0 = android.os.SystemClock.elapsedRealtime()
                // La biblioteca ya está cargada en pantalla: no hace falta volver a leerla.
                val todas = canciones.value.ifEmpty { c.biblioteca.canciones.first() }
                val enLista = c.listas.cancionesDe(listaId).first()
                val descartadas = c.descartes.descartadas(listaId)
                val analisis = c.analisis.todosGuardados()
                val escuchas = c.estadisticas.escuchas.first().mapValues { it.value.veces }
                val semilla = semillaDescubrir?.let { id -> todas.firstOrNull { it.id == id } }
                val (d, actual, detras) = withContext(Dispatchers.Default) {
                    val nuevo = Descubridor(todas, enLista, descartadas, analisis, escuchas, semilla)
                    val a = nuevo.siguiente()
                    Triple(nuevo, a, a?.let { nuevo.siguiente(setOf(it.cancion.id)) })
                }
                dev.arranque.musica.data.Tiempos.anotar("preparar Descubrir (${todas.size} canciones)", t0)
                if (descubrir.value?.listaId != listaId) return@withLock
                descubridor = d
                descubrir.value = EstadoDescubrir(listaId, actual, detras, anadidasAntes, false, descartadas.size, cargando = false)
                sonarActual()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                descubrir.value = EstadoDescubrir(listaId, cargando = false)
            }
        }
    }

    /** Derecha: a la lista; izquierda: descartada para esta lista; arriba: saltada (vuelve más tarde). */
    fun decidirDescubrir(decision: Decision) = viewModelScope.launch {
        turnoDescubrir.withLock {
            val e = descubrir.value ?: return@withLock
            val d = descubridor ?: return@withLock
            val s = e.actual ?: return@withLock
            d.decidir(s, decision)
            // La de detrás pasa delante al momento; la nueva de detrás se elige ya con esta decisión en cuenta.
            descubrir.value = e.copy(
                actual = e.detras, detras = null, anadidas = anadidasAntes + d.anadidas, hayDeshacer = true,
                descartadas = e.descartadas + if (decision == Decision.DESCARTADA) 1 else 0,
            )
            sonarActual()
            when (decision) {
                Decision.ANADIDA -> c.listas.anadir(e.listaId, s.cancion.id)
                Decision.DESCARTADA -> c.descartes.descartar(e.listaId, s.cancion.id)
                Decision.SALTADA -> Unit
            }
            val actual = descubrir.value?.actual ?: withContext(Dispatchers.Default) { d.siguiente() }
            val detras = actual?.let { a -> withContext(Dispatchers.Default) { d.siguiente(setOf(a.cancion.id)) } }
            val cambio = descubrir.value?.actual?.cancion?.id != actual?.cancion?.id
            descubrir.value = descubrir.value?.copy(actual = actual, detras = detras)
            if (cambio) sonarActual() else detras?.let(::precalcular)
        }
    }

    /** Vuelve a la tarjeta anterior y deshace lo que se hizo con ella (la quita de la lista o la recupera). */
    fun deshacerDescubrir() = viewModelScope.launch {
        turnoDescubrir.withLock {
            val e = descubrir.value ?: return@withLock
            val d = descubridor ?: return@withLock
            val (s, decision) = d.deshacer() ?: return@withLock
            when (decision) {
                Decision.ANADIDA -> c.listas.quitar(e.listaId, s.cancion.id)
                Decision.DESCARTADA -> c.descartes.recuperar(e.listaId, s.cancion.id)
                Decision.SALTADA -> Unit
            }
            descubrir.value = e.copy(
                actual = s, detras = e.actual ?: e.detras, anadidas = anadidasAntes + d.anadidas, hayDeshacer = d.hayDeshacer,
                descartadas = e.descartadas - if (decision == Decision.DESCARTADA) 1 else 0,
            )
            sonarActual()
        }
    }

    /** Vuelven a salir las descartadas de esta lista (cuando ya no queda nada que sugerir). */
    fun olvidarDescartes() = viewModelScope.launch {
        val e = descubrir.value ?: return@launch
        c.descartes.olvidarDescartes(e.listaId)
        anadidasAntes = e.anadidas
        descubridor = null
        descubrir.value = EstadoDescubrir(e.listaId, anadidas = anadidasAntes)
        prepararDescubrir(e.listaId)
    }

    /**
     * Suena el estribillo de la tarjeta de arriba. Lo de la tarjeta anterior se calla al momento. Si el estribillo aún
     * no está buscado (el análisis en segundo plano lo deja hecho), se espera un poco y, si no, desde un tercio de la
     * canción. El de la de detrás se va buscando para que la siguiente suene al momento.
     */
    private fun sonarActual() {
        trozo?.cancel()
        c.reproductor.pausarFragmento(true)
        val e = descubrir.value ?: return
        val s = e.actual ?: return
        trozo = viewModelScope.launch {
            val desde = try {
                kotlinx.coroutines.withTimeoutOrNull(ESPERA_ESTRIBILLO_MS) { c.analisis.estribillo(s.cancion) }
            } catch (x: kotlinx.coroutines.CancellationException) { throw x } catch (_: Exception) { null }
                ?: if (s.cancion.duracionMs > 60_000) s.cancion.duracionMs * 3 / 10 else 0L
            c.reproductor.escucharFragmento(s.cancion, desde)
        }
        e.detras?.let(::precalcular)
    }

    /** Busca ya el estribillo de la tarjeta de detrás. Va aparte de `trozo`: aunque se pase de tarjeta, sigue y se guarda. */
    private fun precalcular(s: Sugerencia) {
        viewModelScope.launch { try { c.analisis.estribillo(s.cancion) } catch (x: kotlinx.coroutines.CancellationException) { throw x } catch (_: Exception) {} }
    }

    private companion object {
        /** Lo que se espera a que se encuentre un estribillo antes de empezar desde un tercio de la canción. */
        const val ESPERA_ESTRIBILLO_MS = 800L
    }

    /** Tocar la tarjeta: para o sigue el trozo que suena (también al salir de la app y volver). */
    fun pausarDescubrir(pausa: Boolean) = c.reproductor.pausarFragmento(pausa)

    /** Al salir de «Descubrir»: se calla el trozo y sigue lo que sonaba antes, si sonaba algo. */
    fun cerrarDescubrir() {
        trozo?.cancel()
        descubridor = null
        descubrir.value = null
        c.reproductor.detenerPreescucha()
    }

}


/** Reproducción, letra, ecualizador y temporizador. */
@OptIn(ExperimentalCoroutinesApi::class)
class ReproductorViewModel(private val c: ContenedorMusica) : ViewModel() {
    val estado = c.reproductor.estado
    /** El estado sin la posición, que cambia cuatro veces por segundo: para pantallas que no la pintan. */
    val estadoSinPosicion: StateFlow<EstadoReproductor> = estado.map { it.copy(posicionMs = 0) }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), estado.value.copy(posicionMs = 0))
    /** Solo la posición: la leen la barra de progreso, la letra y el mini reproductor, sin redibujar el resto de la pantalla. */
    val posicion: StateFlow<Long> = estado.map { it.posicionMs }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), estado.value.posicionMs)
    /** Dirección de la canción que suena (para sacar el color de su portada). */
    val uriActual: StateFlow<String?> = estado.map { it.actual?.uri }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), estado.value.actual?.uri)
    /** Id de la canción que suena; solo emite al cambiar de canción. */
    val actualId: StateFlow<String?> = estado.map { it.actual?.id }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), estado.value.actual?.id)
    /** Solo cambia al pausar o reanudar (las listas lo usan para las barritas de audio sin redibujarse con la posición). */
    val reproduciendo: StateFlow<Boolean> = estado.map { it.reproduciendo }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), estado.value.reproduciendo)
    val audio = c.reproductor.audio
    val favoritos: StateFlow<Set<String>> = c.biblioteca.favoritos.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())
    fun alternarFavorito(id: String) = viewModelScope.launch { c.biblioteca.alternarFavorito(id) }
    fun fijarVelocidad(v: Float) = c.reproductor.fijarVelocidad(v)
    fun marcarBucle() = c.reproductor.marcarBucle()
    fun quitarBucle() = c.reproductor.quitarBucle()
    fun cambiarAudio(cambio: (dev.arranque.musica.domain.AjustesAudio) -> dev.arranque.musica.domain.AjustesAudio) = c.reproductor.actualizarAudio(cambio)

    private val recargaLetra = MutableStateFlow(0)

    /** Letra de la canción que suena (se recarga sola al cambiar de canción o al guardar una nueva). */
    val letra: StateFlow<Letra?> = combine(estado.map { it.actual }.distinctUntilChanged { a, b -> a?.id == b?.id }, recargaLetra) { c, _ -> c }
        .flatMapLatest { cancion -> if (cancion == null) flowOf<Letra?>(null) else kotlinx.coroutines.flow.flow<Letra?> { emit(c.cargarLetra(cancion)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Estado de la búsqueda de letra en línea: null = nada, texto = mensaje para mostrar. */
    val buscandoLetra = MutableStateFlow(false)
    val mensajeLetra = MutableStateFlow<String?>(null)

    /** Id de la canción cuya búsqueda automática no encontró letra (para ofrecer «buscar de nuevo» o hacerlo a mano). */
    val sinLetraAuto = MutableStateFlow<String?>(null)

    /** Busca y guarda la letra. true = encontrada, false = no existe en el servicio, null = sin conexión o error. */
    private suspend fun intentarLetra(cancion: dev.arranque.musica.domain.Cancion): Boolean? {
        buscandoLetra.value = true
        return try {
            val ok = c.buscarLetraEnLinea(cancion)
            c.biblioteca.marcarLetraBuscada(cancion.id)
            if (ok) { sinLetraAuto.value = null; recargaLetra.update { it + 1 } }
            ok
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } finally {
            buscandoLetra.value = false
        }
    }

    init {
        // La primera vez que suena una canción sin letra, se busca sola; si no está, la pantalla ofrece reintentar o hacerlo a mano.
        viewModelScope.launch {
            estado.map { it.actual }.distinctUntilChanged { a, b -> a?.id == b?.id }.collectLatest { cancion ->
                if (cancion == null || !Ajustes.letraAutomatica) return@collectLatest
                if (c.cargarLetra(cancion) != null) return@collectLatest
                if (c.biblioteca.letraYaBuscada(cancion.id)) { sinLetraAuto.value = cancion.id; return@collectLatest }
                sinLetraAuto.value = null
                if (intentarLetra(cancion) == false) sinLetraAuto.value = cancion.id
            }
        }
    }

    fun buscarLetraEnLinea() {
        val cancion = estado.value.actual ?: return
        if (buscandoLetra.value) return
        viewModelScope.launch {
            mensajeLetra.value = when (intentarLetra(cancion)) {
                true -> null
                false -> "No se encontró la letra de esta canción"
                null -> "No se pudo buscar: comprueba tu conexión"
            }
        }
    }

    fun guardarLetra(texto: String) {
        val cancion = estado.value.actual ?: return
        viewModelScope.launch { c.guardarLetra(cancion, texto); recargaLetra.update { it + 1 } }
    }

    fun descartarMensajeLetra() { mensajeLetra.value = null }
    fun fijarSalida(id: Int?) = c.reproductor.fijarSalida(id)

    /** Desfase de la letra en ms (positivo = la letra va antes). */
    val desfaseMs = MutableStateFlow(0L)
    fun ajustarDesfase(deltaMs: Long) = desfaseMs.update { (it + deltaMs).coerceIn(-10_000, 10_000) }

    private val _mostrarReproductor = MutableStateFlow(false)
    val mostrarReproductor: StateFlow<Boolean> = _mostrarReproductor
    fun abrirReproductor(abrir: Boolean) = _mostrarReproductor.update { abrir }

    /** Lo último que se puso a sonar desde una lista, un mix o un disco: el reproductor dice de dónde sale. */
    var origenElegido by mutableStateOf<OrigenElegido?>(null)
        private set

    /** El de la cola que se puede recuperar. */
    private var origenAnterior: OrigenElegido? = null
    /** La cola que se puede recuperar tras poner otra o limpiarla. */
    val colaAnterior = c.reproductor.colaAnterior
    private val _avisosCola = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 1)
    /** Se perdió de vista una cola que se puede recuperar: se avisa con «Deshacer». */
    val avisosCola: kotlinx.coroutines.flow.SharedFlow<String> = _avisosCola

    /** Hace algo que cambia la cola; si deja una que recuperar, apunta de dónde salía y avisa si se había preparado a mano. */
    private inline fun cambiandoCola(aviso: String, siempre: Boolean = false, hacer: () -> Unit) {
        val antes = colaAnterior.value
        val origen = origenElegido
        esperaCola?.cancel()
        hacer()
        // En el móvil ya ha cambiado; el motor del PC lo hace en su hilo, un momento después.
        esperaCola = viewModelScope.launch(kotlinx.coroutines.Dispatchers.Main.immediate) {
            val ahora = kotlinx.coroutines.withTimeoutOrNull(1_500) { colaAnterior.first { it !== antes } } ?: return@launch
            origenAnterior = origen
            if (siempre || ahora.tocada) _avisosCola.tryEmit(aviso)
        }
    }
    private var esperaCola: kotlinx.coroutines.Job? = null

    fun recuperarCola() {
        val vuelve = colaAnterior.value ?: return
        if (vuelve.canciones[vuelve.indice].id != estado.value.actual?.id) desfaseMs.value = 0
        esperaCola?.cancel()
        c.reproductor.recuperarCola()
        origenElegido = origenAnterior.also { origenAnterior = origenElegido }
    }

    fun reproducir(pedidas: List<Cancion>, pulsada: Int, origen: OrigenCola? = null) =
        cambiandoCola("Cola sustituida") { poner(pedidas, pulsada, origen) }

    /** Sigue con la cola de la última vez; si no la hay, `sinCola`. Espera a que esté puesta, si la app acaba de abrirse. */
    fun seguirEscuchando(sinCola: () -> Unit) = c.motor.conLaCola {
        viewModelScope.launch {
            // En el PC la cola se pone en el hilo del motor, un momento después.
            val e = kotlinx.coroutines.withTimeoutOrNull(1_000) { c.reproductor.estado.first { it.cola.isNotEmpty() } }
            if (e == null) sinCola() else if (!e.reproduciendo) c.reproductor.alternar()
        }
    }

    /** Como [reproducir], pero entrando en `ms` (un segundo antes, para no cortar el principio del verso). */
    fun reproducirDesde(pedidas: List<Cancion>, pulsada: Int, ms: Long) {
        reproducir(pedidas, pulsada)
        c.reproductor.buscar((ms - 1_000).coerceAtLeast(0))
    }

    private fun poner(pedidas: List<Cancion>, pulsada: Int, origen: OrigenCola? = null) {
        // Con tus copias ya puestas: así también valen para «Reproduciendo desde…» y para lo que se manda a la tele.
        val (lista, indice) = conCopias(pedidas, pulsada)
        origenElegido = origen?.let { OrigenElegido(it, lista) }
        // Van las pedidas: el motor de donde suene (este u otro aparato) pone sus copias y recuerda cuáles eran de YouTube.
        desfaseMs.value = 0; c.reproducir(pedidas, pulsada)
    }
    private fun conCopias(lista: List<Cancion>, indice: Int) =
        dev.arranque.musica.domain.VersionesLocales.cambiar(lista, indice, dev.arranque.musica.player.FuentesEnLinea::preferirLocal)

    /** La de YouTube Music de la que se puede elegir versión: ella misma, o la que se pidió si suena tu archivo en su lugar. */
    fun enLineaDe(c: Cancion): Cancion? = if (c.origen == dev.arranque.musica.domain.Origen.YOUTUBE) c else this.c.reproductor.enLineaDe(c.id)

    /** Corrige a mano qué suena al pedir `enLinea`, también en la cola de ahora. */
    fun elegirVersion(enLinea: Cancion, eleccion: EleccionVersion) {
        val copias = dev.arranque.musica.tube.CopiasLocales
        val antes = copias.indice.elegidas
        val id = (eleccion as? EleccionVersion.Archivo)?.cancion?.id
        copias.poner(if (eleccion == EleccionVersion.Automatica) antes - enLinea.id else antes + (enLinea.id to id))
        // Elegido a propósito: se vuelve a probar aunque antes no se pudiera abrir.
        if (id != null) dev.arranque.musica.player.FuentesEnLinea.fallidas -= id
        c.reproductor.cambiarVersion(enLinea.id)
        viewModelScope.launch { if (eleccion == EleccionVersion.Automatica) c.versiones.olvidarEleccion(enLinea.id) else c.versiones.elegir(enLinea.id, id) }
    }

    fun alCola(cancion: Cancion, tras: Boolean) = c.reproductor.anadirALaCola(cancion, tras)
    fun quitarDeCola(i: Int) = c.reproductor.quitarDeCola(i)
    fun insertarEnCola(i: Int, cancion: Cancion) = c.reproductor.insertarEnCola(i, cancion)
    fun moverEnCola(desde: Int, hasta: Int) = c.reproductor.moverEnCola(desde, hasta)
    fun limpiarCola() = cambiandoCola("Cola vaciada", siempre = true) { c.reproductor.limpiarCola() }

    // ---------- Varias colas ----------

    /** Apunta en la cola activa lo que tiene ahora el reproductor (canciones, la que suena y por dónde va). */
    private fun guardarColaActual() {
        if (c.reproductor.otro != null) return   // lo que se ve es la cola de otro aparato
        val e = estado.value
        // Con la app recién abierta el reproductor está vacío: no se borra lo que tenía guardado.
        if (e.cola.isNotEmpty()) Colas.cambiar(Colas.estado.guardarActual(e.cola, e.indice, e.posicionMs))
    }

    /** Guarda la cola que suena y empieza otra con estas canciones. */
    fun reproducirEnColaNueva(lista: List<Cancion>, indice: Int) {
        if (lista.isEmpty() || !Colas.estado.caben) return
        guardarColaActual()
        Colas.cambiar(Colas.estado.nueva())
        poner(lista, indice)
        c.reproductor.olvidarColaAnterior()   // la de antes está guardada como otra cola
    }

    /** Cola nueva que empieza con la canción que suena, sin cortarla: a partir de ahí se le añade lo que se quiera. */
    fun colaNuevaDesdeActual() {
        val e = estado.value
        val actual = e.actual ?: return
        if (!Colas.estado.caben) return
        val pos = e.posicionMs
        guardarColaActual()
        Colas.cambiar(Colas.estado.nueva())
        poner(listOf(actual), 0)
        c.reproductor.olvidarColaAnterior()
        buscar(pos)
    }

    /** Guarda la cola que suena y pone a sonar la elegida donde se quedó. */
    fun cambiarACola(id: Long) {
        val v = Colas.estado
        if (id == v.activa || v.colas.none { it.id == id }) return
        guardarColaActual()
        val destino = Colas.estado.activar(id)
        Colas.cambiar(destino)
        viewModelScope.launch {
            // Con las de YouTube Music que ya sonaron: las colas guardadas por versiones anteriores solo tienen su id.
            val biblioteca = c.estadisticas.escuchables.first().associateBy { it.id }
            val (canciones, i) = dev.arranque.musica.domain.VariasColas.resolver(destino.actual, biblioteca)
            if (canciones.isEmpty()) { c.reproductor.limpiarCola(); c.reproductor.olvidarColaAnterior(); return@launch }
            poner(canciones, i)
            c.reproductor.olvidarColaAnterior()
            if (canciones[i].id == destino.actual.ids.getOrNull(destino.actual.indice)) buscar(destino.actual.posicionMs)
        }
    }

    /** Borra una cola; si era la que suena, pasa a la de al lado. */
    fun borrarCola(id: Long) {
        val v = Colas.estado
        if (v.colas.size <= 1) return
        if (id == v.activa) {
            val siguiente = v.borrar(id).activa
            cambiarACola(siguiente)
        }
        Colas.cambiar(Colas.estado.borrar(id))
    }

    fun renombrarCola(id: Long, nombre: String) = Colas.cambiar(Colas.estado.renombrar(id, nombre))

    /** «Ordenar para mezclar»: progreso (hechas, total) mientras analiza; null si no está en marcha. */
    val ordenando = MutableStateFlow<Pair<Int, Int>?>(null)
    /** Tempo y tonalidad ya conocidos de canciones de la cola (se ven junto a cada una). */
    val analisisCola = MutableStateFlow<Map<String, dev.arranque.musica.domain.AnalisisCancion>>(emptyMap())
    val mensajeCola = MutableStateFlow<String?>(null)

    fun ordenarParaMezclar() {
        if (ordenando.value != null) return
        val e = estado.value
        if (c.reproductor.otro != null) { mensajeCola.value = "Solo se puede ordenar en el aparato donde suena"; return }
        if (e.cola.size - e.indice - 1 < 2) { mensajeCola.value = "Hacen falta al menos dos canciones después de la que suena"; return }
        mensajeCola.value = null
        ordenando.value = 0 to 0
        viewModelScope.launch {
            try {
                val r = c.ordenarParaMezclar { hechas, total -> ordenando.value = hechas to total }
                analisisCola.update { it + r.datos }
                val sinDatos = r.canciones - r.conDatos
                mensajeCola.value = when {
                    r.conDatos == 0 -> "No se pudo analizar ninguna (AIFF, APE, WavPack o DSD no se pueden): el orden apenas cambia"
                    sinDatos > 0 -> "Ordenadas para mezclar ($sinDatos sin analizar)"
                    else -> "Ordenadas para mezclar"
                }
            } catch (_: Exception) {
                mensajeCola.value = "No se pudo ordenar la cola"
            } finally {
                ordenando.value = null
            }
        }
    }

    /** Transición guardada para la pareja que se está editando (null = la de Ajustes). */
    val transicionEditada = MutableStateFlow<dev.arranque.musica.domain.Transicion?>(null)
    fun cargarTransicion(deId: String, aId: String) = viewModelScope.launch {
        transicionEditada.value = null
        transicionEditada.value = c.transiciones.entre(deId, aId)
    }
    /** Guarda la transición de una canción a otra (null vuelve a la automática); el motor la usa en la próxima mezcla. */
    fun guardarTransicion(deId: String, aId: String, t: dev.arranque.musica.domain.Transicion?) = viewModelScope.launch {
        c.transiciones.guardar(deId, aId, t)
        transicionEditada.value = t
        c.reproductor.recargarTransiciones()
    }

    /** Lee lo ya analizado de la cola (sin analizar nada nuevo), para enseñar tempo y tonalidad. */
    fun cargarAnalisisCola() = viewModelScope.launch {
        val conocidos = analisisCola.value
        val leidos = estado.value.cola.take(500).map { it.id }.distinct().filter { it !in conocidos }
            .mapNotNull { id -> c.analisis.guardado(id)?.let { id to it } }
        if (leidos.isNotEmpty()) analisisCola.update { it + leidos }
    }

    // ---------- Mezcla de las listas y editor de mezcla ----------

    /** Lo que ve el editor de mezcla: el orden, lo analizado de cada canción y las transiciones elegidas por pareja. */
    data class EstadoEditorMezcla(
        /** De [dev.arranque.musica.domain.ClaveMezcla]: una lista propia o un mix automático. */
        val clave: String,
        val orden: List<Cancion>,
        val analisis: Map<String, dev.arranque.musica.domain.AnalisisCancion>,
        val transiciones: Map<Pair<String, String>, dev.arranque.musica.domain.Transicion>,
    )

    /** Preparando la mezcla de una lista: progreso (hechas, total) mientras analiza la primera vez; null si no. */
    val preparandoMezcla = MutableStateFlow<Pair<Int, Int>?>(null)
    val editorMezcla = MutableStateFlow<EstadoEditorMezcla?>(null)
    val mensajeMezcla = MutableStateFlow<String?>(null)
    val preescucha = c.reproductor.preescucha

    /** «Reproducir mezclada»: la mezcla guardada de la lista (la primera vez se calcula y se guarda), sin aleatorio. */
    fun reproducirMezclada(clave: String, canciones: List<Cancion>) {
        if (preparandoMezcla.value != null || canciones.isEmpty()) return
        preparandoMezcla.value = 0 to 0
        viewModelScope.launch {
            try {
                val orden = c.mezclaDeLista(clave, conCopias(canciones, 0).first) { h, t -> preparandoMezcla.value = h to t }
                c.reproductor.aleatorio(false)
                cambiandoCola("Cola sustituida") { c.reproductor.reproducir(orden, 0) }
                c.reproductor.fijarMezclaAutomatica(true)
            } catch (_: Exception) {
                mensajeMezcla.value = "No se pudo preparar la mezcla"
            } finally {
                preparandoMezcla.value = null
            }
        }
    }

    /** Carga el editor con la mezcla al día de la lista; `rehacer` la vuelve a ordenar entera por tonalidad y tempo. */
    fun abrirEditorMezcla(clave: String, canciones: List<Cancion>, rehacer: Boolean = false) {
        if (canciones.size < 2) { editorMezcla.value = EstadoEditorMezcla(clave, canciones, emptyMap(), emptyMap()); return }
        preparandoMezcla.value = 0 to 0
        viewModelScope.launch {
            try {
                val orden = c.mezclaDeLista(clave, canciones, rehacer) { h, t -> preparandoMezcla.value = h to t }
                val analisis = orden.mapNotNull { s -> c.analisis.guardado(s.id)?.let { s.id to it } }.toMap()
                editorMezcla.value = EstadoEditorMezcla(clave, orden, analisis, c.transiciones.todas())
                if (rehacer) mensajeMezcla.value = "Reordenada por tonalidad y tempo"
            } catch (_: Exception) {
                mensajeMezcla.value = "No se pudo preparar la mezcla"
            } finally {
                preparandoMezcla.value = null
            }
        }
    }

    /** Mueve una canción en la mezcla (arrastrando en el editor) y lo guarda. */
    fun moverEnMezcla(desde: Int, hasta: Int) {
        val e = editorMezcla.value ?: return
        if (desde !in e.orden.indices || hasta !in e.orden.indices || desde == hasta) return
        val orden = e.orden.toMutableList().apply { add(hasta, removeAt(desde)) }
        editorMezcla.value = e.copy(orden = orden)
        viewModelScope.launch { c.mezclas.guardarMezcla(e.clave, orden.map { it.id }) }
    }

    /** Guarda la transición de una pareja desde el editor (null = automática); vale cada vez que suenen seguidas. */
    fun guardarTransicionMezcla(deId: String, aId: String, t: dev.arranque.musica.domain.Transicion?) {
        editorMezcla.update { e -> e?.copy(transiciones = if (t == null) e.transiciones - (deId to aId) else e.transiciones + ((deId to aId) to t)) }
        viewModelScope.launch {
            c.transiciones.guardar(deId, aId, t)
            c.reproductor.recargarTransiciones()
        }
    }

    suspend fun ondaPorBandas(cancion: Cancion, desdeMs: Long, duracionMs: Long, porSegundo: Int) = c.ondaPorBandas(cancion, desdeMs, duracionMs, porSegundo)
    /** La onda si ya está en memoria (para pintarla en el primer fotograma, sin esperar); null si no. */
    fun ondaYaHecha(cancion: Cancion, desdeMs: Long, duracionMs: Long, porSegundo: Int) = c.ondaEnMemoria(cancion, desdeMs, duracionMs, porSegundo)
    suspend fun transicionEntre(deId: String, aId: String) = c.transiciones.entre(deId, aId)
    suspend fun analisisDe(id: String) = c.analisis.guardado(id)
    /** Cuándo se canta en una canción, por su letra sincronizada; null si no se sabe. */
    suspend fun vocesDe(cancion: Cancion): dev.arranque.musica.domain.Voces? = dev.arranque.musica.domain.Voces.de(c.letraLista(cancion), cancion.duracionMs)
    fun preescuchar(de: Cancion, a: Cancion, t: dev.arranque.musica.domain.Transicion) = c.reproductor.preescuchar(de, a, t)
    fun detenerPreescucha() = c.reproductor.detenerPreescucha()

    fun saltarError() = c.reproductor.saltarError()
    fun saltarA(i: Int) = c.reproductor.saltarA(i)
    fun alternar() = c.reproductor.alternar()
    fun siguiente() { desfaseMs.value = 0; c.reproductor.siguiente() }
    fun anterior() = c.reproductor.anterior()
    fun buscar(ms: Long) = c.reproductor.buscar(ms)
    fun aleatorio() = c.reproductor.aleatorio(!estado.value.aleatorio)
    fun repetir() = c.reproductor.repetir(
        when (estado.value.repetir) { Repetir.NO -> Repetir.TODO; Repetir.TODO -> Repetir.UNA; Repetir.UNA -> Repetir.NO }
    )
    fun temporizador(min: Int) = c.reproductor.temporizador(min)
    fun temporizadorCanciones(n: Int) = c.reproductor.temporizadorCanciones(n)
    fun refrescar() = c.reproductor.refrescarPosicion()
}
