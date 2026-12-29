package dev.arranque.musica.compartir

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import java.io.File

/** Fondo de la tarjeta de una canción. */
enum class FondoTarjeta(val etiqueta: String) {
    COLOR("Color de la portada"),
    DEGRADADO("Degradado"),
    DIFUMINADO("Portada difuminada"),
    PROPIA("Foto tuya"),
}

/** Qué sale de la app al pie de la tarjeta. */
enum class MarcaTarjeta(val etiqueta: String) {
    COMPLETA("Logo y nombre"),
    LOGO("Solo el logo"),
    NINGUNA("Sin logo"),
}

/**
 * El pie de la tarjeta: la marca de la app y, en la del vídeo, el texto «Vídeo musical». Sin nada, la tarjeta se recoge.
 * `letra`: debajo de la del vídeo, los versos que se cantan ([LetraTarjeta]).
 */
data class PieTarjeta(val marca: MarcaTarjeta = MarcaTarjeta.COMPLETA, val rotulo: Boolean = true, val letra: Boolean = true)

/** Lo que se pinta en la tarjeta. `imagen` es la miniatura del videoclip; `propia`, la elegida de la galería. */
class DatosTarjeta(
    val titulo: String, val artista: String, val portada: Bitmap?, val imagen: Bitmap?, val propia: Bitmap?, val color: Int, val marca: String, val logo: Drawable?,
)

/**
 * Tarjeta de una canción en formato historia (1080×1920), para Instagram Stories, WhatsApp y demás. Se dibuja en el móvil
 * y es la misma imagen que se enseña antes de compartir. Todo lo importante queda lejos de los bordes de arriba y abajo,
 * donde Instagram pone sus botones.
 */
object TarjetaCancion {
    const val ANCHO = 1080
    const val ALTO = 1920
    /** Lo que se acorta la tarjeta de la canción sin la fila del logo. */
    private const val SIN_PIE_CANCION = 130f
    /** Dónde va el videoclip en su tarjeta (16:9). */
    val HUECO_VIDEO = RectF(124f, 604f, 956f, 1072f)

    /** La parte que interesa ver de cerca de cada una: el videoclip o la tarjeta entera. */
    val CAJA_CANCION = RectF(130f, 395f, ANCHO - 130f, 1505f)

    fun cancion(ctx: Context, d: DatosTarjeta, fondo: FondoTarjeta, pie: PieTarjeta): Bitmap = lienzo { c ->
        pintarFondo(c, d, fondo)
        val conPie = pie.marca != MarcaTarjeta.NINGUNA
        // Sin pie es más baja: se centra donde estaba.
        if (!conPie) c.translate(0f, SIN_PIE_CANCION / 2)
        // La tarjeta: portada grande, título y artista sobre un velo oscuro.
        val caja = RectF(CAJA_CANCION).apply { if (!conPie) bottom -= SIN_PIE_CANCION }
        c.drawRoundRect(caja, 44f, 44f, relleno(Color.argb(if (fondo == FondoTarjeta.COLOR || fondo == FondoTarjeta.DEGRADADO) 90 else 165, 0, 0, 0)))
        val m = 48f
        val p = RectF(caja.left + m, caja.top + m, caja.right - m, caja.top + m + (caja.width() - 2 * m))
        c.imagen(d.portada, p, 20f)
        val ancho = p.width()
        c.texto(d.titulo, p.left, p.bottom + 92f, letra(ctx, 62f, true, Color.WHITE), ancho)
        c.texto(d.artista, p.left, p.bottom + 158f, letra(ctx, 44f, false, Color.argb(205, 255, 255, 255)), ancho)
        c.marca(ctx, d, pie.marca, p.left, caja.bottom - 78f)
    }

    /** La del videoclip: su fotograma apaisado arriba, sobre el color de la portada. */
    fun video(ctx: Context, d: DatosTarjeta, pie: PieTarjeta): Bitmap = lienzo { c -> pintarVideo(ctx, c, d, pie); c.imagen(d.imagen, HUECO_VIDEO, 22f) }

