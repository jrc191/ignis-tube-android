package dev.arranque.musica.widget

import dev.arranque.musica.domain.albumConocido
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.net.Uri
import android.os.SystemClock
import android.widget.RemoteViews
import dev.arranque.musica.R
import dev.arranque.musica.data.EtiquetasAudio
import dev.arranque.musica.domain.Repetir
import dev.arranque.musica.domain.formatearTiempo
import dev.arranque.musica.player.MotorMusica
import dev.arranque.musica.presentation.MusicaActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Widget de una fila: portada, título, controles y barra de progreso donde se puede tocar para saltar. */
class WidgetBarra : AppWidgetProvider() {
    override fun onUpdate(contexto: Context, gestor: AppWidgetManager, ids: IntArray) = ActualizadorWidgets.actualizar(contexto)
}

/** Widget 4×1: una tira baja con portada, título, artista y controles (sin barra de progreso, no cabe). */
class WidgetLinea : AppWidgetProvider() {
    override fun onUpdate(contexto: Context, gestor: AppWidgetManager, ids: IntArray) = ActualizadorWidgets.actualizar(contexto)
}

/** Widget grande: portada, datos del archivo, tiempo, aleatorio, repetir y saltos de ±10 s. */
class WidgetGrande : AppWidgetProvider() {
    override fun onUpdate(contexto: Context, gestor: AppWidgetManager, ids: IntArray) = ActualizadorWidgets.actualizar(contexto)
}

/**
 * Recibe los toques de los widgets. No está exportado: solo la propia app (a través de los PendingIntent del widget) puede
 * mandarle órdenes, así que ninguna otra app puede controlar la música por aquí.
 */
