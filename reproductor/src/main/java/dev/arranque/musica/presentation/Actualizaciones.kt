package dev.arranque.musica.presentation

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arranque.musica.domain.ArchivoPublicado
import dev.arranque.musica.domain.Publicacion
import dev.arranque.musica.domain.Versiones
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

/**
 * Avisos de nuevas versiones (Ajustes → Novedades, apagado de serie). Solo pide a GitHub la lista pública de versiones
 * publicadas de Ignis: no envía nada del móvil ni de la música, y como mucho lo hace una vez al día.
 */
object Actualizaciones {
    private const val REPO = "jrc191/ignis-music-android"
    private const val API = "https://api.github.com/repos/$REPO/releases?per_page=15"
    const val PAGINA = "https://github.com/$REPO/releases"
    private const val UN_DIA_MS = 24L * 60 * 60 * 1000

    /** Versión nueva encontrada y pendiente de mostrar. */
    var disponible by mutableStateOf<Publicacion?>(null); private set
    var comprobando by mutableStateOf(false); private set
    /** Resultado de la última comprobación hecha a mano, para enseñarlo en Ajustes. */
    var estado by mutableStateOf<String?>(null); private set

    fun versionInstalada(ctx: Context): String =
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull().orEmpty()

    /** Al abrir la app: comprueba si el aviso está activado y hace más de un día de la última vez. */
    suspend fun alAbrir(ctx: Context) {
        if (!Ajustes.avisarVersiones) return
        if (System.currentTimeMillis() - Ajustes.ultimaComprobacionVersiones < UN_DIA_MS) return
        comprobar(ctx, aMano = false)
    }

    suspend fun comprobar(ctx: Context, aMano: Boolean) {
        if (comprobando) return
        comprobando = true
        try {
            val publicadas = withContext(Dispatchers.IO) { descargar() }
            Ajustes.fijarUltimaComprobacionVersiones(System.currentTimeMillis())
            val actual = versionInstalada(ctx)
            // A mano se enseña aunque se hubiera omitido: es lo que se ha pedido.
            val nueva = Versiones.novedad(actual, publicadas, omitida = if (aMano) null else Ajustes.versionOmitida)
            disponible = nueva
            estado = if (nueva != null) "Hay una versión nueva: ${nueva.etiqueta}" else "Tienes la última versión ($actual)"
        } catch (_: Exception) {
            estado = "No se ha podido comprobar. Revisa la conexión e inténtalo más tarde"
        } finally {
            comprobando = false
        }
    }

    fun cerrar() { disponible = null }

    fun omitir(p: Publicacion) {
        Ajustes.fijarVersionOmitida(p.etiqueta)
        disponible = null
    }

    private fun descargar(): List<Publicacion> {
        val c = URL(API).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.setRequestProperty("User-Agent", "IgnisMusica")
            if (c.responseCode != 200) error("HTTP ${c.responseCode}")
            val texto = c.inputStream.bufferedReader().use { it.readText() }
            val a = JSONArray(texto)
            return (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                val archivos = o.optJSONArray("assets")?.let { l ->
                    (0 until l.length()).mapNotNull { j ->
                        val f = l.optJSONObject(j) ?: return@mapNotNull null
                        ArchivoPublicado(f.optString("name"), f.optString("browser_download_url"), f.optLong("size"))
                    }
                }.orEmpty()
                Publicacion(
                    etiqueta = o.optString("tag_name"),
                    nombre = o.optString("name").ifBlank { o.optString("tag_name") },
                    notas = o.optString("body"),
                    previa = o.optBoolean("prerelease"),
                    borrador = o.optBoolean("draft"),
                    url = o.optString("html_url").ifBlank { PAGINA },
                    archivos = archivos,
                )
            }
        } finally {
            c.disconnect()
        }
    }
}

/** Diálogo con la versión nueva: novedades, tamaño del APK y botón de descarga (se abre en el navegador). */
@Composable
fun AvisoActualizacion() {
    val p = Actualizaciones.disponible ?: return
    val ctx = LocalContext.current
    val apk = Versiones.apk(p)
    fun abrir(url: String) {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    Dialogo(
        onDismissRequest = { Actualizaciones.cerrar() },
        title = { Text("Ignis Música ${p.version ?: p.etiqueta}", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                Text(
                    buildString {
                        append("Tienes la ${Actualizaciones.versionInstalada(ctx)}")
                        if (apk != null && apk.bytes > 0) append(" · APK de ${Versiones.tamano(apk.bytes)}")
                        if (p.previa) append(" · versión de prueba")
                    },
                    fontSize = 13.sp, color = Paleta.TextoSec,
                )
                val notas = Versiones.notasLegibles(p.notas)
                if (notas.isNotEmpty()) Text(notas, Modifier.padding(top = 12.dp), fontSize = 14.sp, color = Paleta.Texto)
            }
        },
        confirmButton = {
            TextButton(onClick = { abrir(apk?.url ?: p.url); Actualizaciones.cerrar() }) {
                Text(if (apk != null) "Descargar" else "Ver en GitHub", color = Paleta.Primario, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = { Actualizaciones.omitir(p) }) { Text("Omitir esta versión", color = Paleta.TextoSec) }
        },
    )
}
