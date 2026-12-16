package dev.arranque.musica.tele.red

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import dev.arranque.musica.red.ContratoRed
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Un móvil que comparte su biblioteca en la red de casa, tal como se anuncia por NSD. */
data class MovilVisto(val servicio: String, val id: String, val nombre: String, val host: String, val puerto: Int, val version: Int)

/**
 * Busca por NSD (mDNS) los móviles que comparten con la tele (`_ignismusica._tcp`, Ignis Música o Ignis Tube). Android
 * resuelve los servicios de uno en uno, así que se encolan. Mientras busca mantiene un bloqueo de multicast: sin él,
 * muchas teles no reciben los anuncios.
 */
@Suppress("DEPRECATION")   // resolveService y host: las alternativas son de Android 14 y la tele empieza en 8.
class BuscadorMoviles(contexto: Context) {
    private val app = contexto.applicationContext
    private val nsd = app.getSystemService(NsdManager::class.java)
    private val wifi = app.getSystemService(WifiManager::class.java)
    private var multicast: WifiManager.MulticastLock? = null
    private var oyente: NsdManager.DiscoveryListener? = null
    private val pendientes = ArrayDeque<NsdServiceInfo>()
    private var resolviendo = false

    private val _vistos = MutableStateFlow<List<MovilVisto>>(emptyList())
    val vistos: StateFlow<List<MovilVisto>> = _vistos.asStateFlow()

    @Synchronized
    fun empezar() {
        if (oyente != null || nsd == null) return
        multicast = wifi?.createMulticastLock("ignis-tele")?.apply { setReferenceCounted(false); acquire() }
        val o = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) { synchronized(this@BuscadorMoviles) { oyente = null } }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onServiceFound(info: NsdServiceInfo) = encolar(info)
            override fun onServiceLost(info: NsdServiceInfo) { _vistos.update { l -> l.filterNot { it.servicio == info.serviceName } } }
        }
        oyente = o
        try {
            nsd.discoverServices(ContratoRed.TIPO_SERVICIO, NsdManager.PROTOCOL_DNS_SD, o)
        } catch (_: RuntimeException) {
            oyente = null
        }
    }

    @Synchronized
    fun parar() {
        oyente?.let { try { nsd?.stopServiceDiscovery(it) } catch (_: RuntimeException) {} }
        oyente = null
        pendientes.clear()
        multicast?.let { if (it.isHeld) it.release() }
        multicast = null
    }

    @Synchronized
    private fun encolar(info: NsdServiceInfo) {
        pendientes.addLast(info)
        siguiente()
    }

    @Synchronized
    private fun siguiente() {
        if (resolviendo) return
        val info = pendientes.removeFirstOrNull() ?: return
        resolviendo = true
        try {
            nsd?.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = terminado()
                override fun onServiceResolved(s: NsdServiceInfo) {
                    val host = s.host?.hostAddress
                    if (host != null) {
                        val txt = s.attributes.orEmpty()
                        fun leer(clave: String) = txt[clave]?.let { String(it, Charsets.UTF_8) }
                        val visto = MovilVisto(
                            servicio = s.serviceName,
                            id = leer(ContratoRed.TXT_ID) ?: s.serviceName,
                            nombre = leer(ContratoRed.TXT_NOMBRE) ?: s.serviceName,
                            host = host,
                            puerto = s.port,
                            version = leer(ContratoRed.TXT_VERSION)?.toIntOrNull() ?: ContratoRed.VERSION,
                        )
                        _vistos.update { l -> l.filterNot { it.servicio == visto.servicio || it.id == visto.id } + visto }
                    }
                    terminado()
                }
            }) ?: terminado()
        } catch (_: RuntimeException) {
            terminado()
        }
    }

    @Synchronized
    private fun terminado() {
        resolviendo = false
        siguiente()
    }
}
