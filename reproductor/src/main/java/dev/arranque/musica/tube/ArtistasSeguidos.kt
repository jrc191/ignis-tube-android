package dev.arranque.musica.tube

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.arranque.musica.domain.ArtistaEnLinea
import dev.arranque.musica.domain.ArtistaSeguido
import dev.arranque.musica.domain.ModoSeguir
import dev.arranque.musica.domain.NombresMusica
import dev.arranque.musica.domain.RedNoPermitida
import dev.arranque.musica.domain.Seguidos
import dev.arranque.musica.enlinea.YouTubeMusic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Artistas que se siguen, guardados en el móvil (sin cuenta). Como seguidor, lo suyo sale antes en las búsquedas y en
 * Explorar; como fan, además, se avisa con una notificación cuando publica un disco o una canción nueva.
 */
object ArtistasSeguidos {
    private lateinit var prefs: SharedPreferences
    private lateinit var app: Context
    private val _lista = MutableStateFlow<List<ArtistaSeguido>>(emptyList())
    val lista: StateFlow<List<ArtistaSeguido>> = _lista.asStateFlow()

    fun iniciar(contexto: Context) {
        if (::prefs.isInitialized) return
        app = contexto.applicationContext
        prefs = app.getSharedPreferences("tube_seguidos", Context.MODE_PRIVATE)
        _lista.value = try { leer(prefs.getString(CLAVE, null)) } catch (_: Exception) { emptyList() }
        programar()
    }

    private fun leer(texto: String?): List<ArtistaSeguido> {
        val a = JSONArray(texto ?: return emptyList())
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val conocidos = o.optJSONArray("conocidos")?.let { c -> (0 until c.length()).map { c.getString(it) }.toSet() }.orEmpty()
            ArtistaSeguido(
                o.getString("id"), o.getString("nombre"), o.optString("foto").takeIf { it.isNotEmpty() },
                ModoSeguir.entries.firstOrNull { it.name == o.optString("modo") } ?: ModoSeguir.SEGUIDOR, o.optLong("desde"), conocidos,
            )
        }
    }

    private fun guardar(l: List<ArtistaSeguido>) {
        _lista.value = l
        val a = JSONArray()
        for (s in l) a.put(
            JSONObject().put("id", s.id).put("nombre", s.nombre).put("foto", s.foto ?: "").put("modo", s.modo.name).put("desde", s.desde)
                .put("conocidos", JSONArray(s.conocidos.toList())),
        )
        prefs.edit().putString(CLAVE, a.toString()).apply()
        programar()
    }

    /** El modo con que se sigue a este artista (por id o, si no, por nombre), o null si no se sigue. */
    fun modoDe(id: String?, nombre: String): ModoSeguir? =
        _lista.value.firstOrNull { (id != null && it.id == id) || NombresMusica.mismoArtista(it.nombre, nombre) }?.modo

    /**
     * Sigue al artista con `modo` (null = dejar de seguir). Lo que ya ha publicado se apunta como conocido: solo avisa
     * de lo que salga a partir de ahora.
     */
    fun fijar(artista: ArtistaEnLinea, modo: ModoSeguir?) {
        val resto = _lista.value.filterNot { it.id == artista.id }
        if (modo == null) { guardar(resto); return }
        val previo = _lista.value.firstOrNull { it.id == artista.id }
        val conocidos = Seguidos.recordar(previo?.conocidos.orEmpty(), artista.secciones.flatMap { it.albumes })
        guardar(resto + ArtistaSeguido(artista.id, artista.nombre, artista.foto, modo, previo?.desde ?: System.currentTimeMillis(), conocidos))
    }

    /** Apunta lo visto en una comprobación (y la foto, por si cambió). */
    internal fun actualizar(id: String, conocidos: Set<String>, foto: String?) {
        guardar(_lista.value.map { if (it.id == id) it.copy(conocidos = conocidos, foto = foto ?: it.foto) else it })
    }

    /** La comprobación de novedades solo existe mientras haya algún fan. Con «Solo con Wi-Fi», solo con red sin coste. */
    fun programar() {
        val wm = WorkManager.getInstance(app)
        if (_lista.value.none { it.modo == ModoSeguir.FAN }) { wm.cancelUniqueWork(TRABAJO); return }
        val red = if (AjustesTube.soloWifi) NetworkType.UNMETERED else NetworkType.CONNECTED
        val peticion = PeriodicWorkRequestBuilder<ComprobarNovedades>(6, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(red).setRequiresBatteryNotLow(true).build())
            .build()
        wm.enqueueUniquePeriodicWork(TRABAJO, ExistingPeriodicWorkPolicy.UPDATE, peticion)
    }

    private const val CLAVE = "lista"
    private const val TRABAJO = "novedades_artistas"
}

