package dev.arranque.musica.compartir

import android.content.Context
import dev.arranque.musica.data.RepositorioSqlite
import dev.arranque.musica.red.CancionMando
import dev.arranque.musica.red.ContratoRed
import dev.arranque.musica.red.DiarioGuardado
import dev.arranque.musica.red.DiarioListas
import dev.arranque.musica.red.ListaActual
import dev.arranque.musica.tele.ClienteMovil
import dev.arranque.musica.tele.ErrorMovil
import dev.arranque.musica.tube.Aparatos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * Las mismas listas y favoritas en el móvil, el PC y la tele. Cada aparato lleva un [DiarioListas] con la hora de cada cambio; al
 * conectarse los dos diarios se funden, así que da igual en cuál se haya tocado, o si no estaban conectados. El móvil (o la tele,
 * cuando lleva ella la sesión) solo contesta; el PC y la tele preguntan en cuanto ven que su revisión no es la misma ([seguir]).
 */
class SincroniaListas(contexto: Context, private val repo: RepositorioSqlite, private val ambito: CoroutineScope) {
    private val archivo = File(contexto.filesDir, "listas_compartidas.json")
    private val json = ContratoRed.json
    private val cerrojo = Mutex()
    private var g: DiarioGuardado? = null
    private val _rev = MutableStateFlow<String?>(null)
    /** Cambia cada vez que cambia algo de las listas o las favoritas; null hasta que se han leído. */
    val rev: StateFlow<String?> = _rev.asStateFlow()

    init {
        @OptIn(FlowPreview::class)
        ambito.launch(Dispatchers.IO) { repo.hayCambios.debounce(CALMA_MS).collect { cerrojo.withLock { apuntar() } } }
    }

    private fun guardar(nuevo: DiarioGuardado) {
        if (nuevo != g) {
            g = nuevo
            try {
                val tmp = File(archivo.path + ".tmp")
                tmp.writeText(json.encodeToString(DiarioGuardado.serializer(), nuevo))
                if (!tmp.renameTo(archivo)) { archivo.delete(); tmp.renameTo(archivo) }
            } catch (_: IOException) {}
        }
        _rev.value = nuevo.diario.rev
    }

    private fun leer(): DiarioGuardado = g ?: (try { archivo.takeIf { it.isFile }?.let { json.decodeFromString(DiarioGuardado.serializer(), it.readText()) } } catch (_: Exception) { null } ?: DiarioGuardado()).also { g = it }

    /** Pasa al diario lo que haya cambiado en la base desde la última vez. Con el cerrojo cogido. */
    private fun apuntar(): DiarioGuardado {
        val antes = leer()
        val listas = repo.leerListas()
        val favoritas = repo.leerFavoritas()
        val datos = repo.datosDe(buildSet { listas.forEach { addAll(it.canciones) }; addAll(favoritas) })
        // De las que solo están en otro aparato se sabe lo que contó él.
        val contadas = HashMap<String, CancionMando>()
        antes.diario.listas.forEach { l -> l.canciones.forEach { contadas[it.cancion.id] = it.cancion } }
        antes.diario.favoritas.forEach { contadas[it.cancion.id] = it.cancion }
        fun mando(id: String) = datos[id]?.let(CancionMando::de) ?: contadas[id] ?: CancionMando(id, "", "")
        val uidDe = antes.ids.entries.associate { (u, id) -> id to u }
        val actuales = listas.map { l -> ListaActual(uidDe[l.id] ?: UUID.randomUUID().toString(), l.nombre, l.descripcion, l.canciones.map(::mando), l.id) }
        val diario = antes.diario.apuntar(actuales, favoritas.map(::mando), System.currentTimeMillis()).podar(System.currentTimeMillis())
        return antes.copy(diario = diario, ids = actuales.associate { it.uid to it.id }).also(::guardar)
    }

    /** Funde el diario de otro aparato con el de este, deja aquí lo que resulte y lo devuelve. */
    suspend fun recibir(otro: DiarioListas): DiarioListas = withContext(Dispatchers.IO) { cerrojo.withLock { fundir(otro, apuntar()) } }

    private suspend fun fundir(otro: DiarioListas, mio: DiarioGuardado): DiarioListas {
        val r = mio.diario.fundir(otro)
        if (r.rev == mio.diario.rev) return r
        val vivas = r.listas.filter { it.existe }
        val aqui = vivas.map { l -> mio.ids[l.uid] to RepositorioSqlite.ListaGuardada(0, l.nombre, l.descripcion, l.puestas.map { it.id }) }
        val borradas = r.listas.filter { !it.existe }.mapNotNull { mio.ids[it.uid] }
        val favoritas = r.favoritas.filter { !it.quitada }
        val yt = (vivas.flatMap { it.puestas } + favoritas.map { it.cancion }).distinctBy { it.id }.filter { it.videoId != null }.mapNotNull { it.aDominio(null) }
        val ids = repo.ponerListas(aqui, borradas, favoritas.map { it.cancion.id to it.cuando }, yt)
        guardar(mio.copy(diario = r, ids = vivas.indices.associate { vivas[it].uid to ids[it] }))
        return r
    }

    /**
     * Sincroniza con quien contesta en `c`. `movil`: el móvil emparejado; la primera vez con él, las listas de aquí que ya son suyas
     * (por `copiadas`: id allí → id aquí, o por el nombre) pasan a ser la misma. false si aún no sabe hacerlo (sin actualizar).
     */
    suspend fun con(c: ClienteMovil, movil: String, copiadas: Map<Long, Long> = emptyMap()): Boolean = withContext(Dispatchers.IO) {
        try {
            cerrojo.withLock {
                var mio = apuntar()
                if (mio.unidoCon != movil) {
                    val suyo = c.sincronizarListas(DiarioListas())
                    val uidDe = mio.ids.entries.associate { (u, id) -> id to u }
                    val cambios = mio.diario.emparejar(suyo, copiadas.mapNotNull { (alli, aqui) -> uidDe[aqui]?.let { alli to it } }.toMap())
                    mio = DiarioGuardado(mio.diario.conUids(cambios), mio.ids.mapKeys { cambios[it.key] ?: it.key }, movil)
                    guardar(mio)
                }
                fundir(c.sincronizarListas(mio.diario), mio)
            }
            true
        } catch (e: ErrorMovil) {
            if (e.codigo == 404) false else throw e
        }
    }

    /** Si ya se han juntado con las de `movil`: entonces no hay listas «del móvil», son de todos. */
    fun unidoCon(movil: String?): Boolean = movil != null && (g ?: leer()).unidoCon == movil

    /** En el PC y la tele: cada vez que las de quien lleva la sesión y las de aquí no son las mismas, se sincronizan. */
    fun seguir(cliente: () -> Pair<ClienteMovil, String>?) {
        ambito.launch(Dispatchers.IO) {
            combine(rev, Aparatos.vista.map { it?.sesion?.listas }.distinctUntilChanged()) { aqui, alli -> aqui to alli }.distinctUntilChanged().collectLatest { (aqui, alli) ->
                var espera = 2_000L
                while (aqui != null && alli != null && aqui != alli) {
                    val (c, movil) = cliente() ?: return@collectLatest
                    try { con(c, movil) } catch (_: IOException) {}
                    delay(espera); espera = (espera * 2).coerceAtMost(60_000)
                }
            }
        }
    }

    private companion object {
        /** Los cambios seguidos se apuntan de una vez. */
        const val CALMA_MS = 400L
    }
}
