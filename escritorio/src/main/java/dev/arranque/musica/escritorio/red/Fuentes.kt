package dev.arranque.musica.escritorio.red

import android.content.Context
import android.net.Uri
import dev.arranque.musica.domain.AudioEnLinea
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.UriEnLinea
import dev.arranque.musica.domain.ReglasCache
import dev.arranque.musica.player.CacheAudio
import dev.arranque.musica.tube.AjustesTube
import dev.arranque.musica.escritorio.motor.Flujo
import dev.arranque.musica.escritorio.motor.Flujos
import dev.arranque.musica.escritorio.motor.NoReintentar
import dev.arranque.musica.escritorio.motor.OrigenRemoto
import dev.arranque.musica.escritorio.motor.PantallaMpv
import dev.arranque.musica.player.FuentesEnLinea
import dev.arranque.musica.red.ContratoRed
import dev.arranque.musica.tele.Tele
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** De dónde sale el sonido de cada canción: un archivo, YouTube Music o el móvil emparejado. */
object Fuentes {
    private val http = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()

    fun iniciar(contexto: Context) {
        CacheAudio.iniciar(File(contexto.cacheDir, "audio")) { AjustesTube.espacioCacheMb * 1024L * 1024 }
        Flujos.abridor = { uri -> if (uri.startsWith("${Flujos.PROTOCOLO}://video/")) PantallaMpv.flujo(uri.substringAfterLast('/')) else abrir(uri) }
    }

    fun direccion(c: Cancion): String = direccion(c.uri)

    /** Lo que abre mpv para una de nuestras uri. */
    fun direccion(uri: String): String {
        val yt = UriEnLinea.videoId(uri)
        return when {
            yt != null -> "${Flujos.PROTOCOLO}://yt/$yt"
            // Lo del móvil: la dirección puede cambiar, así que se guarda el id y se mira la de ahora al abrirla.
            uri.startsWith("http://") -> "${Flujos.PROTOCOLO}://movil/${uri.substringAfterLast('/')}"
            else -> Uri.parse(uri).archivo?.path ?: uri
        }
    }

    private fun delMovil(id: String): Pair<String, Map<String, String>>? = Tele.emparejado.value?.let { e -> (e.base + ContratoRed.Rutas.audio(id)).let { it to Tele.cabeceras(it) } }

    /** Con «Ahorro de datos» suena la versión ligera, pero si ya está la buena se aprovecha; y sin conexión vale la que haya. */
    private fun claveYt(id: String): String {
        val buena = CacheAudio.CLAVE_YT + id; val ligera = buena + CacheAudio.LIGERA
        val ahorro = FuentesEnLinea.politica?.ahorro == true
        return when {
            CacheAudio.cache.tiene(buena) -> buena
            ahorro || CacheAudio.cache.tiene(ligera) && ReglasCache.sirve(true, false, FuentesEnLinea.politica?.disponible() != false) -> ligera
            else -> buena
        }
    }

    /** Baja la siguiente cuando la que suena ya ha llegado entera. */
    suspend fun adelantar(actual: Cancion, siguiente: Cancion) {
        val id = UriEnLinea.videoId(siguiente.uri) ?: return
        while (FuentesEnLinea.adelantar?.invoke() != true || FuentesEnLinea.politica?.disponible() == false || UriEnLinea.videoId(actual.uri)?.let { !CacheAudio.cache.tiene(claveYt(it)) } == true) delay(5_000)
        val trabajo = currentCoroutineContext()[Job]
        withContext(Dispatchers.IO) { CacheAudio.cache.bajar(claveYt(id), { DeYouTube(id) }) { trabajo?.isActive != false } }
    }


    fun abrir(uri: String): Flujo? {
        val (tipo, id) = uri.removePrefix("${Flujos.PROTOCOLO}://").split('/', limit = 2).takeIf { it.size == 2 } ?: return null
        return when (tipo) {
            "yt" -> CacheAudio.cache.abrir(claveYt(id)) { DeYouTube(id) }
            "movil" -> CacheAudio.cache.abrir("movil-$id") { DelMovil(id) }
            else -> null
        }
    }

    private abstract class Peticion : OrigenRemoto {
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

    private class DeYouTube(private val id: String) : Peticion() {
        private var audio: AudioEnLinea? = null

        /** YouTube rechaza a veces una canción que da al momento siguiente: se insiste una vez antes de darla por perdida. */
        private fun resolver(renovar: Boolean, insistir: Boolean = true): AudioEnLinea = try {
            runBlocking { (FuentesEnLinea.resolutor ?: throw NoReintentar("Sin YouTube Music")).resolver(id, renovar) }.also { audio = it }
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

    private class DelMovil(private val id: String) : Peticion() {
        override fun pedir(desde: Long, hasta: Long): Pair<ByteArray, Long?> {
            val (url, cabeceras) = delMovil(id) ?: throw NoReintentar("El móvil no está conectado")
            return get(url, cabeceras, desde, hasta)
        }
    }
}
