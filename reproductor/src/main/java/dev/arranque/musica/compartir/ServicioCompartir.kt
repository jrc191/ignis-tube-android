package dev.arranque.musica.compartir

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dev.arranque.musica.R
import dev.arranque.musica.player.ControlDelOtro
import dev.arranque.musica.red.ContratoRed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.net.Inet4Address

/** Lo que la pantalla «Tele y PC» necesita saber del servicio. */
object EstadoCompartir {
    data class Estado(val activo: Boolean = false, val direccion: String? = null, val codigo: String? = null, val error: String? = null)

    internal val mutable = MutableStateFlow(Estado())
    val estado: StateFlow<Estado> = mutable

    fun iniciar(contexto: Context) {
        val i = Intent(contexto, ServicioCompartir::class.java)
        try { ContextCompat.startForegroundService(contexto, i) } catch (e: Exception) { mutable.value = Estado(error = "Android no deja empezar a compartir ahora") }
    }

    /**
     * Al abrir la app, si hay algún aparato emparejado y no se ha apagado en Ajustes: así el PC y el móvil se encuentran sin tener
     * que activarlo cada vez. Se para solo cuando no se usa.
     */
    fun iniciarSiHayAparatos(contexto: Context) {
        if (mutable.value.activo || !dev.arranque.musica.presentation.Ajustes.conectarSolo || dev.arranque.musica.tele.Tele.activa) return
        if (Emparejamiento(contexto).dispositivos().isNotEmpty()) iniciar(contexto)
    }

    fun parar(contexto: Context) = contexto.startService(Intent(contexto, ServicioCompartir::class.java).setAction(ServicioCompartir.PARAR))
}

/**
 * Comparte la biblioteca con la tele mientras está activo: servidor HTTP, anuncio en la red (NSD) y notificación con el
 * código de emparejamiento. Mantiene el Wi-Fi despierto mientras comparte y se para solo tras 30 min sin peticiones.
 */
