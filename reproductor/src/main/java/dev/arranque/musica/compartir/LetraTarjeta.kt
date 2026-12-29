package dev.arranque.musica.compartir

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.RectF
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import androidx.annotation.OptIn
import androidx.media3.common.OverlaySettings
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.StaticOverlaySettings
import dev.arranque.musica.domain.LetraEnVideo.Verso

/**
 * La letra debajo del vídeo de la tarjeta: el verso que se canta y, más apagado, el siguiente, que sube a su sitio cuando le
 * toca. Si la letra trae tiempos por palabra, se van encendiendo. Se dibuja igual en la vista previa y al montar el vídeo.
 * Cada uno usa el suyo: no se comparte entre hilos.
 */
class LetraTarjeta(private val ctx: Context, private val versos: List<Verso>) {
    val vacia get() = versos.isEmpty()

    /** Un verso ya compuesto, con las palabras que llevan cantadas (-1: entero, sin tiempos por palabra). */
    private class Compuesto(val sonadas: Int, val texto: StaticLayout)
    private val compuestos = arrayOfNulls<Compuesto>(versos.size)

    private fun componer(i: Int, sonadas: Int): StaticLayout {
        compuestos[i]?.let { if (it.sonadas == sonadas) return it.texto }
        val v = versos[i]
        val texto = SpannableString(v.texto)
        if (sonadas >= 0) {
            var hasta = 0
            v.palabras.take(sonadas).forEach { p -> val t = p.texto.trim(); val en = v.texto.indexOf(t, hasta); if (en >= 0) hasta = en + t.length }
            texto.setSpan(ForegroundColorSpan(Color.argb(115, 255, 255, 255)), hasta, texto.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        // El tamaño más grande con el que cabe en dos líneas; los muy largos, en tres.
        fun con(tam: Float, lineas: Int) = TarjetaCancion.letra(ctx, tam, true, Color.WHITE).let { p ->
            p.setShadowLayer(10f, 0f, 2f, Color.argb(110, 0, 0, 0))
            StaticLayout.Builder.obtain(texto, 0, texto.length, p, ANCHO_TEXTO).setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false)
                .setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED).setMaxLines(lineas).setEllipsize(TextUtils.TruncateAt.END).build()
        }
        val s = TAMANOS.firstNotNullOfOrNull { t -> con(t, Int.MAX_VALUE).takeIf { it.lineCount <= 2 } } ?: con(TAMANOS.last(), 3)
        compuestos[i] = Compuesto(sonadas, s)
        return s
    }

    private fun sonadas(i: Int, ms: Long) = if (versos[i].palabras.isEmpty()) -1 else versos[i].palabrasSonadas(ms)

    /** Cambia solo cuando hay que volver a dibujar. */
    fun firma(ms: Long): Int {
        val i = versos.indexOfLast { it.desdeMs <= ms }
        val v = versos.getOrNull(i); val sig = versos.getOrNull(i + 1)
        var h = i
        h = h * 31 + if (v == null) 0 else sonadas(i, ms)
        h = h * 31 + if (v == null) 0 else (ms - v.desdeMs).coerceIn(0, ENTRA_MS).toInt()
        h = h * 31 + if (v == null) 0 else (ms - v.hastaMs).coerceIn(0, SALE_MS).toInt()
        return h * 31 + if (sig == null) 0 else (sig.desdeMs - ms).coerceIn(ANTES_MS - SALE_MS, ANTES_MS).toInt()
    }

    /** Dibuja lo que toca en `ms` del trozo, en una banda de [TarjetaCancion.ANCHO] × [ALTO]. */
    fun pintar(c: Canvas, ms: Long) {
        val i = versos.indexOfLast { it.desdeMs <= ms }
        val v = versos.getOrNull(i)
        val t = if (v == null) 1f else suave((ms - v.desdeMs).toFloat() / ENTRA_MS)
        var debajo = 0f
        if (v != null) {
            val s = componer(i, sonadas(i, ms))
            // Sube desde donde estaba apagado y el de antes, si iba seguido, se va hacia arriba.
            var viene = 0f
            versos.getOrNull(i - 1)?.takeIf { t < 1f }?.let { antes ->
                val a = componer(i - 1, if (antes.palabras.isEmpty()) -1 else antes.palabras.size)
                viene = a.height + SEPARACION
                if (v.desdeMs - antes.hastaMs < SALE_MS) verso(c, a, -a.height * 0.5f * t, 1f, (1f - t) * (1f - t) * (1f - t))
            }
            val alfa = 1f - ((ms - v.hastaMs).toFloat() / SALE_MS).coerceIn(0f, 1f)
            verso(c, s, viene * (1f - t), PEQUENO + (1f - PEQUENO) * t, (APAGADO + (1f - APAGADO) * t) * alfa)
            debajo = s.height + SEPARACION
        }
        val sig = versos.getOrNull(i + 1) ?: return
        // Con tiempo de sobra no se enseña: sería adelantar demasiado.
        val cerca = ((ANTES_MS - (sig.desdeMs - ms)).toFloat() / SALE_MS).coerceIn(0f, 1f)
        if (cerca > 0f) verso(c, componer(i + 1, -1), debajo + 26f * (1f - t), PEQUENO, APAGADO * cerca * t)
    }

    private fun verso(c: Canvas, s: StaticLayout, y: Float, escala: Float, alfa: Float) {
        if (alfa <= 0.01f) return
        c.saveLayerAlpha(RectF(0f, y - 30f, TarjetaCancion.ANCHO.toFloat(), y + s.height * escala + 30f), (alfa * 255).toInt().coerceIn(0, 255))
        c.translate(TarjetaCancion.ANCHO / 2f, y)
        c.scale(escala, escala)
        c.translate(-ANCHO_TEXTO / 2f, 0f)
        s.draw(c)
        c.restore()
    }

    private fun suave(x: Float): Float { val p = 1f - x.coerceIn(0f, 1f); return 1f - p * p * p }

    companion object {
        /** Alto de la banda de la letra. Debajo de ella aún queda sitio para los botones de Instagram. */
        const val ALTO = 290
        private const val ANCHO_TEXTO = 900
        private val TAMANOS = listOf(56f, 50f, 44f, 38f)
        private const val SEPARACION = 20f
        private const val PEQUENO = 0.72f
        private const val APAGADO = 0.45f
        private const val ENTRA_MS = 280L
        private const val SALE_MS = 220L
        private const val ANTES_MS = 6_000L
    }
}

/** [LetraTarjeta] encima del vídeo al montarlo, con su borde de arriba en `arriba` (puntos de la tarjeta). */
@OptIn(UnstableApi::class)
internal class CapaLetra(private val letra: LetraTarjeta, arriba: Float) : BitmapOverlay() {
    private val b = Bitmap.createBitmap(TarjetaCancion.ANCHO, LetraTarjeta.ALTO, Bitmap.Config.ARGB_8888)
    private val lienzo = Canvas(b)
    private var pintada: Int? = null
    // El eje va de -1 a 1, con la y hacia arriba; el centro de la banda, en su sitio.
    private val sitio = StaticOverlaySettings.Builder().setBackgroundFrameAnchor(0f, 1f - 2f * (arriba + LetraTarjeta.ALTO / 2f) / TarjetaCancion.ALTO).build()

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val ms = presentationTimeUs / 1_000
        val f = letra.firma(ms)
        if (f != pintada) {
            pintada = f
            lienzo.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            letra.pintar(lienzo, ms)
        }
        return b
    }

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings = sitio
}
