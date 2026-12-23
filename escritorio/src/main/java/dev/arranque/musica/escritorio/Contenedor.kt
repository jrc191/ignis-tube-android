package dev.arranque.musica.escritorio

import dev.arranque.musica.data.AudioJson
import dev.arranque.musica.domain.ArtistaEnLinea
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.CatalogoEnLinea
import dev.arranque.musica.domain.NombresMusica
import dev.arranque.musica.domain.UriEnLinea
import dev.arranque.musica.enlinea.YouTubeMusic
import dev.arranque.musica.escritorio.datos.AjustesApp
import dev.arranque.musica.escritorio.datos.Base
import dev.arranque.musica.escritorio.datos.Biblioteca
import dev.arranque.musica.escritorio.datos.Letras
import dev.arranque.musica.escritorio.motor.CacheAudio
import dev.arranque.musica.escritorio.motor.EntornoMotor
import dev.arranque.musica.escritorio.motor.EntornoVideo
import dev.arranque.musica.escritorio.motor.Flujos
import dev.arranque.musica.escritorio.motor.MotorEscritorio
import dev.arranque.musica.escritorio.motor.Videoclip
import dev.arranque.musica.escritorio.red.Fuentes
import dev.arranque.musica.escritorio.red.SincroniaMovil
import dev.arranque.musica.escritorio.ui.Imagenes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap

/** Dónde guarda la app sus cosas: `%LOCALAPPDATA%\Ignis Tube` (o `~/.local/share` al desarrollar en Linux). La de prueba, aparte. */
object Carpetas {
    private val nombre = if (DE_PRUEBA) "Ignis Tube Prueba" else "Ignis Tube"
    val raiz: File = (System.getProperty("ignis.datos") ?: System.getenv("LOCALAPPDATA")?.let { "$it\\$nombre" } ?: "${System.getProperty("user.home")}/.local/share/ignis-tube").let(::File)
    val cache = File(raiz, "cache")
    val temporal = File(raiz, "tmp")
}