class ServicioCompartir : Service() {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var servidor: ServidorMusica? = null
    /** Los controles del sistema cuando se escucha en el PC o en la tele. */
    private var delOtro: ControlDelOtro? = null
    private var nsd: NsdManager? = null
    private var registro: NsdManager.RegistrationListener? = null
    private var wifi: WifiManager.WifiLock? = null
    private var cpu: PowerManager.WakeLock? = null
    private lateinit var emparejamiento: Emparejamiento

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == PARAR) { stopSelf(); return START_NOT_STICKY }
        if (delOtro?.atender(intent?.action) == true) return START_NOT_STICKY
        crearCanal()
        ServiceCompat.startForeground(
            this, NOTIFICACION, notificacion("Preparando…"),
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0,
        )
        if (servidor == null) arrancar()
        return START_NOT_STICKY
    }

    private fun arrancar() {
        emparejamiento = Emparejamiento(this).also { e -> e.alCambiarCodigo = { ambito.launch { publicar() } } }
        val nombre = ServidorMusica.nombreMovil()
        // El puerto de siempre si está libre; si no, cualquiera (la tele lo encuentra por NSD).
        val srv = listOf(ContratoRed.PUERTO_PREFERIDO, 0).firstNotNullOfOrNull { puerto ->
            try { ServidorMusica(this, puerto, emparejamiento, nombre).also { it.start(ESPERA_LECTURA_MS, true) } } catch (_: Exception) { null }
        }
        if (srv == null) {
            EstadoCompartir.mutable.value = EstadoCompartir.Estado(error = "No se pudo abrir el servidor")
            stopSelf(); return
        }
        servidor = srv
        srv.sesion.iniciar()
        delOtro = ControlDelOtro(this, dev.arranque.musica.presentation.ContenedorMusica.obtener(this).reproductor, ambito) { accion ->
            PendingIntent.getService(this, 2, Intent(this, ServicioCompartir::class.java).setAction(accion), PendingIntent.FLAG_IMMUTABLE)
        }.also { it.iniciar() }
        anunciar(srv.listeningPort, nombre)
        mantenerDespierto()
        publicar()
        // Si nadie lo usa en 30 min, se deja de compartir (ahorra batería).
        ambito.launch {
            while (true) {
                delay(60_000)
                if (System.currentTimeMillis() - srv.ultimaPeticion > INACTIVIDAD_MS) { stopSelf(); break }
            }
        }
    }

    private fun publicar() {
        val srv = servidor ?: return
        val direccion = ipLocal()?.let { "$it:${srv.listeningPort}" }
        EstadoCompartir.mutable.value = EstadoCompartir.Estado(activo = true, direccion = direccion, codigo = emparejamiento.codigo)
        val texto = "Código ${emparejamiento.codigo}" + (direccion?.let { " · $it" } ?: " · sin Wi-Fi")
        getSystemService(NotificationManager::class.java).notify(NOTIFICACION, notificacion(texto))
    }

    /** Anuncio NSD (mDNS): la tele encuentra el móvil sin escribir la IP. */
    private fun anunciar(puerto: Int, nombre: String) {
        val info = NsdServiceInfo().apply {
            serviceName = "Ignis Música · $nombre"
            serviceType = ContratoRed.TIPO_SERVICIO
            port = puerto
            setAttribute(ContratoRed.TXT_VERSION, ContratoRed.VERSION.toString())
            setAttribute(ContratoRed.TXT_ID, emparejamiento.idServidor)
            setAttribute(ContratoRed.TXT_NOMBRE, nombre)
        }
        val oyente = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {}
            override fun onRegistrationFailed(info: NsdServiceInfo, error: Int) {}
            override fun onServiceUnregistered(info: NsdServiceInfo) {}
            override fun onUnregistrationFailed(info: NsdServiceInfo, error: Int) {}
        }
        try {
            nsd = getSystemService(NsdManager::class.java).also { it.registerService(info, NsdManager.PROTOCOL_DNS_SD, oyente) }
            registro = oyente
        } catch (_: Exception) {}   // sin NSD se puede escribir la dirección a mano en la tele
    }

    // HIGH_PERF sigue siendo lo que mantiene el Wi-Fi a pleno rendimiento con la pantalla apagada. El bloqueo de CPU no
    // caduca: se suelta al dejar de compartir (a mano o tras 30 min sin peticiones).
    @Suppress("DEPRECATION")
    @android.annotation.SuppressLint("WakelockTimeout")
    private fun mantenerDespierto() {
        wifi = getSystemService(WifiManager::class.java)?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "ignis:compartir")?.apply { setReferenceCounted(false); acquire() }
        cpu = getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ignis:compartir")?.apply { setReferenceCounted(false); acquire() }
    }

    private fun ipLocal(): String? {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return null
        val props = cm.getLinkProperties(cm.activeNetwork) ?: return null
        return props.linkAddresses.map { it.address }.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }?.hostAddress
    }

    private fun crearCanal() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CANAL, "Compartir con la tele y el PC", NotificationManager.IMPORTANCE_LOW),
        )
    }

    private fun notificacion(texto: String) = NotificationCompat.Builder(this, CANAL)
        .setSmallIcon(R.drawable.ic_compartir)
        .setColor(0xFF76F265.toInt())   // acento de la app en el icono y las acciones
        .setContentTitle("Conectado con tu tele y tu PC")
        .setContentText(texto)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setContentIntent(
            PendingIntent.getActivity(
                this, 0, Intent(this, dev.arranque.musica.presentation.MusicaActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )
        .addAction(
            0, "Dejar de compartir",
            PendingIntent.getService(this, 1, Intent(this, ServicioCompartir::class.java).setAction(PARAR), PendingIntent.FLAG_IMMUTABLE),
        )
        .build()

    override fun onDestroy() {
        delOtro?.quitar()
        try { registro?.let { nsd?.unregisterService(it) } } catch (_: Exception) {}
        servidor?.sesion?.let { it.parar(); dev.arranque.musica.tube.Aparatos.desconectar() }
        servidor?.stop()
        servidor = null
        wifi?.takeIf { it.isHeld }?.release()
        cpu?.takeIf { it.isHeld }?.release()
        EstadoCompartir.mutable.value = EstadoCompartir.Estado()
        ambito.cancel()
        super.onDestroy()
    }

    companion object {
        const val PARAR = "dev.arranque.musica.compartir.PARAR"
        private const val CANAL = "compartir"
        private const val NOTIFICACION = 7301
        private const val INACTIVIDAD_MS = 30 * 60_000L
        /** Tiempo máximo de espera al leer una petición (ms). */
        private const val ESPERA_LECTURA_MS = 15_000
    }
}
