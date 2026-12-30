package dev.arranque.musica.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import dev.arranque.musica.domain.AnalisisCancion
import dev.arranque.musica.domain.AnalisisRepositorio
import dev.arranque.musica.domain.Artistas
import dev.arranque.musica.domain.Camelot
import dev.arranque.musica.domain.BibliotecaRepositorio
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.DescartesRepositorio
import dev.arranque.musica.domain.EstribilloLetra
import dev.arranque.musica.domain.Formatos
import dev.arranque.musica.domain.LectorLrc
import dev.arranque.musica.domain.Letra
import dev.arranque.musica.domain.EstadisticasRepositorio
import dev.arranque.musica.domain.Escucha
import dev.arranque.musica.domain.FilaHistorial
import dev.arranque.musica.domain.Periodo
import dev.arranque.musica.domain.ListaReproduccion
import dev.arranque.musica.domain.ResumenEscucha
import dev.arranque.musica.domain.ListasRepositorio
import dev.arranque.musica.domain.MezclasRepositorio
import dev.arranque.musica.domain.ClaveMezcla
import dev.arranque.musica.domain.ResultadoEscaneo
import dev.arranque.musica.domain.EstiloTransicion
import dev.arranque.musica.domain.Transicion
import dev.arranque.musica.domain.TransicionesRepositorio
import dev.arranque.musica.red.CancionRed
import dev.arranque.musica.red.Copias
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/** Biblioteca y listas sobre SQLite. Todo el acceso a disco va en `Dispatchers.IO`. */
class RepositorioSqlite(private val contexto: Context, private val base: BaseMusica) : BibliotecaRepositorio, ListasRepositorio, EstadisticasRepositorio, AnalisisRepositorio, TransicionesRepositorio, dev.arranque.musica.domain.VersionesRepositorio, dev.arranque.musica.domain.ReglasRepositorio, MezclasRepositorio, DescartesRepositorio {
    private val cambios = MutableStateFlow(0)
    private val exclusion = Mutex()
    private val _escaneando = MutableStateFlow(false)
    override val escaneando: StateFlow<Boolean> = _escaneando.asStateFlow()

    private val prefs = contexto.getSharedPreferences("musica_biblioteca", Context.MODE_PRIVATE)
    private val _ignorarCortas = MutableStateFlow(prefs.getBoolean("ignorar_cortas", true))
    override val ignorarCortas: StateFlow<Boolean> = _ignorarCortas.asStateFlow()

    override fun fijarIgnorarCortas(activo: Boolean) {
        prefs.edit().putBoolean("ignorar_cortas", activo).apply()
        _ignorarCortas.value = activo
        avisar()
    }

    private val _ultimoEscaneo = MutableStateFlow(prefs.getLong("ultimo_escaneo", 0L))
    override val ultimoEscaneo: StateFlow<Long> = _ultimoEscaneo.asStateFlow()

    private fun avisar() { cambios.value = cambios.value + 1 }

    // ---------- Biblioteca ----------

    override val canciones: Flow<List<Cancion>> = cambios.map { consultarCanciones(null) }.flowOn(Dispatchers.IO).conflate().distinctUntilChanged()

    override val carpetas: Flow<List<String>> = cambios.map {
        base.readableDatabase.rawQuery("SELECT uri FROM carpetas ORDER BY uri", null).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
    }.flowOn(Dispatchers.IO).distinctUntilChanged()

    /** `conEnLinea`: también las de YouTube guardadas (para las estadísticas, que cuentan todo lo que suena). */
    private fun consultarCanciones(listaId: Long?, conEnLinea: Boolean = false): List<Cancion> {
        val sql = if (listaId == null)
            "SELECT $COLUMNAS FROM canciones c LEFT JOIN etiquetas_propias e ON e.cancion_id=c.id " +
                // Ignis Tube: las de YouTube guardadas (en listas o porque sonaron) no son de la biblioteca.
                "WHERE c.id NOT IN (SELECT cancion_id FROM ocultas) " +
                (if (conEnLinea) "" else "AND c.carpeta<>'${dev.arranque.musica.domain.UriEnLinea.CARPETA}' ") + "AND c.carpeta<>'${Copias.GEMELA}' " +
                (if (_ignorarCortas.value) "AND (c.duracion=0 OR c.duracion>=30000) " else "") + "ORDER BY COALESCE(e.titulo,c.titulo) COLLATE NOCASE"
        else
            "SELECT $COLUMNAS " +
                "FROM lista_canciones lc JOIN canciones c ON c.id=lc.cancion_id LEFT JOIN etiquetas_propias e ON e.cancion_id=c.id WHERE lc.lista_id=? AND c.id NOT IN (SELECT cancion_id FROM ocultas) AND $NO_REPETIDA ORDER BY lc.orden"
        return base.readableDatabase.rawQuery(sql, if (listaId == null) null else arrayOf(listaId.toString())).use { c ->
            buildList {
                while (c.moveToNext()) add(deFila(c))
            }
        }
    }

