package dev.arranque.musica.compartir

import dev.arranque.musica.red.CentroSesion
import dev.arranque.musica.red.ContratoRed
import dev.arranque.musica.red.DiarioListas
import dev.arranque.musica.red.ErrorRed
import dev.arranque.musica.red.EstadoTeleRed
import dev.arranque.musica.red.MandoRed
import dev.arranque.musica.red.OrdenRed
import dev.arranque.musica.red.RutasMando
import dev.arranque.musica.red.RutasSesion
import dev.arranque.musica.red.SesionRed
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoHTTPD.Method
import fi.iki.elonen.NanoHTTPD.Response
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.KSerializer

/** Las rutas de la sesión, iguales en el servidor del móvil y en el de relevo de la tele. El token ya está comprobado. */
internal object RutasCentro {
    private val rutas = setOf(RutasMando.MANDO, RutasMando.ESTADO_TELE, RutasSesion.SESION, RutasSesion.ORDEN, RutasSesion.PASAR, DiarioListas.RUTA)

    fun es(ruta: String) = ruta in rutas

    /**
     * La respuesta a una de las rutas de la sesión. Con `centro` null (la lleva otro) contesta 503: quien pregunta tiene que
     * buscar a quien la lleve. `alContar` recibe lo que cuenta cada aparato y desde qué dirección.
     */
    fun atender(ruta: String, s: NanoHTTPD.IHTTPSession, centro: CentroSesion?, listas: SincroniaListas?, alContar: (EstadoTeleRed, String) -> Unit = { _, _ -> }): Response {
        fun dato(n: String) = s.parameters[n]?.firstOrNull()?.takeIf { it.isNotBlank() }
        fun num(n: String, si: Long) = dato(n)?.toLongOrNull() ?: si
        // Siempre se lee: si no, el cuerpo se quedaría en la conexión.
        val cuerpo = if (s.method == Method.POST) HashMap<String, String>().also { s.parseBody(it) }["postData"].orEmpty() else null
        if (centro == null) return nadie()
        return when (ruta) {
            RutasMando.MANDO -> centro.ordenesPara(dato("tele") ?: return falta("Falta la tele"), num("desde", -1), num("espera", 0))?.let { ok(it, MandoRed.serializer()) } ?: nadie()
            RutasSesion.SESION -> centro.esperarCambio(num("desde", -1), num("espera", 0))?.let { ok(it, SesionRed.serializer()) } ?: nadie()
            RutasMando.ESTADO_TELE -> {
                val e = leer(cuerpo, EstadoTeleRed.serializer()) ?: return falta("JSON no válido")
                centro.recibir(e)
                alContar(e, s.remoteIpAddress.orEmpty())
                hecho()
            }
            DiarioListas.RUTA -> {
                val suyo = leer(cuerpo, DiarioListas.serializer()) ?: return falta("JSON no válido")
                ok(listas?.let { l -> runBlocking { l.recibir(suyo) } } ?: return nadie(), DiarioListas.serializer())
            }
            RutasSesion.ORDEN -> {
                centro.ordenar(dato("para") ?: return falta("Falta el aparato"), leer(cuerpo, OrdenRed.serializer()) ?: return falta("JSON no válido"))
                hecho()
            }
            else -> if (centro.pasar(dato("a") ?: return falta("Falta el aparato"))) hecho() else error(Response.Status.CONFLICT, "Lo que suena no se puede oír en ese aparato")
        }
    }

    private fun <T> leer(cuerpo: String?, s: KSerializer<T>): T? = try { cuerpo?.let { ContratoRed.json.decodeFromString(s, it) } } catch (_: Exception) { null }
    private fun nadie() = error(Response.Status.SERVICE_UNAVAILABLE, "La sesión la lleva otro aparato")
    private fun falta(que: String) = error(Response.Status.BAD_REQUEST, que)
    private fun hecho() = ok(ErrorRed("ok"), ErrorRed.serializer())

    fun <T> ok(valor: T, serializador: KSerializer<T>): Response =
        NanoHTTPD.newFixedLengthResponse(Response.Status.OK, "application/json; charset=utf-8", ContratoRed.json.encodeToString(serializador, valor))

    fun error(estado: Response.Status, mensaje: String): Response =
        NanoHTTPD.newFixedLengthResponse(estado, "application/json; charset=utf-8", ContratoRed.json.encodeToString(ErrorRed.serializer(), ErrorRed(mensaje)))
}
