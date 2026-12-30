package dev.arranque.musica.tube

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import dev.arranque.musica.data.leerHasta
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.ElementoEnLinea
import dev.arranque.musica.domain.EmparejarPistas
import dev.arranque.musica.domain.InicioEnLinea
import dev.arranque.musica.domain.LectorCsvListas
import dev.arranque.musica.domain.ListaImportada
import dev.arranque.musica.domain.PistaImportada
import dev.arranque.musica.enlinea.YouTubeMusic
import dev.arranque.musica.presentation.ContenedorMusica
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Una canción del archivo y la que se le ha encontrado aquí; si no hay ninguna segura, lo que salió al buscarla. */
data class PistaHallada(val lista: String, val pista: PistaImportada, val cancion: Cancion? = null, val candidatas: List<Cancion> = emptyList(), val buscada: Boolean = false, val sinRed: Boolean = false)

/** Cómo va la importación. Dura lo que la app, no lo que la pantalla: se puede seguir usando mientras busca. */
class EstadoImportacion(val pistas: List<PistaHallada>, val buscando: Boolean) {
    val hechas get() = pistas.count { it.buscada }
    val halladas get() = pistas.count { it.cancion != null }
    val listas get() = pistas.map { it.lista }.distinct()
}

/**
 * Pasar una lista de otra app (un CSV de Spotify, por ejemplo) a una de aquí. De cada canción se pone tu archivo si lo tienes; si
 * no, la de YouTube Music, solo si es la misma. Las dudosas quedan para elegirlas a mano.
 */
object ImportarLista {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _estado = MutableStateFlow<EstadoImportacion?>(null)
    /** null: no se está importando nada. */
    val estado: StateFlow<EstadoImportacion?> = _estado.asStateFlow()
    private var trabajo: Job? = null
    /** Varias a la vez, pero pocas: con más, YouTube empieza a rechazar peticiones. */
    private const val A_LA_VEZ = 3
    private const val MAX_CANDIDATAS = 5

    fun nombreDe(ctx: Context, uri: Uri): String {
        val visible = try {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        } catch (_: Exception) { null }
        return (visible ?: Uri.decode(uri.toString()).substringAfterLast('/').substringAfterLast(':')).substringBeforeLast('.').replace('_', ' ').trim().ifBlank { "Lista importada" }
    }

    /** Empieza con ese archivo. false si no es un CSV de canciones (será un .m3u). */
    suspend fun abrir(ctx: Context, uri: Uri): Boolean {
        val listas = withContext(Dispatchers.IO) {
            try { ctx.contentResolver.openInputStream(uri)?.use { String(it.leerHasta(8 * 1024 * 1024), Charsets.UTF_8) } } catch (_: Exception) { null }
                ?.let { LectorCsvListas.leer(it, nombreDe(ctx, uri)) }
        } ?: return false
        empezar(listas)
        return true
    }

    fun empezar(listas: List<ListaImportada>) {
        _estado.value = EstadoImportacion(listas.flatMap { l -> l.pistas.map { PistaHallada(l.nombre, it) } }, buscando = true)
        buscar()
    }

    /** Busca las que faltan (todas, o las que se quedaron sin red). */
    fun buscar() {
        trabajo?.cancel()
        trabajo = ambito.launch {
            val tuyas = CopiasLocales.indice
            _estado.update { e -> e?.let { EstadoImportacion(it.pistas.map { p -> if (p.sinRed) p.copy(buscada = false, sinRed = false) else p }, true) } }
            val turno = Semaphore(A_LA_VEZ)
            // Las repetidas (la misma canción en varias listas) se buscan una vez.
            val pendientes = _estado.value?.pistas.orEmpty().filterNot { it.buscada }.map { it.pista }.distinct()
            coroutineScope {
                for (p in pendientes) launch {
                    turno.withPermit {
                        val r = hallar(p, tuyas)
                        _estado.update { e -> e?.let { EstadoImportacion(it.pistas.map { x -> if (x.pista == p && !x.buscada) r.copy(lista = x.lista) else x }, true) } }
                    }
                }
            }
            _estado.update { e -> e?.let { EstadoImportacion(it.pistas, false) } }
        }
    }

    private suspend fun hallar(p: PistaImportada, tuyas: dev.arranque.musica.domain.VersionesLocales): PistaHallada {
        EmparejarPistas.local(p, tuyas)?.let { return PistaHallada("", p, it, buscada = true) }
        repeat(2) { intento ->
            if (!RedYouTube.politica.permitida()) return PistaHallada("", p, buscada = true, sinRed = true)
            try {
                val r = YouTubeMusic.buscar(EmparejarPistas.consulta(p))
                val salen = (listOfNotNull((r.principal as? ElementoEnLinea.DeCancion)?.cancion) + r.canciones).distinctBy { it.id }
                return PistaHallada("", p, EmparejarPistas.elegir(p, salen), salen.take(MAX_CANDIDATAS), buscada = true)
            } catch (e: CancellationException) { throw e } catch (_: Exception) { if (intento == 0) delay(2_000) }
        }
        return PistaHallada("", p, buscada = true, sinRed = true)
    }

    /** Elegida a mano para la canción `i`. */
    fun elegir(i: Int, c: Cancion?) = _estado.update { e -> e?.let { EstadoImportacion(it.pistas.mapIndexed { n, p -> if (n == i) p.copy(cancion = c) else p }, it.buscando) } }

    fun cancelar() { trabajo?.cancel(); _estado.value = null }

    /** Crea las listas con lo encontrado, en su orden. Devuelve qué decir. */
    suspend fun guardar(ctx: Context): String {
        val e = _estado.value ?: return ""
        val c = ContenedorMusica.obtener(ctx)
        val existentes = c.listas.listas.first().map { it.nombre }.toMutableList()
        val creadas = e.pistas.groupBy { it.lista }.mapNotNull { (lista, pistas) ->
            val canciones = pistas.mapNotNull { it.cancion }.distinctBy { it.id }
            if (canciones.isEmpty()) return@mapNotNull null
            val nombre = InicioEnLinea.nombreLibre(lista.take(80), existentes).also { existentes += it }
            guardarEnLinea(ctx, canciones)
            val id = c.gestionarListas.crear(nombre) ?: return@mapNotNull null
            for (x in canciones) c.listas.anadir(id, x.id)
            nombre to canciones.size
        }
        cancelar()
        return when (creadas.size) {
            0 -> "No se ha podido crear la lista"
            1 -> "Lista «${creadas[0].first}» creada con ${creadas[0].second} canciones"
            else -> "${creadas.size} listas creadas, con ${creadas.sumOf { it.second }} canciones"
        }
    }
}
