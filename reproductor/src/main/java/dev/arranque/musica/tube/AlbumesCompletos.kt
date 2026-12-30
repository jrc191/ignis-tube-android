package dev.arranque.musica.tube

import android.content.Context
import android.util.AtomicFile
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import dev.arranque.musica.domain.AlbumCompleto
import dev.arranque.musica.domain.Cancion
import dev.arranque.musica.domain.NombresMusica
import dev.arranque.musica.enlinea.YouTubeMusic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

/**
 * Las pistas que tiene en YouTube Music cada álbum de la biblioteca que se ha abierto. Se guardan en el móvil: así también
 * salen, atenuadas, sin conexión.
 */
object AlbumesCompletos {
    /** `canciones` vacías: YouTube Music no tiene el álbum. `dia`: cuándo se preguntó. */
    class Guardado(val canciones: List<Cancion>, val dia: Long) {
        /** Un disco apenas cambia; si no se encontró, se vuelve a mirar antes. */
        fun vale(hoy: Long): Boolean = hoy - dia < if (canciones.isEmpty()) 7 else 60
    }

    private const val MAX_CANDIDATOS = 3
    private const val MAX_GUARDADOS = 500
    private val memoria = ConcurrentHashMap<String, Guardado>()

    fun clave(album: String, locales: List<Cancion>): String =
        NombresMusica.normalizar(album) + "|" + NombresMusica.normalizar(locales.firstOrNull()?.artistas?.firstOrNull().orEmpty())

    fun enMemoria(clave: String): Guardado? = memoria[clave]

    suspend fun guardado(ctx: Context, clave: String): Guardado? = memoria[clave] ?: withContext(Dispatchers.IO) {
        try {
            val o = JSONObject(archivo(ctx, clave).openRead().use { it.reader().readText() })
            Guardado(MixesEnLinea.deJson(o.getJSONArray("canciones")), o.getLong("dia")).also { memoria[clave] = it }
        } catch (_: Exception) {
            null   // aún no se ha guardado, o no se entiende: se pide
        }
    }

    /** Busca el álbum y guarda sus pistas. Lanza excepción si falla la red: entonces no se apunta nada. */
    suspend fun pedir(ctx: Context, clave: String, album: String, locales: List<Cancion>): Guardado = withContext(Dispatchers.IO) {
        val artista = locales.firstOrNull()?.artistas?.firstOrNull().orEmpty()
        val candidatos = AlbumCompleto.candidatos(album, locales, YouTubeMusic.buscarAlbumes("$album $artista")).take(MAX_CANDIDATOS)
        val discos = candidatos.mapNotNull { YouTubeMusic.disco(it.id)?.canciones }
        val g = Guardado(AlbumCompleto.elegir(locales, discos).orEmpty(), LocalDate.now().toEpochDay())
        memoria[clave] = g
        escribir(ctx, clave, g)
        g
    }

    private fun carpeta(ctx: Context) = File(ctx.filesDir, "albumes_en_linea")

    private fun archivo(ctx: Context, clave: String): AtomicFile {
        val nombre = MessageDigest.getInstance("SHA-1").digest(clave.toByteArray()).joinToString("") { "%02x".format(it) }
        return AtomicFile(File(carpeta(ctx), "$nombre.json"))
    }

    private fun escribir(ctx: Context, clave: String, g: Guardado) {
        carpeta(ctx).mkdirs()
        val a = archivo(ctx, clave)
        val salida = try { a.startWrite() } catch (_: java.io.IOException) { return }
        try {
            salida.write(JSONObject().put("dia", g.dia).put("canciones", MixesEnLinea.aJson(g.canciones)).toString().toByteArray())
            a.finishWrite(salida)
        } catch (_: java.io.IOException) {
            a.failWrite(salida)
        }
        carpeta(ctx).listFiles().orEmpty().sortedByDescending { it.lastModified() }.drop(MAX_GUARDADOS).forEach { it.delete() }
    }
}

/**
 * Las pistas de un álbum de la biblioteca con las que no tienes, de YouTube Music. Al momento, lo que haya guardado (o solo
 * las tuyas); si no hay nada o es viejo y la red lo permite, se pide y se completa solo.
 */
@Composable
fun rememberAlbumCompleto(album: String?, locales: List<Cancion>): List<Cancion> {
    if (album == null || locales.isEmpty()) return locales
    val ctx = LocalContext.current.applicationContext
    val disponible = rememberYouTubeDisponible()
    val clave = AlbumesCompletos.clave(album, locales)
    val disco by produceState(AlbumesCompletos.enMemoria(clave)?.canciones.orEmpty(), clave, disponible) {
        val g = AlbumesCompletos.guardado(ctx, clave)
        value = g?.canciones.orEmpty()
        if (!disponible || g?.vale(LocalDate.now().toEpochDay()) == true) return@produceState
        try {
            value = AlbumesCompletos.pedir(ctx, clave, album, locales).canciones
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Se queda con lo que había; se vuelve a intentar al abrirlo otra vez.
        }
    }
    return remember(locales, disco) { if (disco.isEmpty()) locales else AlbumCompleto.juntar(locales, disco) }
}
