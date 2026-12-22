package dev.arranque.musica.tele

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import dev.arranque.musica.presentation.ContenedorMusica
import java.util.Locale

/**
 * Dictado por voz de la búsqueda. Escucha dentro de la app con el reconocedor de la tele (el del Asistente en Google TV, que
 * usa el micrófono del mando); si la tele no lo deja usar así, abre su ventana de voz. Mientras se habla, la música se para.
 */
internal class Dictado(private val ctx: Context, private val conServicio: Boolean, private val conVentana: Boolean) {
    /** Escuchando ahora. */
    var escuchando by mutableStateOf(false)
        private set
    /** Cómo de alto se habla, de 0 a 1. */
    var nivel by mutableFloatStateOf(0f)
        private set
    /** Por qué no ha salido, para decirlo donde se escribe. */
    var aviso by mutableStateOf<String?>(null)
        private set

    var alTexto: (String) -> Unit = {}
    var alAcabar: (String) -> Unit = {}
    var pedirPermiso: () -> Unit = {}
    var abrirVentana: (Intent) -> Unit = {}

    private var reconocedor: SpeechRecognizer? = null
    private var estabaSonando = false
    private var entendido: String? = null

    fun pulsar() { if (escuchando) parar() else empezar() }

    fun empezar() {
        aviso = null
        when {
            !conServicio -> ventana()
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED -> pedirPermiso()
            else -> escuchar()
        }
    }

    fun alPermiso(dado: Boolean) {
        if (dado) escuchar() else if (conVentana) ventana() else aviso = "Sin permiso para usar el micrófono"
    }

    /** Lo que devuelve la ventana de voz de la tele. */
    fun alVolver(codigo: Int, datos: Intent?) {
        val texto = if (codigo == Activity.RESULT_OK) datos?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() else null
        if (!texto.isNullOrBlank()) alAcabar(texto.trim())
    }

    /** Deja de escuchar y busca lo que se haya entendido hasta ahora. */
    fun parar() { val t = entendido; soltar(); if (t != null) alAcabar(t) }

    private fun peticion() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.packageName)

    private fun ventana() {
        if (!conVentana) { aviso = "Esta tele no permite dictar"; return }
        try { abrirVentana(peticion().putExtra(RecognizerIntent.EXTRA_PROMPT, "Di una canción o un artista")) } catch (_: Exception) { aviso = "Esta tele no permite dictar" }
    }

    private fun escuchar() {
        soltar()
        val r = try { SpeechRecognizer.createSpeechRecognizer(ctx) } catch (_: Exception) { return ventana() }
        reconocedor = r
        val motor = ContenedorMusica.obtener(ctx).reproductor
        estabaSonando = motor.estado.value.reproduciendo
        if (estabaSonando) motor.alternar()
        escuchando = true
        r.setRecognitionListener(object : RecognitionListener {
            override fun onPartialResults(partialResults: Bundle?) { leer(partialResults)?.let { entendido = it; alTexto(it) } }
            override fun onResults(results: Bundle?) {
                val t = leer(results)
                soltar()
                if (t != null) alAcabar(t) else aviso = "No te he entendido. Prueba otra vez."
            }
            override fun onError(error: Int) {
                soltar()
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> aviso = "No te he oído. Prueba otra vez."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> aviso = "Sin conexión para reconocer la voz"
                    // El servicio está, pero no para otras apps: queda la ventana de la tele.
                    else -> if (conVentana) ventana() else aviso = "No se pudo usar el micrófono"
                }
            }
            override fun onRmsChanged(rmsdB: Float) { nivel = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f) }
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        try { r.startListening(peticion()) } catch (_: Exception) { soltar(); ventana() }
    }

    private fun leer(b: Bundle?): String? = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }

    /** Suelta el micrófono y devuelve la música a como estaba. */
    fun soltar() {
        reconocedor?.let { r -> try { r.setRecognitionListener(null); r.destroy() } catch (_: Exception) {} }
        reconocedor = null
        nivel = 0f
        entendido = null
        escuchando = false
        if (estabaSonando) {
            estabaSonando = false
            val motor = ContenedorMusica.obtener(ctx).reproductor
            if (!motor.estado.value.reproduciendo) motor.alternar()
        }
    }

    companion object {
        /** El botón de buscar o de voz del mando, pulsado en cualquier pantalla: lleva a Explorar y empieza a escuchar. */
        var pedido by mutableStateOf(false)
    }
}

/** El dictado de esta pantalla, o null si la tele no puede. `alTexto` recibe lo que se va entendiendo y `alAcabar`, lo final. */
@Composable
internal fun rememberDictado(alTexto: (String) -> Unit, alAcabar: (String) -> Unit): Dictado? {
    val ctx = LocalContext.current.applicationContext
    val d = remember {
        val servicio = SpeechRecognizer.isRecognitionAvailable(ctx)
        val ventana = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).resolveActivity(ctx.packageManager) != null
        if (servicio || ventana) Dictado(ctx, servicio, ventana) else null
    }
    val permiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { d?.alPermiso(it) }
    val ventana = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { d?.alVolver(it.resultCode, it.data) }
    val texto by rememberUpdatedState(alTexto)
    val acabar by rememberUpdatedState(alAcabar)
    DisposableEffect(d) {
        d?.alTexto = { texto(it) }
        d?.alAcabar = { acabar(it) }
        d?.pedirPermiso = { permiso.launch(Manifest.permission.RECORD_AUDIO) }
        d?.abrirVentana = { ventana.launch(it) }
        onDispose { d?.soltar() }
    }
    return d
}