/** Cada pocas horas, mira si los artistas de los que se es fan han publicado algo y lo avisa. */
class ComprobarNovedades(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {
    override suspend fun doWork(): Result {
        ArtistasSeguidos.iniciar(applicationContext)
        for (s in ArtistasSeguidos.lista.value.filter { it.modo == ModoSeguir.FAN }) {
            val a = try {
                YouTubeMusic.artista(s.nombre)?.takeIf { it.id == s.id }
            } catch (_: RedNoPermitida) {
                return Result.retry()
            } catch (_: Exception) {
                null
            } ?: continue
            val actuales = a.secciones.flatMap { it.albumes }
            val nuevos = Seguidos.novedades(s.conocidos, actuales)
            ArtistasSeguidos.actualizar(s.id, Seguidos.recordar(s.conocidos, actuales), a.foto)
            if (nuevos.isNotEmpty()) avisar(applicationContext, s, Seguidos.aviso(a.nombre, nuevos))
        }
        return Result.success()
    }

    private fun avisar(c: Context, s: ArtistaSeguido, texto: String) {
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val gestor = c.getSystemService(NotificationManager::class.java) ?: return
        gestor.createNotificationChannel(NotificationChannel(CANAL, "Novedades de tus artistas", NotificationManager.IMPORTANCE_DEFAULT))
        // Al pulsarla se abre la página del artista.
        val abrir = Intent(c, dev.arranque.musica.presentation.MusicaActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(Aperturas.EXTRA_ARTISTA, s.nombre)
        val pendiente = PendingIntent.getActivity(c, s.id.hashCode(), abrir, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(c, CANAL)
            .setSmallIcon(dev.arranque.musica.R.drawable.ic_notificacion)
            .setContentTitle(s.nombre)
            .setContentText(texto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
            .setAutoCancel(true)
            .setContentIntent(pendiente)
            .build()
        gestor.notify(s.id.hashCode(), n)
    }

    private companion object {
        const val CANAL = "novedades_artistas"
    }
}

/** Pantallas que se piden desde fuera (una notificación): la app las abre al recibirlas. */
object Aperturas {
    const val EXTRA_ARTISTA = "dev.arranque.musica.ARTISTA"
    val artista = MutableStateFlow<String?>(null)

    /** Lo elegido en la bienvenida o el tutorial de la primera vez. */
    enum class Pantalla { EXPLORAR, CARPETAS, AJUSTES }
    val pantalla = MutableStateFlow<Pantalla?>(null)

    /** Lo que se puede hacer sin entrar antes en la app: al mantener pulsado su icono, o con el botón derecho en el de Windows. */
    enum class Acceso(val etiqueta: String) { SEGUIR("Seguir escuchando"), MIX("Tu mix"), FAVORITAS("Tus favoritas"), BUSCAR("Buscar") }
    const val EXTRA_ACCESO = "dev.arranque.musica.ACCESO"
    val acceso = MutableStateFlow<Acceso?>(null)
    /** Explorar se abre con el cursor ya en el buscador. */
    val enfocarBuscador = MutableStateFlow(false)

    fun pedir(nombre: String?) { Acceso.entries.firstOrNull { it.name == nombre }?.let { acceso.value = it } }

    fun desde(intent: Intent?) {
        intent?.getStringExtra(EXTRA_ARTISTA)?.takeIf { it.isNotBlank() }?.let { artista.value = it }
        pedir(intent?.getStringExtra(EXTRA_ACCESO))
    }
}
