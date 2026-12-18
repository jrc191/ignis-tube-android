package dev.arranque.musica.tele

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import dev.arranque.musica.red.ContratoRed
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Portadas de las canciones del móvil, guardadas también en la tele. Antes se pedían al móvil cada vez y, si una petición
 * fallaba (móvil bloqueado, otra red, muchas a la vez), la portada se daba por inexistente hasta reiniciar la app; con
 * el móvil apagado no salía ninguna. Ahora:
 * - se guarda en disco la que llega (dos tamaños: para listas y tarjetas, y para fondos grandes), así que se ven aunque
 *   el móvil no esté;
 * - solo se da por inexistente la que el móvil dice que no tiene (404);
 * - si el móvil no responde, se deja de insistir unos segundos (cada intento esperaba 5 s y atascaba las demás).
 */
internal class PortadasMovil(private val dir: File) {
    private val sinPortada: MutableSet<String> = ConcurrentHashMap.newKeySet()
    @Volatile private var pausaHastaMs = 0L

    /** La portada de `id` a unos `lado` píxeles: del disco o, si no está, del móvil (y se guarda). Bloquea. */
    fun obtener(e: Emparejado, id: String, lado: Int): Bitmap? {
        val tam = if (lado <= PEQUENA) PEQUENA else GRANDE
        val nombre = nombre(id)
        val exacta = File(dir, "${nombre}_$tam.jpg")
        if (exacta.isFile) leer(exacta, lado)?.let { return it }
        // Si no, la del otro tamaño: mejor una grande reducida o una pequeña ampliada que ninguna.
        val otra = File(dir, "${nombre}_${if (tam == PEQUENA) GRANDE else PEQUENA}.jpg").takeIf { it.isFile }
        if (!puedePedir(id)) return otra?.let { leer(it, lado) }
        val bytes = pedir(e, id, tam) ?: return otra?.let { leer(it, lado) }
        guardar(exacta, bytes)
        return decodificar(bytes, lado)
    }

    private val ambito = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
    @Volatile private var precarga: kotlinx.coroutines.Job? = null

    /**
     * Trae del móvil, una a una y sin prisa, las portadas pequeñas de `ids` que aún no están en la tele. Así, al recorrer
     * las listas, cada portada sale del disco en lugar de pedirse por la red mientras se mueve el foco. Si el móvil deja
     * de responder se para (se retoma en la siguiente sincronización).
     */
    fun precargar(e: Emparejado, ids: List<String>) {
        precarga?.cancel()
        precarga = ambito.launch {
            for (id in ids) {
                if (!kotlinx.coroutines.currentCoroutineContext().isActive) return@launch
                if (id in sinPortada) continue
                val f = File(dir, "${nombre(id)}_$PEQUENA.jpg")
                if (f.isFile) continue
                if (System.currentTimeMillis() < pausaHastaMs) return@launch
                pedir(e, id, PEQUENA)?.let { guardar(f, it) }
            }
        }
    }

    /** Si el móvil ha dicho que esta canción no tiene portada (no hace falta volver a pedirla). */
    fun noTiene(id: String): Boolean = id in sinPortada

    /** El móvil vuelve a responder: se puede pedir otra vez lo que faltaba. */
    fun reintentar() {
        pausaHastaMs = 0L
    }

    private fun puedePedir(id: String) = id !in sinPortada && System.currentTimeMillis() >= pausaHastaMs

    private fun pedir(e: Emparejado, id: String, tam: Int): ByteArray? = try {
        val con = URL(e.base + ContratoRed.Rutas.portada(id, tam)).openConnection() as HttpURLConnection
        con.connectTimeout = 4_000
        con.readTimeout = 12_000
        con.setRequestProperty(ContratoRed.CABECERA_AUTH, "Bearer ${e.token}")
        try {
            when (con.responseCode) {
                200 -> con.inputStream.use { it.readBytes() }
                404 -> { sinPortada += id; null }
                else -> null
            }
        } finally {
            con.disconnect()
        }
    } catch (_: IOException) {
        pausaHastaMs = System.currentTimeMillis() + PAUSA_MS
        null
    }

    private fun guardar(f: File, bytes: ByteArray) {
        try {
            dir.mkdirs()
            val tmp = File(dir, f.name + ".tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(f)) tmp.delete()
            recortarSiHaceFalta()
        } catch (_: IOException) {
            // Sin sitio: se verá igual, solo que no se guarda.
        }
    }

    /** Como mucho [MAX_BYTES] en disco (las teles tienen poco): se borran las más antiguas. */
    private fun recortarSiHaceFalta() {
        if (++escritas % 50 != 0) return
        val archivos = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".jpg") } ?: return
        var total = archivos.sumOf { it.length() }
        if (total <= MAX_BYTES) return
        for (f in archivos.sortedBy { it.lastModified() }) {
            if (total <= MAX_BYTES * 3 / 4) break
            total -= f.length()
            f.delete()
        }
    }
    @Volatile private var escritas = 0

    private fun leer(f: File, lado: Int): Bitmap? = try { decodificar(f.readBytes(), lado) } catch (_: IOException) { null }

    private fun decodificar(bytes: ByteArray, lado: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        if (o.outWidth <= 0) return null
        var muestra = 1
        while (o.outWidth / (muestra * 2) >= lado && o.outHeight / (muestra * 2) >= lado) muestra *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = muestra })
    }

    private fun nombre(id: String): String =
        MessageDigest.getInstance("SHA-1").digest(id.toByteArray()).joinToString("") { "%02x".format(it) }.take(20)

    private companion object {
        const val PEQUENA = 400
        const val GRANDE = 800
        const val PAUSA_MS = 20_000L
        const val MAX_BYTES = 80L * 1024 * 1024
    }
}
