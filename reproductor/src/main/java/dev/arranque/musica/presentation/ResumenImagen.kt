package dev.arranque.musica.presentation

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import dev.arranque.musica.data.EtiquetasAudio
import dev.arranque.musica.data.FotosArtistas
import dev.arranque.musica.domain.ResumenEscucha
import dev.arranque.musica.domain.formatearDuracionLarga
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.NumberFormat
import java.util.Locale

private const val ANCHO = 1080
private const val ALTO = 1920

/**
 * Imagen para compartir (formato historia, 1080×1920) al estilo «Wrapped»: minutos escuchados, podio de artistas con su foto,
 * canción más escuchada y artista número uno. Se dibuja aquí mismo, en el móvil; no se sube a ningún sitio.
 */
suspend fun generarResumenImagen(contexto: Context, r: ResumenEscucha, periodo: String, acento: Int, usarFotos: Boolean): File? = withContext(Dispatchers.Default) {
    try {
        val app = contexto.applicationContext
        val top = r.topArtistas.take(3)
        val fotos = top.map { (nombre, _) -> if (usarFotos) withContext(Dispatchers.IO) { FotosArtistas.obtener(app, nombre) } else null }
        val cancion = r.topCanciones.firstOrNull()
        val portada = cancion?.let { (c, _) -> withContext(Dispatchers.IO) { EtiquetasAudio.portada(app, Uri.parse(c.uri), 400) } }

        // El color de foco de la imagen es el principal de la foto del artista más escuchado (o, si no hay foto, de la portada de su canción).
        val deArtista = fotos.firstOrNull()?.let { ColorPortada.principal(it) } ?: portada?.let { ColorPortada.principal(it) }
        val foco = deArtista?.let { vivo(it.toArgb()) } ?: acento

        val bmp = Bitmap.createBitmap(ANCHO, ALTO, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val logo = androidx.core.content.ContextCompat.getDrawable(app, dev.arranque.musica.R.mipmap.ic_launcher)
        dibujar(c, r, periodo, foco, top.map { it.first }, top.map { it.second }, fotos, cancion?.first?.titulo, cancion?.first?.artista, cancion?.second, portada, logo)

        val dir = File(app.cacheDir, "compartir").apply { mkdirs() }
        val f = File(dir, "resumen.png")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        f
    } catch (_: Exception) {
        null
    }
}

/** Aviva el color para que se vea bien sobre fondo oscuro: tono igual, saturación media-alta y mucha luz. */
private fun vivo(argb: Int): Int {
    val h = FloatArray(3)
    Color.colorToHSV(argb, h)
    return Color.HSVToColor(floatArrayOf(h[0], h[1].coerceIn(0.5f, 0.9f), 0.96f))
}

private fun mezcla(a: Int, b: Int, t: Float): Int = Color.rgb(
    (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(), (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
    (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt(),
)

private fun pintura(color: Int, tam: Float, negrita: Boolean = true, alinear: Paint.Align = Paint.Align.LEFT) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
    this.color = color; textSize = tam; textAlign = alinear
    typeface = Typeface.create("sans-serif", if (negrita) Typeface.BOLD else Typeface.NORMAL)
}

private fun Canvas.texto(s: String, x: Float, y: Float, p: TextPaint, maxAncho: Float) {
    drawText(TextUtils.ellipsize(s, p, maxAncho, TextUtils.TruncateAt.END).toString(), x, y, p)
}

private fun Canvas.circular(foto: Bitmap?, cx: Float, cy: Float, r: Float, inicial: String, fondo: Int, borde: Int) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = borde; drawCircle(cx, cy, r + 10f, p)
    p.color = fondo; drawCircle(cx, cy, r, p)
    if (foto != null) {
        save()
        clipPath(Path().apply { addCircle(cx, cy, r, Path.Direction.CW) })
        val lado = minOf(foto.width, foto.height)
        val origen = android.graphics.Rect((foto.width - lado) / 2, (foto.height - lado) / 2, (foto.width + lado) / 2, (foto.height + lado) / 2)
        drawBitmap(foto, origen, RectF(cx - r, cy - r, cx + r, cy + r), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        restore()
    } else {
        val t = pintura(Color.WHITE, r * 0.9f, true, Paint.Align.CENTER)
        drawText(inicial.take(1).uppercase(), cx, cy + r * 0.32f, t)
    }
}

private fun dibujar(
    c: Canvas, r: ResumenEscucha, periodo: String, acento: Int,
    nombres: List<String>, tiempos: List<Long>, fotos: List<Bitmap?>,
    tituloCancion: String?, artistaCancion: String?, vecesCancion: Int?, portada: Bitmap?,
    logo: android.graphics.drawable.Drawable?,
) {
    val oscuro = Color.rgb(0x0E, 0x11, 0x16)
    val tarjeta = Color.rgb(0x1D, 0x24, 0x30)
    val blanco = Color.rgb(0xEE, 0xF1, 0xF6)
    val gris = Color.rgb(0xA9, 0xB2, 0xC1)

    // Fondo: degradado del acento hacia el negro, con dos círculos suaves de adorno.
    val fondo = Paint().apply { shader = LinearGradient(0f, 0f, 0f, ALTO.toFloat(), mezcla(oscuro, acento, 0.38f), oscuro, Shader.TileMode.CLAMP) }
    c.drawRect(0f, 0f, ANCHO.toFloat(), ALTO.toFloat(), fondo)
    val adorno = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(34, Color.red(acento), Color.green(acento), Color.blue(acento)) }
    c.drawCircle(980f, 220f, 340f, adorno); c.drawCircle(60f, 1500f, 420f, adorno)

    // Cabecera y minutos.
    c.drawText("TU RESUMEN", 80f, 150f, pintura(acento, 44f).apply { letterSpacing = 0.18f })
    c.drawText(periodo, 80f, 205f, pintura(gris, 40f, false))
    val minutos = r.totalMs / 60_000
    c.drawText(NumberFormat.getIntegerInstance(Locale("es")).format(minutos), 80f, 420f, pintura(blanco, 190f))
    c.drawText("minutos escuchados", 80f, 490f, pintura(acento, 56f))
    c.drawText("${formatearDuracionLarga(r.totalMs)} · ${r.reproducciones} reproducciones", 80f, 550f, pintura(gris, 38f, false))

    // Podio: 2.º, 1.º, 3.º.
    c.drawText("Tu podio de artistas", 80f, 640f, pintura(blanco, 52f))
    val metales = intArrayOf(Color.rgb(0xFF, 0xC9, 0x4D), Color.rgb(0xC9, 0xCE, 0xD6), Color.rgb(0xD0, 0x8A, 0x4E))
    val alturas = floatArrayOf(200f, 140f, 105f)
    val radios = floatArrayOf(100f, 82f, 74f)
    val centros = floatArrayOf(540f, 250f, 830f)
    val orden = intArrayOf(1, 0, 2)
    val base = 1250f
    for (p in orden) {
        val cx = centros[p]
        val pedTop = base - alturas[p]
        val ped = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, pedTop, 0f, base, metales[p], mezcla(metales[p], oscuro, 0.75f), Shader.TileMode.CLAMP)
        }
        c.drawRoundRect(RectF(cx - 140f, pedTop, cx + 140f, base), 26f, 26f, ped)
        c.drawText("${p + 1}", cx, pedTop + if (p == 0) 92f else 80f, pintura(oscuro, if (p == 0) 84f else 66f, true, Paint.Align.CENTER))
        if (p < nombres.size) {
            val ry = pedTop - radios[p] - 132f
            c.circular(fotos.getOrNull(p), cx, ry, radios[p], nombres[p], tarjeta, metales[p])
            c.texto(nombres[p], cx, pedTop - 68f, pintura(blanco, 38f, true, Paint.Align.CENTER), 300f)
            c.texto(formatearDuracionLarga(tiempos[p]), cx, pedTop - 26f, pintura(gris, 30f, false, Paint.Align.CENTER), 300f)
        }
    }

    // Canción más escuchada.
    val tc = RectF(60f, 1320f, ANCHO - 60f, 1620f)
    c.drawRoundRect(tc, 40f, 40f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tarjeta })
    if (tituloCancion != null) {
        val cuadro = RectF(90f, 1350f, 330f, 1590f)
        if (portada != null) {
            val lado = minOf(portada.width, portada.height)
            c.save(); c.clipPath(Path().apply { addRoundRect(cuadro, 28f, 28f, Path.Direction.CW) })
            c.drawBitmap(portada, android.graphics.Rect((portada.width - lado) / 2, (portada.height - lado) / 2, (portada.width + lado) / 2, (portada.height + lado) / 2), cuadro, Paint(Paint.FILTER_BITMAP_FLAG))
            c.restore()
        } else c.drawRoundRect(cuadro, 28f, 28f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = oscuro })
        c.drawText("CANCIÓN MÁS ESCUCHADA", 370f, 1408f, pintura(acento, 30f).apply { letterSpacing = 0.1f })
        c.texto(tituloCancion, 370f, 1488f, pintura(blanco, 56f), 620f)
        c.texto(artistaCancion ?: "", 370f, 1544f, pintura(gris, 38f, false), 620f)
        if (vecesCancion != null) c.drawText("$vecesCancion ${if (vecesCancion == 1) "vez" else "veces"}", 370f, 1588f, pintura(gris, 32f, false))
    }

    // Artista número uno.
    val ta = RectF(60f, 1660f, ANCHO - 60f, 1830f)
    c.drawRoundRect(ta, 40f, 40f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = mezcla(tarjeta, acento, 0.35f) })
    if (nombres.isNotEmpty()) {
        c.drawText("ARTISTA MÁS ESCUCHADO", 100f, 1722f, pintura(blanco, 30f).apply { letterSpacing = 0.1f })
        c.texto(nombres[0], 100f, 1804f, pintura(blanco, 66f), 880f)
    }

    // El logo de la app (de momento el provisional) en la esquina superior derecha.
    logo?.let { it.setBounds(ANCHO - 80 - 180, 90, ANCHO - 80, 270); it.draw(c) }
}

/** Abre el menú de compartir del sistema con la imagen. El archivo vive en la caché de la app y solo se da acceso a ese archivo. */
fun compartirImagen(contexto: Context, archivo: File) {
    val uri = FileProvider.getUriForFile(contexto, "${contexto.packageName}.compartir", archivo)
    val envio = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_TEXT, "Mi resumen en Ignis Música").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        contexto.startActivity(Intent.createChooser(envio, "Compartir resumen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
    }
}
