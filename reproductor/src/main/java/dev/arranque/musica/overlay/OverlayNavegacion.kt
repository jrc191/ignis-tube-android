package dev.arranque.musica.overlay

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.PowerManager
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import dev.arranque.musica.R
import dev.arranque.musica.player.MotorMusica
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Mini controlador flotante: anterior, play/pausa y siguiente, translúcido, encima de las apps de navegación (Waze, Google Maps…).
 *
 * Solo funciona si el usuario lo activó y concedió los dos permisos. Lo único que se lee de otras apps es cuál está en primer plano,
 * y solo para decidir si se muestra o no: no se guarda ni se envía.
 */
object OverlayNavegacion {
    private var tarea: Job? = null
    private var alcance: CoroutineScope? = null
    private var vista: View? = null
    private var saliendo: View? = null
    private var botonPlay: ImageButton? = null
    private var params: WindowManager.LayoutParams? = null
    private var iconoCancion: android.widget.ImageView? = null
    private var textoCancion: TextView? = null
    private var tituloActual: String? = null
    private var uriActual: String? = null

    fun iniciar(contexto: Context, motor: MotorMusica, ambito: CoroutineScope) {
        if (tarea != null || !Distribucion.overlayPermitido(contexto)) return
        val app = contexto.applicationContext
        alcance = ambito
        tarea = ambito.launch {
            val detector = DetectorPrimerPlano(app)
            // El icono de play/pausa sigue al reproductor al instante.
            launch { motor.estado.map { it.reproduciendo }.distinctUntilChanged().collect { suena -> botonPlay?.setImageResource(if (suena) R.drawable.w_pause else R.drawable.w_play) } }
            // La cabecera lleva la portada y el título de la canción que suena, y cambian con ella.
            launch {
                motor.estado.map { it.actual }.distinctUntilChanged { a, b -> a?.id == b?.id }.collect { c ->
                    tituloActual = c?.titulo; uriActual = c?.uri
                    pintarCancion(app)
                }
            }
            while (true) {
                val debeMostrarse = try { evaluar(app, motor, detector) } catch (_: Exception) { false }
                if (debeMostrarse) mostrar(app, motor) else ocultar(app)
                delay(if (ConfigOverlay.activo(app)) 1200 else 5000)
            }
        }
    }

    private suspend fun evaluar(app: Context, motor: MotorMusica, detector: DetectorPrimerPlano): Boolean {
        if (!ConfigOverlay.activo(app) || !ConfigOverlay.permisosConcedidos(app)) return false
        if (motor.estado.value.cola.isEmpty()) return false
        if (!(app.getSystemService(PowerManager::class.java)?.isInteractive ?: true)) return false   // pantalla apagada
        val paquete = withContext(Dispatchers.Default) { detector.primerPlano() } ?: return false
        if (paquete == app.packageName) return false
        if (ConfigOverlay.cualquierApp(app)) return paquete !in excluidos(app)
        return paquete in ConfigOverlay.apps(app)
    }

    /** En el modo «cualquier app» no tiene sentido sobre el escritorio ni sobre la barra del sistema. */
    private fun excluidos(app: Context): Set<String> {
        val inicio = app.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName
        return setOfNotNull(inicio, "com.android.systemui")
    }

    /** La animación del mini controlador está activa (se lee de los ajustes de la app; el servicio puede arrancar sin la pantalla). */
    private fun animar(app: Context): Boolean {
        dev.arranque.musica.presentation.Ajustes.iniciar(app)
        return dev.arranque.musica.presentation.Animacion.OVERLAY.activa
    }

