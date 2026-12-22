package dev.arranque.musica.intro

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import dev.arranque.musica.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Momentos de la intro, en segundos. Van a la par de los sonidos de `res/raw/intro_*`: no mover unos sin otros. */
internal class TiemposIntro(val tele: Boolean) {
    /** Lo de antes sería pantalla en negro. */
    val inicio = 0.3f
    /** La nota se enciende. */
    val golpe = 1.4f
    /** La nota se aparta y sale el nombre. */
    val nombre = 1.95f
    val nombreFin = 2.65f
    /** Tele: se entra en la app por la cabeza de la nota. Móvil: el logo sube y deja sitio a la bienvenida. */
    val salida = if (tele) 3.6f else 3.25f
    val salidaFin = if (tele) 4.35f else 4.05f
    val fin = if (tele) salidaFin else 4.6f
}

private fun tramo(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
private fun suave(x: Float) = if (x < 0.5f) 4 * x * x * x else 1 - (-2 * x + 2).pow(3) / 2
private fun frena(x: Float) = 1 - (1 - x).pow(4)
private fun mezcla(a: Float, b: Float, k: Float) = a + (b - a) * k

/** Cuánto ha entrado (0-1) una pieza de la bienvenida que empieza `retraso` segundos después de la primera. */
internal fun TiemposIntro.entrada(t: Float, retraso: Float) = frena(tramo(t, salida + 0.35f + retraso, salida + 0.95f + retraso))

/**
 * La intro, dibujada a mano: unas hebras de luz trazan la nota del icono de una pasada, se enciende y sale el nombre.
 * Todo se calcula al crearla y en cada fotograma solo se dibuja, sin desenfoques (la gráfica de una tele no llega): el
 * resplandor es un mapa de bits pequeño ya difuminado. La nota va en las unidades del icono, una rejilla de 24.
 */
internal class DibujoIntro(contexto: Context, private val tiempos: TiemposIntro) {
    private val tele = tiempos.tele

    /** Una hebra: segmentos para `drawLines` (x0, y0, x1, y1…) y qué parte del recorrido llevan al acabar cada uno. */
    private class Hebra(val lineas: FloatArray, val parte: FloatArray, val retraso: Float, val color: Int, val brillo: Int) {
        val segmentos get() = parte.size - 1
        fun hasta(p: Float): Int {
            val i = parte.binarySearch(p)
            return (if (i >= 0) i else -i - 2).coerceIn(0, segmentos)
        }
    }

    private class Brasa(
        val nace: Float, val x: Float, val y: Float, val dx: Float, val dy: Float,
        val vida: Float, val radio: Float, val color: Int, val fase: Float,
    )

    private class LetraNombre(val texto: String, val x: Float, val color: Int, val linea: Int, val orden: Int)

    private val azar = Random(7)
    private val hebras = List(HEBRAS) { hebra(it) }
    private val brasas = List(BRASAS) { brasa(it) }

    private val nota = Path().apply {
        addCircle(10f, 17f, 4f, Path.Direction.CW)
        addRect(12f, 3f, 14f, 17f, Path.Direction.CW)
        addRect(12f, 3f, 18f, 7f, Path.Direction.CW)
    }
    private val resplandor = resplandorDe(nota)
    private val zonaResplandor = RectF(-4f, -5f, 28f, 29f)

    private val lejos = if (tele) 62f else 44f
    private val luzHaz = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        // De verde, donde ya es la nota, a rojo, y se pierde a lo lejos.
        val corte = if (tele) 33f else 28f
        shader = LinearGradient(
            17f, 0f, lejos, 0f, intArrayOf(VERDE, ROJO, ROJO, ROJO and 0xFFFFFF),
            floatArrayOf(0f, (corte - 17f) / (lejos - 17f), (lejos - 10f - 17f) / (lejos - 17f), 1f), Shader.TileMode.CLAMP,
        )
    }
    private val trazo = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val relleno = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fondo = Paint(Paint.DITHER_FLAG).apply {
        shader = RadialGradient(0f, 0f, 1f, 0xFF0B100F.toInt(), 0xFF020303.toInt(), Shader.TileMode.CLAMP)
    }
    private val luzPunta = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 2.6f, intArrayOf(0xFFE6FFD8.toInt(), 0x3097FF8A, 0x0097FF8A), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
    }
    private val matrizFondo = Matrix()
    private val hueco = Path()

    private val tamanoNombre = if (tele) 196f else 158f
    private val pincelNombre = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = ResourcesCompat.getFont(contexto, R.font.manrope)
        fontVariationSettings = "'wght' 800"
        textSize = tamanoNombre
    }
    private val letras: List<LetraNombre>
    private val anchoNombre: Float

    init {
        val lista = ArrayList<LetraNombre>()
        var x = 0f
        var ancho = 0f
        fun anadir(texto: String, color: Int, linea: Int) = texto.forEachIndexed { i, c ->
            if (c != ' ') lista += LetraNombre(c.toString(), x, color, linea, if (tele) i else lista.size)
            x += pincelNombre.measureText(c.toString())
            ancho = max(ancho, x)
        }
        anadir(if (tele) "Ignis" else "Ignis ", Color.WHITE, 0)
        if (tele) x = 0f
        anadir(if (tele) "Tube TV" else "Tube", ROJO, 1)
        letras = lista
        anchoNombre = ancho
    }

    // ---------- Lo que se calcula al crearla ----------

    /** Haz que llega por la derecha → banderola → plica → cabeza (una vuelta por fuera y el resto hacia el centro). */
    private fun hebra(i: Int): Hebra {
        val u = (i + 0.5f) / HEBRAS
        val fase = azar.nextFloat() * 6.28f
        val onda = 0.5f + azar.nextFloat() * 1.1f
        val x = ArrayList<Float>(); val y = ArrayList<Float>()
        fun punto(px: Float, py: Float) { x += px; y += py }
        val largo = if (tele) 44f else 26f
        repeat(TRAMO_HAZ) { j ->
            val k = 1f - j / TRAMO_HAZ.toFloat()
            val abre = if (tele) (u - 0.5f) * 26 + onda * 3 * sin(fase + k * 7) - 7 * k else (u - 0.5f) * 20 + onda * 2.2f * sin(fase + k * 7) - 24 * k
            punto(18 + largo * k, 3 + 4 * u + k.pow(1.5f) * abre)
        }
        punto(18f, 3 + 4 * u)
        repeat(12) { j -> val a = j / 12f * PI.toFloat() / 2; punto(14 - 2 * (1 - u) * sin(a), 7 - 4 * (1 - u) * cos(a)) }
        punto(12 + 2 * u, 7f)
        repeat(110) { j ->
            val vuelta = j / 109f * 2.35f
            val r = 2 + 2 * u - 2 * suave(tramo(vuelta, 0.95f, 1.3f))
            punto(10 + r * cos(vuelta * 2 * PI.toFloat()), 17 + r * sin(vuelta * 2 * PI.toFloat()))
        }
        val n = x.size - 1
        val parte = FloatArray(n + 1)
        val lineas = FloatArray(n * 4)
        for (j in 0 until n) {
            parte[j + 1] = parte[j] + hypot(x[j + 1] - x[j], y[j + 1] - y[j])
            lineas[j * 4] = x[j]; lineas[j * 4 + 1] = y[j]; lineas[j * 4 + 2] = x[j + 1]; lineas[j * 4 + 3] = y[j + 1]
        }
        val total = parte[n]
        for (j in 0..n) parte[j] /= total
        val brillo = 0.65f + azar.nextFloat() * 0.35f
        return Hebra(lineas, parte, azar.nextFloat() * 0.1f, ColorUtils.blendARGB(Color.BLACK, VERDE, brillo), (brillo * 255).toInt())
    }

    /** Un tercio se desprenden del trazo; el resto saltan con el golpe. */
    private fun brasa(i: Int): Brasa {
        val delGolpe = i >= BRASAS / 3
        val angulo = azar.nextFloat() * 6.28f
        val fuerza = if (delGolpe) 3 + azar.nextFloat() * 23 else 1 + azar.nextFloat() * 5
        val nace = if (delGolpe) tiempos.golpe + azar.nextFloat() * 0.05f else 0.45f + azar.nextFloat() * (tiempos.golpe - 0.5f)
        val (x, y) = if (delGolpe) 12 + cos(angulo) * 3 to 12 + sin(angulo) * 6 else {
            val h = hebras[azar.nextInt(HEBRAS)]
            val s = min(h.hasta(cabeza(nace, h.retraso)), h.segmentos - 1)
            h.lineas[s * 4] to h.lineas[s * 4 + 1]
        }
        return Brasa(
            nace, x, y, cos(angulo) * fuerza * 0.87f, sin(angulo) * fuerza * 0.57f, 0.6f + azar.nextFloat() * 1.5f,
            1.5f + azar.nextFloat() * 4.5f, if (azar.nextFloat() > 0.55f) BRASA else VERDE, azar.nextFloat() * 6.28f,
        )
    }

    /** La forma en pequeño (4 píxeles por unidad) y difuminada: al ampliarla es un halo. */
    private fun resplandorDe(forma: Path): Bitmap {
        val ancho = 128; val alto = 136
        val b = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888)
        Canvas(b).apply { scale(4f, 4f); translate(4f, 5f); drawPath(forma, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }) }
        val px = IntArray(ancho * alto)
        b.getPixels(px, 0, ancho, 0, 0, ancho, alto)
        var a = FloatArray(px.size) { (px[it] ushr 24).toFloat() }
        val radio = 5
        repeat(3) {
            for (horizontal in listOf(true, false)) {
                val s = FloatArray(a.size)
                for (y in 0 until alto) for (x in 0 until ancho) {
                    var suma = 0f
                    for (d in -radio..radio) {
                        val xx = if (horizontal) x + d else x
                        val yy = if (horizontal) y else y + d
                        if (xx in 0 until ancho && yy in 0 until alto) suma += a[yy * ancho + xx]
                    }
                    s[y * ancho + x] = suma / (2 * radio + 1)
                }
                a = s
            }
        }
        for (i in px.indices) px[i] = (a[i].toInt().coerceIn(0, 255) shl 24) or (VERDE and 0xFFFFFF)
        b.setPixels(px, 0, ancho, 0, 0, ancho, alto)
        return b
    }

    // ---------- Cada fotograma ----------

    /** Hasta dónde ha llegado la punta de una hebra (0-1 de su recorrido). */
    private fun cabeza(t: Float, retraso: Float): Float {
        val x = tramo(t, retraso - 0.12f, tiempos.golpe - 0.05f - (0.1f - retraso) * 0.3f)
        return (if (x < 0.5f) 2 * x * x else 1 - 2 * (1 - x) * (1 - x)) * 0.8f + 0.2f * x
    }

    /**
     * Dibuja el instante `t` en un lienzo de `ancho` × `alto` píxeles. En el móvil el fondo acaba siendo `lienzo` (el de
     * la app); en la tele se abre un hueco por el que se ve la app, que está debajo.
     */
    fun dibujar(c: Canvas, ancho: Float, alto: Float, t: Float, lienzo: Int) {
        // Se dibuja en las medidas del diseño (1920 × 1080 la tele, 1080 × 2400 el móvil) y se escala a la pantalla.
        val e = if (tele) min(ancho / 1920f, alto / 1080f) else escalaMovil(ancho, alto)
        val w = ancho / e; val h = alto / e
        val centroX = w / 2
        val centroY = if (tele) h / 2 else h / 2 - 110

        // La cámara empieza cerca de la punta y se aleja; al golpe, un latido.
        val aleja = suave(tramo(t, 0.15f, tiempos.golpe + 0.05f))
        var s = if (tele) mezcla(62f, 30f, aleja) else mezcla(54f, 36f, aleja)
        val camX = if (tele) mezcla(21f, 12f, aleja) else mezcla(18.5f, 12f, aleja)
        val camY = mezcla(6.5f, 12f, aleja)
        val desdeGolpe = t - tiempos.golpe
        if (desdeGolpe > 0) s *= 1 + 0.07f * exp(-desdeGolpe * 7) * sin(min(desdeGolpe * 22, PI.toFloat()))
        val camS = s
        val aparta = suave(tramo(t, tiempos.nombre, tiempos.nombreFin))
        val sale = tramo(t, tiempos.salida, tiempos.salidaFin)
        val sube = if (tele) 0f else suave(sale)
        val acerca = if (tele) 1 + 0.025f * tramo(t, tiempos.golpe, tiempos.salida) else 1f
        val conjunto = 12 * NOTA_TELE + HUECO_TELE + anchoNombre
        var ox = centroX; var oy = centroY
        if (tele) {
            s = mezcla(s * acerca, NOTA_TELE * acerca, aparta)
            ox = mezcla(centroX, centroX + (6 * NOTA_TELE - conjunto / 2) * acerca, aparta)
        } else {
            s = mezcla(s, NOTA_MOVIL * (1 - 0.12f * sube), aparta)
            oy = mezcla(centroY, centroY - 70, aparta) - 250 * sube
        }

        c.save()
        c.scale(e, e)
        val cabezaX = ox + (10 - camX) * s
        val cabezaY = oy + (17 - camY) * s
        var zoom = 1f; var haciaX = cabezaX; var haciaY = cabezaY
        if (tele && sale > 0) {
            zoom = exp(5.2f * sale.pow(2.1f))
            val centra = suave(tramo(t, tiempos.salida, tiempos.salida + 0.55f))
            haciaX = mezcla(cabezaX, centroX, centra); haciaY = mezcla(cabezaY, centroY, centra)
            val r = 4 * s * 0.985f * suave(tramo(sale, 0.12f, 0.86f)) * zoom
            if (r > 0) {
                hueco.rewind(); hueco.addCircle(haciaX, haciaY, r, Path.Direction.CW)
                c.clipOutPath(hueco)
            }
        }
        dibujarFondo(c, w, h, mezcla(centroX, ox, 0.5f * aparta), centroY, t, lienzo)
        if (desdeGolpe > 0) dibujarOndas(c, centroX, centroY, desdeGolpe)
        c.translate(haciaX, haciaY); c.scale(zoom, zoom); c.translate(-cabezaX, -cabezaY)

        c.save()
        c.translate(ox, oy); c.scale(s, s); c.translate(-camX, -camY)
        val encendida = tramo(t, tiempos.golpe - 0.07f, tiempos.golpe + 0.02f)
        if (encendida < 1) dibujarHebras(c, t)
        if (encendida > 0) {
            val destello = exp(-max(0f, desdeGolpe) * 9)
            val halo = (0.45f + 0.55f * exp(-max(0f, desdeGolpe) * 3.2f)) * encendida * (1 - 0.6f * sale)
            relleno.color = Color.WHITE; relleno.alpha = (halo * 255).toInt()
            c.drawBitmap(resplandor, null, zonaResplandor, relleno)
            relleno.color = ColorUtils.blendARGB(VERDE, Color.WHITE, destello * 0.85f); relleno.alpha = (encendida * 255).toInt()
            c.drawPath(nota, relleno)
        }
        c.restore()

        if (t > tiempos.nombre) if (tele) nombreTele(c, w, h, t, ox + 2.6f * s, centroX, centroY, conjunto, acerca) else nombreMovil(c, w, h, t, oy + 9.3f * s, centroX, centroY, sube)
        c.restore()

        if (sale < 0.45f) dibujarBrasas(c, e, t, camX, camY, camS, centroX, centroY, 1 - sale / 0.45f)
    }

    private fun dibujarFondo(c: Canvas, w: Float, h: Float, x: Float, y: Float, t: Float, lienzo: Int) {
        c.drawColor(Color.BLACK)
        val brillo = 0.5f * tramo(t, 0.3f, tiempos.golpe) + 0.5f * tramo(t, tiempos.golpe - 0.05f, tiempos.golpe)
        if (brillo > 0) {
            val r = if (tele) 1150f else 1400f
            matrizFondo.setScale(r, r); matrizFondo.postTranslate(x, y)
            fondo.shader.setLocalMatrix(matrizFondo)
            fondo.alpha = (brillo * 255).toInt()
            c.drawRect(0f, 0f, w, h, fondo)
        }
        val app = if (tele) 0f else tramo(t, tiempos.salida - 0.1f, tiempos.salidaFin)
        if (app > 0) c.drawColor(ColorUtils.setAlphaComponent(lienzo, (app * 255).toInt()))
    }

    private fun dibujarOndas(c: Canvas, x: Float, y: Float, desde: Float) {
        for (i in 0..1) {
            val k = (desde - i * 0.09f) / 0.9f
            if (k <= 0 || k >= 1) continue
            trazo.color = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(VERDE, ROJO, min(1f, k * 1.2f)), ((1 - k) * (1 - k) * 140).toInt())
            trazo.strokeWidth = (if (i == 0) 10 else 4) * (1 - k) + 0.5f
            c.drawCircle(x, y, 240 + 1150 * frena(k), trazo)
        }
    }

    private fun dibujarHebras(c: Canvas, t: Float) {
        val seVa = suave(tramo(t, 0.55f, tiempos.golpe - 0.02f))
        // El halo de la nota aparece según se cierra la cabeza.
        relleno.color = Color.WHITE; relleno.alpha = (120 * suave(tramo(t, 0.75f, 1.2f))).toInt()
        c.drawBitmap(resplandor, null, zonaResplandor, relleno)
        for ((i, h) in hebras.withIndex()) {
            val punta = cabeza(t, h.retraso)
            val cola = h.parte[TRAMO_HAZ] * seVa
            if (punta <= cola) continue
            // Hasta el final de la banderola va cada hebra a su ancho; luego se aprietan a la mitad.
            val corte = h.parte[TRAMO_HAZ + 1]
            luzHaz.strokeWidth = 4f / HEBRAS * 0.9f; luzHaz.alpha = h.brillo
            lineas(c, h, cola, min(punta, corte), luzHaz)
            trazo.strokeCap = Paint.Cap.ROUND
            trazo.strokeWidth = 2f / HEBRAS; trazo.color = h.color
            lineas(c, h, max(cola, corte), punta, trazo)
            // La punta, al blanco. Son capas translúcidas: con remate redondo se verían las uniones.
            trazo.strokeCap = Paint.Cap.BUTT
            trazo.strokeWidth = (if (punta <= corte) 4f else 2f) / HEBRAS * 1.2f
            trazo.color = ColorUtils.setAlphaComponent(PUNTA, 60)
            for (n in 1..5) lineas(c, h, max(cola, punta - 0.075f * n / 5), punta, trazo)
            if (i % 3 == 0) {
                val s = min(h.hasta(punta), h.segmentos - 1)
                val k = (punta - h.parte[s]) / (h.parte[s + 1] - h.parte[s])
                val x = mezcla(h.lineas[s * 4], h.lineas[s * 4 + 2], k); val y = mezcla(h.lineas[s * 4 + 1], h.lineas[s * 4 + 3], k)
                luzPunta.alpha = 70
                c.save(); c.translate(x, y); c.drawCircle(0f, 0f, 2.6f, luzPunta); c.restore()
            }
        }
        trazo.strokeCap = Paint.Cap.ROUND
    }

    /** El trozo de hebra entre dos partes de su recorrido, con los extremos justos: avanza sin saltos de un punto a otro. */
    private fun lineas(c: Canvas, h: Hebra, desde: Float, hasta: Float, p: Paint) {
        if (hasta <= desde) return
        val a = min(h.hasta(desde), h.segmentos - 1); val b = min(h.hasta(hasta), h.segmentos - 1)
        fun trozo(s: Int, k0: Float, k1: Float) {
            val l = h.lineas; val i = s * 4
            c.drawLine(mezcla(l[i], l[i + 2], k0), mezcla(l[i + 1], l[i + 3], k0), mezcla(l[i], l[i + 2], k1), mezcla(l[i + 1], l[i + 3], k1), p)
        }
        fun k(s: Int, q: Float) = ((q - h.parte[s]) / (h.parte[s + 1] - h.parte[s])).coerceIn(0f, 1f)
        if (a == b) { trozo(a, k(a, desde), k(a, hasta)); return }
        trozo(a, k(a, desde), 1f)
        if (b > a + 1) c.drawLines(h.lineas, (a + 1) * 4, (b - a - 1) * 4, p)
        trozo(b, 0f, k(b, hasta))
    }

    /** Las letras salen de detrás de la nota mientras se aparta. */
    private fun nombreTele(c: Canvas, w: Float, h: Float, t: Float, borde: Float, cx: Float, cy: Float, conjunto: Float, acerca: Float) {
        c.save()
        c.clipRect(borde, -h, w * 2, h * 2)
        c.translate(cx, cy); c.scale(acerca, acerca)
        val x0 = 12 * NOTA_TELE + HUECO_TELE - conjunto / 2
        for (l in letras) {
            val q = frena(tramo(t, tiempos.nombre + 0.16f + 0.035f * l.orden + 0.05f * l.linea, tiempos.nombre + 0.82f + 0.035f * l.orden + 0.05f * l.linea))
            letra(c, l, q, x0 + l.x - (1 - q) * 330, if (l.linea == 0) -29f else 177f)
        }
        c.restore()
    }

    /** En vertical no cabe al lado: el nombre sale de debajo de la nota. */
    private fun nombreMovil(c: Canvas, w: Float, h: Float, t: Float, borde: Float, cx: Float, cy: Float, sube: Float) {
        c.save()
        c.clipRect(0f, borde, w, h)
        c.translate(cx, cy + 345 - 272 * sube)
        val k = 1 - 0.12f * sube
        c.scale(k, k)
        for (l in letras) {
            val q = frena(tramo(t, tiempos.nombre + 0.16f + 0.035f * l.orden, tiempos.nombre + 0.85f + 0.035f * l.orden))
            letra(c, l, q, l.x - anchoNombre / 2, -(1 - q) * 190)
        }
        c.restore()
    }

    private fun letra(c: Canvas, l: LetraNombre, q: Float, x: Float, y: Float) {
        if (q <= 0) return
        pincelNombre.color = ColorUtils.blendARGB(VERDE, l.color, (q * 1.6f - 0.6f).coerceIn(0f, 1f))
        pincelNombre.alpha = (min(1f, q * 1.5f) * 255).toInt()
        c.drawText(l.texto, x, y, pincelNombre)
    }

    private fun dibujarBrasas(c: Canvas, e: Float, t: Float, camX: Float, camY: Float, s: Float, ox: Float, oy: Float, opacidad: Float) {
        c.save()
        c.scale(e, e)
        for (b in brasas) {
            val v = t - b.nace
            if (v <= 0 || v >= b.vida) continue
            val lanzada = 1 - exp(-3 * v)
            val x = b.x + b.dx * lanzada + 0.35f * sin(b.fase + v * 5)
            val y = b.y + b.dy * lanzada - 1.5f * v * v
            val a = (1 - v / b.vida).pow(1.5f) * min(1f, v * 20) * opacidad * (0.7f + 0.3f * sin(b.fase + v * 30))
            relleno.color = ColorUtils.setAlphaComponent(b.color, (a.coerceIn(0f, 1f) * 255).toInt())
            c.drawCircle(ox + (x - camX) * s, oy + (y - camY) * s, b.radio, relleno)
        }
        c.restore()
    }

    companion object {
        private const val HEBRAS = 26
        private const val BRASAS = 120
        private const val TRAMO_HAZ = 60
        /** Tamaño final de la nota (píxeles del diseño por unidad del icono) y hueco hasta el nombre. */
        private const val NOTA_TELE = 22f
        private const val HUECO_TELE = 74f
        private const val NOTA_MOVIL = 25f
        /** Los colores del icono y del banner de la app. */
        private const val VERDE = 0xFF97FF8A.toInt()
        private const val ROJO = 0xFFFF5252.toInt()
        private const val BRASA = 0xFFFF6B40.toInt()
        private const val PUNTA = 0xFFFFFFF0.toInt()

        private fun escalaMovil(ancho: Float, alto: Float) = min(ancho / 1080f, alto / 2100f)

        /** Altura, en píxeles, a la que acaba el nombre cuando ya está arriba: debajo va la bienvenida. */
        fun bajoElNombre(ancho: Float, alto: Float): Float = alto / 2 + (-110 + 345 - 272 + 60) * escalaMovil(ancho, alto)
    }
}
