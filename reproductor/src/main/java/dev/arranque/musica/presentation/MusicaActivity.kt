package dev.arranque.musica.presentation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import dev.arranque.musica.intro.ConIntro
import dev.arranque.musica.intro.Intro
import kotlinx.coroutines.launch

/** Pantalla Música (Compose, MVVM): biblioteca, listas, reproductor, letra y ecualizador. */
class MusicaActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Ignis Tube TV: el error de la vez anterior, en pantalla, antes de arrancar nada.
        if (dev.arranque.musica.tele.InformeFallo.activo(this)) {
            dev.arranque.musica.tele.InformeFallo.pendiente(this)?.let { dev.arranque.musica.tele.InformeFallo.mostrar(this, it); return }
        }
        enableEdgeToEdge()
        Ajustes.iniciar(this)
        // Fondo de la ventana con el lienzo del tema elegido en la app: sin destellos de otro color al girar o volver.
        val oscuro = when (Ajustes.tema) {
            ModoTema.OSCURO -> true
            ModoTema.CLARO -> false
            ModoTema.SISTEMA -> (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        }
        val cristal = Ajustes.estilo == EstiloApp.CRISTAL
        val lienzo = when { Ajustes.estilo == EstiloApp.PRISMA -> if (oscuro) 0xFF101113 else 0xFFF4F5F6; !oscuro -> if (cristal) 0xFFF2F2F7 else 0xFFF6F8FB; Ajustes.amoled || cristal -> 0xFF000000; else -> 0xFF0E1116 }.toInt()
        // Ignis Tube: abierta desde la notificación de novedades de un artista.
        // Al volver desde Recientes o tras cerrarla Android, el acceso directo con el que se abrió ya se hizo.
        if (savedInstanceState != null || intent.flags and android.content.Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) intent.removeExtra(dev.arranque.musica.tube.Aperturas.EXTRA_ACCESO)
        dev.arranque.musica.tube.Aperturas.desde(intent)
        if (!dev.arranque.musica.tele.Tele.activa) dev.arranque.musica.widget.AccesosDelIcono.poner(this)
        Intro.preparar(recreada = savedInstanceState != null, conDestino = dev.arranque.musica.tube.Aperturas.run { artista.value != null || acceso.value != null })
        // La intro empieza en negro.
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(if (Intro.visible) android.graphics.Color.BLACK else lienzo))
        // Análisis de tempo, tonalidad y final del sonido mientras carga (si no está ya programado, se programa).
        dev.arranque.musica.trabajo.AnalisisBiblioteca.programar(this, Ajustes.analisisAlCargar)
        if (Ajustes.analisisAlCargar) dev.arranque.musica.trabajo.AnalisisBiblioteca.alActualizar(this)
        dev.arranque.musica.trabajo.AvisoVersiones.programar(this, Ajustes.avisarVersiones)
        if (savedInstanceState == null) ensenarActualizacion(intent)
        if (!Intro.visible) pedirNotificaciones()
        val proveedor = ViewModelProvider(this, ContenedorMusica.fabrica(this))
        val bib = proveedor[BibliotecaViewModel::class.java]
        val rep = proveedor[ReproductorViewModel::class.java]
        setContent {
            // Con «Color según la canción», el acento de toda la app sale de la portada de lo que suena.
            val uri by rep.uriActual.collectAsState()
            val ctx = androidx.compose.ui.platform.LocalContext.current.applicationContext
            var acento by remember { mutableStateOf<androidx.compose.ui.graphics.Color?>(null) }
            LaunchedEffect(uri, Ajustes.colorSegunCancion) {
                acento = if (!Ajustes.colorSegunCancion) null else uri?.let { ColorPortada.deUri(ctx, it) } ?: acento.takeIf { uri != null }
            }
            TemaMusica(acento) {
                ConIntro(alTerminar = {
                    window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(lienzo))
                    pedirNotificaciones()
                }) { MusicaApp(bib, rep, alSalir = { finish() }) }
                if (!Intro.visible && !dev.arranque.musica.intro.Tutorial.visible) AvisoActualizacion()
            }
        }
    }

    /** La notificación multimedia necesita este permiso en Android 13+; si se deniega, la música suena igual. */
    private fun pedirNotificaciones() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onStart() {
        super.onStart()
        if (!dev.arranque.musica.tele.Tele.activa) dev.arranque.musica.compartir.EstadoCompartir.iniciarSiHayAparatos(applicationContext)
    }

    // Se mira cada vez que se vuelve a la app: con la música puesta puede pasar días sin arrancar de cero.
    override fun onResume() {
        super.onResume()
        Actualizaciones.enPantalla = true
        lifecycleScope.launch { Actualizaciones.alVolver(applicationContext) }
    }

    override fun onPause() {
        Actualizaciones.enPantalla = false
        super.onPause()
    }

    private fun ensenarActualizacion(i: android.content.Intent?) {
        if (i?.getBooleanExtra(dev.arranque.musica.trabajo.AvisoVersiones.EXTRA, false) == true) lifecycleScope.launch { Actualizaciones.comprobar(applicationContext, aMano = true) }
    }

    @android.annotation.SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean = Intro.tecla(event) || volumenDelOtro(event) || super.dispatchKeyEvent(event)

    /** Ignis Tube: con la música en otro aparato, los botones de volumen cambian el de allí. */
    private fun volumenDelOtro(event: android.view.KeyEvent): Boolean {
        val paso = when (event.keyCode) {
            android.view.KeyEvent.KEYCODE_VOLUME_UP -> 5
            android.view.KeyEvent.KEYCODE_VOLUME_DOWN -> -5
            else -> return false
        }
        val rep = ContenedorMusica.existente()?.reproductor ?: return false
        val v = rep.otro?.estado?.volumen ?: return false
        if (event.action == android.view.KeyEvent.ACTION_DOWN) rep.volumenDelOtro(v + paso)
        return true
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        ensenarActualizacion(intent)
        dev.arranque.musica.tube.Aperturas.desde(intent)
    }
}