    /** La canción de una fila con [COLUMNAS]. */
    private fun deFila(c: android.database.Cursor) = Cancion(
        c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4),
        c.getLong(5), c.getInt(6), c.getString(7), c.getString(8), c.getString(9), c.getLong(10), c.getInt(11), c.getString(12),
    )

    override suspend fun anadirCarpeta(uri: String) = withContext(Dispatchers.IO) {
        base.writableDatabase.insertWithOnConflict("carpetas", null, ContentValues().apply { put("uri", uri) }, 4)
        avisar()
    }

    override suspend fun quitarCarpeta(uri: String) = withContext(Dispatchers.IO) {
        val db = base.writableDatabase
        db.beginTransaction()
        try {
            db.delete("carpetas", "uri=?", arrayOf(uri))
            db.delete("canciones", "carpeta=?", arrayOf(uri))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        avisar()
    }

    override suspend fun sincronizar(): List<ResultadoEscaneo> = exclusion.withLock {
        _escaneando.value = true
        try {
            // Ignis Tube TV: la biblioteca es la del móvil emparejado, no carpetas del aparato.
            val remoto = FuenteRemota.actual?.let { f -> sincronizarRemota(f).also { if (!f.conCarpetas) return@withLock it } }.orEmpty()
            withContext(Dispatchers.IO) {
                val carpetas = base.readableDatabase.rawQuery("SELECT uri FROM carpetas ORDER BY uri", null)
                    .use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
                (carpetas.map { sincronizarCarpeta(it) } + remoto).also {
                    casar(null)
                    val ahora = System.currentTimeMillis()
                    prefs.edit().putLong("ultimo_escaneo", ahora).apply()
                    _ultimoEscaneo.value = ahora
                    avisar()
                }
            }
        } finally {
            _escaneando.value = false
        }
    }

    /**
     * Ignis Tube: guarda canciones de YouTube Music para poder ponerlas en listas (las listas apuntan a filas de esta
     * tabla). No salen en la biblioteca. Si ya estaban, no se tocan.
     */
    suspend fun guardarEnLinea(canciones: List<Cancion>) = withContext(Dispatchers.IO) {
        val db = base.writableDatabase
        var nuevas = 0
        db.beginTransaction()
        try {
            for (c in canciones) {
                if (dev.arranque.musica.domain.UriEnLinea.videoId(c.uri) == null) continue
                val v = ContentValues()
                v.put("id", c.id); v.put("uri", c.uri); v.put("titulo", c.titulo); v.put("artista", c.artista)
                v.put("album", c.album); v.put("duracion", c.duracionMs); v.put("pista", c.pista); v.put("formato", c.formato)
                v.put("carpeta", dev.arranque.musica.domain.UriEnLinea.CARPETA); v.putNull("lrc_uri"); v.put("modificado", 0L); v.put("tamano", 0L)
                v.put("anio", c.anio); v.put("genero", c.genero)
                if (db.insertWithOnConflict("canciones", null, v, android.database.sqlite.SQLiteDatabase.CONFLICT_IGNORE) != -1L) nuevas++
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        // Solo si había alguna nueva: se llama cada vez que suena una canción de YouTube.
        if (nuevas > 0) avisar()
    }

    /** Ignis Tube TV: guarda la biblioteca del móvil (si cambió) como si fuera local, y luego sus listas y transiciones. */
    private suspend fun sincronizarRemota(f: FuenteRemota): List<ResultadoEscaneo> {
        val remotas = f.canciones()
        val resultado = withContext(Dispatchers.IO) {
            val db = base.writableDatabase
            val conocidas = db.rawQuery("SELECT id FROM canciones WHERE carpeta=?", arrayOf(f.carpeta)).use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }
            if (remotas == null) return@withContext ResultadoEscaneo(f.carpeta, 0, 0, conocidas.size, true)
            db.beginTransaction()
            try {
                // Las que el móvil tiene porque se las mandó este PC, o las que ya se copiaron aquí, son archivos de aquí.
                val deAqui = db.rawQuery("SELECT id FROM canciones WHERE carpeta<>?", arrayOf(f.carpeta)).use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }
                for (c in remotas) {
                    if (c.id in deAqui) continue
                    val v = ContentValues()
                    v.put("id", c.id); v.put("uri", c.uri); v.put("titulo", c.titulo); v.put("artista", c.artista)
                    v.put("album", c.album); v.put("duracion", c.duracionMs); v.put("pista", c.pista); v.put("formato", c.formato)
                    v.put("carpeta", f.carpeta); v.putNull("lrc_uri"); v.put("modificado", c.anadida); v.put("tamano", 0L)
                    v.put("anio", c.anio); v.put("genero", c.genero)
                    db.insertWithOnConflict("canciones", null, v, 5)
                }
                val vistas = remotas.mapTo(HashSet()) { it.id }
                for (id in conocidas - vistas) db.delete("canciones", "id=?", arrayOf(id))
                db.setTransactionSuccessful()
                ResultadoEscaneo(f.carpeta, (vistas - conocidas).size, (conocidas - vistas).size, vistas.size, true)
            } finally {
                db.endTransaction()
            }
        }
        val ahora = System.currentTimeMillis()
        prefs.edit().putLong("ultimo_escaneo", ahora).apply()
        _ultimoEscaneo.value = ahora
        avisar()
        f.despuesDeSincronizar(this, this, this)
        return listOf(resultado)
    }

    // ---------- La misma música en el móvil y en el PC ----------

    /** Las canciones con archivo propio de este aparato (de sus carpetas), con lo que ocupan. */
    internal suspend fun propias(conOcultas: Boolean = false): List<Pair<Cancion, Long>> = withContext(Dispatchers.IO) {
        base.readableDatabase.rawQuery(
            "SELECT $COLUMNAS,c.tamano FROM canciones c LEFT JOIN etiquetas_propias e ON e.cancion_id=c.id WHERE ${if (conOcultas) "" else "c.id NOT IN (SELECT cancion_id FROM ocultas) AND "}c.carpeta NOT IN (?,?,?,?)",
            arrayOf(FuenteRemota.CARPETA, dev.arranque.musica.domain.UriEnLinea.CARPETA, Copias.CARPETA, Copias.GEMELA),
        ).use { c -> buildList { while (c.moveToNext()) add(deFila(c) to c.getLong(13)) } }
    }

    /** Las copiadas del otro aparato. */
    internal suspend fun copias(): List<Cancion> = withContext(Dispatchers.IO) {
        base.readableDatabase.rawQuery("SELECT $COLUMNAS FROM canciones c LEFT JOIN etiquetas_propias e ON e.cancion_id=c.id WHERE c.carpeta=?", arrayOf(Copias.CARPETA)).use { c -> buildList { while (c.moveToNext()) add(deFila(c)) } }
    }

    /** Los ids que ya suenan desde un archivo de aquí. */
    internal suspend fun idsConArchivo(): Set<String> = withContext(Dispatchers.IO) {
        base.readableDatabase.rawQuery("SELECT id FROM canciones WHERE carpeta NOT IN (?,?)", arrayOf(FuenteRemota.CARPETA, dev.arranque.musica.domain.UriEnLinea.CARPETA)).use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }
    }

    internal fun tamanos(): Map<String, Long> =
        base.readableDatabase.rawQuery("SELECT id,tamano FROM canciones WHERE tamano>0", null).use { c -> buildMap { while (c.moveToNext()) put(c.getString(0), c.getLong(1)) } }

    /** Una canción del otro aparato ya copiada en `uri`, con el id de allí. */
    internal suspend fun guardarCopia(c: CancionRed, uri: String, lrc: String?, bytes: Long) = withContext(Dispatchers.IO) {
        base.writableDatabase.insertWithOnConflict("canciones", null, filaDe(c, uri, Copias.CARPETA, bytes).apply { if (lrc != null) put("lrc_uri", lrc) }, 5)
        avisar()
    }

    /**
     * Que ninguna canción que tengan los dos aparatos salga dos veces: de las `suyas` (null = las que ya se conocen del otro aparato),
     * las que aquí están con otro archivo se quedan como gemelas, y si se habían copiado, sobra la copia. También cuentan las copias:
     * si allí cambió de carpeta, llega con otro id. Las ocultas de aquí no cuentan: puede que se ocultara esa y se dejara la otra.
     */
    internal suspend fun casar(suyas: List<CancionRed>?) = withContext(Dispatchers.IO) {
        val copias = copias()
        val db = base.writableDatabase
        val todas = suyas ?: (copias.map { CancionRed.de(it) } + db.rawQuery("SELECT $COLUMNAS FROM canciones c LEFT JOIN etiquetas_propias e ON e.cancion_id=c.id WHERE c.carpeta IN (?,?)", arrayOf(FuenteRemota.CARPETA, Copias.GEMELA))
            .use { c -> buildList { while (c.moveToNext()) add(CancionRed.de(deFila(c))) } })
        if (todas.isEmpty() && suyas == null) return@withContext
        val propias = propias().map { it.first }
        val deAqui = propias(conOcultas = true).mapTo(HashSet()) { it.first.id }
        val ajenas = todas.filter { it.id !in deAqui }.associateBy { it.id }
        val conArchivo = Copias.gemelas(propias, ajenas.values.map { it.aDominio("") })
        val copiadas = copias.mapTo(HashSet()) { it.id }
        val conCopia = Copias.gemelas(copias.filter { it.id !in conArchivo }, ajenas.values.filter { it.id !in conArchivo && it.id !in copiadas }.map { it.aDominio("") })
        copias.filter { it.id in conArchivo }.forEach {
            dev.arranque.musica.compartir.AlmacenCopias.borrar(contexto, it.uri)
            // Si se había ocultado por repetida, que no se lleve a la de aquí de las listas.
            db.delete("ocultas", "cancion_id=?", arrayOf(it.id))
        }
        val antes = gemelas().keys
        marcarGemelas((conArchivo + conCopia).map { (id, mia) -> ajenas.getValue(id) to mia })
        // Las que dejan de serlo (se borró el archivo de aquí) vuelven a ser del otro aparato: hay que pedirle otra vez sus datos.
        if ((antes - conArchivo.keys - conCopia.keys).isNotEmpty()) FuenteRemota.actual?.olvidarRevision()
    }

    /** Los ids que llevan al mismo archivo que `id`: el suyo y el que tiene en el otro aparato. */
    private fun iguales(id: String): List<String> =
        base.readableDatabase.rawQuery("SELECT o.id FROM canciones c JOIN canciones o ON o.uri=c.uri WHERE c.id=?", arrayOf(id)).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }.ifEmpty { listOf(id) }

    /** Las del otro aparato que aquí ya estaban con otro archivo: su id pasa a valer para el de aquí. */
    private suspend fun marcarGemelas(pares: List<Pair<CancionRed, Cancion>>) = withContext(Dispatchers.IO) {
        val db = base.writableDatabase
        val antes = db.rawQuery("SELECT id,uri FROM canciones WHERE carpeta=?", arrayOf(Copias.GEMELA)).use { c -> buildMap { while (c.moveToNext()) put(c.getString(0), c.getString(1)) } }
        if (antes == pares.associate { it.first.id to it.second.uri }) return@withContext
        db.beginTransaction()
        try {
            for (id in antes.keys - pares.map { it.first.id }.toSet()) db.delete("canciones", "id=?", arrayOf(id))
            for ((suya, mia) in pares) if (antes[suya.id] != mia.uri && suya.id != mia.id) db.insertWithOnConflict("canciones", null, filaDe(suya, mia.uri, Copias.GEMELA, 0).apply { mia.lrcUri?.let { put("lrc_uri", it) } }, 5)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        avisar()
    }

    /** id del otro aparato → la canción de aquí que es la misma. */
    internal suspend fun gemelas(): Map<String, Cancion> = withContext(Dispatchers.IO) {
        base.readableDatabase.rawQuery("SELECT $COLUMNAS FROM canciones c LEFT JOIN etiquetas_propias e ON e.cancion_id=c.id WHERE c.carpeta=?", arrayOf(Copias.GEMELA)).use { c -> buildMap { while (c.moveToNext()) deFila(c).let { put(it.id, it) } } }
    }

    internal val lasGemelas: Flow<Map<String, Cancion>> = cambios.map { gemelas() }.conflate().distinctUntilChanged()

    private fun filaDe(c: CancionRed, uri: String, carpeta: String, bytes: Long) = ContentValues().apply {
        put("id", c.id); put("uri", uri); put("titulo", c.titulo); put("artista", c.artista); put("album", c.album); put("duracion", c.duracionMs)
        put("pista", c.pista); put("formato", c.formato); put("carpeta", carpeta); putNull("lrc_uri"); put("modificado", c.anadida); put("tamano", bytes)
        put("anio", c.anio); put("genero", c.genero)
    }

    internal suspend fun quitarCopias(ids: List<String>) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        ids.forEach { base.writableDatabase.delete("canciones", "id=? AND carpeta=?", arrayOf(it, Copias.CARPETA)) }
        avisar()
    }

    private class Fila(val id: String, val h: Hallazgo, val titulo: String, val artista: String, val album: String, val duracion: Long, val pista: Int, val anio: Int, val genero: String, val formato: String)

    private suspend fun sincronizarCarpeta(carpeta: String): ResultadoEscaneo = coroutineScope {
        val hallazgos = try {
            // Lo copiado del otro aparato ya está en la biblioteca, con su id de allí.
            EscanerSaf(contexto).escanear(Uri.parse(carpeta)).filterNot { Copias.esCopia(Uri.decode(it.uri)) }
        } catch (_: Exception) {
            // Carpeta o unidad no disponible: se conserva lo guardado (no se vacía la biblioteca).
            val total = base.readableDatabase.rawQuery("SELECT COUNT(*) FROM canciones WHERE carpeta=?", arrayOf(carpeta))
                .use { it.moveToFirst(); it.getInt(0) }
            return@coroutineScope ResultadoEscaneo(carpeta, 0, 0, total, false)
        }
        val db = base.writableDatabase
        val conocidas = HashMap<String, Triple<Long, Long, String?>>() // id -> (modificado, tamaño, lrc)
        db.rawQuery("SELECT id,modificado,tamano,lrc_uri FROM canciones WHERE carpeta=?", arrayOf(carpeta)).use { c ->
            while (c.moveToNext()) conocidas[c.getString(0)] = Triple(c.getLong(1), c.getLong(2), c.getString(3))
        }
        val vistas = HashSet<String>()
        val permiso = Semaphore(4)
        val pendientes = hallazgos.mapNotNull { h ->
            val id = idDe(h.uri)
            vistas += id
            val k = conocidas[id]
            if (k != null && k.first == h.modificado && k.second == h.tamano && k.third == h.lrcUri) null else Pair(id, h)
        }
        val leidas = pendientes.map { (id, h) ->
            async {
                permiso.withPermit {
                    val extension = Formatos.extensionDe(h.nombre)
                    val e = EtiquetasAudio.leer(contexto, Uri.parse(h.uri), extension)
                    Fila(
                        id, h, e?.titulo ?: h.nombre.substringBeforeLast('.'), e?.artista ?: "Artista desconocido",
                        e?.album ?: "Álbum desconocido", e?.duracionMs ?: 0, e?.pista ?: 0, e?.anio ?: 0, e?.genero ?: "",
                        EtiquetasAudio.formato(contexto, Uri.parse(h.uri), extension),
                    )
                }
            }
        }.awaitAll()

        val quitadas = conocidas.keys - vistas
        db.beginTransaction()
        try {
            for (f in leidas) {
                val v = ContentValues()
                v.put("id", f.id); v.put("uri", f.h.uri); v.put("titulo", f.titulo); v.put("artista", f.artista)
                v.put("album", f.album); v.put("duracion", f.duracion); v.put("pista", f.pista)
                v.put("formato", f.formato); v.put("carpeta", carpeta)
                v.put("lrc_uri", f.h.lrcUri); v.put("modificado", f.h.modificado); v.put("tamano", f.h.tamano); v.put("anio", f.anio); v.put("genero", f.genero)
                db.insertWithOnConflict("canciones", null, v, 5)
            }
            for (id in quitadas) db.delete("canciones", "id=?", arrayOf(id))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        ResultadoEscaneo(carpeta, leidas.size, quitadas.size, vistas.size, true)
    }

    override suspend fun guardarLetra(cancion: Cancion, texto: String) = withContext(Dispatchers.IO) {
        val db = base.writableDatabase
        if (texto.isBlank()) db.delete("letras", "cancion_id=?", arrayOf(cancion.id))
        else {
            val v = ContentValues()
            v.put("cancion_id", cancion.id); v.put("texto", texto)
            db.insertWithOnConflict("letras", null, v, 5)
        }
        indiceLetras.cambiada(cancion.id)
    }

    override suspend fun letraYaBuscada(cancionId: String): Boolean = withContext(Dispatchers.IO) {
        base.readableDatabase.rawQuery("SELECT 1 FROM letras_buscadas WHERE cancion_id=?", arrayOf(cancionId)).use { it.moveToFirst() }
    }

    override suspend fun marcarLetraBuscada(cancionId: String) = withContext(Dispatchers.IO) {
        base.writableDatabase.insertWithOnConflict("letras_buscadas", null, ContentValues().apply { put("cancion_id", cancionId) }, 4)
        Unit
    }

    override suspend fun letraDe(cancion: Cancion): Letra? = withContext(Dispatchers.IO) {
        // Primero la letra guardada en la app; si no hay, el .lrc junto al fichero.
        val propia = base.readableDatabase.rawQuery("SELECT texto FROM letras WHERE cancion_id=?", arrayOf(cancion.id))
            .use { if (it.moveToFirst()) it.getString(0) else null }
        if (propia != null) return@withContext LectorLrc.leer(propia)
        // Ignis Tube TV: la letra de las canciones del móvil la da el móvil.
        FuenteRemota.actual?.takeIf { it.esSuya(cancion) }?.let { return@withContext it.letra(cancion) }
        cancion.lrcUri?.let(::leerLrc)
    }

    private val indiceLetras = IndiceLetras(base, ::leerLrc)

    override fun buscarEnLetras(frase: String): Flow<List<dev.arranque.musica.domain.LetraEncontrada>> =
        kotlinx.coroutines.flow.flow { indiceLetras.buscar(frase, consultarCanciones(null, conEnLinea = true)).collect { emit(it) } }.flowOn(Dispatchers.IO)

    private fun leerLrc(uri: String): Letra? {
        return try {
            contexto.contentResolver.openInputStream(Uri.parse(uri))?.use { s ->
                LectorLrc.leer(String(s.leerHasta(256 * 1024), Charsets.UTF_8))
            }
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun forzarAnalisis() = withContext(Dispatchers.IO) {
        base.writableDatabase.execSQL("UPDATE canciones SET modificado=-1")
        avisar()
    }

    override suspend fun limpiarFaltantes(): Int = withContext(Dispatchers.IO) {
        val db = base.writableDatabase
        // Las del móvil emparejado (Ignis Tube TV) no son archivos de aquí: las quita la sincronización.
        val ids = db.rawQuery("SELECT id,uri FROM canciones WHERE carpeta<>? AND carpeta<>?", arrayOf(FuenteRemota.CARPETA, dev.arranque.musica.domain.UriEnLinea.CARPETA)).use { c -> buildList { while (c.moveToNext()) add(c.getString(0) to c.getString(1)) } }
        var quitadas = 0
        for ((id, uri) in ids) {
            val existe = try { contexto.contentResolver.openFileDescriptor(Uri.parse(uri), "r")?.use { true } ?: false } catch (_: Exception) { false }
            if (!existe) { db.delete("canciones", "id=?", arrayOf(id)); quitadas++ }
        }
        if (quitadas > 0) avisar()
        quitadas
    }

    override suspend fun limpiarBiblioteca() = withContext(Dispatchers.IO) {
        // Las de YouTube guardadas en listas (Ignis Tube) no son de la biblioteca: se quedan.
        base.writableDatabase.delete("canciones", "carpeta<>? AND carpeta<>?", arrayOf(dev.arranque.musica.domain.UriEnLinea.CARPETA, Copias.CARPETA))
        avisar()
    }

    // ---------- Etiquetas propias ----------

    override suspend fun guardarEtiquetas(ids: List<String>, titulo: String?, artista: String?, album: String?) = withContext(Dispatchers.IO) {
        fun limpio(t: String?) = t?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
        val nuevo = Triple(limpio(titulo), limpio(artista), limpio(album))
        val db = base.writableDatabase
        db.beginTransaction()
        try {
            for (id in ids) {
                val previo = db.rawQuery("SELECT titulo,artista,album FROM etiquetas_propias WHERE cancion_id=?", arrayOf(id))
                    .use { if (it.moveToFirst()) Triple(it.getString(0), it.getString(1), it.getString(2)) else Triple(null, null, null) }
                val v = ContentValues()
                v.put("cancion_id", id)
                v.put("titulo", nuevo.first ?: previo.first); v.put("artista", nuevo.second ?: previo.second); v.put("album", nuevo.third ?: previo.third)
                db.insertWithOnConflict("etiquetas_propias", null, v, 5)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        avisar()
    }

    override suspend fun restaurarEtiquetas(ids: List<String>) = withContext(Dispatchers.IO) {
        val db = base.writableDatabase
        db.beginTransaction()
        try {
            for (id in ids) db.delete("etiquetas_propias", "cancion_id=?", arrayOf(id))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        avisar()
    }

    // ---------- Duplicados ----------

    override val cantidadOcultas: Flow<Int> = cambios.map {
        base.readableDatabase.rawQuery("SELECT COUNT(*) FROM ocultas", null).use { it.moveToFirst(); it.getInt(0) }
    }.flowOn(Dispatchers.IO).distinctUntilChanged()

    override suspend fun ocultar(ids: List<String>) = withContext(Dispatchers.IO) {
        val db = base.writableDatabase
        db.beginTransaction()
        try {
            for (id in ids) db.insertWithOnConflict("ocultas", null, ContentValues().apply { put("cancion_id", id) }, 4)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        avisar()
    }

    override suspend fun restaurarOcultas(): Int = withContext(Dispatchers.IO) {
        val n = base.writableDatabase.delete("ocultas", null, null)
        if (n > 0) avisar()
        n
    }

    override suspend fun eliminarArchivos(ids: List<String>): Int = withContext(Dispatchers.IO) {
        val db = base.writableDatabase
        var borradas = 0
        for (id in ids) {
            // La ruta sale de la biblioteca, nunca de quien llama: solo se pueden borrar ficheros que la app ya conoce.
            val uri = db.rawQuery("SELECT uri FROM canciones WHERE id=?", arrayOf(id)).use { if (it.moveToFirst()) it.getString(0) else null } ?: continue
            val ok = try { android.provider.DocumentsContract.deleteDocument(contexto.contentResolver, Uri.parse(uri)) } catch (_: Exception) { false }
            if (ok) {
                db.delete("canciones", "id=?", arrayOf(id))
                db.delete("ocultas", "cancion_id=?", arrayOf(id))
                db.delete("canciones", "uri=? AND carpeta=?", arrayOf(uri, Copias.GEMELA))
                borradas++
            }
        }
        if (borradas > 0) avisar()
        borradas
    }

    // ---------- Estadísticas ----------

    private val ambitoEscritura = kotlinx.coroutines.CoroutineScope(Dispatchers.IO + kotlinx.coroutines.SupervisorJob())

    private var ultimoAviso = 0L

    override fun registrar(cancionId: String, ms: Long, nueva: Boolean) {
        ambitoEscritura.launch {
            val db = base.writableDatabase
            val ahora = System.currentTimeMillis()
            val v = if (nueva) 1 else 0
            db.execSQL(
                "INSERT INTO escuchas(cancion_id,veces,ms,ultima) VALUES(?,?,?,?) ON CONFLICT(cancion_id) DO UPDATE SET veces=veces+?, ms=ms+?, ultima=?",
                arrayOf<Any>(cancionId, v, ms, ahora, v, ms, ahora),
            )
            val dia = java.time.LocalDate.now().toEpochDay()
            val hora = java.time.LocalTime.now().hour
            db.execSQL(
                "INSERT INTO escuchas_dia(cancion_id,dia,hora,veces,ms) VALUES(?,?,?,?,?) ON CONFLICT(cancion_id,dia,hora) DO UPDATE SET veces=veces+?, ms=ms+?",
                arrayOf<Any>(cancionId, dia, hora, v, ms, v, ms),
            )
            // Avisar a las pantallas reconsulta toda la biblioteca: se hace al contar una reproducción nueva y, como mucho, una vez por minuto.
            if (nueva || ahora - ultimoAviso > 60_000) { ultimoAviso = ahora; avisar() }
        }
    }

    private class FilaEscucha(val id: String, val veces: Int, val ms: Long, val ultima: Long)

    private fun construirResumen(porId: Map<String, Cancion>, filas: List<FilaEscucha>): ResumenEscucha {
        val conCancion = filas.mapNotNull { f -> porId[f.id]?.let { c -> Triple(c, f.veces, f.ms) to f.ultima } }
        return ResumenEscucha(
            totalMs = filas.sumOf { it.ms },
            reproducciones = filas.sumOf { it.veces },
            topCanciones = conCancion.map { it.first }.filter { it.second > 0 }.sortedByDescending { it.second }.take(10).map { it.first to it.second },
            topArtistas = topArtistas(conCancion.map { it.first.first to it.first.third }),
            recientes = conCancion.sortedByDescending { it.second }.take(15).map { it.first.first },
        )
    }

    override val resumen: Flow<ResumenEscucha> = cambios.map {
        val porId = consultarCanciones(null, conEnLinea = true).associateBy { it.id }
        val filas = base.readableDatabase.rawQuery("SELECT cancion_id,veces,ms,ultima FROM escuchas", null).use { c ->
            buildList { while (c.moveToNext()) add(FilaEscucha(c.getString(0), c.getInt(1), c.getLong(2), c.getLong(3))) }
        }
        construirResumen(porId, filas)
    }.flowOn(Dispatchers.IO).conflate()

    override fun resumenDe(periodo: Periodo): Flow<ResumenEscucha> {
        if (periodo == Periodo.TODO) return resumen
        return cambios.map {
            val desde = java.time.LocalDate.now().toEpochDay() - periodo.dias + 1
            val porId = consultarCanciones(null, conEnLinea = true).associateBy { it.id }
            val filas = base.readableDatabase.rawQuery(
                "SELECT cancion_id,SUM(veces),SUM(ms),MAX(dia) FROM escuchas_dia WHERE dia>=? GROUP BY cancion_id", arrayOf(desde.toString()),
            ).use { c -> buildList { while (c.moveToNext()) add(FilaEscucha(c.getString(0), c.getInt(1), c.getLong(2), c.getLong(3) * 86_400_000L)) } }
            construirResumen(porId, filas)
        }.flowOn(Dispatchers.IO).conflate()
    }

    override val escuchas: Flow<Map<String, Escucha>> = cambios.map {
        val db = base.readableDatabase
        val horas = HashMap<String, LongArray>()
        db.rawQuery("SELECT cancion_id,hora,SUM(ms) FROM escuchas_dia GROUP BY cancion_id,hora", null).use { c ->
            while (c.moveToNext()) horas.getOrPut(c.getString(0)) { LongArray(24) }[c.getInt(1).coerceIn(0, 23)] = c.getLong(2)
        }
        buildMap {
            db.rawQuery("SELECT cancion_id,veces,ms,ultima FROM escuchas", null).use { c ->
                while (c.moveToNext()) put(c.getString(0), Escucha(c.getInt(1), c.getLong(2), c.getLong(3), horas[c.getString(0)] ?: LongArray(24)))
            }
        }
    }.flowOn(Dispatchers.IO).conflate()

    override val historial: Flow<List<FilaHistorial>> = cambios.map {
        base.readableDatabase.rawQuery("SELECT d.cancion_id,d.dia,d.hora,d.veces,d.ms,COALESCE(e.ultima,0) FROM escuchas_dia d LEFT JOIN escuchas e ON e.cancion_id=d.cancion_id", null).use { c ->
            ArrayList<FilaHistorial>(c.count).apply { while (c.moveToNext()) add(FilaHistorial(c.getString(0), c.getLong(1), c.getInt(2), c.getInt(3), c.getLong(4), c.getLong(5))) }
        }
    }.flowOn(Dispatchers.IO).conflate()

    override val escuchables: Flow<List<Cancion>> = cambios.map { consultarCanciones(null, conEnLinea = true) }.flowOn(Dispatchers.IO).conflate().distinctUntilChanged()

    // ---------- Copia de seguridad y .m3u ----------

    private val copia by lazy { CopiaSeguridad(contexto, base) { avisar() } }

    override suspend fun exportarCopia(destinoUri: String) = copia.exportar(Uri.parse(destinoUri))
    override suspend fun importarCopia(origenUri: String) = copia.importar(Uri.parse(origenUri))
    override suspend fun exportarM3u(listaId: Long, destinoUri: String) = copia.exportarM3u(listaId, Uri.parse(destinoUri))
    override suspend fun importarM3u(origenUri: String, nombreLista: String): String {
        val canciones = withContext(Dispatchers.IO) { consultarCanciones(null) }
        return copia.importarM3u(
            Uri.parse(origenUri), nombreLista, canciones,
            crearLista = { n -> base.writableDatabase.insert("listas", null, ContentValues().apply { put("nombre", n) }) },
            anadir = { lista, id ->
                val db = base.writableDatabase
                val orden = db.rawQuery("SELECT COALESCE(MAX(orden),-1)+1 FROM lista_canciones WHERE lista_id=?", arrayOf(lista.toString())).use { it.moveToFirst(); it.getInt(0) }
                db.insertWithOnConflict("lista_canciones", null, ContentValues().apply { put("lista_id", lista); put("cancion_id", id); put("orden", orden) }, 4)
            },
        ).also { avisar() }
    }

    // ---------- Favoritos ----------

    override val favoritos: Flow<Set<String>> = cambios.map {
        val db = base.readableDatabase
        val ids = db.rawQuery("SELECT cancion_id FROM favoritos", null).use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }
        // La que se marcó en el otro aparato con su id también lo es aquí con el nuestro.
        ids + db.rawQuery("SELECT g.id,o.id FROM canciones g JOIN canciones o ON o.uri=g.uri AND o.id<>g.id WHERE g.carpeta=? AND g.id IN (SELECT cancion_id FROM favoritos)", arrayOf(Copias.GEMELA))
            .use { c -> buildSet { while (c.moveToNext()) add(c.getString(1)) } }
    }.flowOn(Dispatchers.IO).distinctUntilChanged()

    override suspend fun alternarFavorito(cancionId: String) = withContext(Dispatchers.IO) {
        val db = base.writableDatabase
        val ya = iguales(cancionId).count { db.delete("favoritos", "cancion_id=?", arrayOf(it)) > 0 } > 0
        if (ya) Unit
        else db.insertWithOnConflict("favoritos", null, ContentValues().apply { put("cancion_id", cancionId); put("fecha", System.currentTimeMillis()) }, 4)
        avisar()
    }

    /** Cada artista de una canción con varios suma el tiempo entero de esa canción; «dn.aire» y «Dn.Aire» cuentan como uno. */
    private fun topArtistas(escuchas: List<Pair<Cancion, Long>>): List<Pair<String, Long>> {
        val ms = HashMap<String, Long>()
        val formas = HashMap<String, HashMap<String, Int>>()
        for ((c, t) in escuchas) for (a in c.artistas) {
            val k = Artistas.clave(a)
            ms.merge(k, t, Long::plus)
            formas.getOrPut(k) { HashMap() }.merge(a, 1, Int::plus)
        }
        return ms.entries.sortedByDescending { it.value }.take(20).map { Artistas.elegirNombre(formas.getValue(it.key)) to it.value }
    }

    override suspend fun borrar() = withContext(Dispatchers.IO) {
        base.writableDatabase.delete("escuchas", null, null)
        base.writableDatabase.delete("escuchas_dia", null, null)
        avisar()
    }

    // ---------- Listas compartidas entre aparatos (SincroniaListas) ----------

    /** Una lista tal como está guardada: también las canciones que en este aparato no se pueden oír. */
    class ListaGuardada(val id: Long, val nombre: String, val descripcion: String, val canciones: List<String>)

    val hayCambios: Flow<Int> = cambios

    fun leerListas(): List<ListaGuardada> = base.readableDatabase.let { db ->
        val ids = HashMap<Long, MutableList<String>>()
        db.rawQuery("SELECT lista_id,cancion_id FROM lista_canciones ORDER BY lista_id,orden", null).use { c -> while (c.moveToNext()) ids.getOrPut(c.getLong(0)) { ArrayList() } += c.getString(1) }
        db.rawQuery("SELECT id,nombre,descripcion FROM listas ORDER BY id", null).use { c -> buildList { while (c.moveToNext()) add(ListaGuardada(c.getLong(0), c.getString(1), c.getString(2).orEmpty(), ids[c.getLong(0)].orEmpty())) } }
    }
    fun leerFavoritas(): List<String> = base.readableDatabase.rawQuery("SELECT cancion_id FROM favoritos ORDER BY fecha,cancion_id", null).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }

    /** Los datos de las que están en este aparato (o guardadas de YouTube), por id. */
    fun datosDe(ids: Set<String>): Map<String, Cancion> = HashMap<String, Cancion>().also { r ->
        for (grupo in ids.chunked(500)) base.readableDatabase.rawQuery("SELECT $COLUMNAS FROM canciones c LEFT JOIN etiquetas_propias e ON e.cancion_id=c.id WHERE c.id IN (${grupo.joinToString(",") { "?" }})", grupo.toTypedArray())
            .use { c -> while (c.moveToNext()) deFila(c).let { r[it.id] = it } }
    }

    /**
     * Deja las listas y las favoritas como diga la sincronización, de una vez. `id` null crea la lista; devuelve el id de cada una, en
     * el mismo orden. Las canciones que no estén aquí se apuntan igual y salen en cuanto se tengan.
     */
    suspend fun ponerListas(listas: List<Pair<Long?, ListaGuardada>>, borradas: List<Long>, favoritas: List<Pair<String, Long>>, deYouTube: List<Cancion>): List<Long> {
        guardarEnLinea(deYouTube)
        borradas.forEach { eliminar(it) }
        return withContext(Dispatchers.IO) {
            val db = base.writableDatabase
            db.beginTransaction()
            try {
                val hay = leerListas().associateBy { it.id }
                val ids = listas.map { (id, l) ->
                    val v = ContentValues().apply { put("nombre", l.nombre); put("descripcion", l.descripcion) }
                    val antes = id?.let { hay[it] }
                    val suya = if (antes == null) db.insert("listas", null, v) else id.also { if (antes.nombre != l.nombre || antes.descripcion != l.descripcion) db.update("listas", v, "id=?", arrayOf(id.toString())) }
                    if (antes?.canciones != l.canciones) {
                        db.delete("lista_canciones", "lista_id=?", arrayOf(suya.toString()))
                        l.canciones.forEachIndexed { i, c -> db.insertWithOnConflict("lista_canciones", null, ContentValues().apply { put("lista_id", suya); put("cancion_id", c); put("orden", i) }, 4) }
                    }
                    suya
                }
                if (leerFavoritas().toSet() != favoritas.map { it.first }.toSet()) {
                    db.delete("favoritos", null, null)
                    for ((c, fecha) in favoritas) db.insertWithOnConflict("favoritos", null, ContentValues().apply { put("cancion_id", c); put("fecha", fecha) }, 4)
                }
                db.setTransactionSuccessful()
                ids
            } finally {
                db.endTransaction()
            }
        }.also { avisar() }
    }

    // ---------- Listas ----------

    override val listas: Flow<List<ListaReproduccion>> = cambios.map {
        base.readableDatabase.rawQuery(
            "SELECT l.id,l.nombre,(SELECT COUNT(*) FROM lista_canciones lc JOIN canciones c ON c.id=lc.cancion_id WHERE lc.lista_id=l.id AND $NO_REPETIDA)," +
                "(SELECT COALESCE(SUM(c.duracion),0) FROM lista_canciones lc JOIN canciones c ON c.id=lc.cancion_id WHERE lc.lista_id=l.id AND $NO_REPETIDA)," +
                "l.descripcion,l.portada," +
                "COALESCE((SELECT c.uri FROM canciones c WHERE c.id=l.portada_cancion)," +
                "(SELECT c.uri FROM lista_canciones lc JOIN canciones c ON c.id=lc.cancion_id WHERE lc.lista_id=l.id ORDER BY lc.orden LIMIT 1)),l.portada_cancion " +
                "FROM listas l ORDER BY l.nombre COLLATE NOCASE", null,
        ).use { c -> buildList { while (c.moveToNext()) add(ListaReproduccion(c.getLong(0), c.getString(1), c.getInt(2), c.getLong(3), c.getString(4), c.getString(5)?.let { f -> File(carpetaPortadas(), File(f).name).path }, c.getString(6), c.getString(7))) } }
    }.flowOn(Dispatchers.IO).conflate()

    override fun cancionesDe(listaId: Long): Flow<List<Cancion>> = cambios.map { consultarCanciones(listaId) }.flowOn(Dispatchers.IO).conflate()

    override fun listasDe(cancionId: String): Flow<Set<Long>> = cambios.map {
        iguales(cancionId).flatMapTo(HashSet<Long>()) { id ->
            base.readableDatabase.rawQuery("SELECT lista_id FROM lista_canciones WHERE cancion_id=?", arrayOf(id)).use { c -> buildList { while (c.moveToNext()) add(c.getLong(0)) } }
        }.toSet()
    }.flowOn(Dispatchers.IO).distinctUntilChanged()

    override suspend fun crear(nombre: String): Long = withContext(Dispatchers.IO) {
        base.writableDatabase.insert("listas", null, ContentValues().apply { put("nombre", nombre) }).also { avisar() }
    }

    override suspend fun renombrar(listaId: Long, nombre: String) = withContext(Dispatchers.IO) {
        base.writableDatabase.update("listas", ContentValues().apply { put("nombre", nombre) }, "id=?", arrayOf(listaId.toString()))
        avisar()
    }

    private fun carpetaPortadas() = File(contexto.filesDir, "portadas_listas").apply { mkdirs() }

    override suspend fun editar(listaId: Long, nombre: String, descripcion: String) = withContext(Dispatchers.IO) {
        val v = ContentValues().apply { put("nombre", nombre); put("descripcion", descripcion) }
        base.writableDatabase.update("listas", v, "id=?", arrayOf(listaId.toString()))
        avisar()
    }

    override suspend fun fijarPortada(listaId: Long, imagenUri: String?): Unit = withContext(Dispatchers.IO) {
        val db = base.writableDatabase
        val previa = db.rawQuery("SELECT portada FROM listas WHERE id=?", arrayOf(listaId.toString())).use { if (it.moveToFirst()) it.getString(0) else null }
        var nueva: String? = null
        if (imagenUri != null) {
            val bmp = prepararPortada(Uri.parse(imagenUri)) ?: return@withContext
            // El nombre sale del id (un número) y de la hora: nada que venga de fuera forma parte de la ruta.
            nueva = "${listaId}_${System.currentTimeMillis()}.jpg"
            File(carpetaPortadas(), nueva).outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, it) }
        }
        db.update("listas", ContentValues().apply { put("portada", nueva); putNull("portada_cancion") }, "id=?", arrayOf(listaId.toString()))
        previa?.let { File(carpetaPortadas(), File(it).name).delete() }
        avisar()
    }

    override suspend fun fijarPortadaCancion(listaId: Long, cancionId: String?): Unit = withContext(Dispatchers.IO) {
        val db = base.writableDatabase
        val previa = db.rawQuery("SELECT portada FROM listas WHERE id=?", arrayOf(listaId.toString())).use { if (it.moveToFirst()) it.getString(0) else null }
        db.update("listas", ContentValues().apply { putNull("portada"); if (cancionId != null) put("portada_cancion", cancionId) else putNull("portada_cancion") }, "id=?", arrayOf(listaId.toString()))
        previa?.let { File(carpetaPortadas(), File(it).name).delete() }
        avisar()
    }

    /** Lee la imagen elegida (máx. 12 MB), la recorta en cuadrado y la reduce a 800 px. */
    private fun prepararPortada(uri: Uri): android.graphics.Bitmap? = try {
        val bytes = contexto.contentResolver.openInputStream(uri)?.use { it.leerHasta(12 * 1024 * 1024) } ?: return null
        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        var muestra = 1
        while (o.outWidth / (muestra * 2) >= 800 && o.outHeight / (muestra * 2) >= 800) muestra *= 2
        val b = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = muestra })
        if (b == null) null else {
            val lado = minOf(b.width, b.height)
            val cuadrada = android.graphics.Bitmap.createBitmap(b, (b.width - lado) / 2, (b.height - lado) / 2, lado, lado)
            if (lado > 800) android.graphics.Bitmap.createScaledBitmap(cuadrada, 800, 800, true) else cuadrada
        }
    } catch (_: Exception) {
        null
    }

    override suspend fun eliminar(listaId: Long) = withContext(Dispatchers.IO) {
        base.readableDatabase.rawQuery("SELECT portada FROM listas WHERE id=?", arrayOf(listaId.toString())).use { if (it.moveToFirst()) it.getString(0) else null }
            ?.let { File(carpetaPortadas(), File(it).name).delete() }
        base.writableDatabase.delete("listas", "id=?", arrayOf(listaId.toString()))
        avisar()
    }

    override suspend fun anadir(listaId: Long, cancionId: String) = withContext(Dispatchers.IO) {
        val db = base.writableDatabase
        // Puede estar ya con el id que tiene en el otro aparato.
        if (iguales(cancionId).any { x -> x != cancionId && db.rawQuery("SELECT 1 FROM lista_canciones WHERE lista_id=? AND cancion_id=?", arrayOf(listaId.toString(), x)).use { it.moveToFirst() } }) return@withContext
        val orden = db.rawQuery("SELECT COALESCE(MAX(orden),-1)+1 FROM lista_canciones WHERE lista_id=?", arrayOf(listaId.toString()))
            .use { it.moveToFirst(); it.getInt(0) }
        val v = ContentValues()
        v.put("lista_id", listaId); v.put("cancion_id", cancionId); v.put("orden", orden)
        db.insertWithOnConflict("lista_canciones", null, v, 4)
        avisar()
    }

    override suspend fun quitar(listaId: Long, cancionId: String) = withContext(Dispatchers.IO) {
        for (id in iguales(cancionId)) base.writableDatabase.delete("lista_canciones", "lista_id=? AND cancion_id=?", arrayOf(listaId.toString(), id))
        avisar()
    }

    override suspend fun mover(listaId: Long, desde: Int, hasta: Int) = withContext(Dispatchers.IO) {
        val ids = base.readableDatabase.rawQuery("SELECT cancion_id FROM lista_canciones WHERE lista_id=? ORDER BY orden", arrayOf(listaId.toString()))
            .use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }.toMutableList()
        // Las posiciones son de las que se ven: puede haber otras que solo están en otro aparato.
        val vistas = consultarCanciones(listaId).map { it.id }
        if (desde !in vistas.indices || hasta !in vistas.indices || desde == hasta) return@withContext
        ids.remove(vistas[desde])
        ids.add(ids.indexOf(vistas[hasta]) + (if (hasta > desde) 1 else 0), vistas[desde])
        val db = base.writableDatabase
        db.beginTransaction()
        try {
            ids.forEachIndexed { i, id ->
                db.update("lista_canciones", ContentValues().apply { put("orden", i) }, "lista_id=? AND cancion_id=?", arrayOf(listaId.toString(), id))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        avisar()
    }

    // ---------- Transiciones entre canciones ----------

    override suspend fun entre(deId: String, aId: String): Transicion? = withContext(Dispatchers.IO) {
        base.readableDatabase.rawQuery("SELECT estilo, segundos, salida_ms, entrada_ms, duracion_ms, curvas FROM transiciones WHERE de_id=? AND a_id=?", arrayOf(deId, aId)).use { c ->
            if (!c.moveToFirst()) null else transicionDe(c, 0)
        }
    }

    /**
     * La transición en las columnas estilo, segundos, salida_ms, entrada_ms, duracion_ms y curvas a partir de `desde`;
     * null si el estilo no existe.
     */
    private fun transicionDe(c: android.database.Cursor, desde: Int): Transicion? =
        EstiloTransicion.entries.firstOrNull { it.name == c.getString(desde) }?.let {
            Transicion(
                it, c.getInt(desde + 1),
                salidaMs = if (c.isNull(desde + 2)) null else c.getLong(desde + 2),
                entradaMs = if (c.isNull(desde + 3)) null else c.getLong(desde + 3),
                duracionMs = if (c.isNull(desde + 4)) null else c.getLong(desde + 4),
                curvas = dev.arranque.musica.red.CurvasRed.leer(c.getString(desde + 5)),
            )
        }

    override suspend fun guardar(deId: String, aId: String, transicion: Transicion?) = withContext(Dispatchers.IO) {
        val db = base.writableDatabase
        if (transicion == null) db.delete("transiciones", "de_id=? AND a_id=?", arrayOf(deId, aId))
        else db.insertWithOnConflict("transiciones", null, ContentValues().apply {
            put("de_id", deId); put("a_id", aId); put("estilo", transicion.estilo.name)
            put("segundos", transicion.segundos.coerceIn(Transicion.MIN_SEG, Transicion.MAX_SEG))
            put("salida_ms", transicion.salidaMs); put("entrada_ms", transicion.entradaMs)
            put("duracion_ms", transicion.duracionMs); put("curvas", dev.arranque.musica.red.CurvasRed.escribir(transicion.curvas))
        }, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
        Unit
    }

    override suspend fun todas(): Map<Pair<String, String>, Transicion> = withContext(Dispatchers.IO) {
        base.readableDatabase.rawQuery("SELECT de_id, a_id, estilo, segundos, salida_ms, entrada_ms, duracion_ms, curvas FROM transiciones", null).use { c ->
            buildMap {
                while (c.moveToNext()) {
                    val t = transicionDe(c, 2) ?: continue
                    put(c.getString(0) to c.getString(1), t)
                }
            }
        }
    }

    // ---------- Versión elegida de cada canción de YouTube Music ----------

    override val elegidas: Flow<Map<String, String?>> = cambios.map {
        base.readableDatabase.rawQuery("SELECT enlinea_id, cancion_id FROM versiones_elegidas", null).use { c ->
            buildMap<String, String?> { while (c.moveToNext()) put(c.getString(0), if (c.isNull(1)) null else c.getString(1)) }
        }
    }.flowOn(Dispatchers.IO).conflate().distinctUntilChanged()

    private fun anotarVersion(db: android.database.sqlite.SQLiteDatabase, enLineaId: String, cancionId: String?) =
        db.insertWithOnConflict("versiones_elegidas", null, ContentValues().apply { put("enlinea_id", enLineaId); put("cancion_id", cancionId) }, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)

    override suspend fun elegir(enLineaId: String, cancionId: String?) {
        withContext(Dispatchers.IO) { anotarVersion(base.writableDatabase, enLineaId, cancionId) }
        avisar()
    }

    override suspend fun olvidarEleccion(enLineaId: String) {
        withContext(Dispatchers.IO) { base.writableDatabase.delete("versiones_elegidas", "enlinea_id=?", arrayOf(enLineaId)) }
        avisar()
    }

    override suspend fun sustituirElegidas(todas: Map<String, String?>) {
        if (todas == elegidas.first()) return
        withContext(Dispatchers.IO) {
            val db = base.writableDatabase
            db.beginTransaction()
            try {
                db.delete("versiones_elegidas", null, null)
                for ((enLinea, cancion) in todas) anotarVersion(db, enLinea, cancion)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
        avisar()
    }

    // ---------- Listas por reglas ----------

    override val porReglas: Flow<List<dev.arranque.musica.domain.ListaPorReglas>> = cambios.map {
        base.readableDatabase.rawQuery("SELECT datos FROM listas_reglas", null).use { c -> buildList { while (c.moveToNext()) dev.arranque.musica.domain.ListaPorReglas.leer(c.getString(0))?.let(::add) } }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.nombre })
    }.flowOn(Dispatchers.IO).conflate().distinctUntilChanged()

    override suspend fun guardarReglas(l: dev.arranque.musica.domain.ListaPorReglas) {
        withContext(Dispatchers.IO) {
            base.writableDatabase.insertWithOnConflict(
                "listas_reglas", null, ContentValues().apply { put("id", l.id); put("datos", dev.arranque.musica.domain.ListaPorReglas.escribir(l)) }, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE,
            )
        }
        avisar()
    }

    override suspend fun borrarReglas(id: String) {
        withContext(Dispatchers.IO) {
            base.writableDatabase.delete("listas_reglas", "id=?", arrayOf(id))
            // Y su mezcla guardada, que ya no la usa nadie.
            base.writableDatabase.delete("mezclas_mix", "clave=?", arrayOf(dev.arranque.musica.domain.ListaPorReglas.CLAVE + id))
        }
        avisar()
    }

    // ---------- Mezcla guardada de cada lista ----------

    /**
     * Tabla, columna y valor de la clave: las listas propias van en `mezclas` (se borran con la lista) y los mixes
     * automáticos, en `mezclas_mix`.
     */
    private fun dondeMezcla(clave: String): Triple<String, String, String>? {
        ClaveMezcla.listaId(clave)?.let { return Triple("mezclas", "lista_id", it.toString()) }
        ClaveMezcla.mixClave(clave)?.let { return Triple("mezclas_mix", "clave", it) }
        return null
    }

    override suspend fun mezclaDe(clave: String): List<String> = withContext(Dispatchers.IO) {
        val (tabla, columna, valor) = dondeMezcla(clave) ?: return@withContext emptyList()
        base.readableDatabase.rawQuery("SELECT cancion_id FROM $tabla WHERE $columna=? ORDER BY posicion", arrayOf(valor)).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }
        }
    }

    override suspend fun guardarMezcla(clave: String, ids: List<String>) = withContext(Dispatchers.IO) {
        val (tabla, columna, valor) = dondeMezcla(clave) ?: return@withContext
        val db = base.writableDatabase
        db.beginTransaction()
        try {
            db.delete(tabla, "$columna=?", arrayOf(valor))
            ids.forEachIndexed { i, id ->
                db.insert(tabla, null, ContentValues().apply { put(columna, valor); put("posicion", i); put("cancion_id", id) })
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override suspend fun borrarMezcla(clave: String) = withContext(Dispatchers.IO) {
        val (tabla, columna, valor) = dondeMezcla(clave) ?: return@withContext
        base.writableDatabase.delete(tabla, "$columna=?", arrayOf(valor))
        Unit
    }

    // ---------- Descartes de «Descubrir» ----------

    override suspend fun descartadas(listaId: Long): Set<String> = withContext(Dispatchers.IO) {
        base.readableDatabase.rawQuery("SELECT cancion_id FROM descartes WHERE lista_id=?", arrayOf(listaId.toString()))
            .use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }
    }

    override suspend fun descartar(listaId: Long, cancionId: String) = withContext(Dispatchers.IO) {
        base.writableDatabase.insertWithOnConflict("descartes", null, ContentValues().apply { put("lista_id", listaId); put("cancion_id", cancionId) }, android.database.sqlite.SQLiteDatabase.CONFLICT_IGNORE)
        Unit
    }

    override suspend fun recuperar(listaId: Long, cancionId: String) = withContext(Dispatchers.IO) {
        base.writableDatabase.delete("descartes", "lista_id=? AND cancion_id=?", arrayOf(listaId.toString(), cancionId))
        Unit
    }

    override suspend fun olvidarDescartes(listaId: Long): Int = withContext(Dispatchers.IO) {
        base.writableDatabase.delete("descartes", "lista_id=?", arrayOf(listaId.toString()))
    }

    // ---------- Análisis del sonido ----------

    /** Lo analizado, también con cálculos algo más antiguos (tempo y tonalidad valen): se reanaliza en segundo plano. */
    override suspend fun guardado(cancionId: String): AnalisisCancion? = withContext(Dispatchers.IO) {
        base.readableDatabase.rawQuery(
            "SELECT $COLUMNAS_ANALISIS FROM analisis WHERE cancion_id=? AND version>=?",
            arrayOf(cancionId, AnalizadorArchivo.VERSION_MINIMA.toString()),
        ).use { c -> if (c.moveToFirst()) analisisDe(c, 0) else null }
    }

    override suspend fun todosGuardados(): Map<String, AnalisisCancion> = withContext(Dispatchers.IO) {
        base.readableDatabase.rawQuery(
            "SELECT cancion_id, $COLUMNAS_ANALISIS FROM analisis WHERE version>=?", arrayOf(AnalizadorArchivo.VERSION_MINIMA.toString()),
        ).use { c -> buildMap { while (c.moveToNext()) put(c.getString(0), analisisDe(c, 1)) } }
    }

    private fun analisisDe(c: android.database.Cursor, desde: Int): AnalisisCancion {
        fun largo(i: Int) = if (c.isNull(desde + i)) null else c.getLong(desde + i)
        return AnalisisCancion(
            finSonidoMs = largo(0),
            bpm = if (c.isNull(desde + 1)) null else c.getFloat(desde + 1),
            camelot = Camelot.leer(c.getString(desde + 2)),
            introFinMs = largo(3), outroInicioMs = largo(4), compasInicioMs = largo(5), compasFinMs = largo(6),
        )
    }

    /** Un estribillo a la vez: decodificar la canción entera cuesta, y la tarjeta actual y la de detrás lo piden juntas. */
    private val calculandoEstribillo = Mutex()

    override suspend fun necesitaEstribillo(cancionId: String): Boolean = withContext(Dispatchers.IO) {
        base.readableDatabase.rawQuery("SELECT version FROM estribillos WHERE cancion_id=?", arrayOf(cancionId))
            .use { !it.moveToFirst() || it.getInt(0) < AnalizadorArchivo.VERSION_ESTRIBILLO }
    }

    override suspend fun estribillo(cancion: Cancion, actualizar: Boolean): Long? = withContext(Dispatchers.IO) {
        /** Lo guardado (-1: no se pudo) y con qué versión. */
        fun leido(): Pair<Long, Int>? = base.readableDatabase.rawQuery("SELECT ms, version FROM estribillos WHERE cancion_id=?", arrayOf(cancion.id))
            .use { if (it.moveToFirst()) it.getLong(0) to it.getInt(1) else null }
        fun vale(g: Pair<Long, Int>?) = g != null && (!actualizar || g.second >= AnalizadorArchivo.VERSION_ESTRIBILLO)
        leido().takeIf(::vale)?.let { return@withContext it.first.takeIf { ms -> ms >= 0 } }
        calculandoEstribillo.withLock {
            leido().takeIf(::vale)?.let { return@withLock it.first.takeIf { ms -> ms >= 0 } }
            val t0 = android.os.SystemClock.elapsedRealtime()
            // La letra sincronizada lo dice al momento; si no hay, se escucha la canción.
            val deLetra = try { letraDe(cancion)?.let(EstribilloLetra::buscar) } catch (_: Exception) { null }
            val ms = deLetra ?: AnalizadorArchivo.estribillo(contexto, cancion)
            Tiempos.anotar("estribillo «${cancion.titulo}» (${if (deLetra != null) "letra" else cancion.formato})", t0)
            // Que entre con el «1» del compás, si se conoce y queda cerca (antes del verso, si es por la letra).
            val cuadrado = ms?.let { e -> guardado(cancion.id)?.compasCerca(e, antes = true)?.takeIf { it >= 0 && kotlin.math.abs(it - e) <= 2_500 } ?: e }
            // -1: no se pudo (sin letra y con un formato que solo abre el reproductor); así no se vuelve a intentar.
            base.writableDatabase.insertWithOnConflict("estribillos", null, ContentValues().apply {
                put("cancion_id", cancion.id); put("ms", cuadrado ?: -1L); put("version", AnalizadorArchivo.VERSION_ESTRIBILLO)
            }, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
            cuadrado
        }
    }

    override suspend fun necesitaAnalisis(cancionId: String): Boolean = withContext(Dispatchers.IO) {
        base.readableDatabase.rawQuery("SELECT version FROM analisis WHERE cancion_id=?", arrayOf(cancionId)).use { c ->
            !c.moveToFirst() || c.getInt(0) < AnalizadorArchivo.VERSION
        }
    }

    override suspend fun cuantasAnalizadas(): Int = withContext(Dispatchers.IO) {
        base.readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM analisis a JOIN canciones c ON c.id = a.cancion_id WHERE a.version=?",
            arrayOf(AnalizadorArchivo.VERSION.toString()),
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    override suspend fun analizar(cancion: Cancion, actualizar: Boolean): AnalisisCancion {
        if (!actualizar || !necesitaAnalisis(cancion.id)) guardado(cancion.id)?.let { return it }
        // Ignis Tube TV: lo analiza el móvil; aquí solo se lee (y, si aún no lo tiene, nada: no se guarda).
        val remota = FuenteRemota.actual?.takeIf { it.esSuya(cancion) }
        val delMovil = remota?.analisis(cancion)
        if (remota != null && delMovil == null) return AnalisisCancion()
        return withContext(Dispatchers.IO) {
            val a = delMovil ?: AnalizadorArchivo.analizar(contexto, cancion)
            base.writableDatabase.insertWithOnConflict("analisis", null, ContentValues().apply {
                put("cancion_id", cancion.id)
                put("version", AnalizadorArchivo.VERSION)
                put("fin_ms", a.finSonidoMs)
                put("bpm", a.bpm)
                put("camelot", a.camelot?.toString())
                put("intro_fin_ms", a.introFinMs); put("outro_inicio_ms", a.outroInicioMs)
                put("compas_inicio_ms", a.compasInicioMs); put("compas_fin_ms", a.compasFinMs)
            }, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
            a
        }
    }

    companion object {
        /** En una lista (`lc`, `c`), que no sea la misma que otra de esa lista, puesta desde el otro aparato con su id. */
        private const val NO_REPETIDA = "NOT (c.carpeta='${Copias.GEMELA}' AND EXISTS (SELECT 1 FROM lista_canciones l2 JOIN canciones c2 ON c2.id=l2.cancion_id " +
            "WHERE l2.lista_id=lc.lista_id AND c2.uri=c.uri AND c2.id<>c.id AND (c2.carpeta<>'${Copias.GEMELA}' OR c2.id<c.id)))"
        /** Columnas de una canción: la etiqueta corregida por el usuario manda sobre la del archivo. */
        private const val COLUMNAS_ANALISIS = "fin_ms, bpm, camelot, intro_fin_ms, outro_inicio_ms, compas_inicio_ms, compas_fin_ms"
        private const val COLUMNAS = "c.id,c.uri,COALESCE(e.titulo,c.titulo),COALESCE(e.artista,c.artista),COALESCE(e.album,c.album)," +
            "c.duracion,c.pista,c.formato,c.carpeta,c.lrc_uri,c.modificado,c.anio,c.genero"

        fun idDe(uri: String): String {
            val h = MessageDigest.getInstance("SHA-256").digest(uri.toByteArray(Charsets.UTF_8))
            return h.take(8).joinToString("") { "%02x".format(it) }
        }
    }
}
