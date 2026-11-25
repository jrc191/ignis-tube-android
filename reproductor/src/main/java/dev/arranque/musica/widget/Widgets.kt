package dev.arranque.musica.widget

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
            // Nada cargado (la app se había cerrado): se abre la app para elegir qué sonar.
            try { contexto.startActivity(abrirApp(contexto).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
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

    companion object {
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

    /** Guarda lo último que sonó para que los widgets lo sigan mostrando aunque la app se cierre. */
    fun recordar(contexto: Context, titulo: String?, artista: String?, album: String?, uri: String?) {
        contexto.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("titulo", titulo).putString("artista", artista).putString("album", album).putString("uri", uri).apply()
    }

    private fun ids(contexto: Context): Map<Int, IntArray> {
        val g = AppWidgetManager.getInstance(contexto)
        val barra = g.getAppWidgetIds(ComponentName(contexto, WidgetBarra::class.java))
        val grande = g.getAppWidgetIds(ComponentName(contexto, WidgetGrande::class.java))
        return buildMap { if (barra.isNotEmpty()) put(R.layout.w_barra, barra); if (grande.isNotEmpty()) put(R.layout.w_grande, grande) }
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
            a?.titulo ?: prefs.getString("titulo", null), a?.artista ?: prefs.getString("artista", null), a?.album ?: prefs.getString("album", null),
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
        ambito.launch {
            try {
                val portada = f.uri?.let { try { EtiquetasAudio.portada(app, Uri.parse(it), 240)?.let(::redondear) } catch (_: Exception) { null } }
                val gestor = AppWidgetManager.getInstance(app)
                for ((layout, lista) in destinos) {
                    val v = RemoteViews(app.packageName, layout)
                    v.setTextViewText(R.id.w_titulo, f.titulo ?: "Ignis Música")
                    if (portada != null) v.setImageViewBitmap(R.id.w_portada, portada) else v.setImageViewResource(R.id.w_portada, R.mipmap.ic_launcher)
                    v.setImageViewResource(R.id.w_play, if (f.suena) R.drawable.w_pause else R.drawable.w_play)
                    v.setOnClickPendingIntent(R.id.w_raiz, PendingIntent.getActivity(app, 0, abrirApp(app), FLAGS))
                    v.setOnClickPendingIntent(R.id.w_anterior, orden(app, ReceptorControlWidget.ACCION_ANTERIOR, 1, f.hayCola))
                    v.setOnClickPendingIntent(R.id.w_play, orden(app, ReceptorControlWidget.ACCION_ALTERNAR, 2, f.hayCola))
                    v.setOnClickPendingIntent(R.id.w_siguiente, orden(app, ReceptorControlWidget.ACCION_SIGUIENTE, 3, f.hayCola))
                    if (layout == R.layout.w_grande) {
                        v.setTextViewText(R.id.w_artista, listOfNotNull(f.artista, f.album?.takeIf { it.isNotBlank() }).joinToString(" · ").ifEmpty { "Toca para elegir música" })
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
