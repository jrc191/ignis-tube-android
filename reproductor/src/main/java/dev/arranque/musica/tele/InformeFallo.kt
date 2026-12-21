package dev.arranque.musica.tele

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Process
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File

/**
 * Ignis Tube TV: si la app se cierra por un error, lo guarda y, al abrirla otra vez, lo enseña en pantalla (sin arrancar
 * nada más) para poder fotografiarlo. En la tele no suele haber `adb` a mano. Solo en el APK de la tele.
 */
object InformeFallo {
    private fun archivo(c: Context) = File(c.filesDir, "ultimo_fallo.txt")

    fun activo(c: Context): Boolean = c.packageName.startsWith("dev.arranque.tube.tele")

    fun instalar(c: Context) {
        val app = c.applicationContext
        val anterior = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { hilo, error ->
            try {
                val version = try { app.packageManager.getPackageInfo(app.packageName, 0).versionName } catch (_: Exception) { "?" }
                archivo(app).writeText(
                    "Ignis Tube TV $version · ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · " +
                        "${Build.SUPPORTED_ABIS.joinToString()}\nHilo: ${hilo.name}\n\n${error.stackTraceToString()}",
                )
            } catch (_: Exception) {}
            anterior?.uncaughtException(hilo, error)
        }
    }

    fun pendiente(c: Context): String? = try { archivo(c).takeIf { it.exists() }?.readText() } catch (_: Exception) { null }

    /** Enseña el error con vistas sencillas (sin Compose ni nada de la app, por si el fallo está ahí). */
    fun mostrar(a: Activity, texto: String) {
        val caja = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 32, 48, 32)
            setBackgroundColor(Color.BLACK)
        }
        caja.addView(TextView(a).apply {
            text = "Ignis Tube TV se cerró por un error. Haz una foto de esta pantalla y pásala. Después pulsa «Seguir»."
            setTextColor(Color.WHITE)
            textSize = 20f
        })
        val seguir = Button(a).apply {
            text = "Seguir"
            setOnClickListener {
                archivo(a).delete()
                // Arranca la app de nuevo, ya sin el informe (el proceso se reinicia para iniciarlo todo).
                a.startActivity(a.intent)
                a.finish()
                Process.killProcess(Process.myPid())
            }
        }
        caja.addView(seguir)
        caja.addView(ScrollView(a).apply {
            addView(TextView(a).apply {
                text = texto
                setTextColor(Color.rgb(255, 200, 200))
                typeface = Typeface.MONOSPACE
                textSize = 12f
                setTextIsSelectable(true)
            })
        })
        a.setContentView(caja)
        seguir.requestFocus()
    }
}