    /** La misma con el sitio del vídeo transparente: va encima de él al montarlo ([VideoTarjeta]). */
    fun marcoVideo(ctx: Context, d: DatosTarjeta, pie: PieTarjeta): Bitmap = lienzo { c ->
        pintarVideo(ctx, c, d, pie)
        c.drawRoundRect(HUECO_VIDEO, 22f, 22f, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) })
    }

    /** Dónde acaba la tarjeta del vídeo: debajo va la letra. */
    private fun bajoVideo(pie: PieTarjeta) = if (pie.marca != MarcaTarjeta.NINGUNA || pie.rotulo) 1350f else 1264f
    /** El borde de arriba de la banda de la letra. */
    fun arribaLetra(pie: PieTarjeta) = bajoVideo(pie) + 44f

    private fun pintarVideo(ctx: Context, c: Canvas, d: DatosTarjeta, pie: PieTarjeta) {
        pintarFondo(c, d, FondoTarjeta.DEGRADADO)
        // El hueco del vídeo no se mueve: solo se recoge por abajo.
        val caja = RectF(80f, 560f, ANCHO - 80f, bajoVideo(pie))
        c.drawRoundRect(caja, 52f, 52f, relleno(mezcla(d.color, Color.BLACK, 0.25f)))
        val v = HUECO_VIDEO
        val p = RectF(v.left, v.bottom + 28f, v.left + 120f, v.bottom + 148f)
        c.imagen(d.portada, p, 14f)
        val x = p.right + 30f
        c.texto(d.titulo, x, p.top + 52f, letra(ctx, 48f, true, Color.WHITE), v.right - x)
        c.texto(d.artista, x, p.top + 106f, letra(ctx, 38f, false, Color.argb(215, 255, 255, 255)), v.right - x)
        c.marca(ctx, d, pie.marca, v.left, caja.bottom - 62f)
        if (!pie.rotulo) return
        val t = letra(ctx, 34f, true, Color.WHITE).apply { textAlign = Paint.Align.RIGHT }
        c.drawText("Vídeo musical", v.right, caja.bottom - 50f, t)
        val xi = v.right - t.measureText("Vídeo musical") - 26f
        val yi = caja.bottom - 62f
        c.drawPath(Path().apply { moveTo(xi - 18f, yi - 15f); lineTo(xi + 8f, yi); lineTo(xi - 18f, yi + 15f); close() }, relleno(Color.WHITE))
    }

    /** La guarda en la carpeta de compartir de la caché (la única que se puede abrir desde fuera) y borra las anteriores. */
    fun guardar(ctx: Context, b: Bitmap): File {
        val dir = File(ctx.cacheDir, "compartir").apply { mkdirs() }
        dir.listFiles { f -> f.name.startsWith("cancion-") }?.forEach { it.delete() }
        return File(dir, "cancion-${System.currentTimeMillis()}.jpg").also { f -> f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 94, it) } }
    }

    private inline fun lienzo(pintar: (Canvas) -> Unit): Bitmap = Bitmap.createBitmap(ANCHO, ALTO, Bitmap.Config.ARGB_8888).also { pintar(Canvas(it)) }

    private fun pintarFondo(c: Canvas, d: DatosTarjeta, fondo: FondoTarjeta) {
        val todo = RectF(0f, 0f, ANCHO.toFloat(), ALTO.toFloat())
        val foto = when (fondo) { FondoTarjeta.PROPIA -> d.propia; FondoTarjeta.DIFUMINADO -> d.portada?.let(::difuminada); else -> null }
        c.drawColor(mezcla(d.color, Color.BLACK, 0.15f))
        when {
            foto != null -> { c.imagen(foto, todo, 0f); c.drawColor(Color.argb(60, 0, 0, 0)) }
            fondo != FondoTarjeta.COLOR -> c.drawRect(todo, Paint().apply { shader = LinearGradient(0f, 0f, 0f, ALTO.toFloat(), d.color, Color.rgb(0x12, 0x12, 0x12), Shader.TileMode.CLAMP) })
        }
    }

    /** Difuminada sin efectos del sistema (vale desde Android 8): se reduce mucho y se amplía por pasos con suavizado. */
    private fun difuminada(b: Bitmap): Bitmap {
        var x = Bitmap.createScaledBitmap(b, 14, 14, true)
        for (lado in intArrayOf(32, 80, 220)) x = Bitmap.createScaledBitmap(x, lado, lado, true)
        return x
    }

    private fun relleno(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    internal fun letra(ctx: Context, tam: Float, gruesa: Boolean, color: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color; textSize = tam
        // Manrope e Inter son fuentes variables: el grosor se pide por su eje.
        typeface = runCatching { ResourcesCompat.getFont(ctx, if (gruesa) dev.arranque.musica.R.font.manrope else dev.arranque.musica.R.font.inter) }.getOrNull() ?: Typeface.SANS_SERIF
        fontVariationSettings = if (gruesa) "'wght' 800" else "'wght' 450"
        letterSpacing = if (gruesa) -0.01f else 0f
    }

    private fun mezcla(a: Int, b: Int, t: Float): Int = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(), (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(), (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt(),
    )

    private fun Canvas.texto(s: String, x: Float, y: Float, p: TextPaint, ancho: Float) = drawText(TextUtils.ellipsize(s, p, ancho, TextUtils.TruncateAt.END).toString(), x, y, p)

    /** La imagen recortada para llenar `en`; sin imagen, un hueco gris. */
    private fun Canvas.imagen(b: Bitmap?, en: RectF, radio: Float) {
        save()
        if (radio > 0f) clipPath(Path().apply { addRoundRect(en, radio, radio, Path.Direction.CW) })
        if (b == null) drawRect(en, relleno(Color.rgb(0x33, 0x33, 0x33)))
        else {
            val e = maxOf(en.width() / b.width, en.height() / b.height)
            val w = (en.width() / e).toInt().coerceIn(1, b.width); val h = (en.height() / e).toInt().coerceIn(1, b.height)
            val x = (b.width - w) / 2; val y = (b.height - h) / 2
            drawBitmap(b, Rect(x, y, x + w, y + h), en, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }
        restore()
    }

    private fun Canvas.marca(ctx: Context, d: DatosTarjeta, marca: MarcaTarjeta, x: Float, cy: Float) {
        if (marca == MarcaTarjeta.NINGUNA) return
        val lado = 54
        d.logo?.let {
            save()
            clipPath(Path().apply { addCircle(x + lado / 2f, cy, lado / 2f, Path.Direction.CW) })
            it.setBounds(x.toInt(), (cy - lado / 2f).toInt(), x.toInt() + lado, (cy + lado / 2f).toInt()); it.draw(this)
            restore()
        }
        if (marca == MarcaTarjeta.COMPLETA) drawText(d.marca, x + (if (d.logo != null) lado + 16f else 0f), cy + 12f, letra(ctx, 34f, true, Color.WHITE))
    }
}
