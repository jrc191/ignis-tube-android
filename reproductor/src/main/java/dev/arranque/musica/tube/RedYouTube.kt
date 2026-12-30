package dev.arranque.musica.tube

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.arranque.musica.domain.EstadoRed
import dev.arranque.musica.domain.PoliticaRed
import dev.arranque.musica.domain.PoliticaRedAjustes
import dev.arranque.musica.domain.ReglasRed
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Ajustes propios de Ignis Tube (sección «YouTube Music»). Van aparte de los de Ignis, en su propio archivo de
 * preferencias, para que traer cambios de Ignis Música no choque aquí. Los dos interruptores empiezan apagados.
 * En la tele no existen: está siempre en la red de casa y, sin el móvil, todo sale de YouTube Music.
 */
object AjustesTube {
    private lateinit var prefs: SharedPreferences

    /** Audio de menos calidad, miniaturas pequeñas y nada de YouTube cargado por adelantado. */
    var ahorroDatos by mutableStateOf(false); private set
    /** Con datos móviles (o un punto de acceso del móvil) no se usa YouTube Music. */
    var soloWifi by mutableStateOf(false); private set
    /** Al acabar la cola sigue sonando música parecida a la última canción de YouTube. */
    var radioAutomatica by mutableStateOf(true); private set

    /** Lo que puede ocupar el audio de YouTube Music ya oído, en MB; 0 = no se guarda. */
    var espacioCacheMb by mutableIntStateOf(512); private set
    /** Cuándo se baja entera la que suena y la siguiente (nunca con ahorro de datos). */
    var adelanto by mutableStateOf(dev.arranque.musica.domain.ModoAdelanto.SIEMPRE); private set

    /** Estilo Escena: cuándo va el videoclip detrás del reproductor del móvil (nunca con ahorro de datos). */
    var modoVideo by mutableStateOf(dev.arranque.musica.domain.ModoVideo.CON_WIFI); private set

    /** A qué resolución se pide el videoclip. */
    var calidadVideo by mutableStateOf(dev.arranque.musica.domain.CalidadVideo.AUTOMATICA); private set
    /** En automático, lo más con lo que han podido el móvil y la red desde que se abrió la app. */
    var topeVideo by mutableIntStateOf(dev.arranque.musica.domain.CalidadVideo.MAXIMA)

    /** El videoclip solo se enseña si va al compás de la canción; si no se puede encajar, queda la portada. */
    var soloAlCompas by mutableStateOf(true); private set
    /** Cuánto se adelanta (positivo) o se retrasa el vídeo respecto a lo que suena: hay auriculares que tardan en sonar. */
    var ajusteVideoMs by mutableStateOf(0); private set

    /** Si es la app de la tele (paquete dev.arranque.tube.tele…): sin ahorro de datos ni «Solo con Wi-Fi». */
    var enTele = false
        private set

    fun iniciar(contexto: Context) {
        if (::prefs.isInitialized) return
        prefs = contexto.applicationContext.getSharedPreferences("tube_ajustes", Context.MODE_PRIVATE)
        enTele = contexto.packageName.startsWith("dev.arranque.tube.tele")
        // En la tele se ignora lo guardado: si alguna vez se encendieron, la dejaban sin portadas ni música por adelantado.
        ahorroDatos = !enTele && prefs.getBoolean("ahorro_datos", false)
        soloWifi = !enTele && prefs.getBoolean("solo_wifi", false)
        radioAutomatica = prefs.getBoolean("radio_automatica", true)
        // Las teles van justas de espacio; un PC, sobrado.
        espacioCacheMb = prefs.getInt("cache_audio_mb", if (enTele) 256 else if (dev.arranque.musica.tele.Tele.enPc) 1024 else 512)
        adelanto = dev.arranque.musica.domain.ModoAdelanto.entries.firstOrNull { it.name == prefs.getString("adelanto", null) } ?: dev.arranque.musica.domain.ModoAdelanto.SIEMPRE
        modoVideo = dev.arranque.musica.domain.ModoVideo.entries.firstOrNull { it.name == prefs.getString("modo_video", null) }
            ?: dev.arranque.musica.domain.ModoVideo.CON_WIFI
        calidadVideo = dev.arranque.musica.domain.CalidadVideo.entries.firstOrNull { it.name == prefs.getString("calidad_video", null) }
            ?: dev.arranque.musica.domain.CalidadVideo.AUTOMATICA
        soloAlCompas = prefs.getBoolean("video_al_compas", true)
        ajusteVideoMs = prefs.getInt("ajuste_video", 0)
    }

