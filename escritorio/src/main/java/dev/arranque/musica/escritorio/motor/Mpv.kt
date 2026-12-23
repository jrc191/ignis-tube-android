package dev.arranque.musica.escritorio.motor

import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.ptr.PointerByReference
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** Lo que se usa de libmpv (client.h, stream_cb.h y render.h). */
@Suppress("FunctionName")
internal interface LibMpv : Library {
    fun mpv_create(): Pointer?
    fun mpv_initialize(ctx: Pointer): Int
    fun mpv_terminate_destroy(ctx: Pointer)
    fun mpv_error_string(error: Int): String
    fun mpv_free(p: Pointer)
    fun mpv_set_option_string(ctx: Pointer, nombre: String, valor: String): Int
    fun mpv_set_property_string(ctx: Pointer, nombre: String, valor: String): Int
    fun mpv_get_property_string(ctx: Pointer, nombre: String): Pointer?
    fun mpv_command(ctx: Pointer, args: Array<String?>): Int
    fun mpv_observe_property(ctx: Pointer, marca: Long, nombre: String, formato: Int): Int
    fun mpv_wait_event(ctx: Pointer, segundos: Double): Pointer
    fun mpv_wakeup(ctx: Pointer)
    fun mpv_stream_cb_add_ro(ctx: Pointer, protocolo: String, datos: Pointer?, abrir: AbrirFlujo): Int
    fun mpv_render_context_create(salida: PointerByReference, ctx: Pointer, params: Pointer): Int
    fun mpv_render_context_set_update_callback(r: Pointer, aviso: AvisoImagen?, datos: Pointer?)
    fun mpv_render_context_update(r: Pointer): Long
    fun mpv_render_context_render(r: Pointer, params: Pointer): Int
    fun mpv_render_context_free(r: Pointer)

    fun interface AbrirFlujo : Callback { fun abrir(datos: Pointer?, uri: String, info: Pointer): Int }
    fun interface LeerFlujo : Callback { fun leer(id: Pointer, destino: Pointer, n: Long): Long }
    fun interface SaltarFlujo : Callback { fun saltar(id: Pointer, posicion: Long): Long }
    fun interface TamanoFlujo : Callback { fun tamano(id: Pointer): Long }
    fun interface CerrarFlujo : Callback { fun cerrar(id: Pointer) }
    fun interface AvisoImagen : Callback { fun hay(datos: Pointer?) }

    companion object {
        val NOMBRES = listOf("libmpv-2", "mpv-2", "mpv", "libmpv.so.2")

        /** La biblioteca nativa: la que va junto a la app (`compose.application.resources.dir`) o, si no, la del sistema. */
        val lib: LibMpv by lazy {
            System.getProperty("compose.application.resources.dir")?.let { com.sun.jna.NativeLibrary.addSearchPath("libmpv-2", it) }
            val opciones = mapOf(Library.OPTION_STRING_ENCODING to "UTF-8")
            var fallo: Throwable? = null
            for (n in NOMBRES) try { return@lazy Native.load(n, LibMpv::class.java, opciones) } catch (e: UnsatisfiedLinkError) { if (fallo == null) fallo = e }
            throw IllegalStateException("No se encuentra libmpv", fallo)
        }
    }
}

/** Algo que mpv lee por bytes y por donde quiera: una canción que se descarga mientras suena. Se usa desde un hilo de mpv. */
interface Flujo : java.io.Closeable {
    /** Tamaño en bytes, o -1 si no se sabe. */
    val tamano: Long
    /** Lee en `destino` desde `posicion`; devuelve cuántos bytes, o -1 si es el final. */
    fun leer(posicion: Long, destino: ByteArray, n: Int): Int
    /** Se deja de leer (se cambió de canción): la lectura en curso tiene que acabar cuanto antes. */
    fun cancelar() {}
}

/** Lo que avisa un [Mpv]. Llega desde su propio hilo. */
sealed interface EventoMpv {
    data object Cargado : EventoMpv
    /** Se acabó el archivo; `error` es null si llegó al final por sí solo. */
    data class Fin(val error: String?) : EventoMpv
    data class Cambio(val propiedad: String) : EventoMpv
    data class Mensaje(val texto: String) : EventoMpv
}

/**
 * Un reproductor de libmpv sin ventana. mpv decodifica, procesa y saca el sonido en sus hilos nativos: por la JVM no pasa
 * ninguna muestra de audio.
 */
