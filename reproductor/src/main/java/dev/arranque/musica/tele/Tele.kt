package dev.arranque.musica.tele

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.os.Build
import dev.arranque.musica.data.FuenteRemota
import dev.arranque.musica.domain.AnalisisCancion
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.Letra
import dev.arranque.musica.domain.ListasRepositorio
import dev.arranque.musica.domain.TransicionesRepositorio
import dev.arranque.musica.player.FuentesEnLinea
import dev.arranque.musica.red.ClienteRed
import dev.arranque.musica.red.ContratoRed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException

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
 * Ignis Tube TV. Es la misma app que la del móvil (mismas pantallas y funciones, en horizontal); solo cambia de dónde
 * sale la biblioteca: del móvil emparejado por la red de casa (contrato v1 de `nucleo/red`) en lugar de carpetas del
 * aparato. Se activa solo en el APK de la tele (`dev.arranque.tube.tele…`); en el del móvil no hace nada.
 */
object Tele : FuenteRemota {
    /** Si esta app es la de la tele. */
    @Volatile var activa = false
        private set
    /** Si es la de PC (Windows o Linux): la interfaz y los ajustes del móvil, con sus propias carpetas y, además, la biblioteca del móvil. */
    @Volatile var enPc = false
        private set
    /** La de PC, en Linux. Android también dice que es «Linux», por eso va detrás de [enPc]. */
    val enLinux: Boolean get() = enPc && System.getProperty("os.name") == "Linux"
    /** Cómo se llama el sistema del PC en los textos de los ajustes. */
    val sistemaPc: String get() = if (enLinux) "el sistema" else "Windows"
    val delSistema: String get() = if (enLinux) "del sistema" else "de Windows"
    override val conCarpetas: Boolean get() = enPc

    private lateinit var prefs: SharedPreferences
    lateinit var buscador: BuscadorMoviles
        private set
    private lateinit var portadas: PortadasMovil
    private lateinit var dirPortadas: java.io.File

    private val _emparejado = MutableStateFlow<Emparejado?>(null)
    val emparejado: StateFlow<Emparejado?> = _emparejado.asStateFlow()
    private val _estado = MutableStateFlow<EstadoMovil>(EstadoMovil.SinEmparejar)
    val estado: StateFlow<EstadoMovil> = _estado.asStateFlow()

    /**
     * Si lo del móvil se puede oír y ver ahora: en la tele, solo con el móvil conectado (si no, ni su audio ni sus
     * portadas llegan); en el móvil, siempre.
     */
    fun movilAlAlcance(e: EstadoMovil = _estado.value): Boolean = !(activa || enPc) || e is EstadoMovil.Conectado

    /** Las listas de la tele que son copia de las del móvil (las creadas en la tele no). */
    fun listasDelMovil(): Set<Long> =
        if (!activa && !enPc || sincronia?.unidoCon(_emparejado.value?.id) == true) emptySet() else prefs.all.filterKeys { it.startsWith("lista_") }.values.mapNotNull { it as? Long }.toSet()

    private val sincronia get() = dev.arranque.musica.presentation.ContenedorMusica.existente()?.sincronia
    /** Las que ya se habían copiado: id en el móvil → id aquí. */
    private fun copiadas(): Map<Long, Long> = prefs.all.entries.mapNotNull { (k, v) -> k.takeIf { it.startsWith("lista_") }?.removePrefix("lista_")?.toLongOrNull()?.let { it to (v as? Long ?: return@mapNotNull null) } }.toMap()

    /** Se llama al arrancar el proceso (AppMusica). En el APK del móvil solo comprueba el nombre del paquete. */
    fun iniciar(contexto: Context) {
        if (activa || enPc) return
        activa = contexto.packageName.startsWith(PAQUETE)
        enPc = contexto.packageName.startsWith(PAQUETE_PC)
        if (!activa && !enPc) return
        val app = contexto.applicationContext
        prefs = app.getSharedPreferences("tele_movil", Context.MODE_PRIVATE)
        buscador = BuscadorMoviles(app)
        dirPortadas = java.io.File(app.cacheDir, "portadas_movil")
        portadas = PortadasMovil(dirPortadas)
        _emparejado.value = leerEmparejado()
        if (_emparejado.value != null) _estado.value = EstadoMovil.Conectando
        FuenteRemota.actual = this
        // El audio del móvil se pide con el token.
        FuentesEnLinea.cabeceras = ::cabeceras
        // Lo que no llega del móvil (o la tele no puede leer) suena desde YouTube Music; si tampoco, se salta.
        RespaldoYouTube.iniciar(app)
        FuentesEnLinea.respaldo = RespaldoYouTube::buscar
        FuentesEnLinea.inalcanzable = ::inalcanzable
        // El móvil puede mandar lo que suena aquí («Reproducir en la tele»).
        MandoTele.iniciar(app)
    }

