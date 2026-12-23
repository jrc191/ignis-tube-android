package dev.arranque.musica.escritorio.red

import dev.arranque.musica.domain.AudioEnLinea
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.ResolutorAudio
import dev.arranque.musica.domain.UriEnLinea
import dev.arranque.musica.escritorio.datos.Biblioteca
import dev.arranque.musica.escritorio.motor.CacheAudio
import dev.arranque.musica.escritorio.motor.Flujo
import dev.arranque.musica.escritorio.motor.Flujos
import dev.arranque.musica.escritorio.motor.NoReintentar
import dev.arranque.musica.escritorio.motor.OrigenRemoto
import kotlinx.coroutines.runBlocking
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/** De dónde sale el sonido de cada canción: un archivo, YouTube Music o el móvil emparejado. */
class Fuentes(
    private val cache: CacheAudio, private val youtube: ResolutorAudio, private val ahorro: () -> Boolean,
    /** Dirección y cabeceras del audio de una canción del móvil; null si ahora no está conectado. */
    private val delMovil: (String) -> Pair<String, Map<String, String>>?,
) {
    private val http = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()

    fun direccion(c: Cancion): String {
        val yt = UriEnLinea.videoId(c.uri)
        return when {
            yt != null -> "${Flujos.PROTOCOLO}://yt/$yt"
            c.uri.startsWith(Biblioteca.ESQUEMA_MOVIL) -> "${Flujos.PROTOCOLO}://movil/${c.uri.removePrefix(Biblioteca.ESQUEMA_MOVIL)}"
            else -> c.uri
        }
    }

    fun abrir(uri: String): Flujo? {
        val (tipo, id) = uri.removePrefix("${Flujos.PROTOCOLO}://").split('/', limit = 2).takeIf { it.size == 2 } ?: return null
        return when (tipo) {
            "yt" -> cache.abrir("yt-$id" + if (ahorro()) "-ahorro" else "") { DeYouTube(id) }
            "movil" -> cache.abrir("movil-$id") { DelMovil(id) }
            else -> null
        }
    }

    private abstract inner class Peticion : OrigenRemoto {
        @Volatile private var llamada: Call? = null
        @Volatile protected var cancelada = false
            private set

        protected fun get(url: String, cabeceras: Map<String, String>, desde: Long, hasta: Long): Pair<ByteArray, Long?> {
            if (cancelada) throw NoReintentar("Cancelado")
            val r = Request.Builder().url(url).apply { cabeceras.forEach { (k, v) -> header(k, v) } }.header("Range", "bytes=$desde-$hasta").build()
            http.newCall(r).also { llamada = it }.execute().use { x ->
                if (x.code !in 200..206) throw ErrorHttp(x.code)
                if (x.code == 200 && desde > 0) throw NoReintentar("No deja buscar dentro de la canción")
                val total = x.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull() ?: x.header("Content-Length")?.toLongOrNull()?.takeIf { x.code == 200 }
                return x.body.source().let { s -> s.request(hasta - desde + 1); s.buffer.readByteArray(minOf(s.buffer.size, hasta - desde + 1)) } to total
            }
        }
        override fun cancelar() { cancelada = true; llamada?.cancel() }
    }

    private class ErrorHttp(val codigo: Int) : IOException("HTTP $codigo")

    private inner class DeYouTube(private val id: String) : Peticion() {
        private var audio: AudioEnLinea? = null

        /** YouTube rechaza a veces una canción que da al momento siguiente: se insiste una vez antes de darla por perdida. */
        private fun resolver(renovar: Boolean, insistir: Boolean = true): AudioEnLinea = try {
            runBlocking { youtube.resolver(id, renovar) }.also { audio = it }
        } catch (e: IOException) { throw e } catch (e: Exception) {
            if (!insistir || cancelada) throw NoReintentar(e.message ?: "YouTube no da esta canción", e)
            Thread.sleep(800)
            resolver(true, insistir = false)
        }

        override fun pedir(desde: Long, hasta: Long): Pair<ByteArray, Long?> {
            val a = audio?.takeIf { it.vigente(System.currentTimeMillis()) } ?: resolver(false)
            return try { entero(a, desde, hasta) } catch (e: ErrorHttp) {
                // El enlace ha caducado o YouTube ya no lo acepta: se pide otro, una vez.
                if (e.codigo == 403 || e.codigo == 410 || e.codigo == 404) entero(resolver(true), desde, hasta) else throw e
            }
        }

        /** Junta varias peticiones si YouTube no deja pedir tanto de una vez. */
        private fun entero(a: AudioEnLinea, desde: Long, hasta: Long): Pair<ByteArray, Long?> {
            var (b, total) = get(a.url, a.cabeceras, desde, a.finTrozo(desde, hasta - desde + 1))
            total = a.tamano ?: total
            while (desde + b.size <= hasta && (total == null || desde + b.size < total)) {
                val p = desde + b.size
                val (mas, _) = get(a.url, a.cabeceras, p, a.finTrozo(p, hasta - p + 1))
                if (mas.isEmpty()) break
                b += mas
            }
            return b to total
        }
    }

    private inner class DelMovil(private val id: String) : Peticion() {
        override fun pedir(desde: Long, hasta: Long): Pair<ByteArray, Long?> {
            val (url, cabeceras) = delMovil(id) ?: throw NoReintentar("El móvil no está conectado")
            return get(url, cabeceras, desde, hasta)
        }
    }
}