class Mpv(opciones: Map<String, String>, observar: List<String> = emptyList(), private val alEvento: (EventoMpv) -> Unit) : java.io.Closeable {
    private val lib = LibMpv.lib
    internal val ctx: Pointer = lib.mpv_create() ?: error("mpv no arranca")
    private val propiedades = observar.withIndex().associate { (it.index + 1).toLong() to it.value }
    @Volatile private var cerrado = false

    init {
        for ((k, v) in opciones) lib.mpv_set_option_string(ctx, k, v)   // las que no conozca esta versión se ignoran
        val r = lib.mpv_initialize(ctx)
        check(r >= 0) { "mpv: ${lib.mpv_error_string(r)}" }
        lib.mpv_stream_cb_add_ro(ctx, Flujos.PROTOCOLO, null, Flujos.abrir)
        propiedades.forEach { (marca, nombre) -> lib.mpv_observe_property(ctx, marca, nombre, 0) }
    }

    private val hilo = Thread(::escuchar, "mpv").apply { isDaemon = true; start() }

    private fun escuchar() {
        while (true) {
            val e = lib.mpv_wait_event(ctx, -1.0)
            if (cerrado) break
            when (e.getInt(0)) {
                1 -> break
                7 -> {
                    val d = e.getPointer(16)
                    when (d.getInt(0)) {
                        0 -> alEvento(EventoMpv.Fin(null))
                        4 -> alEvento(EventoMpv.Fin(lib.mpv_error_string(d.getInt(4))))
                        // Parado o cambiado por otro: lo pidió la app.
                    }
                }
                8 -> alEvento(EventoMpv.Cargado)
                16 -> {
                    val d = e.getPointer(16)
                    if (d.getInt(0) > 0) alEvento(EventoMpv.Mensaje(d.getPointer(8).getPointer(0).getString(0, "UTF-8")))
                }
                22 -> propiedades[e.getLong(8)]?.let { alEvento(EventoMpv.Cambio(it)) }
            }
        }
        lib.mpv_terminate_destroy(ctx)
    }

    fun orden(vararg args: String): Boolean = !cerrado && lib.mpv_command(ctx, arrayOf(*args, null)) >= 0
    fun poner(propiedad: String, valor: String): Boolean = !cerrado && lib.mpv_set_property_string(ctx, propiedad, valor) >= 0

    fun leer(propiedad: String): String? {
        if (cerrado) return null
        val p = lib.mpv_get_property_string(ctx, propiedad) ?: return null
        return try { p.getString(0, "UTF-8") } finally { lib.mpv_free(p) }
    }

    /** Una propiedad de tiempo de mpv (segundos), en ms. */
    fun ms(propiedad: String): Long? = leer(propiedad)?.toDoubleOrNull()?.let { (it * 1000).toLong() }

    override fun close() {
        if (cerrado) return
        cerrado = true
        lib.mpv_wakeup(ctx)
        hilo.join(3_000)
    }
}

/** Las direcciones `ignis://…` que mpv pide a la app. Quien sepa abrirlas se pone en [abridor]. */
object Flujos {
    const val PROTOCOLO = "ignis"
    @Volatile var abridor: (String) -> Flujo? = { null }

    private class Abierto(val flujo: Flujo) { var posicion = 0L; var bufer = ByteArray(64 * 1024) }
    private val abiertos = ConcurrentHashMap<Long, Abierto>()
    private val siguiente = AtomicLong(1)
    private const val FALLO = -13   // MPV_ERROR_LOADING_FAILED
    private const val NO_SE_SABE = -18L   // MPV_ERROR_UNSUPPORTED

    // En propiedades y no en variables: si la JVM recogiera una, mpv llamaría a memoria liberada.
    private val leer = LibMpv.LeerFlujo { id, destino, n ->
        val a = abiertos[Pointer.nativeValue(id)] ?: return@LeerFlujo -1
        try {
            val pedidos = minOf(n, a.bufer.size.toLong()).toInt()
            val leidos = a.flujo.leer(a.posicion, a.bufer, pedidos)
            if (leidos <= 0) 0L else { destino.write(0, a.bufer, 0, leidos); a.posicion += leidos; leidos.toLong() }
        } catch (_: Throwable) { -1L }
    }
    private val saltar = LibMpv.SaltarFlujo { id, posicion -> abiertos[Pointer.nativeValue(id)]?.let { it.posicion = posicion; posicion } ?: -1L }
    private val tamano = LibMpv.TamanoFlujo { id -> try { abiertos[Pointer.nativeValue(id)]?.flujo?.tamano?.takeIf { it >= 0 } ?: NO_SE_SABE } catch (_: Throwable) { NO_SE_SABE } }
    private val cerrar = LibMpv.CerrarFlujo { id -> try { abiertos.remove(Pointer.nativeValue(id))?.flujo?.close() } catch (_: Throwable) {} }
    private val cancelar = LibMpv.CerrarFlujo { id -> try { abiertos[Pointer.nativeValue(id)]?.flujo?.cancelar() } catch (_: Throwable) {} }

