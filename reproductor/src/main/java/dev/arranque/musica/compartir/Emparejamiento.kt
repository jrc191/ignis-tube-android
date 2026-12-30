package dev.arranque.musica.compartir

import android.content.Context
import dev.arranque.musica.red.ContratoRed
import dev.arranque.musica.red.RelevoRed
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

/**
 * Quién puede usar la biblioteca desde la red: un código de 6 dígitos que se ve en el móvil (de un solo uso, y cambia
 * tras 5 intentos fallidos) y, tras emparejar, un token por tele. Del token solo se guarda su huella SHA-256.
 */
class Emparejamiento(contexto: Context) {
    data class Dispositivo(val clave: String, val nombre: String, val desde: Long)

    private val prefs = contexto.applicationContext.getSharedPreferences("compartir", Context.MODE_PRIVATE)
    private val azar = SecureRandom()
    private var fallos = 0

    /** Se llama cuando cambia el código (tras emparejar o tras demasiados fallos), para enseñarlo. */
    var alCambiarCodigo: ((String) -> Unit)? = null

    @Volatile var codigo: String = generar()
        private set

    /** Id estable de este móvil como servidor (va en el anuncio NSD: la tele reconoce al mismo móvil aunque cambie de IP). */
    val idServidor: String
        get() = prefs.getString("id", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("id", it).apply() }

    /**
     * La tele que lleva la sesión cuando este móvil no está. Se guarda para dársela a los demás aunque la tele esté apagada; al
     * olvidar un aparato se borra, y la tele vuelve a ofrecerse si sigue emparejada.
     */
    var relevo: RelevoRed?
        get() = prefs.getString("relevo", null)?.let { try { ContratoRed.json.decodeFromString(RelevoRed.serializer(), it) } catch (_: Exception) { null } }
        set(v) { prefs.edit().putString("relevo", v?.let { ContratoRed.json.encodeToString(RelevoRed.serializer(), it) }).apply() }

    private fun generar() = "%06d".format(azar.nextInt(1_000_000))

    private fun renovar() {
        codigo = generar()
        alCambiarCodigo?.invoke(codigo)
    }

    /** Un token nuevo si `intento` es el código de ahora; null si no. */
    @Synchronized
    fun emparejar(intento: String, nombreDispositivo: String): String? {
        if (intento.trim() != codigo) {
            if (++fallos >= 5) { fallos = 0; renovar() }
            return null
        }
        fallos = 0
        val token = ByteArray(32).also(azar::nextBytes).joinToString("") { "%02x".format(it) }
        val nombre = nombreDispositivo.replace('|', ' ').take(60).ifBlank { "Tele" }
        prefs.edit().putString(CLAVE + huella(token), "$nombre|${System.currentTimeMillis()}").apply()
        renovar()   // un código, un uso
        return token
    }

    fun valido(token: String?): Boolean = !token.isNullOrBlank() && prefs.contains(CLAVE + huella(token))

    fun dispositivos(): List<Dispositivo> = prefs.all.mapNotNull { (k, v) ->
        if (!k.startsWith(CLAVE)) return@mapNotNull null
        val partes = (v as? String)?.split('|') ?: return@mapNotNull null
        Dispositivo(k, partes.first(), partes.getOrNull(1)?.toLongOrNull() ?: 0L)
    }.sortedByDescending { it.desde }

    /** Quita una tele: tendrá que volver a emparejar. */
    fun olvidar(clave: String) = prefs.edit().remove(clave).remove("relevo").apply()

    private fun huella(token: String) = MessageDigest.getInstance("SHA-256").digest(token.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val CLAVE = "tv_"
    }
}
