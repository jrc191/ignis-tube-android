package dev.arranque.musica.tele

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import dev.arranque.musica.compartir.RutasCentro
import dev.arranque.musica.red.CentroSesion
import dev.arranque.musica.red.ContratoRed
import dev.arranque.musica.red.RelevoRed
import fi.iki.elonen.NanoHTTPD

/**
 * El servidor de la tele para cuando falta el móvil: solo las rutas de la sesión y solo con `clave`, que el móvil reparte entre sus
 * aparatos emparejados. Está siempre abierto con la app; mientras la sesión la lleva el móvil (`centro` da null), contesta 503.
 */
internal class ServidorRelevo(puerto: Int, private val clave: () -> String?, private val centro: () -> CentroSesion?) : NanoHTTPD(puerto) {
    private var anuncio: NsdManager.RegistrationListener? = null

    override fun serve(s: IHTTPSession): Response {
        val llave = s.headers[ContratoRed.CABECERA_AUTH.lowercase()]?.removePrefix("Bearer ")?.trim()
        val suya = clave()
        if (suya == null || llave == null || !java.security.MessageDigest.isEqual(llave.toByteArray(), suya.toByteArray())) return RutasCentro.error(Response.Status.UNAUTHORIZED, "Hace falta emparejar con el móvil")
        return try {
            val ruta = s.uri.trimEnd('/')
            if (RutasCentro.es(ruta)) RutasCentro.atender(ruta, s, centro(), dev.arranque.musica.presentation.ContenedorMusica.existente()?.sincronia) else RutasCentro.error(Response.Status.NOT_FOUND, "No existe")
        } catch (_: Exception) {
            RutasCentro.error(Response.Status.INTERNAL_ERROR, "Error en la tele")
        }
    }

    /** Por si la tele cambia de dirección mientras no está el móvil para contarlo. */
    fun anunciar(contexto: Context, id: String, nombre: String) {
        if (anuncio != null) return
        val info = NsdServiceInfo().apply {
            serviceName = "Ignis Tube · $nombre"
            serviceType = RelevoRed.TIPO_SERVICIO
            port = listeningPort
            setAttribute(ContratoRed.TXT_ID, id)
            setAttribute(ContratoRed.TXT_NOMBRE, nombre)
        }
        val o = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {}
            override fun onRegistrationFailed(info: NsdServiceInfo, error: Int) {}
            override fun onServiceUnregistered(info: NsdServiceInfo) {}
            override fun onUnregistrationFailed(info: NsdServiceInfo, error: Int) {}
        }
        try { contexto.getSystemService(NsdManager::class.java)?.registerService(info, NsdManager.PROTOCOL_DNS_SD, o); anuncio = o } catch (_: RuntimeException) {}
    }

    companion object {
        private const val ESPERA_LECTURA_MS = 15_000

        fun abrir(clave: () -> String?, centro: () -> CentroSesion?): ServidorRelevo? = listOf(RelevoRed.PUERTO_PREFERIDO, 0).firstNotNullOfOrNull { p ->
            try { ServidorRelevo(p, clave, centro).also { it.start(ESPERA_LECTURA_MS, true) } } catch (_: Exception) { null }
        }
    }
}