    init {
        // Los hilos de mpv se quedan enganchados a la JVM: por defecto JNA los engancha y suelta en cada llamada, y lee muchas veces.
        val hilos = com.sun.jna.CallbackThreadInitializer(true, false, "mpv-flujo")
        listOf(leer, saltar, tamano, cerrar, cancelar).forEach { Native.setCallbackThreadInitializer(it, hilos) }
    }

    internal val abrir = LibMpv.AbrirFlujo { _, uri, info ->
        try {
            val f = abridor(uri) ?: return@AbrirFlujo FALLO
            val id = siguiente.getAndIncrement()
            abiertos[id] = Abierto(f)
            InfoFlujo(info).apply {
                galleta = Pointer.createConstant(id); leer = Flujos.leer; saltar = Flujos.saltar; tamano = Flujos.tamano; cerrar = Flujos.cerrar; cancelar = Flujos.cancelar
                write()
            }
            0
        } catch (_: Throwable) { FALLO }
    }
}

/** `mpv_stream_cb_info`. */
@Structure.FieldOrder("galleta", "leer", "saltar", "tamano", "cerrar", "cancelar")
internal class InfoFlujo(p: Pointer) : Structure(p) {
    @JvmField var galleta: Pointer? = null
    @JvmField var leer: LibMpv.LeerFlujo? = null
    @JvmField var saltar: LibMpv.SaltarFlujo? = null
    @JvmField var tamano: LibMpv.TamanoFlujo? = null
    @JvmField var cerrar: LibMpv.CerrarFlujo? = null
    @JvmField var cancelar: LibMpv.CerrarFlujo? = null
}

/** Dibuja el vídeo de un [Mpv] en memoria (RGB de 32 bits), sin ventana propia: así Compose lo pone donde quiera. */
class LienzoMpv(mpv: Mpv, alHaberImagen: () -> Unit) : java.io.Closeable {
    private val lib = LibMpv.lib
    private val aviso = LibMpv.AvisoImagen { alHaberImagen() }
    private val contexto: Pointer
    private var memoria: Memory? = null
    private var ancho = 0
    private var alto = 0
    private val formato = texto("rgb0")
    private val talla = Memory(8)
    private val paso = Memory(8)
    private val params = Memory(16L * 5)

    init {
        val tipo = texto("sw")
        val p = Memory(32).apply { clear(); setInt(0, 1); setPointer(8, tipo) }   // MPV_RENDER_PARAM_API_TYPE
        val salida = PointerByReference()
        val r = lib.mpv_render_context_create(salida, mpv.ctx, p)
        check(r >= 0) { "mpv no dibuja: ${lib.mpv_error_string(r)}" }
        contexto = salida.value
        lib.mpv_render_context_set_update_callback(contexto, aviso, null)
    }

    /** Si hay un fotograma nuevo, lo dibuja a ese tamaño y lo deja en `destino` (ancho × alto × 4 bytes). */
    @Synchronized
    fun dibujar(w: Int, h: Int, destino: ByteArray): Boolean {
        if (lib.mpv_render_context_update(contexto) and 1L == 0L) return false
        if (w != ancho || h != alto || memoria == null) { ancho = w; alto = h; memoria = Memory(w * h * 4L + 64) }
        val m = memoria!!
        talla.setInt(0, w); talla.setInt(4, h); paso.setLong(0, w * 4L)
        params.clear()
        fun par(i: Int, tipo: Int, dato: Pointer) { params.setInt(i * 16L, tipo); params.setPointer(i * 16L + 8, dato) }
        par(0, 17, talla); par(1, 18, formato); par(2, 19, paso); par(3, 20, m)
        if (lib.mpv_render_context_render(contexto, params) < 0) return false
        m.read(0, destino, 0, w * h * 4)
        return true
    }

    @Synchronized
    override fun close() {
        lib.mpv_render_context_set_update_callback(contexto, null, null)
        lib.mpv_render_context_free(contexto)
    }

    private fun texto(s: String) = Memory(s.length + 1L).apply { setString(0, s) }
}
