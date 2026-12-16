package dev.arranque.musica.data

import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * Lee como mucho `max` bytes. Hace lo que readNBytes de InputStream, que solo existe desde Android 13: con ella la app
 * se cerraba en Android 8–12 (por ejemplo, al buscar letras en una tele con Android 11).
 */
fun InputStream.leerHasta(max: Int): ByteArray {
    val salida = ByteArrayOutputStream(minOf(max, 64 * 1024))
    val buf = ByteArray(16 * 1024)
    while (salida.size() < max) {
        val n = read(buf, 0, minOf(buf.size, max - salida.size()))
        if (n < 0) break
        salida.write(buf, 0, n)
    }
    return salida.toByteArray()
}