    private fun cliente(): ClienteMovil? = _emparejado.value?.let { ClienteMovil(it.base, it.token) }

    /**
     * Si ya se sabe que el audio de `c` no llegará: es del móvil y el móvil no responde (o ya no está emparejado). Así se
     * busca en YouTube Music enseguida, sin esperar segundos a que falle la conexión con cada canción.
     */
    private fun inalcanzable(c: Cancion): Boolean {
        if (!c.uri.startsWith("http://")) return false
        val e = _emparejado.value ?: return true
        if (!c.uri.startsWith(e.base)) return true
        val s = _estado.value
        return s is EstadoMovil.SinRespuesta || s is EstadoMovil.SinPermiso
    }

    /** Cabeceras para pedir al móvil una de sus uri (audio, portada); vacías para cualquier otra. */
    fun cabeceras(uri: String): Map<String, String> {
        val e = _emparejado.value ?: return emptyMap()
        return if (uri.startsWith(e.base)) mapOf(ContratoRed.CABECERA_AUTH to "Bearer ${e.token}") else emptyMap()
    }

    // ---------- Emparejar ----------

    /**
     * Se empareja con el móvil de `host:puerto` con el código que enseña. Lanza [ErrorMovil] (código incorrecto o
     * error del móvil) o [IOException] (no responde, otra versión), con el mensaje para enseñarlo tal cual.
     */
    suspend fun emparejar(host: String, puerto: Int, codigo: String) = withContext(Dispatchers.IO) {
        val base = ClienteRed.base(host, puerto)
        val info = try {
            ClienteMovil(base, null).info()
        } catch (e: ErrorMovil) {
            throw e
        } catch (e: IOException) {
            throw IOException("No responde $host:$puerto. Comprueba que el móvil está en la misma red y compartiendo (${e.javaClass.simpleName}).", e)
        }
        if (!ClienteRed.compatible(info.version)) throw IOException("Este móvil usa otra versión de Ignis: actualiza las dos apps.")
        val nombreTele = Build.MODEL?.takeIf { it.isNotBlank() } ?: if (enPc) "PC" else "Google TV"
        val token = ClienteMovil(base, null).emparejar(ClienteRed.limpiarCodigo(codigo), nombreTele)
        val e = Emparejado(info.id, info.nombre, host, puerto, token)
        // Otro móvil: su biblioteca se pedirá entera.
        if (_emparejado.value?.id != e.id) prefs.edit().remove("rev").apply()
        guardarEmparejado(e)
        _estado.value = EstadoMovil.Conectando
    }

    /** Olvida el móvil. Su biblioteca se quita en la siguiente sincronización (devuelve una lista vacía). */
    fun olvidar() {
        prefs.edit().clear().putBoolean("olvidado", true).apply()
        _emparejado.value = null
        _estado.value = EstadoMovil.SinEmparejar
    }

    /** Si el móvil emparejado aparece por NSD en otra dirección (cambió de IP), se apunta la nueva. */
    fun relocalizar(vistos: List<MovilVisto>): Boolean {
        val e = _emparejado.value ?: return false
        val v = vistos.firstOrNull { it.id == e.id } ?: return false
        if (v.host == e.host && v.puerto == e.puerto) return false
        guardarEmparejado(e.copy(host = v.host, puerto = v.puerto, nombre = v.nombre))
        return true
    }

    // ---------- FuenteRemota: lo que guarda RepositorioSqlite ----------

    override fun olvidarRevision() { prefs.edit().remove("rev").apply() }

