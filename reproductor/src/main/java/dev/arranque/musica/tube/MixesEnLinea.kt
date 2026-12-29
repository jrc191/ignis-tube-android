package dev.arranque.musica.tube

import android.content.Context
import android.util.AtomicFile
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import dev.arranque.musica.domain.Animo
import dev.arranque.musica.domain.Artistas
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.CatalogoMixes
import dev.arranque.musica.domain.ListasDeAnimo
import dev.arranque.musica.domain.NombresMusica
import dev.arranque.musica.domain.SeccionListas
import dev.arranque.musica.domain.UriEnLinea
import dev.arranque.musica.domain.cancionEnLinea
import dev.arranque.musica.enlinea.YouTubeMusic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import kotlin.random.Random

/**
 * Lo que YouTube Music pone en los mixes: la radio y los parecidos de tus artistas y canciones de cada estado de ánimo. Se
 * pide una vez al día, poco a poco, y se guarda en el móvil: al abrir la app los mixes ya están, también sin red. Los
 * gustos no se envían: a YouTube solo le llega el nombre de los artistas, como en una búsqueda.
 */
object MixesEnLinea {
    /** Artistas de los que se pide la radio, y cuántos cuentan para saber qué listas pegan contigo. */
    const val MAX_ARTISTAS = 6
    const val MAX_ENTORNO = 40
    /** Listas que se mezclan en cada ánimo. */
    private const val LISTAS_POR_ANIMO = 3
    /** Listas que se prueban al día mientras no haya bastantes buenas; con ellas, solo una, por si hay otra mejor. */
    private const val PRUEBAS = 10
    /** Días que valen las notas de las listas: los gustos cambian y las listas también. */
    private const val DIAS_NOTAS = 14

    private lateinit var archivo: AtomicFile
    private val turno = Mutex()
    private val _catalogo = MutableStateFlow(CatalogoMixes())
    val catalogo: StateFlow<CatalogoMixes> = _catalogo.asStateFlow()

    /** Lo que ya se ha pedido hoy: los ánimos y cada artista. Un fallo no se apunta, así que se reintenta. */
    private var dia = 0L
    private val hechos = HashSet<String>()
    /** Cuánto pega contigo cada lista probada ([ListasDeAnimo.nota]), por id, y desde qué día se apuntan. */
    private val notas = HashMap<String, Double>()
    private var notasDesde = 0L

    fun iniciar(contexto: Context) {
        if (::archivo.isInitialized) return
        archivo = AtomicFile(File(contexto.applicationContext.filesDir, "mixes_en_linea.json"))
        CoroutineScope(Dispatchers.IO).launch { turno.withLock { leer() } }
    }

    /**
     * Pide lo que falte de hoy para estos artistas (de más a menos escuchado) y los ánimos. Lo que no se consigue se queda
     * como estaba y, si se corta a medias, lo ya pedido se aprovecha.
     */
    suspend fun actualizar(artistas: List<String>) = withContext(Dispatchers.IO) {
        turno.withLock {
            val hoy = LocalDate.now().toEpochDay()
            if (dia != hoy) { dia = hoy; hechos.clear() }
            if (hoy - notasDesde >= DIAS_NOTAS) { notasDesde = hoy; notas.clear() }
            pedirArtistas(artistas.take(MAX_ARTISTAS))
            pedirAnimos(artistas, hoy)
        }
    }

    private suspend fun pedirArtistas(artistas: List<String>) {
        val radios = HashMap(_catalogo.value.radios)
        val parecidos = HashMap(_catalogo.value.parecidos)
        val pendientes = artistas.filter { claveDe(it) !in hechos }
        if (pendientes.isEmpty()) return
        try {
            for (a in pendientes) intentar {
                val radio = RadiosEnLinea.deArtista(a)
                val similares = ArtistasEnLinea.obtener(a)?.similares.orEmpty().map { it.nombre }
                radios[a] = radio
                parecidos[a] = (similares + radio.flatMap { it.artistas }).distinctBy(Artistas::clave).filterNot { NombresMusica.mismoArtista(it, a) }
                hechos += claveDe(a)
            }
        } finally {
            // Solo lo de los artistas de ahora: lo de los que ya no se escuchan no se acumula.
            publicar(CatalogoMixes(radios.filterKeys { it in artistas }, parecidos.filterKeys { it in artistas }, _catalogo.value.animos))
        }
    }

    private suspend fun pedirAnimos(artistas: List<String>, hoy: Long) {
        if (Animo.entries.all { it.clave in hechos }) return
        val momentos = intentar { GenerosEnLinea.obtener() }.orEmpty().groupBy { Animo.deCatalogo(it.titulo) }
        val entorno = (artistas + _catalogo.value.parecidos.values.flatten()).mapTo(HashSet(), Artistas::clave)
        val animos = HashMap(_catalogo.value.animos)
        try {
            for (animo in Animo.entries) {
                if (animo.clave in hechos) continue
                val secciones = intentar { momentos[animo].orEmpty().flatMap { GenerosEnLinea.pagina(it) } }.orEmpty()
                if (secciones.isEmpty()) continue
                val azar = Random(hoy * Animo.entries.size + animo.ordinal)
                val canciones = if (animo.deFondo || entorno.isEmpty()) generales(animo, secciones, azar) else afines(secciones.map { s -> s.listas.map { it.id } }, entorno, azar)
                // Si ninguna lista pega, mejor sin ellas que con música ajena; mañana se prueban otras.
                if (canciones != null) { animos[animo] = canciones; hechos += animo.clave }
            }
        } finally {
            publicar(CatalogoMixes(_catalogo.value.radios, _catalogo.value.parecidos, animos))
        }
    }

