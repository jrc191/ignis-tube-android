package dev.arranque.musica.tele

import dev.arranque.musica.red.AnalisisRed
import dev.arranque.musica.red.BibliotecaRed
import dev.arranque.musica.red.ContratoRed
import dev.arranque.musica.red.DiarioListas
import dev.arranque.musica.red.ErrorRed
import dev.arranque.musica.red.InfoServidor
import dev.arranque.musica.red.LetraRed
import dev.arranque.musica.red.ListaConCanciones
import dev.arranque.musica.red.ListaRed
import dev.arranque.musica.red.MandoRed
import dev.arranque.musica.red.RutasMando
import dev.arranque.musica.red.EstadoTeleRed
import dev.arranque.musica.red.OrdenRed
import dev.arranque.musica.red.RutasSesion
import dev.arranque.musica.red.SesionRed
import dev.arranque.musica.red.PeticionEmparejar
import dev.arranque.musica.red.RespuestaEmparejar
import dev.arranque.musica.red.TransicionRed
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** El móvil respondió con un error (`codigo` HTTP); el mensaje es el que manda el móvil, en español. */
class ErrorMovil(val codigo: Int, mensaje: String) : IOException(mensaje) {
    /** El token ya no vale (se olvidó esta tele en el móvil) o el código era incorrecto. */
    val sinPermiso: Boolean get() = codigo == 401
}

/**
 * Peticiones al móvil según el contrato v1 (`nucleo/red`). Bloquean: se llaman desde `Dispatchers.IO`. `token` es el
 * que dio el móvil al emparejar (null antes de emparejar: solo valen `info` y `emparejar`). También lo usa la app de Windows.
 */
class ClienteMovil(val base: String, private val token: String?) {
    private val json = ContratoRed.json

    fun cabeceras(): Map<String, String> = token?.let { mapOf(ContratoRed.CABECERA_AUTH to "Bearer $it") }.orEmpty()

    fun info(): InfoServidor = pedir(ContratoRed.Rutas.INFO, InfoServidor.serializer())

    /** El token para esta tele si `codigo` es el que enseña el móvil; si no, [ErrorMovil] con `sinPermiso`. */
    fun emparejar(codigo: String, nombreDispositivo: String): String =
        pedir(
            ContratoRed.Rutas.EMPAREJAR, RespuestaEmparejar.serializer(),
            cuerpo = json.encodeToString(PeticionEmparejar.serializer(), PeticionEmparejar(codigo, nombreDispositivo)),
        ).token

    fun canciones(desde: String?): BibliotecaRed =
        pedir(ContratoRed.Rutas.CANCIONES + (desde?.let { "?desde=" + URLEncoder.encode(it, "UTF-8") } ?: ""), BibliotecaRed.serializer())

    fun listas(): List<ListaRed> = pedir(ContratoRed.Rutas.LISTAS, ListSerializer(ListaRed.serializer()))
    fun lista(id: Long): ListaConCanciones = pedir(ContratoRed.Rutas.lista(id), ListaConCanciones.serializer())
    fun transiciones(): List<TransicionRed> = pedir(ContratoRed.Rutas.TRANSICIONES, ListSerializer(TransicionRed.serializer()))

    /** Manda el diario de listas de este aparato y devuelve el de los dos, ya fundido. [ErrorMovil] 404 si aún no sabe hacerlo. */
    fun sincronizarListas(d: DiarioListas): DiarioListas = pedir(DiarioListas.RUTA, DiarioListas.serializer(), cuerpo = json.encodeToString(DiarioListas.serializer(), d))

    /** Null si la canción no tiene letra (404). */
    fun letra(id: String): LetraRed? = siExiste { pedir(ContratoRed.Rutas.letra(codificar(id)), LetraRed.serializer()) }

    /** Null si aún no está analizada (404). */
    fun analisis(id: String): AnalisisRed? = siExiste { pedir(ContratoRed.Rutas.analisis(codificar(id)), AnalisisRed.serializer()) }

