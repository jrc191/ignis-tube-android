package dev.arranque.musica.tele.red

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import dev.arranque.musica.domain.AnalisisCancion
import dev.arranque.musica.domain.AnalisisRepositorio
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.Letra
import dev.arranque.musica.domain.Transicion
import dev.arranque.musica.domain.TransicionesRepositorio
import dev.arranque.musica.red.BibliotecaRed
import dev.arranque.musica.red.ClienteRed
import dev.arranque.musica.red.ContratoRed
import dev.arranque.musica.red.ListaRed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** El móvil con el que está emparejada la tele. `id` es estable aunque cambie de IP. */
data class Emparejado(val id: String, val nombre: String, val host: String, val puerto: Int, val token: String) {
    val base: String get() = ClienteRed.base(host, puerto)
}

/** Cómo va la conexión con el móvil emparejado. */
sealed interface EstadoMovil {
    data object SinEmparejar : EstadoMovil
    data object Conectando : EstadoMovil
    data class Conectado(val sincronizadoMs: Long) : EstadoMovil
    /** No responde (apagado, otra red, «Compartir con la tele» parado): se sigue viendo la última biblioteca. */
    data class SinRespuesta(val mensaje: String) : EstadoMovil
    /** El móvil ya no reconoce esta tele (la olvidó): hay que volver a emparejar. */
    data object SinPermiso : EstadoMovil
}

/**
 * La biblioteca del móvil en la tele: emparejar, sincronizar (solo lo que cambió, por revisión) y lo que se pide al
 * momento (letras, análisis, portadas). La última biblioteca se guarda en la tele para verse al abrir aunque el móvil
 * aún no responda. También son los repositorios de análisis y transiciones del motor: así la tele mezcla igual que el
 * móvil.
 */
object Movil {
    private lateinit var prefs: SharedPreferences
    private lateinit var archivo: File
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cerrojo = Mutex()

    private val _emparejado = MutableStateFlow<Emparejado?>(null)
    val emparejado: StateFlow<Emparejado?> = _emparejado.asStateFlow()
    private val _estado = MutableStateFlow<EstadoMovil>(EstadoMovil.SinEmparejar)
    val estado: StateFlow<EstadoMovil> = _estado.asStateFlow()
    private val _canciones = MutableStateFlow<List<Cancion>>(emptyList())
    val canciones: StateFlow<List<Cancion>> = _canciones.asStateFlow()
    private val _listas = MutableStateFlow<List<ListaRed>>(emptyList())
    val listas: StateFlow<List<ListaRed>> = _listas.asStateFlow()
    private val _sincronizando = MutableStateFlow(false)
    val sincronizando: StateFlow<Boolean> = _sincronizando.asStateFlow()

    @Volatile private var biblioteca: BibliotecaRed? = null
    @Volatile private var transicionesPar: Map<Pair<String, String>, Transicion> = emptyMap()

    fun iniciar(contexto: Context) {
        if (::prefs.isInitialized) return
        prefs = contexto.applicationContext.getSharedPreferences("tele_movil", Context.MODE_PRIVATE)
        archivo = File(contexto.applicationContext.filesDir, "biblioteca_movil.json")
        _emparejado.value = leerEmparejado()
        if (_emparejado.value != null) _estado.value = EstadoMovil.Conectando
        ambito.launch {
            val guardada = try {
                archivo.takeIf { it.exists() }?.readText()?.let { ContratoRed.json.decodeFromString(BibliotecaRed.serializer(), it) }
            } catch (_: Exception) {
                null
            }
            if (guardada != null && biblioteca == null) { biblioteca = guardada; publicarCanciones() }
        }
    }

    private fun cliente(): ClienteMovil? = _emparejado.value?.let { ClienteMovil(it.base, it.token) }

    /** Cabeceras para pedir al móvil una de sus uri (audio, portada); vacías para cualquier otra. */
    fun cabeceras(uri: String): Map<String, String> {
        val e = _emparejado.value ?: return emptyMap()
        return if (uri.startsWith(e.base)) mapOf(ContratoRed.CABECERA_AUTH to "Bearer ${e.token}") else emptyMap()
    }

