package androidx.compose.material3

import android.content.Context
import androidx.compose.ui.graphics.Color

/** El color de acento del sistema en lugar del fondo de pantalla del móvil. */
private val acento: Color get() = if (dev.arranque.musica.escritorio.linux.Linux.es) dev.arranque.musica.escritorio.linux.Bus.acento ?: Color(0xFF6750A4) else deWindows
private val deWindows: Color by lazy {
    try {
        val p = ProcessBuilder("reg", "query", "HKCU\\Software\\Microsoft\\Windows\\DWM", "/v", "AccentColor").redirectErrorStream(true).start()
        // Va como 0xAABBGGRR.
        val n = Regex("0x([0-9a-fA-F]{8})").find(p.inputStream.bufferedReader().readText())!!.groupValues[1].toLong(16)
        Color((n and 0xFF).toInt(), (n shr 8 and 0xFF).toInt(), (n shr 16 and 0xFF).toInt())
    } catch (_: Exception) { Color(0xFF6750A4) }
}
private fun mezcla(a: Color, b: Color, t: Float) = androidx.compose.ui.graphics.lerp(a, b, t)

@Suppress("UNUSED_PARAMETER")
fun dynamicDarkColorScheme(c: Context): ColorScheme {
    val gris = mezcla(Color(0xFF131316), acento, 0.05f)
    return darkColorScheme(
        primary = mezcla(acento, Color.White, 0.5f), onPrimary = mezcla(acento, Color.Black, 0.65f), primaryContainer = mezcla(acento, Color.Black, 0.45f), onPrimaryContainer = mezcla(acento, Color.White, 0.8f),
        secondary = mezcla(acento, Color(0xFFCCCCD2), 0.75f), secondaryContainer = mezcla(acento, Color(0xFF3A3A40), 0.75f), onSecondaryContainer = Color(0xFFE6E1E9),
        background = gris, surface = gris, surfaceContainerLowest = mezcla(gris, Color.Black, 0.3f), surfaceContainerLow = mezcla(gris, Color.White, 0.04f), surfaceContainer = mezcla(gris, Color.White, 0.06f),
        surfaceContainerHigh = mezcla(gris, Color.White, 0.1f), surfaceContainerHighest = mezcla(gris, Color.White, 0.14f),
    )
}

@Suppress("UNUSED_PARAMETER")
fun dynamicLightColorScheme(c: Context): ColorScheme {
    val claro = mezcla(Color(0xFFFBF9FC), acento, 0.03f)
    return lightColorScheme(
        primary = mezcla(acento, Color.Black, 0.25f), primaryContainer = mezcla(acento, Color.White, 0.75f), onPrimaryContainer = mezcla(acento, Color.Black, 0.7f),
        secondary = mezcla(acento, Color(0xFF55555B), 0.75f), secondaryContainer = mezcla(acento, Color.White, 0.8f),
        background = claro, surface = claro, surfaceContainerLowest = Color.White, surfaceContainerLow = mezcla(claro, Color.Black, 0.02f), surfaceContainer = mezcla(claro, Color.Black, 0.04f),
        surfaceContainerHigh = mezcla(claro, Color.Black, 0.06f), surfaceContainerHighest = mezcla(claro, Color.Black, 0.09f),
    )
}