    fun fijarAhorroDatos(v: Boolean) { if (enTele) return; ahorroDatos = v; prefs.edit().putBoolean("ahorro_datos", v).apply() }
    fun fijarSoloWifi(v: Boolean) { if (enTele) return; soloWifi = v; prefs.edit().putBoolean("solo_wifi", v).apply() }
    fun fijarEspacioCache(mb: Int) {
        espacioCacheMb = mb; prefs.edit().putInt("cache_audio_mb", mb).apply()
        kotlin.concurrent.thread { dev.arranque.musica.player.CacheAudio.recortar() }
    }
    fun fijarAdelanto(v: dev.arranque.musica.domain.ModoAdelanto) { adelanto = v; prefs.edit().putString("adelanto", v.name).apply() }
    fun fijarModoVideo(v: dev.arranque.musica.domain.ModoVideo) { modoVideo = v; prefs.edit().putString("modo_video", v.name).apply() }
    fun fijarCalidadVideo(v: dev.arranque.musica.domain.CalidadVideo) {
        calidadVideo = v
        // Volver a «Automática» es darle otra oportunidad.
        topeVideo = dev.arranque.musica.domain.CalidadVideo.MAXIMA
        prefs.edit().putString("calidad_video", v.name).apply()
    }
    fun fijarSoloAlCompas(v: Boolean) { soloAlCompas = v; prefs.edit().putBoolean("video_al_compas", v).apply() }
    fun fijarAjusteVideo(ms: Int) { ajusteVideoMs = ms.coerceIn(-1_000, 1_000); prefs.edit().putInt("ajuste_video", ajusteVideoMs).apply() }
    fun fijarRadioAutomatica(v: Boolean) { radioAutomatica = v; prefs.edit().putBoolean("radio_automatica", v).apply() }
}

/**
 * La red del móvil: si hay conexión y si es de pago por uso. Un punto de acceso del móvil también cuenta como de pago
 * (Android lo marca sin `NET_CAPABILITY_NOT_METERED`). Se lee al momento en cada consulta y además se avisa de los
 * cambios para que la interfaz se redibuje.
 */
object RedDelMovil {
    private var cm: ConnectivityManager? = null
    /** Si el sistema avisa de los cambios: entonces manda lo avisado (ver [actual]). */
    @Volatile private var conAvisos = false
    private val _estado = MutableStateFlow(EstadoRed(conectada = true, dePago = false))
    val estado: StateFlow<EstadoRed> = _estado.asStateFlow()