    private fun mostrar(app: Context, motor: MotorMusica) {
        if (vista != null) return
        val wm = app.getSystemService(WindowManager::class.java)
        // Si la ventana anterior aún estaba haciendo la animación de salida, la retiramos ya para no duplicarla.
        saliendo?.let { v ->
            saliendo = null
            v.animate().cancel()
            try { wm.removeView(v) } catch (_: Exception) {}
        }
        val d = app.resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val opacidad = ConfigOverlay.opacidad(app)
        // Mismos colores que el tema elegido en la app (claro u oscuro), no siempre oscuro.
        val ajustes = dev.arranque.musica.presentation.Ajustes
        val oscuro = when (ajustes.tema) {
            dev.arranque.musica.presentation.ModoTema.OSCURO -> true
            dev.arranque.musica.presentation.ModoTema.CLARO -> false
            dev.arranque.musica.presentation.ModoTema.SISTEMA ->
                (app.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        }
        val colorFondo = when {
            !oscuro -> Color.argb(205, 246, 248, 251)
            ajustes.amoled -> Color.argb(190, 0, 0, 0)
            else -> Color.argb(170, 14, 17, 22)
        }
        val colorTexto = if (oscuro) Color.argb(220, 238, 241, 246) else Color.argb(220, 16, 21, 28)
        val colorAsa = if (oscuro) Color.argb(200, 238, 241, 246) else Color.argb(200, 16, 21, 28)
        val colorIcono = if (oscuro) Color.rgb(238, 241, 246) else Color.rgb(16, 21, 28)

        // Cabecera mínima (portada y título de la canción que suena) encima de la fila de controles.
        val raiz = LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(10), px(6), px(10), px(4))
            background = GradientDrawable().apply { cornerRadius = px(26).toFloat(); setColor(colorFondo) }
        }
        val cabecera = LinearLayout(app).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(android.widget.ImageView(app).apply {
                layoutParams = LinearLayout.LayoutParams(px(16), px(16)); contentDescription = null
                scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                outlineProvider = object : android.view.ViewOutlineProvider() {
                    override fun getOutline(v: View, o: android.graphics.Outline) { o.setRoundRect(0, 0, v.width, v.height, 3 * d) }
                }
                clipToOutline = true
                iconoCancion = this
            })
            addView(TextView(app).apply {
                textSize = 10f; setTextColor(colorTexto)
                maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; maxWidth = px(150)
                setPadding(px(5), 0, 0, 0)
                textoCancion = this
            })
        }
        val fila = LinearLayout(app).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val asa = TextView(app).apply {
            text = "⋮"; setTextColor(colorAsa); textSize = 22f; gravity = Gravity.CENTER
            minimumWidth = px(26); minimumHeight = px(44)
            contentDescription = "Mover el mini controlador"
        }
        fun boton(icono: Int, descripcion: String, lado: Int, fondo: Int? = null, alPulsar: () -> Unit) = ImageButton(app).apply {
            setImageResource(icono); contentDescription = descripcion
            if (fondo != null) setBackgroundResource(fondo) else { background = null; imageTintList = android.content.res.ColorStateList.valueOf(colorIcono) }
            layoutParams = LinearLayout.LayoutParams(px(lado), px(lado)).apply { marginStart = px(2) }
            setOnClickListener { alPulsar() }
            // Respuesta táctil: el botón se encoge un instante al pulsarlo (útil para confirmarlo de reojo mientras se conduce).
            setOnTouchListener { v, e ->
                if (animar(app)) when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(dev.arranque.musica.presentation.ms(70).toLong()).start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(dev.arranque.musica.presentation.ms(140).toLong()).start()
                }
                false
            }
        }
        fila.addView(asa)
        fila.addView(boton(R.drawable.w_prev, "Canción anterior", 42) { motor.anterior() })
        val play = boton(if (motor.estado.value.reproduciendo) R.drawable.w_pause else R.drawable.w_play, "Reproducir o pausar", 46, R.drawable.w_boton_play) { motor.alternar() }
        fila.addView(play)
        fila.addView(boton(R.drawable.w_next, "Canción siguiente", 42) { motor.siguiente() })
        raiz.addView(cabecera)
        raiz.addView(fila)

        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            alpha = opacidad
            val pos = ConfigOverlay.posicion(app)
            x = pos?.first ?: px(12)
            y = pos?.second ?: (app.resources.displayMetrics.heightPixels * 0.30f).toInt()
        }

        // Se arrastra desde el asa (⋮); los botones solo pulsan, así que no se mueve sin querer.
        var ox = 0f; var oy = 0f; var px0 = 0; var py0 = 0
        asa.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { ox = e.rawX; oy = e.rawY; px0 = p.x; py0 = p.y; true }
                MotionEvent.ACTION_MOVE -> {
                    p.x = (px0 + (e.rawX - ox)).toInt().coerceAtLeast(0); p.y = (py0 + (e.rawY - oy)).toInt().coerceAtLeast(0)
                    try { wm.updateViewLayout(raiz, p) } catch (_: Exception) {}
                    true
                }
                MotionEvent.ACTION_UP -> { ConfigOverlay.fijarPosicion(app, p.x, p.y); true }
                else -> false
            }
        }
        try {
            wm.addView(raiz, p)
            // Entrada: aparece y crece un poco (0,92 → 1).
            if (animar(app)) {
                raiz.alpha = 0f; raiz.scaleX = 0.92f; raiz.scaleY = 0.92f
                raiz.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(dev.arranque.musica.presentation.ms(180).toLong()).start()
            }
            alcance?.launch { pintarCancion(app) }
            vista = raiz; botonPlay = play; params = p
        } catch (_: Exception) {
            // Sin permiso (o el sistema lo rechaza): no se muestra y no pasa nada.
        }
    }

    private fun ocultar(app: Context) {
        val v = vista ?: return
        vista = null; botonPlay = null; params = null; iconoCancion = null; textoCancion = null
        v.animate().cancel()
        val quitar = {
            if (saliendo === v) saliendo = null
            try { app.getSystemService(WindowManager::class.java).removeView(v) } catch (_: Exception) {}
        }
        // Salida: se desvanece y encoge antes de quitar la ventana.
        if (animar(app) && v.isAttachedToWindow) {
            saliendo = v
            v.animate().alpha(0f).scaleX(0.92f).scaleY(0.92f).setDuration(dev.arranque.musica.presentation.ms(150).toLong()).withEndAction { quitar() }.start()
        } else quitar()
    }

    /** Pone el título y la portada de la canción actual en la cabecera (si la ventana está visible). */
    private suspend fun pintarCancion(app: Context) {
        textoCancion?.text = tituloActual ?: ""
        val uri = uriActual
        val icono = iconoCancion ?: return
        if (uri == null) { icono.setImageDrawable(null); return }
        val bmp = withContext(Dispatchers.IO) { try { dev.arranque.musica.data.EtiquetasAudio.portada(app, android.net.Uri.parse(uri), 64) } catch (_: Exception) { null } }
        if (uri == uriActual) { if (bmp != null) icono.setImageBitmap(bmp) else icono.setImageResource(R.mipmap.ic_launcher) }
    }
}

/**
 * Averigua qué app está en primer plano con el «Acceso al uso» del sistema. Lee los eventos desde la última consulta y se queda
 * con la última app que pasó a primer plano; no guarda historial.
 */
private class DetectorPrimerPlano(contexto: Context) {
    private val um = contexto.getSystemService(UsageStatsManager::class.java)
    private var desde = System.currentTimeMillis() - 2 * 3600_000L
    private var actual: String? = null

    fun primerPlano(): String? {
        val ahora = System.currentTimeMillis()
        try {
            val eventos = um.queryEvents(desde, ahora)
            val e = UsageEvents.Event()
            while (eventos.hasNextEvent()) {
                eventos.getNextEvent(e)
                if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) actual = e.packageName
            }
            desde = ahora
        } catch (_: Exception) {
        }
        return actual
    }
}