    /** URL de la portada de una canción del móvil (o null si no es suya), para pedirla con [cabeceras]. */
    fun urlPortada(c: Cancion, lado: Int): String? {
        val e = _emparejado.value ?: return null
        if (!c.uri.startsWith(e.base)) return null
        return ClienteMovil(e.base, e.token).urlPortada(c.id, lado)
    }

    // ---------- Emparejar ----------

    /**
     * Se empareja con el móvil de `host:puerto` con el código que enseña. Lanza [ErrorMovil] (código incorrecto) o
     * [IOException] (no responde, versión distinta).
     */
    suspend fun emparejar(host: String, puerto: Int, codigo: String) = withContext(Dispatchers.IO) {
        val base = ClienteRed.base(host, puerto)
        val info = ClienteMovil(base, null).info()
        if (!ClienteRed.compatible(info.version)) throw IOException("Este móvil usa otra versión de Ignis: actualiza las dos apps")
        val nombreTele = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Google TV"
        val token = ClienteMovil(base, null).emparejar(ClienteRed.limpiarCodigo(codigo), nombreTele)
        val e = Emparejado(info.id, info.nombre, host, puerto, token)
        // Otro móvil: lo del anterior no vale.
        if (_emparejado.value?.id != e.id) borrarBiblioteca()
        guardarEmparejado(e)
        sincronizar()
    }

    /** Olvida el móvil: su biblioteca deja de verse aquí (en el móvil, la tele se quita desde sus ajustes). */
    fun olvidar() {
        prefs.edit().clear().apply()
        _emparejado.value = null
        _estado.value = EstadoMovil.SinEmparejar
        borrarBiblioteca()
    }

    private fun borrarBiblioteca() {
        biblioteca = null
        transicionesPar = emptyMap()
        analisisGuardados.clear()
        letras.clear()
        _canciones.value = emptyList()
        _listas.value = emptyList()
        archivo.delete()
    }

    /** Si el móvil emparejado aparece por NSD en otra dirección (cambió de IP), se apunta la nueva y se sincroniza. */
    fun relocalizar(vistos: List<MovilVisto>) {
        val e = _emparejado.value ?: return
        val v = vistos.firstOrNull { it.id == e.id } ?: return
        if (v.host == e.host && v.puerto == e.puerto && _estado.value !is EstadoMovil.SinRespuesta) return
        guardarEmparejado(e.copy(host = v.host, puerto = v.puerto, nombre = v.nombre))
        publicarCanciones()
        ambito.launch { sincronizar() }
    }

    // ---------- Sincronizar ----------

    /** Pide lo que cambió de la biblioteca, las listas y las transiciones. No lanza: el resultado queda en [estado]. */
    suspend fun sincronizar() {
        val c = cliente() ?: return
        cerrojo.withLock {
            _sincronizando.value = true
            if (_estado.value !is EstadoMovil.Conectado) _estado.value = EstadoMovil.Conectando
            try {
                withContext(Dispatchers.IO) {
                    val nueva = ClienteRed.aplicar(biblioteca, c.canciones(ClienteRed.desde(biblioteca)))
                    if (nueva !== biblioteca) {
                        biblioteca = nueva
                        try { archivo.writeText(ContratoRed.json.encodeToString(BibliotecaRed.serializer(), nueva)) } catch (_: IOException) {}
                        letras.clear()
                    }
                    _listas.value = c.listas()
                    transicionesPar = c.transiciones().mapNotNull { t -> t.aDominio()?.let { (t.de to t.a) to it } }.toMap()
                }
                publicarCanciones()
                _estado.value = EstadoMovil.Conectado(System.currentTimeMillis())
            } catch (e: ErrorMovil) {
                _estado.value = if (e.sinPermiso) EstadoMovil.SinPermiso else EstadoMovil.SinRespuesta(e.message ?: "Error en el móvil")
            } catch (_: IOException) {
                _estado.value = EstadoMovil.SinRespuesta("No se encuentra el móvil. ¿Está en la misma red y con «Compartir con la tele» activado?")
            } finally {
                _sincronizando.value = false
            }
        }
    }