class ReceptorControlWidget : BroadcastReceiver() {
    override fun onReceive(contexto: Context, intent: Intent) {
        val motor = MotorMusica.existente()
        if (motor == null || motor.estado.value.cola.isEmpty()) {
            // La app se había cerrado: se sigue la cola guardada. Si no la hay, se abre la app para elegir qué sonar.
            if (intent.action in SIGUEN && MotorMusica.hayColaGuardada(contexto)) seguir(contexto, intent.action)
            else try { contexto.startActivity(abrirApp(contexto).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
            return
        }
        val e = motor.estado.value
        val dur = motor.player.duration.takeIf { it > 0 } ?: 0L
        when (intent.action) {
            ACCION_ALTERNAR -> motor.alternar()
            ACCION_ANTERIOR -> motor.anterior()
            ACCION_SIGUIENTE -> motor.siguiente()
            ACCION_ALEATORIO -> motor.aleatorio(!e.aleatorio)
            ACCION_REPETIR -> motor.repetir(when (e.repetir) { Repetir.NO -> Repetir.TODO; Repetir.TODO -> Repetir.UNA; Repetir.UNA -> Repetir.NO })
            ACCION_ATRAS -> { motor.buscar((motor.player.currentPosition - 10_000).coerceAtLeast(0)); ActualizadorWidgets.progreso(contexto) }
            ACCION_ADELANTE -> { motor.buscar((motor.player.currentPosition + 10_000).coerceIn(0, if (dur > 0) dur else Long.MAX_VALUE)); ActualizadorWidgets.progreso(contexto) }
            ACCION_BUSCAR -> {
                val f = intent.getFloatExtra(EXTRA_FRACCION, -1f)
                if (f in 0f..1f && dur > 0) { motor.buscar((dur * f).toLong()); ActualizadorWidgets.progreso(contexto) }
            }
        }
    }

    private fun seguir(contexto: Context, accion: String?) {
        val fin = goAsync()   // el proceso no se cierra hasta que la cola esté puesta
        dev.arranque.musica.presentation.Ajustes.iniciar(contexto)
        // Con el contenedor: sin él no se contarían las escuchas ni habría transiciones.
        dev.arranque.musica.presentation.ContenedorMusica.obtener(contexto)
        val motor = MotorMusica.obtener(contexto)
        motor.conLaCola {
            if (accion == ACCION_ANTERIOR) motor.anterior() else if (accion == ACCION_SIGUIENTE) motor.siguiente()
            if (!motor.estado.value.reproduciendo) motor.alternar()
            fin.finish()
        }
    }

    companion object {
        private val SIGUEN get() = setOf(ACCION_ALTERNAR, ACCION_ANTERIOR, ACCION_SIGUIENTE)
        const val ACCION_ALTERNAR = "dev.arranque.musica.widget.ALTERNAR"
        const val ACCION_ANTERIOR = "dev.arranque.musica.widget.ANTERIOR"
        const val ACCION_SIGUIENTE = "dev.arranque.musica.widget.SIGUIENTE"
        const val ACCION_ALEATORIO = "dev.arranque.musica.widget.ALEATORIO"
        const val ACCION_REPETIR = "dev.arranque.musica.widget.REPETIR"
        const val ACCION_ATRAS = "dev.arranque.musica.widget.ATRAS"
        const val ACCION_ADELANTE = "dev.arranque.musica.widget.ADELANTE"
        const val ACCION_BUSCAR = "dev.arranque.musica.widget.BUSCAR"
        const val EXTRA_FRACCION = "fraccion"
    }
}

/**
 * Aspecto de los widgets. Un widget no puede desenfocar lo que tiene detrás (Android no lo permite ni deja leer el fondo
 * de pantalla), así que el cristal esmerilado se hace con la portada de lo que suena.
 */
enum class EstiloWidget(val etiqueta: String, val descripcion: String) {
    SOLIDO("Sólido", "Fondo oscuro, como siempre"),
    CRISTAL("Cristal", "Transparente, con borde claro: se ve el fondo de pantalla a través"),
    CRISTAL_PORTADA("Cristal con portada", "Esmerilado con la portada desenfocada de lo que suena (Android 12+)"),
}

private fun abrirApp(contexto: Context) = Intent(contexto, MusicaActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)

/** Pinta los widgets con lo que suena (o con lo último que sonó si la app está cerrada). */
object ActualizadorWidgets {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private const val PREFS = "musica_widget"
    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    private val zonas = intArrayOf(
        R.id.w_s0, R.id.w_s1, R.id.w_s2, R.id.w_s3, R.id.w_s4, R.id.w_s5, R.id.w_s6, R.id.w_s7, R.id.w_s8, R.id.w_s9,
        R.id.w_s10, R.id.w_s11, R.id.w_s12, R.id.w_s13, R.id.w_s14, R.id.w_s15, R.id.w_s16, R.id.w_s17, R.id.w_s18, R.id.w_s19,
    )

    /** El elegido en Ajustes; si aún no se ha elegido ninguno, el que pega con la app (vidrio esmerilado con Cristal). */
    fun estilo(contexto: Context): EstiloWidget =
        EstiloWidget.entries.firstOrNull { it.name == preferencias(contexto).getString("estilo", null) }
            ?: if (contexto.getSharedPreferences("musica_ajustes", Context.MODE_PRIVATE).getString("estilo", null) in setOf("CRISTAL", "PRISMA")) EstiloWidget.CRISTAL_PORTADA
            else EstiloWidget.SOLIDO

    /** Preferencias de los widgets (estilo y lo último que sonó). El servicio de medios escucha aquí el estilo. */
    fun preferencias(contexto: Context): android.content.SharedPreferences =
        contexto.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Cambia el aspecto de los widgets y los repinta. */
    fun fijarEstilo(contexto: Context, estilo: EstiloWidget) {
        contexto.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("estilo", estilo.name).apply()
        actualizar(contexto)
    }

    /** Guarda lo último que sonó para que los widgets lo sigan mostrando aunque la app se cierre. */
    fun recordar(contexto: Context, titulo: String?, artista: String?, album: String?, uri: String?) {
        contexto.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("titulo", titulo).putString("artista", artista).putString("album", album).putString("uri", uri).apply()
    }

    private fun ids(contexto: Context): Map<Int, IntArray> {
        // Sin widgets en el aparato (Google TV) no hay gestor: no hay nada que actualizar.
        val g = try { AppWidgetManager.getInstance(contexto) } catch (_: Exception) { null } ?: return emptyMap()
        val barra = g.getAppWidgetIds(ComponentName(contexto, WidgetBarra::class.java))
        val grande = g.getAppWidgetIds(ComponentName(contexto, WidgetGrande::class.java))
        val linea = g.getAppWidgetIds(ComponentName(contexto, WidgetLinea::class.java))
        return buildMap {
            if (barra.isNotEmpty()) put(R.layout.w_barra, barra)
            if (grande.isNotEmpty()) put(R.layout.w_grande, grande)
            if (linea.isNotEmpty()) put(R.layout.w_linea, linea)
        }
    }

    /** Lo que se ve en el widget en este instante; se toma en el hilo principal, que es el del reproductor. */
    private class Foto(
        val titulo: String?, val artista: String?, val album: String?, val uri: String?,
        val suena: Boolean, val hayCola: Boolean, val posMs: Long, val durMs: Long, val info: String?,
        val aleatorio: Boolean, val repetir: Repetir,
    )

    private fun tomar(app: Context): Foto {
        val motor = MotorMusica.existente()
        val e = motor?.estado?.value
        val a = e?.actual
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Foto(
            a?.titulo ?: prefs.getString("titulo", null), a?.artista ?: prefs.getString("artista", null), a?.let { it.albumConocido.orEmpty() } ?: prefs.getString("album", null),
            a?.uri ?: prefs.getString("uri", null),
            e?.reproduciendo == true, e?.cola?.isNotEmpty() == true,
            motor?.player?.currentPosition?.coerceAtLeast(0) ?: 0L, motor?.player?.duration?.takeIf { it > 0 } ?: 0L, e?.infoAudio,
            e?.aleatorio == true, e?.repetir ?: Repetir.NO,
        )
    }

    fun actualizar(contexto: Context) {
        val app = contexto.applicationContext
        val destinos = ids(app)
        if (destinos.isEmpty()) return
        val f = tomar(app)
        // Antes de Android 12 el widget no recorta la portada con sus esquinas: allí se usa el cristal transparente.
        val estilo = estilo(app).let { if (it == EstiloWidget.CRISTAL_PORTADA && android.os.Build.VERSION.SDK_INT < 31) EstiloWidget.CRISTAL else it }
        ambito.launch {
            try {
                val cruda = f.uri?.let { try { EtiquetasAudio.portada(app, Uri.parse(it), 240) } catch (_: Exception) { null } }
                val portada = cruda?.let(::redondear)
                val esmerilada = if (estilo == EstiloWidget.CRISTAL_PORTADA) cruda?.let(::desenfocar) else null
                val gestor = AppWidgetManager.getInstance(app)
                for ((layout, lista) in destinos) {
                    val v = RemoteViews(app.packageName, layout)
                    v.setTextViewText(R.id.w_titulo, f.titulo ?: "Ignis Música")
                    if (portada != null) v.setImageViewBitmap(R.id.w_portada, portada) else v.setImageViewResource(R.id.w_portada, R.mipmap.ic_launcher)
                    v.setImageViewResource(R.id.w_play, if (f.suena) R.drawable.w_pause else R.drawable.w_play)
                    v.setOnClickPendingIntent(R.id.w_raiz, PendingIntent.getActivity(app, 0, abrirApp(app), FLAGS))
                    pintarFondo(v, estilo, esmerilada)
                    v.setOnClickPendingIntent(R.id.w_anterior, orden(app, ReceptorControlWidget.ACCION_ANTERIOR, 1, f.hayCola))
                    v.setOnClickPendingIntent(R.id.w_play, orden(app, ReceptorControlWidget.ACCION_ALTERNAR, 2, f.hayCola))
                    v.setOnClickPendingIntent(R.id.w_siguiente, orden(app, ReceptorControlWidget.ACCION_SIGUIENTE, 3, f.hayCola))
                    if (layout == R.layout.w_grande) {
                        v.setTextViewText(R.id.w_artista, lineaGrande(f))
                        v.setTextViewText(R.id.w_info, f.info ?: "")
                        v.setImageViewResource(R.id.w_aleatorio, if (f.aleatorio) R.drawable.w_shuffle_on else R.drawable.w_shuffle)
                        v.setImageViewResource(R.id.w_repetir, when (f.repetir) { Repetir.NO -> R.drawable.w_repeat; Repetir.TODO -> R.drawable.w_repeat_on; Repetir.UNA -> R.drawable.w_repeat_one_on })
                        v.setOnClickPendingIntent(R.id.w_aleatorio, orden(app, ReceptorControlWidget.ACCION_ALEATORIO, 5, f.hayCola))
                        v.setOnClickPendingIntent(R.id.w_repetir, orden(app, ReceptorControlWidget.ACCION_REPETIR, 6, f.hayCola))
                        v.setOnClickPendingIntent(R.id.w_atras10, orden(app, ReceptorControlWidget.ACCION_ATRAS, 7, f.hayCola))
                        v.setOnClickPendingIntent(R.id.w_adelante10, orden(app, ReceptorControlWidget.ACCION_ADELANTE, 8, f.hayCola))
                    } else {
                        v.setTextViewText(R.id.w_artista, f.artista ?: "Toca para elegir música")
                    }
                    // Barra de progreso: cada una de sus 20 zonas salta a su punto de la canción.
                    zonas.forEachIndexed { i, zona ->
                        val intento = Intent(app, ReceptorControlWidget::class.java).setAction(ReceptorControlWidget.ACCION_BUSCAR)
                            .putExtra(ReceptorControlWidget.EXTRA_FRACCION, (i + 0.5f) / zonas.size)
                        v.setOnClickPendingIntent(zona, if (f.hayCola) PendingIntent.getBroadcast(app, 100 + i, intento, FLAGS) else PendingIntent.getActivity(app, 0, abrirApp(app), FLAGS))
                    }
                    pintarProgreso(v, layout, f)
                    gestor.updateAppWidget(lista, v)
                }
            } catch (_: Exception) {
                // Un widget que no se pinta no debe cerrar la app.
            }
        }
    }

    /** Verso de la letra que suena (Ajustes → Letra); null = se ve el artista y el álbum. */
    @Volatile private var verso: String? = null

    private fun lineaGrande(f: Foto): String =
        verso ?: listOfNotNull(f.artista, f.album?.takeIf { it.isNotBlank() }).joinToString(" · ").ifEmpty { "Toca para elegir música" }

    /** Cambia el verso del widget grande sin repintar lo demás. */
    fun fijarVerso(contexto: Context, nuevo: String?) {
        if (nuevo == verso) return
        verso = nuevo
        val app = contexto.applicationContext
        val lista = ids(app)[R.layout.w_grande] ?: return
        val v = RemoteViews(app.packageName, R.layout.w_grande)
        v.setTextViewText(R.id.w_artista, lineaGrande(tomar(app)))
        try { AppWidgetManager.getInstance(app).partiallyUpdateAppWidget(lista, v) } catch (_: Exception) {}
    }

    /** Solo la barra y el tiempo (sin tocar la portada): barato, se repite mientras suena. */
    fun progreso(contexto: Context) {
        val app = contexto.applicationContext
        val destinos = ids(app)
        if (destinos.isEmpty()) return
        val f = tomar(app)
        val gestor = AppWidgetManager.getInstance(app)
        for ((layout, lista) in destinos) {
            val v = RemoteViews(app.packageName, layout)
            pintarProgreso(v, layout, f)
            gestor.partiallyUpdateAppWidget(lista, v)
        }
    }

    private fun pintarProgreso(v: RemoteViews, layout: Int, f: Foto) {
        v.setProgressBar(R.id.w_progreso, 1000, if (f.durMs > 0) (f.posMs * 1000 / f.durMs).toInt().coerceIn(0, 1000) else 0, false)
        if (layout == R.layout.w_grande) {
            // El cronómetro avanza solo, sin repintar el widget cada segundo.
            v.setChronometer(R.id.w_transcurrido, SystemClock.elapsedRealtime() - f.posMs, null, f.suena)
            v.setTextViewText(R.id.w_total, if (f.durMs > 0) formatearTiempo(f.durMs) else "")
        }
    }

    /** Con música cargada el botón la controla; sin nada cargado abre la app. */
    private fun orden(contexto: Context, accion: String, codigo: Int, hayCola: Boolean): PendingIntent =
        if (hayCola) PendingIntent.getBroadcast(contexto, codigo, Intent(contexto, ReceptorControlWidget::class.java).setAction(accion), FLAGS)
        else PendingIntent.getActivity(contexto, 0, abrirApp(contexto), FLAGS)

    /**
     * Fondo según el estilo. El cristal con portada pone la portada desenfocada y encima el velo (oscurece para que el
     * texto se lea y añade el borde y el brillo); sin portada, solo el velo sobre el cristal.
     */
    private fun pintarFondo(v: RemoteViews, estilo: EstiloWidget, esmerilada: Bitmap?) {
        v.setInt(R.id.w_raiz, "setBackgroundResource", if (estilo == EstiloWidget.SOLIDO) R.drawable.w_fondo else R.drawable.w_fondo_cristal)
        val conPortada = estilo == EstiloWidget.CRISTAL_PORTADA && esmerilada != null
        if (conPortada) v.setImageViewBitmap(R.id.w_fondo_portada, esmerilada)
        v.setViewVisibility(R.id.w_fondo_portada, if (conPortada) android.view.View.VISIBLE else android.view.View.GONE)
        v.setViewVisibility(R.id.w_velo, if (estilo == EstiloWidget.CRISTAL_PORTADA) android.view.View.VISIBLE else android.view.View.GONE)
    }

    /**
     * Portada esmerilada: se reduce a 24 px, se difumina (tres pasadas de caja, que se parecen a un desenfoque gaussiano)
     * y se vuelve a ampliar con suavizado. Un poco más saturada, como el cristal de iOS.
     */
    private fun desenfocar(b: Bitmap): Bitmap {
        val lado = 24
        val peq = Bitmap.createScaledBitmap(b, lado, lado, true).copy(Bitmap.Config.ARGB_8888, true)
        val px = IntArray(lado * lado)
        peq.getPixels(px, 0, lado, 0, 0, lado, lado)
        repeat(3) { cajaHorizontal(px, lado); cajaVertical(px, lado) }
        for (i in px.indices) px[i] = saturar(px[i], 1.25f)
        peq.setPixels(px, 0, lado, 0, 0, lado, lado)
        return Bitmap.createScaledBitmap(peq, 256, 256, true)
    }

    /** Media de cada píxel con sus vecinos a 2 de distancia (los bordes se repiten). */
    private fun cajaHorizontal(px: IntArray, lado: Int) {
        val fila = IntArray(lado)
        for (y in 0 until lado) {
            for (x in 0 until lado) fila[x] = px[y * lado + x]
            for (x in 0 until lado) px[y * lado + x] = media(IntArray(5) { k -> fila[(x + k - 2).coerceIn(0, lado - 1)] })
        }
    }

    private fun cajaVertical(px: IntArray, lado: Int) {
        val col = IntArray(lado)
        for (x in 0 until lado) {
            for (y in 0 until lado) col[y] = px[y * lado + x]
            for (y in 0 until lado) px[y * lado + x] = media(IntArray(5) { k -> col[(y + k - 2).coerceIn(0, lado - 1)] })
        }
    }

    private fun media(c: IntArray): Int {
        var r = 0; var g = 0; var b = 0
        for (p in c) { r += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF }
        return (0xFF shl 24) or ((r / c.size) shl 16) or ((g / c.size) shl 8) or (b / c.size)
    }

    private fun saturar(p: Int, factor: Float): Int {
        val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
        val gris = 0.299f * r + 0.587f * g + 0.114f * b
        fun c(v: Int) = (gris + (v - gris) * factor).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (c(r) shl 16) or (c(g) shl 8) or c(b)
    }

    private fun redondear(b: Bitmap): Bitmap {
        val salida = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(salida)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = b.width * 0.14f
        c.drawRoundRect(RectF(0f, 0f, b.width.toFloat(), b.height.toFloat()), r, r, p)
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        c.drawBitmap(b, 0f, 0f, p)
        return salida
    }
}