    fun iniciar(contexto: Context) {
        if (cm != null) return
        val c = contexto.applicationContext.getSystemService(ConnectivityManager::class.java) ?: return
        cm = c
        _estado.value = actual()
        try {
            c.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { _estado.value = deCapacidades(caps) }
                override fun onLost(network: Network) { _estado.value = preguntar() }
                override fun onAvailable(network: Network) { c.getNetworkCapabilities(network)?.let { _estado.value = deCapacidades(it) } }
            })
            conAvisos = true
        } catch (_: RuntimeException) {
            // Sin aviso de cambios (límite de callbacks): se sigue leyendo al consultar.
        }
    }

    /**
     * La red de ahora. Con los avisos del sistema, la última avisada: preguntar al momento no vale con la pantalla
     * bloqueada, porque Android puede decir que no hay red activa aunque la haya (y se saltaban las canciones de YouTube).
     */
    fun actual(): EstadoRed = if (conAvisos) _estado.value else preguntar()

    /** La velocidad de bajada que calcula el sistema, en kbps; 0 si no la da. */
    fun kbps(): Int = try {
        cm?.run { getNetworkCapabilities(activeNetwork)?.linkDownstreamBandwidthKbps } ?: 0
    } catch (_: RuntimeException) { 0 }

    private fun preguntar(): EstadoRed {
        val c = cm ?: return _estado.value
        return try {
            deCapacidades(c.getNetworkCapabilities(c.activeNetwork))
        } catch (_: RuntimeException) {
            _estado.value
        }
    }

    private fun deCapacidades(caps: NetworkCapabilities?): EstadoRed =
        if (caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) EstadoRed(conectada = false, dePago = false)
        else EstadoRed(conectada = true, dePago = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))
}

/** Engancha la política de red a YouTube Music y al reproductor. Se llama al arrancar el proceso. */
object RedYouTube {
    val politica: PoliticaRed = PoliticaRedAjustes(
        soloWifi = { AjustesTube.soloWifi },
        ahorroDatos = { AjustesTube.ahorroDatos },
        red = { RedDelMovil.actual() },
    )

    fun iniciar(contexto: Context) {
        AjustesTube.iniciar(contexto)
        ImagenesEnDisco.iniciar(contexto)
        GenerosEnLinea.iniciar(contexto)
        ArtistasSeguidos.iniciar(contexto)
        MixesEnLinea.iniciar(contexto)
        RedDelMovil.iniciar(contexto)
        dev.arranque.musica.enlinea.YouTubeMusic.politica = politica
        dev.arranque.musica.player.FuentesEnLinea.politica = politica
        dev.arranque.musica.player.FuentesEnLinea.adelantar = {
            dev.arranque.musica.domain.ReglasCache.adelanta(AjustesTube.adelanto, AjustesTube.espacioCacheMb, politica.ahorro, RedDelMovil.actual().dePago)
        }
        kotlin.concurrent.thread {
            dev.arranque.musica.player.CacheAudio.iniciar(java.io.File(contexto.cacheDir, "audio")) { AjustesTube.espacioCacheMb * 1024L * 1024 }
        }
        // Portada de la notificación: la miniatura (pequeña con ahorro); con «Solo con Wi-Fi» y sin Wi-Fi, ninguna.
        dev.arranque.musica.player.FuentesEnLinea.radio = { semilla ->
            val id = dev.arranque.musica.domain.UriEnLinea.videoId(semilla.uri)
            if (!AjustesTube.radioAutomatica || id == null || !politica.permitida()) emptyList()
            else dev.arranque.musica.enlinea.YouTubeMusic.radio(id)
        }
        dev.arranque.musica.player.FuentesEnLinea.portada = { id ->
            if (politica.permitida()) dev.arranque.musica.enlinea.YouTubeMusic.miniatura(id) else null
        }
    }
}

/** Si ahora se pueden oír canciones de YouTube Music (hay red y está permitida); se redibuja si cambia. */
@Composable
fun rememberYouTubeDisponible(): Boolean {
    val red by RedDelMovil.estado.collectAsState()
    return ReglasRed.disponible(AjustesTube.soloWifi, red)
}

/** Las de YouTube Music guardadas enteras, que suenan también sin conexión; se redibuja si cambian. */
@Composable
fun rememberGuardadas(): Set<String> = dev.arranque.musica.player.CacheAudio.guardadas.collectAsState().value

/** Si ahora se puede usar YouTube Music; se redibuja al cambiar la red o el ajuste «Solo con Wi-Fi». */
@Composable
fun rememberYouTubePermitido(): Boolean {
    val red by RedDelMovil.estado.collectAsState()
    return ReglasRed.permitida(AjustesTube.soloWifi, red)
}