    private fun publicarCanciones() {
        val b = biblioteca ?: return
        val base = _emparejado.value?.base ?: return
        _canciones.value = b.canciones.map { it.aDominio(base) }
    }

    /** Las canciones de una lista, en su orden (las que ya no están en la biblioteca se saltan). */
    suspend fun cancionesDeLista(id: Long): List<Cancion> = withContext(Dispatchers.IO) {
        val c = cliente() ?: return@withContext emptyList()
        val porId = _canciones.value.associateBy { it.id }
        c.lista(id).canciones.mapNotNull { porId[it] }
    }

    // ---------- Al momento: letras y análisis ----------

    private class Guardado<T>(val valor: T?)
    private val letras = ConcurrentHashMap<String, Guardado<Letra>>()
    private val analisisGuardados = ConcurrentHashMap<String, Guardado<AnalisisCancion>>()

    /** La letra de una canción del móvil (null si no tiene o no es suya). Se guarda en memoria. */
    suspend fun letra(c: Cancion): Letra? {
        letras[c.id]?.let { return it.valor }
        val cli = cliente()?.takeIf { c.uri.startsWith(it.base) } ?: return null
        return try {
            withContext(Dispatchers.IO) { cli.letra(c.id)?.aDominio() }.also { letras[c.id] = Guardado(it) }
        } catch (_: IOException) {
            null
        }
    }

    /** Análisis del móvil (fin del sonido, tempo, tonalidad, compases). En la tele no se analiza nada: solo se lee. */
    val analisis: AnalisisRepositorio = object : AnalisisRepositorio {
        override suspend fun guardado(cancionId: String): AnalisisCancion? {
            analisisGuardados[cancionId]?.let { return it.valor }
            val cli = cliente() ?: return null
            if (_canciones.value.none { it.id == cancionId }) return null
            return try {
                withContext(Dispatchers.IO) { cli.analisis(cancionId)?.aDominio() }.also { analisisGuardados[cancionId] = Guardado(it) }
            } catch (_: IOException) {
                null
            }
        }
        override suspend fun analizar(cancion: Cancion, actualizar: Boolean): AnalisisCancion = guardado(cancion.id) ?: AnalisisCancion()
        override suspend fun necesitaAnalisis(cancionId: String): Boolean = false
        override suspend fun cuantasAnalizadas(): Int = analisisGuardados.values.count { it.valor != null }
        override suspend fun todosGuardados(): Map<String, AnalisisCancion> =
            analisisGuardados.mapNotNull { (k, v) -> v.valor?.let { k to it } }.toMap()
        override suspend fun estribillo(cancion: Cancion, actualizar: Boolean): Long? = null
        override suspend fun necesitaEstribillo(cancionId: String): Boolean = false
    }

    /** Las transiciones elegidas en el móvil. En la tele solo se leen. */
    val transiciones: TransicionesRepositorio = object : TransicionesRepositorio {
        override suspend fun entre(deId: String, aId: String): Transicion? = transicionesPar[deId to aId]
        override suspend fun guardar(deId: String, aId: String, transicion: Transicion?) {}
        override suspend fun todas(): Map<Pair<String, String>, Transicion> = transicionesPar
    }

    // ---------- Guardado ----------

    private fun leerEmparejado(): Emparejado? {
        val id = prefs.getString("id", null) ?: return null
        val token = prefs.getString("token", null) ?: return null
        return Emparejado(id, prefs.getString("nombre", null) ?: "Móvil", prefs.getString("host", null) ?: return null, prefs.getInt("puerto", ContratoRed.PUERTO_PREFERIDO), token)
    }

    private fun guardarEmparejado(e: Emparejado) {
        prefs.edit().putString("id", e.id).putString("nombre", e.nombre).putString("host", e.host).putInt("puerto", e.puerto).putString("token", e.token).apply()
        _emparejado.value = e
    }
}