    override suspend fun canciones(): List<Cancion>? {
        val e = _emparejado.value
        if (e == null) {
            // Tras olvidar el móvil, una vez: vaciar lo suyo.
            if (prefs.getBoolean("olvidado", false)) { prefs.edit().remove("olvidado").apply(); return emptyList() }
            return null
        }
        val c = ClienteMovil(e.base, e.token)
        return try {
            withContext(Dispatchers.IO) {
                // Si cambió la dirección, las uri guardadas ya no valen: se pide entera.
                val desde = prefs.getString("rev", null)?.takeIf { prefs.getString("rev_base", null) == e.base }
                val b = c.canciones(desde)
                val antes = _estado.value
                _estado.value = EstadoMovil.Conectado(System.currentTimeMillis())
                // Vuelve a responder: las portadas que no llegaron se piden otra vez (también las que ya se ven con «♪»).
                if (antes !is EstadoMovil.Conectado) { portadas.reintentar(); dev.arranque.musica.presentation.CachePortadas.reintentar() }
                if (b.sinCambios && desde != null && b.rev == desde) {
                    precargarPortadas(e, null)
                    return@withContext null
                }
                prefs.edit().putString("rev", b.rev).putString("rev_base", e.base).apply()
                precargarPortadas(e, b.canciones.map { it.id })
                b.canciones.map { it.aDominio(e.base).copy(carpeta = carpeta) }
            }
        } catch (x: ErrorMovil) {
            _estado.value = if (x.sinPermiso) EstadoMovil.SinPermiso else EstadoMovil.SinRespuesta(x.message ?: "Error en el móvil")
            null
        } catch (_: IOException) {
            _estado.value = EstadoMovil.SinRespuesta("No se encuentra el móvil. ¿Está en la misma red y compartiendo con la tele?")
            null
        }
    }

    override suspend fun despuesDeSincronizar(listas: ListasRepositorio, transiciones: TransicionesRepositorio, versiones: dev.arranque.musica.domain.VersionesRepositorio) {
        val c = cliente() ?: return
        try {
            withContext(Dispatchers.IO) {
                for (t in c.transiciones()) t.aDominio()?.let { transiciones.guardar(t.de, t.a, it) }
                // Null en un móvil con una versión anterior: se deja lo que haya.
                c.versiones()?.let { l -> seguirVersiones(l.associate { it.enLinea to it.cancion }, versiones) }
                // Las listas son las mismas en todos los aparatos; con un móvil sin actualizar, se copian las suyas.
                val e = _emparejado.value ?: return@withContext
                if (sincronia?.con(c, e.id, copiadas()) != true) copiarListas(c, listas)
                if (enPc) copiarMusica()
            }
        } catch (_: IOException) {
            // Se intentará en la siguiente sincronización.
        }
    }

    /** Quita lo copiado del móvil: sus canciones vuelven a sonar desde él. */
    suspend fun quitarCopias() {
        prefs.edit().remove("rev").apply()   // para que las vuelva a mandar todas
        dev.arranque.musica.presentation.ContenedorMusica.existente()?.copia?.quitar()
    }

    /** En el PC: se pone a copiar lo que falte en cada uno, si está activado (y si no, lo para). */
    fun copiarMusica() { cliente()?.let { dev.arranque.musica.presentation.ContenedorMusica.existente()?.copia?.empezar(it) } }

    /** Lo corregido en el móvil, salvo lo que se haya cambiado aquí (en el PC también se puede elegir la versión que suena). */
    private suspend fun seguirVersiones(delMovil: Map<String, String?>, versiones: dev.arranque.musica.domain.VersionesRepositorio) {
        if (activa) { versiones.sustituirElegidas(delMovil); return }   // en la tele no se elige
        val json = kotlinx.serialization.json.Json
        val forma = kotlinx.serialization.builtins.ListSerializer(dev.arranque.musica.red.VersionRed.serializer())
        val antes = prefs.getString("versiones", null)?.let { t -> runCatching { json.decodeFromString(forma, t) }.getOrNull() }.orEmpty().associate { it.enLinea to it.cancion }
        versiones.sustituirElegidas(dev.arranque.musica.domain.VersionesLocales.juntarElegidas(versiones.elegidas.first(), antes, delMovil))
        if (delMovil != antes) prefs.edit().putString("versiones", json.encodeToString(forma, delMovil.map { (y, c) -> dev.arranque.musica.red.VersionRed(y, c) })).apply()
    }

