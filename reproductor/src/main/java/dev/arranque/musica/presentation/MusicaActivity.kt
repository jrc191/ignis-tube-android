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

/** Pantalla Música (Compose, MVVM): biblioteca, listas, reproductor, letra y ecualizador. */
class MusicaActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Ajustes.iniciar(this)
        // Análisis de tempo, tonalidad y final del sonido mientras carga (si no está ya programado, se programa).
        dev.arranque.musica.trabajo.AnalisisBiblioteca.programar(this, Ajustes.analisisAlCargar)
        if (Ajustes.analisisAlCargar) dev.arranque.musica.trabajo.AnalisisBiblioteca.alActualizar(this)
        // La notificación multimedia necesita este permiso en Android 13+; si se deniega, la música suena igual.
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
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
            TemaMusica(acento) { MusicaApp(bib, rep, alSalir = { finish() }) }
        }
    }
}
