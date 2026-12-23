package dev.arranque.musica.compartir

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import dev.arranque.musica.data.EtiquetasAudio
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.Origen
import dev.arranque.musica.presentation.ContenedorMusica
import dev.arranque.musica.red.AnalisisRed
import dev.arranque.musica.red.BibliotecaRed
import dev.arranque.musica.red.CancionMando
import dev.arranque.musica.red.CancionRed
import dev.arranque.musica.red.ContratoRed
import dev.arranque.musica.red.ErrorRed
import dev.arranque.musica.red.EstadoTeleRed
import dev.arranque.musica.red.InfoServidor
import dev.arranque.musica.red.LetraRed
import dev.arranque.musica.red.ListaConCanciones
import dev.arranque.musica.red.ListaRed
import dev.arranque.musica.red.PeticionEmparejar
import dev.arranque.musica.red.RespuestaEmparejar
import dev.arranque.musica.red.RutasSesion
import dev.arranque.musica.red.SesionRed
import dev.arranque.musica.red.TransicionRed
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.FileInputStream
import java.io.FilterInputStream

/**
 * Servidor HTTP de la biblioteca para la tele, según `ContratoRed` (v1). Solo en la red de casa y solo para teles
 * emparejadas: sin token, solo responden `info` y `emparejar`. El audio sale tal cual, con `Range` para buscar.
 */