/** Construye la app una vez y une sus piezas. */
class Contenedor(
    /** `-Dignis.ao=null` al desarrollar en un equipo sin tarjeta de sonido. */
    opcionesMpv: Map<String, String> = System.getProperty("ignis.ao")?.let { mapOf("ao" to it) }.orEmpty(),
    val catalogo: CatalogoEnLinea = YouTubeMusic,
) {
    val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val base = Base(File(Carpetas.raiz, "ignis.db"))
    val biblioteca = Biblioteca(base).also { runBlocking { it.cargar() } }
    val ajustes = AjustesApp(biblioteca)
    val cacheAudio = CacheAudio(File(Carpetas.cache, "audio")) { ajustes.cacheMb * 1024L * 1024 }
    private val fuentes = Fuentes(cacheAudio, YouTubeMusic, { ajustes.ahorroDatos }) { id -> movil.audio(id) }

    val motor = MotorEscritorio(
        object : EntornoMotor {
            override fun leer(clave: String) = biblioteca.ajuste(clave)
            override fun guardar(clave: String, valor: String) = biblioteca.fijarAjuste(clave, valor)
            override fun direccion(c: Cancion) = fuentes.direccion(c)
            override suspend fun radio(semilla: Cancion) = if (!ajustes.radio) emptyList() else UriEnLinea.videoId(semilla.uri)?.let { catalogo.radio(it) }.orEmpty()
            override fun escuchado(c: Cancion, ms: Long, nueva: Boolean) { ambito.launch { biblioteca.registrar(c, ms, nueva) } }
        },
        AudioJson.leer(biblioteca.ajuste("audio")), AudioJson::escribir, opcionesMpv,
    )
    val movil: SincroniaMovil = SincroniaMovil(ambito, biblioteca, motor, Carpetas.raiz, nombrePc())
    val mando = Mando(ambito, motor, movil)
    val letras = Letras(biblioteca, ajustes) { movil.letra(it) }
    val imagenes = Imagenes(File(Carpetas.cache, "imagenes"), catalogo::miniatura) { id, lado -> movil.portada(id, lado) }
    val video = EntornoVideo(YouTubeMusic, Carpetas.temporal, biblioteca::ajuste, biblioteca::fijarAjuste, fuentes::direccion)
    private val _avisos = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val avisos: SharedFlow<String> = _avisos

    init {
        YouTubeMusic.politica = ajustes
        Carpetas.temporal.apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        Flujos.abridor = { uri -> if (uri.startsWith("${Flujos.PROTOCOLO}://video/")) Videoclip.flujo(uri.substringAfterLast('/')) else fuentes.abrir(uri) }
        motor.alCambiarCola = { canciones, indice -> ambito.launch { recordarCola(canciones, indice) } }
        ambito.launch { mando.avisos.collect { _avisos.emit(it) } }
        ambito.launch { restaurarCola(); biblioteca.sincronizar() }
        ambito.launch(Dispatchers.IO) { imagenes.recortarDisco() }
        movil.iniciar()
        // Por si Windows se apaga con la app abierta: al volver sigue más o menos por donde iba.
        ambito.launch { while (true) { delay(20_000); if (motor.estado.value.reproduciendo) { motor.refrescarPosicion(); recordarPosicion() } } }
    }

    fun avisar(t: String) { _avisos.tryEmit(t) }

    // ---------- La cola de la última vez ----------

    private suspend fun recordarCola(canciones: List<Cancion>, indice: Int) {
        val desde = (indice - 50).coerceAtLeast(0)
        val trozo = canciones.drop(desde).take(500)
        biblioteca.guardarCola(trozo)
        biblioteca.fijarAjuste("cola", trozo.joinToString(",") { it.id })
        biblioteca.fijarAjuste("colaIndice", (indice - desde).toString())
    }

    private fun recordarPosicion() {
        val e = motor.estado.value
        biblioteca.fijarAjuste("colaIndice", biblioteca.ajuste("cola")?.split(',')?.indexOf(e.actual?.id)?.coerceAtLeast(0)?.toString() ?: "0")
        biblioteca.fijarAjuste("colaPosicion", e.posicionMs.toString())
    }

    private suspend fun restaurarCola() {
        val ids = biblioteca.ajuste("cola")?.split(',')?.filter { it.isNotEmpty() } ?: return
        val i = biblioteca.ajuste("colaIndice")?.toIntOrNull() ?: 0
        val canciones = biblioteca.porIds(ids)
        val indice = canciones.indexOfFirst { it.id == ids.getOrNull(i) }.coerceAtLeast(0)
        motor.restaurar(canciones, indice, biblioteca.ajuste("colaPosicion")?.toLongOrNull() ?: 0)
    }

    // ---------- Artistas y radios de YouTube Music, mientras la app está abierta ----------

    private val artistas = ConcurrentHashMap<String, ArtistaEnLinea>()

    suspend fun artista(nombre: String): ArtistaEnLinea? {
        val clave = NombresMusica.normalizar(nombre)
        return artistas[clave] ?: withContext(Dispatchers.IO) { catalogo.artista(nombre) }?.also { artistas[clave] = it }
    }

    /** Su canción más popular y, detrás, las parecidas. */
    suspend fun radioDe(artista: String): List<Cancion> = artista(artista)?.populares?.firstOrNull()?.let { radioDe(it) }.orEmpty()

    suspend fun radioDe(c: Cancion): List<Cancion> {
        val id = UriEnLinea.videoId(c.uri) ?: return radioDe(c.artistas.firstOrNull() ?: return emptyList())
        return (listOf(c) + withContext(Dispatchers.IO) { catalogo.radio(id) }).distinctBy { it.id }
    }

    fun cerrar() {
        recordarPosicion()
        ambito.cancel()
        motor.cerrar()
        base.close()
    }

    private fun nombrePc(): String = System.getenv("COMPUTERNAME")?.takeIf { it.isNotBlank() } ?: try { InetAddress.getLocalHost().hostName } catch (_: Exception) { "PC" }
}