    /** Las órdenes del móvil para esta tele posteriores a `desde`, esperando hasta `esperaMs` a que haya alguna. */
    fun mando(tele: String, desde: Long, esperaMs: Long): MandoRed = pedir(
        RutasMando.MANDO + "?tele=" + URLEncoder.encode(tele, "UTF-8") + "&desde=$desde&espera=$esperaMs",
        MandoRed.serializer(), lectura = (esperaMs + 6_000).toInt(), conexion = CONEXION_SESION_MS,
    )

    /** Cuenta al móvil lo que suena en la tele. */
    fun estado(e: EstadoTeleRed) {
        abrir(RutasMando.ESTADO_TELE, json.encodeToString(EstadoTeleRed.serializer(), e), 10_000, CONEXION_SESION_MS)
    }

    /** La sesión de todos los aparatos, en cuanto cambie respecto a `desde` o tras `esperaMs`. Null si el móvil no está actualizado (404). */
    fun sesion(desde: Long, esperaMs: Long): SesionRed? = siExiste {
        pedir(RutasSesion.SESION + "?desde=$desde&espera=$esperaMs", SesionRed.serializer(), lectura = (esperaMs + 6_000).toInt(), conexion = CONEXION_SESION_MS)
    }

    /** Le pide algo a un aparato de la sesión (el móvil se lo hace llegar). */
    fun ordenar(para: String, o: OrdenRed) {
        abrir(RutasSesion.ORDEN + "?para=" + codificar(para), json.encodeToString(OrdenRed.serializer(), o), 10_000, CONEXION_SESION_MS)
    }

    /** Pasa lo que suena al aparato `a`. false si allí no se puede oír. */
    fun pasar(a: String): Boolean = try {
        abrir(RutasSesion.PASAR + "?a=" + codificar(a), "", 10_000)
        true
    } catch (e: ErrorMovil) {
        if (e.codigo == 409) false else throw e
    }

    /** URL de la portada (JPEG); se pide con [cabeceras]. */
    fun urlPortada(id: String, lado: Int): String = base + ContratoRed.Rutas.portada(codificar(id), lado)

    private fun codificar(id: String) = URLEncoder.encode(id, "UTF-8").replace("+", "%20")

    private inline fun <T> siExiste(pedir: () -> T): T? = try {
        pedir()
    } catch (e: ErrorMovil) {
        if (e.codigo == 404) null else throw e
    }

    private fun <T> pedir(ruta: String, serializador: KSerializer<T>, cuerpo: String? = null, lectura: Int = 20_000, conexion: Int = CONEXION_MS): T {
        val texto = String(abrir(ruta, cuerpo, lectura, conexion), Charsets.UTF_8)
        return try {
            json.decodeFromString(serializador, texto)
        } catch (e: Exception) {
            throw IOException("Respuesta del móvil no válida", e)
        }
    }

    private fun abrir(ruta: String, cuerpo: String?, lectura: Int = 20_000, conexion: Int = CONEXION_MS): ByteArray {
        val con = URL(base + ruta).openConnection() as HttpURLConnection
        con.connectTimeout = conexion
        con.readTimeout = lectura
        cabeceras().forEach { (k, v) -> con.setRequestProperty(k, v) }
        try {
            if (cuerpo != null) {
                con.requestMethod = "POST"
                con.doOutput = true
                con.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                con.outputStream.use { it.write(cuerpo.toByteArray(Charsets.UTF_8)) }
            }
            val codigo = con.responseCode
            if (codigo !in 200..299) {
                val mensaje = try {
                    con.errorStream?.use { String(it.readBytes(), Charsets.UTF_8) }
                        ?.let { json.decodeFromString(ErrorRed.serializer(), it).error }
                } catch (_: Exception) {
                    null
                }
                throw ErrorMovil(codigo, mensaje ?: "El móvil respondió con un error ($codigo)")
            }
            return con.inputStream.use { it.readBytes() }
        } finally {
            con.disconnect()
        }
    }

    private companion object {
        const val CONEXION_MS = 5_000
        /** En la sesión conviene saber pronto que el otro no está, para buscar a quien la lleve. */
        const val CONEXION_SESION_MS = 2_500
    }
}
