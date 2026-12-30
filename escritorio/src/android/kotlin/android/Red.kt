@file:Suppress("unused", "UNUSED_PARAMETER")

package android.net

import java.io.File
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

/** Una dirección. Las canciones del PC son `file:///C:/…`. */
class Uri private constructor(private val texto: String) {
    val scheme: String? get() = texto.substringBefore(':', "").takeIf { it.isNotEmpty() }
    val archivo: File? get() = when {
        texto.startsWith("file:") -> try { File(URI(texto)) } catch (_: Exception) { null }
        else -> null
    }
    val lastPathSegment: String? get() = decode(texto).trimEnd('/').substringAfterLast('/')
    override fun toString() = texto
    override fun equals(other: Any?) = other is Uri && other.texto == texto
    override fun hashCode() = texto.hashCode()

    companion object {
        fun parse(s: String) = Uri(s)
        // Con las tres barras de siempre: `File.toURI` da `file:/C:/…`, y el texto de la uri es la identidad de la canción.
        fun fromFile(f: File) = Uri("file://" + f.toURI().rawPath)
        fun decode(s: String?): String = try { URLDecoder.decode((s ?: "").replace("+", "%2B"), "UTF-8") } catch (_: IllegalArgumentException) { s ?: "" }
        fun encode(s: String?): String = URLEncoder.encode(s ?: "", "UTF-8").replace("+", "%20")
    }
}

class Network
class NetworkCapabilities {
    /** No se sabe. */
    val linkDownstreamBandwidthKbps: Int get() = 0
    fun hasCapability(c: Int) = true
    companion object { const val NET_CAPABILITY_INTERNET = 12; const val NET_CAPABILITY_NOT_METERED = 11 }
}

/** El PC: si hay conexión se nota al pedir algo, y nunca es de pago por uso. */
class ConnectivityManager {
    abstract class NetworkCallback {
        open fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {}
        open fun onLost(network: Network) {}
        open fun onAvailable(network: Network) {}
    }
    val activeNetwork: Network? = Network()
    fun getNetworkCapabilities(n: Network?): NetworkCapabilities? = NetworkCapabilities()
    fun registerDefaultNetworkCallback(c: NetworkCallback) {}
}
