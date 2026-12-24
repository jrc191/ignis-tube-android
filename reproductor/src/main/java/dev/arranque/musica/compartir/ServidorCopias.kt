package dev.arranque.musica.compartir

import android.content.Context
import dev.arranque.musica.data.RepositorioSqlite
import dev.arranque.musica.presentation.Ajustes
import dev.arranque.musica.red.CancionRed
import dev.arranque.musica.red.ContratoRed
import dev.arranque.musica.red.Copias
import dev.arranque.musica.red.PlanCopias
import dev.arranque.musica.red.RespuestaCopias
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoHTTPD.Method
import fi.iki.elonen.NanoHTTPD.Response
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.util.Base64

/** La parte del móvil en la copia de la música del PC ([Copias]): dice lo que le falta y lo guarda. El token ya está comprobado. */
internal class ServidorCopias(private val contexto: Context, private val repo: RepositorioSqlite) {
    fun atender(ruta: String, s: NanoHTTPD.IHTTPSession): Response = when {
        ruta == Copias.PLAN && s.method == Method.POST -> plan(HashMap<String, String>().also { s.parseBody(it) }["postData"].orEmpty())
        s.method == Method.PUT -> recibir(ruta.removePrefix(Copias.RAIZ), s)
        else -> RutasCentro.error(Response.Status.METHOD_NOT_ALLOWED, "No se puede")
    }

    private fun plan(cuerpo: String): Response {
        val suyas = ContratoRed.json.decodeFromString(PlanCopias.serializer(), cuerpo).canciones
        val faltan = runBlocking {
            // Las que se borraron a mano desde otra app dejan de contar.
            repo.quitarCopias(repo.copias().filterNot { AlmacenCopias.existe(contexto, it.uri) }.map { it.id })
            val gemelas = Copias.gemelas(repo.propias().map { it.first }, suyas.map { it.aDominio("") })
            repo.marcarGemelas(suyas.mapNotNull { c -> gemelas[c.id]?.let { c to it } })
            val hay = repo.idsConArchivo()
            suyas.map { it.id }.filter { it !in hay }
        }
        return RutasCentro.ok(RespuestaCopias(faltan, Ajustes.aceptarCopias, AlmacenCopias.libre(contexto)), RespuestaCopias.serializer())
    }

    private fun recibir(id: String, s: NanoHTTPD.IHTTPSession): Response {
        val largo = s.headers["content-length"]?.toLongOrNull() ?: return RutasCentro.error(Response.Status.LENGTH_REQUIRED, "Falta el tamaño")
        fun leer(donde: java.io.OutputStream?) {
            val bufer = ByteArray(64 * 1024)
            var quedan = largo
            while (quedan > 0) {
                val n = s.inputStream.read(bufer, 0, minOf(quedan, bufer.size.toLong()).toInt())
                if (n < 0) throw IOException("Se ha cortado")
                donde?.write(bufer, 0, n)
                quedan -= n
            }
        }
        val c = try { ContratoRed.json.decodeFromString(CancionRed.serializer(), String(Base64.getDecoder().decode(s.headers[Copias.CABECERA.lowercase()].orEmpty()), Charsets.UTF_8)) } catch (_: Exception) { null }
        // Aunque no se quiera, el cuerpo hay que leerlo: si no, estropea la petición siguiente de la misma conexión.
        val no = when {
            c == null || c.id != android.net.Uri.decode(id) -> Response.Status.BAD_REQUEST to "Datos no válidos"
            !Ajustes.aceptarCopias -> Response.Status.FORBIDDEN to "El móvil no acepta música del PC"
            largo > AlmacenCopias.libre(contexto) - MARGEN -> Response.Status.SERVICE_UNAVAILABLE to "No queda sitio en el móvil"
            else -> null
        }
        if (no != null) { leer(null); return RutasCentro.error(no.first, no.second) }
        val uri = AlmacenCopias.guardar(contexto, c!!) { leer(it) }
        runBlocking { repo.guardarCopia(c, uri, null, largo) }
        return RutasCentro.ok(dev.arranque.musica.red.ErrorRed("ok"), dev.arranque.musica.red.ErrorRed.serializer())
    }

    private companion object {
        /** Lo que se deja siempre libre: un móvil lleno deja de funcionar bien. */
        const val MARGEN = 1_000_000_000L
    }
}
