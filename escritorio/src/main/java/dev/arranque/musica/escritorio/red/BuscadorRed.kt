package dev.arranque.musica.escritorio.red

import dev.arranque.musica.red.ContratoRed
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import java.nio.ByteBuffer

/** Un móvil que comparte en la red de casa, tal como se anuncia. */
data class MovilVisto(val id: String, val nombre: String, val host: String, val puerto: Int, val version: Int)

/**
 * Encuentra los móviles que se anuncian por mDNS (`_ignismusica._tcp`, ver `ContratoRed`). Pregunta desde un puerto cualquiera y
 * los móviles contestan directamente a él: no hace falta abrir el 5353, y el cortafuegos de Windows deja pasar esas respuestas
 * sin preguntar nada.
 */
object BuscadorRed {
    private const val SERVICIO_MOVIL = ContratoRed.TIPO_SERVICIO + ".local"
    private val grupo = InetSocketAddress(InetAddress.getByAddress(byteArrayOf(224.toByte(), 0, 0, 251.toByte())), 5353)

    /** Pregunta por cada tarjeta de red y espera respuestas durante `esperaMs`. Bloquea. `tipo`: el móvil o la tele de relevo. */
    fun buscar(esperaMs: Int = 1_500, tipo: String = ContratoRed.TIPO_SERVICIO): List<MovilVisto> {
        val servicio = "$tipo.local"
        val direcciones = try {
            NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback && it.supportsMulticast() }
                .flatMap { it.inetAddresses.toList() }.filterIsInstance<Inet4Address>()
        } catch (_: Exception) { emptyList() }
        return direcciones.map { ip ->
            java.util.concurrent.CompletableFuture.supplyAsync { try { preguntar(ip, esperaMs, servicio) } catch (_: Exception) { emptyList() } }
        }.flatMap { it.join() }.distinctBy { it.id }
    }

    private fun preguntar(desde: Inet4Address, esperaMs: Int, servicio: String): List<MovilVisto> {
        val respuestas = Registros(servicio)
        DatagramSocket(InetSocketAddress(desde, 0)).use { s ->
            fun preguntar(nombre: String, tipo: Int) = pregunta(nombre, tipo, servicio).let { s.send(DatagramPacket(it, it.size, grupo)) }
            preguntar(servicio, PTR)
            val fin = System.currentTimeMillis() + esperaMs
            var repetida = false
            val pedidos = HashSet<String>()
            val b = ByteArray(9_000)
            while (true) {
                val queda = fin - System.currentTimeMillis()
                if (queda <= 0) break
                s.soTimeout = minOf(queda, 400L).toInt().coerceAtLeast(1)
                try {
                    val p = DatagramPacket(b, b.size)
                    s.receive(p)
                    respuestas.leer(b.copyOf(p.length), p.address.hostAddress)
                    // Algunos solo contestan el nombre: se les piden el puerto y los datos.
                    respuestas.incompletos().filter { pedidos.add(it) }.forEach { preguntar(it, SRV); preguntar(it, TXT) }
                } catch (_: SocketTimeoutException) {
                    if (!repetida) { repetida = true; preguntar(servicio, PTR) }   // UDP: la primera se pudo perder
                }
            }
        }
        return respuestas.moviles()
    }

    /** Una pregunta de DNS que pide la respuesta directa (bit QU). */
    internal fun pregunta(nombre: String, tipo: Int, servicio: String = SERVICIO_MOVIL): ByteArray = ByteArrayOutputStream().also { o ->
        DataOutputStream(o).apply {
            writeShort(0); writeShort(0); writeShort(1); writeShort(0); writeShort(0); writeShort(0)
            etiquetas(nombre, servicio).forEach { e -> val x = e.toByteArray(); writeByte(x.size); write(x) }
            writeByte(0); writeShort(tipo); writeShort(0x8001)
        }
    }.toByteArray()

    /** Las partes de un nombre. El de la instancia puede llevar puntos («Ignis Música · Pixel 9.1»): va entero. */
    private fun etiquetas(nombre: String, servicio: String): List<String> {
        val instancia = nombre.removeSuffix(".$servicio")
        return if (instancia != nombre) listOf(instancia) + servicio.split('.') else nombre.split('.')
    }

    /** Lo que han contestado, juntando los distintos registros de cada servicio. */
    internal class Registros(private val servicio: String = SERVICIO_MOVIL) {
        private val nombres = LinkedHashSet<String>()
        private val puertos = HashMap<String, Pair<String, Int>>()
        private val datos = HashMap<String, Map<String, String>>()
        private val ips = HashMap<String, String>()
        private val origen = HashMap<String, String>()

        fun incompletos() = nombres.filter { it !in puertos || it !in datos }

        fun moviles(): List<MovilVisto> = nombres.mapNotNull { n ->
            val (equipo, puerto) = puertos[n] ?: return@mapNotNull null
            val txt = datos[n].orEmpty()
            MovilVisto(
                txt[ContratoRed.TXT_ID] ?: n, txt[ContratoRed.TXT_NOMBRE] ?: n.removeSuffix(".$servicio"), ips[equipo] ?: origen[n] ?: return@mapNotNull null,
                puerto, txt[ContratoRed.TXT_VERSION]?.toIntOrNull() ?: ContratoRed.VERSION,
            )
        }

        fun leer(paquete: ByteArray, de: String) {
            try {
                val b = ByteBuffer.wrap(paquete)
                b.position(4)
                val preguntas = b.short.toInt() and 0xFFFF
                val registros = (0 until 3).sumOf { b.short.toInt() and 0xFFFF }
                repeat(preguntas) { nombre(b); b.position(b.position() + 4) }
                repeat(registros) {
                    val n = nombre(b)
                    val tipo = b.short.toInt() and 0xFFFF
                    b.position(b.position() + 6)
                    val largo = b.short.toInt() and 0xFFFF
                    val fin = b.position() + largo
                    when (tipo) {
                        PTR -> if (n.equals(servicio, true)) nombre(b).let { nombres += it; origen[it] = de }
                        SRV -> if (n.endsWith(".$servicio", true)) { b.position(b.position() + 4); val p = b.short.toInt() and 0xFFFF; puertos[n] = nombre(b) to p; nombres += n; origen[n] = de }
                        TXT -> if (n.endsWith(".$servicio", true)) datos[n] = buildMap {
                            while (b.position() < fin) {
                                val x = ByteArray(b.get().toInt() and 0xFF).also(b::get)
                                val t = String(x)
                                if ('=' in t) put(t.substringBefore('='), t.substringAfter('='))
                            }
                        }
                        A -> if (largo == 4) ips[n] = ByteArray(4).also(b::get).joinToString(".") { (it.toInt() and 0xFF).toString() }
                    }
                    b.position(fin)
                }
            } catch (_: RuntimeException) {
                // Un paquete a medias o de otra cosa: vale lo leído hasta ahí.
            }
        }

        private fun nombre(b: ByteBuffer): String {
            val partes = ArrayList<String>()
            var vuelta = -1
            var saltos = 0
            while (true) {
                val n = b.get().toInt() and 0xFF
                if (n == 0) break
                if (n and 0xC0 == 0xC0) {
                    val a = ((n and 0x3F) shl 8) or (b.get().toInt() and 0xFF)
                    if (vuelta < 0) vuelta = b.position()
                    require(++saltos < 20) { "Nombre en bucle" }
                    b.position(a)
                } else partes += String(ByteArray(n).also(b::get))
            }
            if (vuelta >= 0) b.position(vuelta)
            return partes.joinToString(".")
        }
    }

    const val A = 1
    const val PTR = 12
    const val TXT = 16
    const val SRV = 33
}
