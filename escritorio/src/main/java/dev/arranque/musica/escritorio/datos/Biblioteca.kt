package dev.arranque.musica.escritorio.datos

import dev.arranque.musica.domain.ArtistaEnLinea
import dev.arranque.musica.domain.ArtistaSeguido
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.FilaHistorial
import dev.arranque.musica.domain.Escucha
import dev.arranque.musica.domain.ListaReproduccion
import dev.arranque.musica.domain.ModoSeguir
import dev.arranque.musica.domain.NombresMusica
import dev.arranque.musica.domain.Origen
import dev.arranque.musica.domain.Periodo
import dev.arranque.musica.domain.ResumenEscucha
import dev.arranque.musica.domain.Seguidos
import dev.arranque.musica.domain.UriEnLinea
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File
import java.sql.ResultSet
import java.time.LocalDate
import java.time.LocalTime

/**
 * La biblioteca de este PC: canciones de las carpetas elegidas, favoritas, listas, artistas seguidos, letras e historial. Lo que
 * se ve va en flujos en memoria; cada cambio se guarda y los refresca. Las canciones que no son de una carpeta (de YouTube Music
 * o del móvil) solo se guardan si están en una lista, en favoritas o en el historial.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class Biblioteca(private val base: Base) {
    /** Todo lo que toca la base va por aquí, de uno en uno. */
    private val disco: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1)

    private val _canciones = MutableStateFlow<List<Cancion>>(emptyList())
    /** Las de las carpetas de este PC. */
    val canciones: StateFlow<List<Cancion>> = _canciones.asStateFlow()
    private val _carpetas = MutableStateFlow<List<String>>(emptyList())
    val carpetas: StateFlow<List<String>> = _carpetas.asStateFlow()
    private val _favoritas = MutableStateFlow<List<Cancion>>(emptyList())
    /** De la última marcada a la primera. */
    val favoritas: StateFlow<List<Cancion>> = _favoritas.asStateFlow()
    private val _listas = MutableStateFlow<List<ListaReproduccion>>(emptyList())
    val listas: StateFlow<List<ListaReproduccion>> = _listas.asStateFlow()
    private val _seguidos = MutableStateFlow<List<ArtistaSeguido>>(emptyList())
    val seguidos: StateFlow<List<ArtistaSeguido>> = _seguidos.asStateFlow()
    private val _escaneando = MutableStateFlow(false)
    val escaneando: StateFlow<Boolean> = _escaneando.asStateFlow()
    private val _escuchado = MutableStateFlow(0)
    /** Cambia con cada reproducción nueva: para releer el historial y las estadísticas. */
    val escuchado: StateFlow<Int> = _escuchado.asStateFlow()

    suspend fun cargar() = withContext(disco) {
        _carpetas.value = base.leer("SELECT ruta FROM carpeta ORDER BY ruta") { it.getString(1) }
        leerCanciones(); leerFavoritas(); leerListas(); leerSeguidos()
    }

    // ---------- Canciones ----------

    private fun cancion(r: ResultSet) = Cancion(
        r.getString("id"), r.getString("uri"), r.getString("titulo"), r.getString("artista"), r.getString("album"), r.getLong("duracion"),
        r.getInt("pista"), r.getString("formato"), r.getString("carpeta"), r.getString("lrc"), r.getLong("anadida"), r.getInt("anio"), r.getString("genero"),
    )

    private fun leerCanciones() {
        _canciones.value = base.leer("SELECT c.* FROM cancion c JOIN carpeta k ON k.ruta = c.carpeta ORDER BY c.artista COLLATE NOCASE, c.album COLLATE NOCASE, c.pista, c.titulo COLLATE NOCASE", fila = ::cancion)
    }

    private fun filaDe(c: Cancion, modificada: Long): Array<Any?> =
        arrayOf(c.id, c.uri, c.titulo, c.artista, c.album, c.duracionMs, c.pista, c.formato, c.carpeta, c.lrcUri, c.anadida, c.anio, c.genero, modificada)

    /** Guarda los datos de una canción de fuera de las carpetas, para poder enseñarla en listas, favoritas o historial. */
    private fun recordar(c: Cancion) {
        val carpeta = when { c.origen == Origen.YOUTUBE -> UriEnLinea.CARPETA; c.uri.startsWith(ESQUEMA_MOVIL) -> CARPETA_MOVIL; else -> return }
        base.enLote(METER.replace("REPLACE", "IGNORE"), listOf(filaDe(c.copy(carpeta = carpeta), 0)))
    }

    private val cerrojo = Mutex()

    /** Pone al día la biblioteca con lo que hay en las carpetas: solo lee las etiquetas de lo nuevo o cambiado. */
    suspend fun sincronizar() {
        if (!cerrojo.tryLock()) return
        _escaneando.value = true
        try {
            for (carpeta in _carpetas.value) {
                val raiz = File(carpeta)
                if (!raiz.isDirectory) continue   // un disco externo sin conectar: lo suyo se queda como estaba
                val sabidas = withContext(disco) { base.leer("SELECT uri, modificada FROM cancion WHERE carpeta = ?", carpeta) { it.getString(1) to it.getLong(2) }.toMap() }
                val vistas = HashSet<String>()
                val nuevas = ArrayList<Array<Any?>>()
                withContext(Dispatchers.IO) {
                    for (f in Escaner.archivos(raiz)) {
                        vistas += f.path
                        val fecha = f.lastModified()
                        if (sabidas[f.path] == fecha) continue
                        nuevas += filaDe(Escaner.leer(f, carpeta), fecha)
                        if (nuevas.size >= 200) { guardarLote(nuevas); nuevas.clear() }
                    }
                }
                guardarLote(nuevas)
                val sobran = sabidas.keys - vistas
                if (sobran.isNotEmpty()) withContext(disco) { base.enTransaccion { base.enLote("DELETE FROM cancion WHERE uri = ?", sobran.map { arrayOf(it) }) }; leerCanciones() }
            }
        } finally {
            _escaneando.value = false
            cerrojo.unlock()
        }
    }

    private suspend fun guardarLote(filas: List<Array<Any?>>) {
        if (filas.isEmpty()) return
        withContext(disco) { base.enTransaccion { base.enLote(METER, filas) }; leerCanciones() }
    }

    suspend fun anadirCarpeta(ruta: String) {
        // Una carpeta dentro de otra que ya está no aporta nada; y si la nueva contiene a otras, las sustituye.
        val sep = File.separator
        if (_carpetas.value.any { ruta == it || ruta.startsWith(it.removeSuffix(sep) + sep) }) { sincronizar(); return }
        _carpetas.value.filter { it.startsWith(ruta.removeSuffix(sep) + sep) }.forEach { quitarCarpeta(it) }
        withContext(disco) { base.escribir("INSERT OR IGNORE INTO carpeta VALUES(?)", ruta); _carpetas.value = base.leer("SELECT ruta FROM carpeta ORDER BY ruta") { it.getString(1) } }
        sincronizar()
    }

    suspend fun quitarCarpeta(ruta: String) = withContext(disco) {
        base.enTransaccion { base.escribir("DELETE FROM carpeta WHERE ruta = ?", ruta); base.escribir("DELETE FROM cancion WHERE carpeta = ?", ruta) }
        _carpetas.value = _carpetas.value - ruta
        leerCanciones(); leerFavoritas(); leerListas()
    }

    /** Canciones guardadas por su id, sean de donde sean. */
    suspend fun porIds(ids: List<String>): List<Cancion> = withContext(disco) {
        val mapa = ids.distinct().chunked(500).flatMap { t -> base.leer("SELECT * FROM cancion WHERE id IN (${t.joinToString(",") { "?" }})", *t.toTypedArray(), fila = ::cancion) }.associateBy { it.id }
        ids.mapNotNull { mapa[it] }
    }

    /** La cola de la última vez, con los datos de sus canciones. */
    suspend fun guardarCola(canciones: List<Cancion>) = withContext(disco) { base.enTransaccion { canciones.forEach(::recordar) } }

    // ---------- Favoritas ----------

    private fun leerFavoritas() { _favoritas.value = base.leer("SELECT c.* FROM favorita f JOIN cancion c ON c.id = f.cancion ORDER BY f.cuando DESC", fila = ::cancion) }

    suspend fun alternarFavorita(c: Cancion) = withContext(disco) {
        if (base.escribir("DELETE FROM favorita WHERE cancion = ?", c.id) == 0) { recordar(c); base.escribir("INSERT INTO favorita VALUES(?, ?)", c.id, System.currentTimeMillis()) }
        leerFavoritas()
    }

    // ---------- Listas ----------

    private fun leerListas() {
        _listas.value = base.leer(
            """SELECT l.id, l.nombre, l.descripcion, COUNT(c.id) n, COALESCE(SUM(c.duracion), 0) d,
               (SELECT c2.uri FROM lista_cancion lc2 JOIN cancion c2 ON c2.id = lc2.cancion WHERE lc2.lista = l.id ORDER BY lc2.posicion LIMIT 1) u
               FROM lista l LEFT JOIN lista_cancion lc ON lc.lista = l.id LEFT JOIN cancion c ON c.id = lc.cancion GROUP BY l.id ORDER BY l.nombre COLLATE NOCASE""",
        ) { ListaReproduccion(it.getLong(1), it.getString(2), it.getInt(4), it.getLong(5), it.getString(3), portadaUri = it.getString(6)) }
    }

    suspend fun cancionesDe(lista: Long): List<Cancion> = withContext(disco) {
        base.leer("SELECT c.* FROM lista_cancion lc JOIN cancion c ON c.id = lc.cancion WHERE lc.lista = ? ORDER BY lc.posicion", lista, fila = ::cancion)
    }

    /** Crea una lista (con `canciones`, si se dan) y devuelve su id; null si el nombre está vacío. */
    suspend fun crearLista(nombre: String, canciones: List<Cancion> = emptyList()): Long? = withContext(disco) {
        val n = nombre.trim().take(80).ifEmpty { return@withContext null }
        base.enTransaccion {
            base.escribir("INSERT INTO lista(nombre, creada) VALUES(?, ?)", n, System.currentTimeMillis())
            val id = base.leer("SELECT last_insert_rowid()") { it.getLong(1) }.first()
            escribirLista(id, canciones)
            id
        }.also { leerListas() }
    }

    private fun escribirLista(id: Long, canciones: List<Cancion>) {
        canciones.forEach(::recordar)
        base.escribir("DELETE FROM lista_cancion WHERE lista = ?", id)
        base.enLote("INSERT INTO lista_cancion VALUES(?, ?, ?)", canciones.mapIndexed { i, c -> arrayOf(id, i, c.id) })
    }

    /** Deja la lista con estas canciones, en este orden. */
    suspend fun fijarLista(id: Long, canciones: List<Cancion>) = withContext(disco) { base.enTransaccion { escribirLista(id, canciones) }; leerListas() }

    /** Añade al final las que no estén ya; devuelve cuántas. */
    suspend fun anadirALista(id: Long, canciones: List<Cancion>): Int {
        val tiene = cancionesDe(id)
        val ya = tiene.mapTo(HashSet()) { it.id }
        val nuevas = canciones.filter { ya.add(it.id) }
        if (nuevas.isNotEmpty()) fijarLista(id, tiene + nuevas)
        return nuevas.size
    }

    suspend fun renombrarLista(id: Long, nombre: String) = withContext(disco) {
        nombre.trim().take(80).takeIf { it.isNotEmpty() }?.let { base.escribir("UPDATE lista SET nombre = ? WHERE id = ?", it, id) }
        leerListas()
    }

    suspend fun borrarLista(id: Long) = withContext(disco) { base.escribir("DELETE FROM lista WHERE id = ?", id); leerListas() }

    // ---------- Artistas seguidos ----------

    private fun leerSeguidos() {
        _seguidos.value = base.leer("SELECT * FROM seguido ORDER BY nombre COLLATE NOCASE") { r ->
            ArtistaSeguido(
                r.getString("id"), r.getString("nombre"), r.getString("foto"), ModoSeguir.entries.firstOrNull { it.name == r.getString("modo") } ?: ModoSeguir.SEGUIDOR,
                r.getLong("desde"), r.getString("conocidos").split('\n').filter { it.isNotEmpty() }.toSet(),
            )
        }
    }

    fun modoDe(id: String?, nombre: String): ModoSeguir? = _seguidos.value.firstOrNull { (id != null && it.id == id) || NombresMusica.mismoArtista(it.nombre, nombre) }?.modo

    /** Sigue al artista, o deja de seguirlo con `modo` null. Lo ya publicado se apunta como conocido. */
    suspend fun seguir(a: ArtistaEnLinea, modo: ModoSeguir?) = withContext(disco) {
        if (modo == null) base.escribir("DELETE FROM seguido WHERE id = ?", a.id)
        else {
            val previo = _seguidos.value.firstOrNull { it.id == a.id }
            val conocidos = Seguidos.recordar(previo?.conocidos.orEmpty(), a.secciones.flatMap { it.albumes })
            base.escribir("INSERT OR REPLACE INTO seguido VALUES(?, ?, ?, ?, ?, ?)", a.id, a.nombre, a.foto, modo.name, previo?.desde ?: System.currentTimeMillis(), conocidos.joinToString("\n"))
        }
        leerSeguidos()
    }

    // ---------- Letras ----------

    /** La letra guardada y si ya se buscó en línea. */
    suspend fun letra(id: String): Pair<String?, Boolean> = withContext(disco) {
        base.leer("SELECT texto, buscada FROM letra WHERE cancion = ?", id) { it.getString(1) to (it.getInt(2) == 1) }.firstOrNull() ?: (null to false)
    }

    suspend fun guardarLetra(id: String, texto: String?) = withContext(disco) { base.escribir("INSERT OR REPLACE INTO letra VALUES(?, ?, 1)", id, texto); Unit }

    // ---------- Historial ----------

    suspend fun registrar(c: Cancion, ms: Long, nueva: Boolean) = withContext(disco) {
        if (nueva) recordar(c)
        base.escribir(
            "INSERT INTO escucha VALUES(?, ?, ?, ?, ?, ?) ON CONFLICT DO UPDATE SET veces = veces + excluded.veces, ms = ms + excluded.ms, ultima = excluded.ultima",
            c.id, LocalDate.now().toEpochDay(), LocalTime.now().hour, if (nueva) 1 else 0, ms, System.currentTimeMillis(),
        )
        if (nueva) _escuchado.value++
    }

    suspend fun historial(): List<FilaHistorial> = withContext(disco) {
        base.leer("SELECT * FROM escucha") { FilaHistorial(it.getString("cancion"), it.getLong("dia"), it.getInt("hora"), it.getInt("veces"), it.getLong("ms"), it.getLong("ultima")) }
    }

    /** Las del historial, por id. */
    suspend fun escuchables(): Map<String, Cancion> = withContext(disco) { base.leer("SELECT * FROM cancion WHERE id IN (SELECT cancion FROM escucha)", fila = ::cancion).associateBy { it.id } }

    suspend fun borrarHistorial() = withContext(disco) { base.escribir("DELETE FROM escucha"); _escuchado.value++; Unit }

    suspend fun escuchas(): Map<String, Escucha> = historial().groupBy { it.cancionId }.mapValues { (_, f) ->
        Escucha(f.sumOf { it.veces }, f.sumOf { it.ms }, f.maxOf { it.ultima }, LongArray(24).also { h -> f.forEach { h[it.hora.coerceIn(0, 23)] += it.ms } })
    }

    suspend fun resumen(periodo: Periodo): ResumenEscucha {
        val desde = if (periodo == Periodo.TODO) Long.MIN_VALUE else LocalDate.now().toEpochDay() - periodo.dias + 1
        val filas = historial().filter { it.dia >= desde }
        val porId = escuchables()
        val porCancion = filas.groupBy { it.cancionId }
        val artistas = HashMap<String, Long>()
        filas.forEach { f -> porId[f.cancionId]?.artistas?.forEach { artistas.merge(it, f.ms, Long::plus) } }
        return ResumenEscucha(
            filas.sumOf { it.ms }, filas.sumOf { it.veces },
            porCancion.mapNotNull { (id, f) -> porId[id]?.let { it to f.sumOf { x -> x.veces } } }.filter { it.second > 0 }.sortedByDescending { it.second }.take(50),
            artistas.entries.sortedByDescending { it.value }.take(30).map { it.key to it.value },
            porCancion.entries.filter { e -> e.value.any { it.veces > 0 } }.sortedByDescending { e -> e.value.maxOf { it.ultima } }.mapNotNull { porId[it.key] }.take(40),
        )
    }

    // ---------- Ajustes ----------

    fun ajuste(clave: String): String? = base.leer("SELECT valor FROM ajuste WHERE clave = ?", clave) { it.getString(1) }.firstOrNull()
    fun fijarAjuste(clave: String, valor: String) { base.escribir("INSERT OR REPLACE INTO ajuste VALUES(?, ?)", clave, valor) }

    companion object {
        /** Las canciones del móvil emparejado: `movil://<id>`. La dirección de verdad se pone al reproducir, porque cambia. */
        const val ESQUEMA_MOVIL = "movil://"
        const val CARPETA_MOVIL = "movil:"
        private const val METER = "INSERT OR REPLACE INTO cancion VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"
    }
}