    /**
     * Las listas del móvil, copiadas en la tele (cada una enlazada con la suya por su id del móvil). Solo se reescriben
     * las que cambiaron; las que se borran en el móvil se borran aquí. Las listas creadas en la tele no se tocan.
     */
    private suspend fun copiarListas(c: ClienteMovil, listas: ListasRepositorio) {
        val delMovil = c.listas()
        val locales = listas.listas.first().associateBy { it.id }
        val nuevasClaves = HashSet<String>()
        for (l in delMovil) {
            val clave = "lista_${l.id}"
            nuevasClaves += clave
            val guardada = prefs.getLong(clave, -1L).takeIf { it in locales }
            val local = guardada ?: listas.crear(l.nombre).also { prefs.edit().putLong(clave, it).remove("firma_${l.id}").apply() }
            if (guardada != null && locales[guardada]?.nombre != l.nombre) listas.renombrar(guardada, l.nombre)
            val ids = c.lista(l.id).canciones
            val firma = ids.hashCode().toString()
            if (prefs.getString("firma_${l.id}", null) == firma) continue
            listas.cancionesDe(local).first().forEach { listas.quitar(local, it.id) }
            ids.forEach { listas.anadir(local, it) }
            prefs.edit().putString("firma_${l.id}", firma).apply()
        }
        // Las que ya no están en el móvil.
        val sobran = prefs.all.keys.filter { it.startsWith("lista_") && it !in nuevasClaves }
        for (k in sobran) {
            val local = prefs.getLong(k, -1L)
            if (local in locales) listas.eliminar(local)
            prefs.edit().remove(k).remove("firma_" + k.removePrefix("lista_")).apply()
        }
    }

    override suspend fun letra(c: Cancion): Letra? {
        val cli = cliente()?.takeIf { c.uri.startsWith(it.base) } ?: return null
        return try { withContext(Dispatchers.IO) { cli.letra(c.id)?.aDominio() } } catch (_: IOException) { null }
    }

    override suspend fun buscarEnLetras(frase: String): List<dev.arranque.musica.red.LetraHalladaRed> {
        val cli = cliente() ?: return emptyList()
        return try { withContext(Dispatchers.IO) { cli.buscarEnLetras(frase) }.orEmpty() } catch (_: IOException) { emptyList() }
    }

    override suspend fun analisis(c: Cancion): AnalisisCancion? {
        val cli = cliente()?.takeIf { c.uri.startsWith(it.base) } ?: return null
        return try { withContext(Dispatchers.IO) { cli.analisis(c.id)?.aDominio() } } catch (_: IOException) { null }
    }

    override fun portada(uri: String, lado: Int): Bitmap? {
        val e = _emparejado.value ?: return null
        if (!uri.startsWith(e.base)) return null
        val id = idDe(uri)
        // Si el móvil no la da (no responde, o la canción no lleva portada) y ya sonó desde YouTube Music, la de allí.
        return portadas.obtener(e, id, lado.coerceIn(64, 1024)) ?: RespaldoYouTube.miniatura(id, lado)
    }

    /**
     * Las portadas de la biblioteca del móvil se van guardando en la tele en segundo plano. Sin cambios en la biblioteca
     * (`ids` null), se usan los ids de la última vez.
     */
    private fun precargarPortadas(e: Emparejado, ids: List<String>?) {
        val archivo = java.io.File(dirPortadas, "ids.txt")
        val lista = ids?.also { runCatching { dirPortadas.mkdirs(); archivo.writeText(it.joinToString("\n")) } }
            ?: runCatching { archivo.readLines().filter { it.isNotBlank() } }.getOrNull() ?: return
        portadas.precargar(e, lista)
    }

    override fun sinPortada(uri: String): Boolean = portadas.noTiene(idDe(uri))

    private fun idDe(uri: String) = uri.substringAfterLast('/').substringBefore('?')

    // ---------- Guardado ----------

    private fun leerEmparejado(): Emparejado? {
        val id = prefs.getString("id", null) ?: return null
        val token = prefs.getString("token", null) ?: return null
        val host = prefs.getString("host", null) ?: return null
        return Emparejado(id, prefs.getString("nombre", null) ?: "Móvil", host, prefs.getInt("puerto", ContratoRed.PUERTO_PREFERIDO), token)
    }

    private fun guardarEmparejado(e: Emparejado) {
        prefs.edit().putString("id", e.id).putString("nombre", e.nombre).putString("host", e.host).putInt("puerto", e.puerto)
            .putString("token", e.token).remove("olvidado").apply()
        _emparejado.value = e
    }

    /** Quien sigue la sesión ha dejado de llegar al móvil: lo suyo ya no se puede oír hasta que vuelva. */
    internal fun perdido() { if (_estado.value is EstadoMovil.Conectado) _estado.value = EstadoMovil.SinRespuesta("El móvil no está conectado") }

    private const val PAQUETE = "dev.arranque.tube.tele"
    private const val PAQUETE_PC = "dev.arranque.tube.pc"
}