    /** Las de las listas que más pegan contigo, probando algunas nuevas. Null si no se pudo pedir ninguna. */
    private suspend fun afines(secciones: List<List<String>>, entorno: Set<String>, azar: Random): List<Cancion>? {
        val pedidas = HashMap<String, List<Cancion>>()
        suspend fun pedir(id: String) {
            // Un fallo de red no dice nada de la lista: se queda sin nota y ya se probará.
            val canciones = intentar { YouTubeMusic.cancionesDeLista(id) } ?: return
            pedidas[id] = canciones
            notas[id] = ListasDeAnimo.nota(canciones, entorno)
        }
        fun mejores() = ListasDeAnimo.mejores(secciones, notas, LISTAS_POR_ANIMO)
        for (id in mejores()) pedir(id)
        var pruebas = 0
        while (pruebas < (if (mejores().size >= LISTAS_POR_ANIMO) 1 else PRUEBAS)) {
            pedir(ListasDeAnimo.siguiente(secciones, notas, azar) ?: break)
            pruebas++
        }
        if (pedidas.isEmpty()) return null
        return mejores().flatMap { pedidas[it].orEmpty() }.distinctBy { it.id }
    }

    /**
     * Sin gustos aún, o para los ánimos en los que el artista da igual: listas que lo dicen en su título o, si no hay, de la
     * primera sección, que es la más general.
     */
    private suspend fun generales(animo: Animo, secciones: List<SeccionListas>, azar: Random): List<Cancion>? =
        secciones.flatMap { it.listas }.distinctBy { it.id }.filter { animo.nombra(it.titulo) }.ifEmpty { secciones.first().listas }
            .shuffled(azar).take(LISTAS_POR_ANIMO).flatMap { l -> intentar { YouTubeMusic.cancionesDeLista(l.id) }.orEmpty() }
            .distinctBy { it.id }.ifEmpty { null }

    private fun claveDe(artista: String) = "artista:${NombresMusica.normalizar(artista)}"

    private fun publicar(c: CatalogoMixes) { _catalogo.value = c; guardar() }

    private suspend fun <T> intentar(pedir: suspend () -> T): T? =
        try { pedir() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

    // ---------- En el móvil ----------

    private fun guardar() {
        val c = _catalogo.value
        val o = JSONObject().put("dia", dia).put("hechos", JSONArray(hechos.toList()))
            .put("notasDesde", notasDesde).put("notas", JSONObject(notas.toMap()))
            .put("radios", JSONObject().apply { c.radios.forEach { (a, l) -> put(a, aJson(l)) } })
            .put("parecidos", JSONObject().apply { c.parecidos.forEach { (a, l) -> put(a, JSONArray(l)) } })
            .put("animos", JSONObject().apply { c.animos.forEach { (a, l) -> put(a.name, aJson(l)) } })
        val salida = try { archivo.startWrite() } catch (_: java.io.IOException) { return }
        try { salida.write(o.toString().toByteArray()); archivo.finishWrite(salida) } catch (_: java.io.IOException) { archivo.failWrite(salida) }
    }

    private fun leer() {
        try {
            val o = JSONObject(archivo.openRead().use { it.reader().readText() })
            fun <T> mapa(nombre: String, valor: (JSONArray) -> T): Map<String, T> =
                o.getJSONObject(nombre).let { m -> m.keys().asSequence().associateWith { valor(m.getJSONArray(it)) } }
            val animos = mapa("animos", ::deJson).mapNotNull { (n, l) -> Animo.entries.firstOrNull { it.name == n }?.let { it to l } }.toMap()
            _catalogo.value = CatalogoMixes(mapa("radios", ::deJson), mapa("parecidos", ::textos), animos)
            dia = o.getLong("dia")
            hechos += textos(o.getJSONArray("hechos"))
            notasDesde = o.getLong("notasDesde")
            o.getJSONObject("notas").let { n -> n.keys().forEach { notas[it] = n.getDouble(it) } }
        } catch (_: Exception) {
            // Aún no hay nada guardado o no se entiende: se pide de nuevo.
        }
    }

    private fun textos(a: JSONArray): List<String> = (0 until a.length()).map(a::getString)

    internal fun aJson(l: List<Cancion>) = JSONArray().apply {
        for (c in l) UriEnLinea.videoId(c.uri)?.let { id ->
            put(JSONObject().put("id", id).put("titulo", c.titulo).put("artista", c.artista).put("album", c.album).put("ms", c.duracionMs))
        }
    }

    internal fun deJson(a: JSONArray): List<Cancion> = (0 until a.length()).map { i ->
        val o = a.getJSONObject(i)
        cancionEnLinea(o.getString("id"), o.getString("titulo"), listOf(o.getString("artista")), o.getString("album"), o.getLong("ms"))
    }
}

/**
 * Pone al día lo de YouTube Music de los mixes. Con ahorro de datos no se pide nada nuevo: se usa lo ya guardado.
 * `artistas` es null mientras no se sabe qué se escucha: pedir antes traería listas generales para todo el día.
 */
@Composable
fun PonerAlDiaMixes(artistas: List<String>?) {
    val permitido = rememberYouTubePermitido() && !AjustesTube.ahorroDatos
    LaunchedEffect(artistas, permitido) { if (permitido && artistas != null) MixesEnLinea.actualizar(artistas) }
}
