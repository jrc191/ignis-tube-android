package dev.arranque.musica.escritorio

import com.sun.jna.Function
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import dev.arranque.musica.escritorio.motor.MotorEscritorio
import dev.arranque.musica.tube.Aperturas
import java.io.File
import java.util.UUID
import kotlin.concurrent.thread

/**
 * Lo que sale con el botón derecho en el icono de la barra de tareas y en Inicio: los accesos del icono del móvil
 * ([Aperturas.Acceso]). Cada uno abre el programa con [OPCION]; si ya está abierto, se lo pasa al que hay.
 */
internal object AccesosWindows {
    const val OPCION = "--acceso="

    fun iniciar() { if (MotorEscritorio.esWindows) thread(isDaemon = true, name = "accesos") { ponerLosDeLaApp() } }

    /** Los de la app. null si han quedado puestos. */
    fun ponerLosDeLaApp(): String? {
        val exe = System.getProperty("jpackage.app-path")?.let(::File)?.takeIf { it.isFile } ?: return "no es el programa instalado"
        return poner(exe, Aperturas.Acceso.entries.map { it.etiqueta to OPCION + it.name })
    }

    /**
     * null si ha ido bien; si no, qué ha fallado. Sin accesos la app funciona igual, así que nadie lo enseña. `programa`: a quién se
     * le ponen; null = al que se ejecuta (a `java.exe` Windows no le deja).
     */
    fun poner(exe: File, accesos: List<Pair<String, String>>, programa: String? = null): String? = try {
        // 2 = COINIT_APARTMENTTHREADED: la shell lo pide así.
        val iniciado = ole32.CoInitializeEx(null, 2)
        try {
            crear(LISTA_DESTINOS, I_LISTA_DESTINOS).use { lista ->
                if (programa != null) lista.pedir("SetAppID", 3, WString(programa))
                val quitados = PointerByReference()
                lista.pedir("BeginList", 4, IntByReference(), guid(I_ARRAY), quitados)
                Com(quitados.value).close()
                crear(COLECCION, I_COLECCION).use { coleccion ->
                    for ((titulo, orden) in accesos) enlace(exe, titulo, orden).use { coleccion.pedir("AddObject", 5, it.p) }
                    lista.pedir("AddUserTasks", 7, coleccion.p)
                }
                lista.pedir("CommitList", 8)
            }
            null
        } finally { if (iniciado >= 0) ole32.CoUninitialize() }
    } catch (e: Throwable) { e.message ?: e.javaClass.simpleName }

    private fun enlace(exe: File, titulo: String, orden: String): Com = crear(ENLACE, I_ENLACE).apply {
        try {
            pedir("SetArguments", 11, WString(orden))
            pedir("SetIconLocation", 17, WString(exe.path), 0)
            pedir("SetPath", 20, WString(exe.path))
            // El nombre que se lee va en sus propiedades, no en la descripción.
            val propiedades = PointerByReference()
            pedir("QueryInterface", 0, guid(I_PROPIEDADES), propiedades)
            Com(propiedades.value).use { p ->
                val clave = Memory(20).apply { write(0, bytes(TITULO), 0, 16); setInt(16, 2) }
                val texto = Memory((titulo.length + 1) * 2L).apply { setWideString(0, titulo) }
                // Un PROPVARIANT con un texto: 31 = VT_LPWSTR.
                val valor = Memory(24).apply { clear(); setShort(0, 31); setPointer(8, texto) }
                p.pedir("SetValue", 6, clave, valor)
                p.pedir("Commit", 7)
            }
        } catch (e: Throwable) { close(); throw e }
    }

    private fun crear(clase: String, interfaz: String): Com {
        val r = PointerByReference()
        val hr = ole32.CoCreateInstance(guid(clase), null, 1, guid(interfaz), r)
        if (hr < 0) error("CoCreateInstance $clase: ${Integer.toHexString(hr)}")
        return Com(r.value)
    }

    /** Un objeto COM: sus funciones están en una tabla y se llaman por su número. */
    private class Com(val p: Pointer) : AutoCloseable {
        private fun llamar(n: Int, vararg args: Any?): Int = Function.getFunction(p.getPointer(0).getPointer(n * Native.POINTER_SIZE.toLong()), Function.ALT_CONVENTION).invokeInt(arrayOf(p, *args))
        fun pedir(nombre: String, n: Int, vararg args: Any?) { val hr = llamar(n, *args); if (hr < 0) error("$nombre: ${Integer.toHexString(hr)}") }
        override fun close() { llamar(2) }   // Release
    }

    /** Los tres primeros campos de un GUID van al revés en memoria. */
    private fun bytes(id: String): ByteArray {
        val u = UUID.fromString(id)
        val b = java.nio.ByteBuffer.allocate(16).putLong(u.mostSignificantBits).putLong(u.leastSignificantBits).array()
        return byteArrayOf(b[3], b[2], b[1], b[0], b[5], b[4], b[7], b[6]) + b.copyOfRange(8, 16)
    }
    private fun guid(id: String) = Memory(16).apply { write(0, bytes(id), 0, 16) }

    @Suppress("FunctionName")
    private interface Ole32 : Library {
        fun CoInitializeEx(reservado: Pointer?, modo: Int): Int
        fun CoUninitialize()
        fun CoCreateInstance(clase: Pointer, fuera: Pointer?, contexto: Int, interfaz: Pointer, salida: PointerByReference): Int
    }
    private val ole32 by lazy { Native.load("ole32", Ole32::class.java) }

    private const val LISTA_DESTINOS = "77f10cf0-3db5-4966-b520-b7c54fd35ed6"
    private const val I_LISTA_DESTINOS = "6332debf-87b5-4670-90c0-5e57b408a49e"
    private const val I_ARRAY = "92ca9dcd-5622-4bba-a805-5e9f541bd8c9"
    private const val COLECCION = "2d3468c1-36a7-43b6-ac24-d3f02fd9607a"
    private const val I_COLECCION = "5632b1a4-e38a-400a-928a-d4cd63230295"
    private const val ENLACE = "00021401-0000-0000-c000-000000000046"
    private const val I_ENLACE = "000214f9-0000-0000-c000-000000000046"
    private const val I_PROPIEDADES = "886d8eeb-8cf2-4446-8d02-cdba1dbdcf99"
    /** PKEY_Title. */
    private const val TITULO = "f29f85e0-4ff9-1068-ab91-08002b27b3d9"
}