class ServidorMusica(
    private val contexto: Context,
    puerto: Int,
    private val emparejamiento: Emparejamiento,
    private val nombre: String,
) : NanoHTTPD(puerto) {
    private val c = ContenedorMusica.obtener(contexto)
    private val json = ContratoRed.json

    /** Hora de la última petición (para dejar de compartir si nadie lo usa). */
    @Volatile var ultimaPeticion = System.currentTimeMillis()
        private set

    /** Canciones por id, para no leer toda la biblioteca en cada trozo de audio. Se refresca cada 30 s o si falta una. */
    @Volatile private var indice: Map<String, Cancion> = emptyMap()
    @Volatile private var indiceHora = 0L
    @Volatile private var rev = ""

    private fun biblioteca(): List<Cancion> {
        val todas = runBlocking { c.biblioteca.canciones.first() }
        indice = todas.associateBy { it.id }
        indiceHora = System.currentTimeMillis()
        rev = Integer.toHexString(todas.hashCode())
        return todas
    }

    private fun cancion(id: String): Cancion? {
        if (System.currentTimeMillis() - indiceHora > 30_000 || id !in indice) biblioteca()
        return indice[id]
    }

    /** La sesión de todos los aparatos: empieza y acaba con el servidor. */
    val sesion = SesionMovil(contexto, emparejamiento.idServidor, nombre, c.motor)

    /**
     * Si la petición cuenta como usar el servidor. Un PC pregunta sin parar mientras está encendido: solo cuenta si suena algo
     * en él o aquí. Si no, el móvil no dejaría nunca de compartir y gastaría batería.
     */
    private fun esUso(ruta: String, s: IHTTPSession): Boolean {
        if (ruta == dev.arranque.musica.red.RutasMando.ESTADO_TELE) return false   // lo decide lo que cuente
        val pc = when (ruta) {
            RutasSesion.SESION -> null
            dev.arranque.musica.red.RutasMando.MANDO -> MandoTeles.teles.value[s.parameters["tele"]?.firstOrNull()]?.estado?.takeIf { it.aparato == EstadoTeleRed.APARATO_PC } ?: return true
            else -> return true
        }
        return pc?.reproduciendo == true || sesion.sonando
    }

    override fun serve(s: IHTTPSession): Response {
        val ruta = s.uri.trimEnd('/')
        if (esUso(ruta, s)) ultimaPeticion = System.currentTimeMillis()
        return try {
            when {
                ruta == ContratoRed.Rutas.INFO -> info()
                ruta == ContratoRed.Rutas.EMPAREJAR -> if (s.method == Method.POST) emparejar(s) else error(Response.Status.METHOD_NOT_ALLOWED, "Usa POST")
                !autorizado(s) -> error(Response.Status.UNAUTHORIZED, "Hace falta emparejar con el código que muestra el móvil")
                // Ignis Tube: el móvil como mando de la tele (la tele cuenta qué suena y pide órdenes).
                ruta == dev.arranque.musica.red.RutasMando.ESTADO_TELE && s.method == Method.POST -> estadoTele(s)
                // Ignis Tube: la sesión que comparten todos los aparatos.
                ruta == RutasSesion.ORDEN && s.method == Method.POST -> orden(s)
                ruta == RutasSesion.PASAR && s.method == Method.POST -> pasar(s)
                s.method != Method.GET -> error(Response.Status.METHOD_NOT_ALLOWED, "Solo GET")
                ruta == dev.arranque.musica.red.RutasMando.MANDO -> mando(s)
                ruta == RutasSesion.SESION -> ok(
                    sesion.esperar(s.parameters["desde"]?.firstOrNull()?.toLongOrNull() ?: -1L, s.parameters["espera"]?.firstOrNull()?.toLongOrNull() ?: 0L),
                    SesionRed.serializer(),
                )
                ruta == ContratoRed.Rutas.CANCIONES -> canciones(s.parameters["desde"]?.firstOrNull())
                ruta == ContratoRed.Rutas.LISTAS -> ok(runBlocking { c.listas.listas.first() }.map(ListaRed::de), ListSerializer(ListaRed.serializer()))
                ruta == ContratoRed.Rutas.TRANSICIONES -> ok(
                    runBlocking { c.transiciones.todas() }.map { (par, t) -> TransicionRed.de(par.first, par.second, t) },
                    ListSerializer(TransicionRed.serializer()),
                )
                ruta.startsWith("/v1/listas/") -> lista(ruta.substringAfterLast('/').toLongOrNull())
                ruta.startsWith("/v1/portada/") -> conCancion(ruta) { portada(it, s.parameters["lado"]?.firstOrNull()?.toIntOrNull()) }
                ruta.startsWith("/v1/audio/") -> conCancion(ruta) { audio(it, s.headers["range"]) }
                ruta.startsWith("/v1/letra/") -> conCancion(ruta) { letra(it) }
                ruta.startsWith("/v1/analisis/") -> conCancion(ruta) { analisis(it) }
                else -> error(Response.Status.NOT_FOUND, "No existe")
            }
        } catch (_: Exception) {
            error(Response.Status.INTERNAL_ERROR, "Error en el móvil")
        }
    }

    private fun autorizado(s: IHTTPSession): Boolean =
        emparejamiento.valido(s.headers[ContratoRed.CABECERA_AUTH.lowercase()]?.removePrefix("Bearer ")?.trim())

    private fun conCancion(ruta: String, hacer: (Cancion) -> Response): Response =
        cancion(Uri.decode(ruta.substringAfterLast('/')))?.let(hacer) ?: error(Response.Status.NOT_FOUND, "No existe esa canción")

    // ---------- Respuestas ----------

    private fun info(): Response {
        val n = if (indice.isEmpty()) biblioteca().size else indice.size
        return ok(InfoServidor(nombre, emparejamiento.idServidor, ContratoRed.VERSION, n, rev), InfoServidor.serializer())
    }

    private fun emparejar(s: IHTTPSession): Response {
        val cuerpo = HashMap<String, String>().also { s.parseBody(it) }["postData"] ?: return error(Response.Status.BAD_REQUEST, "Falta el cuerpo")
        val p = try { json.decodeFromString(PeticionEmparejar.serializer(), cuerpo) } catch (_: Exception) { return error(Response.Status.BAD_REQUEST, "JSON no válido") }
        val token = emparejamiento.emparejar(p.codigo, p.nombreDispositivo) ?: return error(Response.Status.UNAUTHORIZED, "Código incorrecto")
        return ok(RespuestaEmparejar(token), RespuestaEmparejar.serializer())
    }

    private fun estadoTele(s: IHTTPSession): Response {
        val cuerpo = HashMap<String, String>().also { s.parseBody(it) }["postData"] ?: return error(Response.Status.BAD_REQUEST, "Falta el cuerpo")
        val e = try { json.decodeFromString(dev.arranque.musica.red.EstadoTeleRed.serializer(), cuerpo) } catch (_: Exception) { return error(Response.Status.BAD_REQUEST, "JSON no válido") }
        sesion.recibir(MandoTeles.recibir(e))
        if (e.aparato != EstadoTeleRed.APARATO_PC || e.reproduciendo) ultimaPeticion = System.currentTimeMillis()
        return ok(ErrorRed("ok"), ErrorRed.serializer())
    }

    private fun orden(s: IHTTPSession): Response {
        val para = s.parameters["para"]?.firstOrNull() ?: return error(Response.Status.BAD_REQUEST, "Falta el aparato")
        val cuerpo = HashMap<String, String>().also { s.parseBody(it) }["postData"] ?: return error(Response.Status.BAD_REQUEST, "Falta el cuerpo")
        val o = try { json.decodeFromString(dev.arranque.musica.red.OrdenRed.serializer(), cuerpo) } catch (_: Exception) { return error(Response.Status.BAD_REQUEST, "JSON no válido") }
        sesion.ordenar(para, o)
        return ok(ErrorRed("ok"), ErrorRed.serializer())
    }

    private fun pasar(s: IHTTPSession): Response {
        s.parseBody(HashMap<String, String>())   // sin leerlo, la conexión se quedaría con él dentro
        val a = s.parameters["a"]?.firstOrNull() ?: return error(Response.Status.BAD_REQUEST, "Falta el aparato")
        return if (sesion.pasarYa(a)) ok(ErrorRed("ok"), ErrorRed.serializer()) else error(Response.Status.CONFLICT, "Lo que suena no se puede oír en ese aparato")
    }

    private fun mando(s: IHTTPSession): Response {
        val tele = s.parameters["tele"]?.firstOrNull()?.takeIf { it.isNotBlank() } ?: return error(Response.Status.BAD_REQUEST, "Falta la tele")
        val desde = s.parameters["desde"]?.firstOrNull()?.toLongOrNull() ?: -1L
        val espera = s.parameters["espera"]?.firstOrNull()?.toLongOrNull() ?: 0L
        return ok(MandoTeles.esperar(tele, desde, espera), dev.arranque.musica.red.MandoRed.serializer())
    }

    private fun canciones(desde: String?): Response {
        val todas = biblioteca()
        val respuesta = if (desde != null && desde == rev) BibliotecaRed(rev, sinCambios = true) else BibliotecaRed(rev, canciones = todas.map(CancionRed::de))
        return ok(respuesta, BibliotecaRed.serializer())
    }

    private fun lista(id: Long?): Response {
        val l = runBlocking { c.listas.listas.first() }.firstOrNull { it.id == id } ?: return error(Response.Status.NOT_FOUND, "No existe esa lista")
        val canciones = runBlocking { c.listas.cancionesDe(l.id).first() }
        val deYouTube = canciones.filter { it.origen == Origen.YOUTUBE }.map(CancionMando::de)
        return ok(ListaConCanciones(ListaRed.de(l), canciones.map { it.id }, deYouTube), ListaConCanciones.serializer())
    }

    private fun portada(c: Cancion, lado: Int?): Response {
        val bmp = EtiquetasAudio.portada(contexto, Uri.parse(c.uri), (lado ?: 512).coerceIn(64, 1024)) ?: return error(Response.Status.NOT_FOUND, "Sin portada")
        val bytes = ByteArrayOutputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it); it.toByteArray() }
        return newFixedLengthResponse(Response.Status.OK, "image/jpeg", ByteArrayInputStream(bytes), bytes.size.toLong())
            .apply { addHeader("Cache-Control", "max-age=86400") }
    }

    private fun letra(c: Cancion): Response {
        val l = runBlocking { this@ServidorMusica.c.biblioteca.letraDe(c) } ?: return error(Response.Status.NOT_FOUND, "Sin letra")
        return ok(LetraRed.de(l), LetraRed.serializer())
    }

    private fun analisis(c: Cancion): Response {
        val a = runBlocking { this@ServidorMusica.c.analisis.guardado(c.id) } ?: return error(Response.Status.NOT_FOUND, "Sin analizar todavía")
        return ok(AnalisisRed.de(a), AnalisisRed.serializer())
    }

    /** El archivo original. Con `Range: bytes=a-b` responde 206 con ese trozo, para que la tele pueda buscar. */
    private fun audio(c: Cancion, rango: String?): Response {
        val pfd = contexto.contentResolver.openFileDescriptor(Uri.parse(c.uri), "r") ?: return error(Response.Status.NOT_FOUND, "No se puede abrir")
        val total = pfd.statSize
        val entrada = FileInputStream(pfd.fileDescriptor)
        val datos = object : FilterInputStream(entrada) {
            override fun close() { try { super.close() } finally { pfd.close() } }
        }
        val mime = mime(c.formato)
        if (total < 0) return newChunkedResponse(Response.Status.OK, mime, datos)   // tamaño desconocido: sin buscar
        val r = rango?.removePrefix("bytes=")?.split(',')?.firstOrNull()?.split('-')
        val respuesta = if (r != null && r.size == 2) {
            val inicio = r[0].toLongOrNull() ?: (total - (r[1].toLongOrNull() ?: 0))   // «bytes=-500» = los últimos 500
            val fin = (if (r[0].isEmpty()) total - 1 else r[1].toLongOrNull() ?: (total - 1)).coerceAtMost(total - 1)
            if (inicio < 0 || inicio > fin) {
                datos.close()
                return newFixedLengthResponse(Response.Status.RANGE_NOT_SATISFIABLE, MIME_PLAINTEXT, "").apply { addHeader("Content-Range", "bytes */$total") }
            }
            entrada.channel.position(inicio)
            newFixedLengthResponse(Response.Status.PARTIAL_CONTENT, mime, datos, fin - inicio + 1).apply { addHeader("Content-Range", "bytes $inicio-$fin/$total") }
        } else newFixedLengthResponse(Response.Status.OK, mime, datos, total)
        return respuesta.apply { addHeader("Accept-Ranges", "bytes") }
    }

    private fun mime(formato: String) = when (formato.lowercase()) {
        "mp3" -> "audio/mpeg"
        "flac" -> "audio/flac"
        "m4a", "aac", "alac", "mp4" -> "audio/mp4"
        "ogg", "oga" -> "audio/ogg"
        "opus" -> "audio/opus"
        "aiff", "aif", "aifc" -> "audio/aiff"
        "wav" -> "audio/wav"
        else -> "application/octet-stream"   // APE, WavPack, DSD…: la tele los reconoce por su contenido
    }

    private fun <T> ok(valor: T, serializador: KSerializer<T>): Response =
        newFixedLengthResponse(Response.Status.OK, "application/json; charset=utf-8", json.encodeToString(serializador, valor))

    private fun error(estado: Response.Status, mensaje: String): Response =
        newFixedLengthResponse(estado, "application/json; charset=utf-8", json.encodeToString(ErrorRed.serializer(), ErrorRed(mensaje)))

    companion object {
        /** Nombre con que se ve el móvil en la tele. */
        fun nombreMovil(): String = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Móvil"
    }
}
