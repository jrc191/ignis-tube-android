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
import dev.arranque.musica.tele.Tele
import dev.arranque.musica.domain.ArchivoPublicado
import dev.arranque.musica.domain.Publicacion
import dev.arranque.musica.domain.Versiones
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

/**
 * Avisos de nuevas versiones (Ajustes → Novedades, apagado de serie). Solo pide a GitHub la lista pública de versiones
 * publicadas de Ignis Tube: no envía nada del móvil ni de la música. Con la app a la vista sale un diálogo; si no, una
 * notificación ([dev.arranque.musica.trabajo.AvisoVersiones]).
 *
 * Ignis Tube: las versiones están en un repo público aparte, solo con los APK (el del código es privado y GitHub no
 * deja leerlo sin sesión). El APK de prueba sigue el canal de pruebas («movil-prueba», «tele-prueba»); la tele, su APK.
 */
object Actualizaciones {
    private const val REPO = "jrc191/ignis-tube-versiones"
    private const val API = "https://api.github.com/repos/$REPO/releases?per_page=15"
    const val PAGINA = "https://github.com/$REPO/releases"

    /** Versión nueva encontrada y pendiente de mostrar. */
    var disponible by mutableStateOf<Publicacion?>(null); private set
    /** Su APK para este aparato (móvil o tele, su arquitectura, prueba o estable). */
    var apk by mutableStateOf<ArchivoPublicado?>(null); private set
    var comprobando by mutableStateOf(false); private set
    /** Resultado de la última comprobación hecha a mano, para enseñarlo en Ajustes. */
    var estado by mutableStateOf<String?>(null); private set

    fun versionInstalada(ctx: Context): String =
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull().orEmpty()

    /** El versionCode: en los APK de prueba, el número de la compilación de la CI. */
    @Suppress("DEPRECATION")
    fun codigoInstalado(ctx: Context): Long = runCatching {
        val i = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        if (android.os.Build.VERSION.SDK_INT >= 28) i.longVersionCode else i.versionCode.toLong()
    }.getOrDefault(0L)

    private fun deTele(ctx: Context) = ctx.packageName.startsWith("dev.arranque.tube.tele")

    private fun dePc(ctx: Context) = ctx.packageName.startsWith("dev.arranque.tube.pc")

    private fun dePrueba(ctx: Context) = ctx.packageName.endsWith(".prueba")

    /** Cada compilación de prueba cuenta como una versión; por eso se mira más a menudo. */
    private fun cadaMs(ctx: Context) = if (dePrueba(ctx)) 30L * 60 * 1000 else 6L * 60 * 60 * 1000

    /** La app está a la vista: entonces el aviso es el diálogo, no una notificación. */
    @Volatile var enPantalla = false

    /** Una versión nueva, con su APK para este aparato y lo que la distingue de las demás. */
    class Nueva(val publicacion: Publicacion, val apk: ArchivoPublicado?, val id: String, val texto: String)

    /** Lo que ya se ha cerrado sin instalar: no se vuelve a enseñar solo hasta que se reinicie la app. */
    private var pospuesta: String? = null

    /** Cada vez que la app vuelve a la pantalla (no solo al arrancar): comprueba si toca. */
    suspend fun alVolver(ctx: Context) {
        if (!Ajustes.avisarVersiones || disponible != null) return
        if (System.currentTimeMillis() - Ajustes.ultimaComprobacionVersiones < cadaMs(ctx)) return
        comprobar(ctx, aMano = false)
    }

    /** Pregunta a GitHub; null si ya se tiene la última. Lanza una excepción si no se puede saber. */
    suspend fun buscar(ctx: Context): Nueva? {
        val publicadas = withContext(Dispatchers.IO) { descargar() }
        val tele = deTele(ctx)
        // Canal de pruebas: lo último que compiló la CI para este aparato.
        if (dePrueba(ctx)) return Versiones.pruebaNueva(codigoInstalado(ctx), publicadas, if (tele) "tele-prueba" else if (dePc(ctx)) "windows-prueba" else "movil-prueba", tele)
            ?.let { (p, a) -> Nueva(p, a, a.nombre, "Hay una versión de prueba nueva (${Versiones.numeroPrueba(a.nombre)})") }
        return Versiones.novedad(versionInstalada(ctx), publicadas)
            ?.let { Nueva(it, if (dePc(ctx)) Versiones.instalador(it) else Versiones.apkPara(it, tele, android.os.Build.SUPPORTED_ABIS.toList()), it.etiqueta, "Hay una versión nueva: ${it.etiqueta}") }
    }

    suspend fun comprobar(ctx: Context, aMano: Boolean) {
        if (comprobando) return
        comprobando = true
        try {
            val n = buscar(ctx)
            Ajustes.fijarUltimaComprobacionVersiones(System.currentTimeMillis())
            estado = n?.texto ?: "Tienes la última versión (${if (dePrueba(ctx)) codigoInstalado(ctx) else versionInstalada(ctx)})"
            // A mano se enseña aunque se hubiera omitido o cerrado: es lo que se ha pedido.
            val ensenar = n?.takeIf { aMano || (it.id != Ajustes.versionOmitida && it.id != pospuesta) }
            nueva = ensenar
            apk = ensenar?.apk
            disponible = ensenar?.publicacion
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            estado = "No se ha podido comprobar. Revisa la conexión e inténtalo más tarde"
        } finally {
            comprobando = false
        }
    }

    private var nueva: Nueva? = null

    fun cerrar() { pospuesta = nueva?.id; disponible = null }

    fun omitir() {
        nueva?.let { Ajustes.fijarVersionOmitida(it.id) }
        disponible = null
    }

    private fun descargar(): List<Publicacion> {
        val c = URL(API).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.setRequestProperty("User-Agent", "IgnisTube")
            if (c.responseCode != 200) error("HTTP ${c.responseCode}")
            val texto = c.inputStream.bufferedReader().use { it.readText() }
            val a = JSONArray(texto)
            return (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                val archivos = o.optJSONArray("assets")?.let { l ->
                    (0 until l.length()).mapNotNull { j ->
                        val f = l.optJSONObject(j) ?: return@mapNotNull null
                        ArchivoPublicado(f.optString("name"), f.optString("browser_download_url"), f.optLong("size"), f.optString("digest").substringAfter("sha256:", "").ifEmpty { null })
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

/**
 * Diálogo con la versión nueva: novedades, tamaño del APK y «Descargar e instalar» (se descarga aquí y se abre el
 * instalador de Android; sin pasar el APK a mano, también en la tele).
 */
@Composable
fun AvisoActualizacion() {
    val p = Actualizaciones.disponible ?: return
    val ctx = LocalContext.current
    val ambito = androidx.compose.runtime.rememberCoroutineScope()
    val apk = Actualizaciones.apk ?: if (Tele.enPc) Versiones.instalador(p) else Versiones.apk(p)
    val progreso = Instalador.progreso
    var aviso by androidx.compose.runtime.remember { mutableStateOf<String?>(null) }
    fun abrir(url: String) {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    Dialogo(
        onDismissRequest = { Actualizaciones.cerrar() },
        title = { Text("Ignis Tube ${p.version ?: p.etiqueta}", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                Text(
                    buildString {
                        append("Tienes la ${Actualizaciones.versionInstalada(ctx)}")
                        if (apk != null && apk.bytes > 0) append(if (Tele.enPc) " · " else " · APK de ").append(Versiones.tamano(apk.bytes))
                        if (p.previa) append(" · versión de prueba")
                    },
                    fontSize = 13.sp, color = Paleta.TextoSec,
                )
                if (progreso != null) {
                    LinearProgressIndicator(progress = { progreso }, Modifier.padding(top = 12.dp))
                    Text(if (Tele.enPc && progreso >= 1f) "Instalando…" else "Descargando… ${(progreso * 100).toInt()} %", Modifier.padding(top = 6.dp), fontSize = 13.sp, color = Paleta.TextoSec)
                }
                if (Tele.enPc && apk != null) Text("Ignis Tube se cierra unos segundos y se vuelve a abrir sola, ya actualizada.", Modifier.padding(top = 10.dp), fontSize = 13.sp, color = Paleta.TextoSec)
                aviso?.let { Text(it, Modifier.padding(top = 10.dp), fontSize = 13.sp, color = Paleta.Primario) }
                val notas = Versiones.notasLegibles(p.notas)
                if (notas.isNotEmpty()) Text(notas, Modifier.padding(top = 12.dp), fontSize = 14.sp, color = Paleta.Texto)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (apk == null) { abrir(p.url); Actualizaciones.cerrar() }
                    else ambito.launch { aviso = Instalador.instalar(ctx, apk) }
                },
                enabled = progreso == null,
            ) {
                Text(if (apk != null && Tele.enPc) "Actualizar" else if (apk != null) "Descargar e instalar" else "Ver en GitHub", color = Paleta.Primario, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = { Actualizaciones.omitir() }) { Text("Omitir esta versión", color = Paleta.TextoSec) }
        },
    )
}

/**
 * Descarga el APK de una actualización y abre el instalador de Android, que pide confirmarla. La primera vez Android pide
 * permitir que Ignis Tube instale apps (en la tele: Ajustes → Apps → Seguridad → Fuentes desconocidas). Android solo deja
 * instalar encima si el APK está firmado con la misma clave.
 */
object Instalador {
    /** Avance de la descarga (0–1), o null si no se descarga nada. */
    var progreso by mutableStateOf<Float?>(null); private set

    /** Null si se abrió el instalador; si no, qué hacer, para enseñarlo. */
    suspend fun instalar(ctx: Context, a: ArchivoPublicado): String? {
        if (progreso != null) return null
        if (!dev.arranque.musica.tube.RedYouTube.politica.permitida()) return "Sin Wi-Fi: con «Solo con Wi-Fi» la descarga espera a una red Wi-Fi"
        if (android.os.Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
            runCatching {
                ctx.startActivity(
                    Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            return "Permite que Ignis Tube instale apps (en la tele: Ajustes → Apps → Seguridad → Fuentes desconocidas) y vuelve a pulsar"
        }
        progreso = 0f
        return try {
            val archivo = withContext(Dispatchers.IO) { descargar(ctx, a) }
            val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.compartir", archivo)
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            "No se pudo descargar. Revisa la conexión e inténtalo otra vez"
        } finally {
            progreso = null
        }
    }

    /** En la carpeta «compartir» de la caché: la única que el FileProvider deja abrir al instalador. */
    private fun descargar(ctx: Context, a: ArchivoPublicado): java.io.File {
        val dir = java.io.File(ctx.cacheDir, "compartir").apply { mkdirs() }
        val destino = java.io.File(dir, if (Tele.enPc) "actualizacion.msi" else "actualizacion.apk")
        val c = URL(a.url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "IgnisTube")
            if (c.responseCode != 200) error("HTTP ${c.responseCode}")
            val total = c.contentLengthLong.takeIf { it > 0 } ?: a.bytes
            var leidos = 0L
            val huella = java.security.MessageDigest.getInstance("SHA-256")
            c.inputStream.use { entrada ->
                destino.outputStream().use { salida ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = entrada.read(buf)
                        if (n < 0) break
                        salida.write(buf, 0, n)
                        huella.update(buf, 0, n)
                        leidos += n
                        if (total > 0) progreso = (leidos.toFloat() / total).coerceIn(0f, 1f)
                    }
                }
            }
            if (a.bytes > 0 && leidos != a.bytes) error("Descarga incompleta")
            // GitHub publica la huella de cada archivo: si no es la misma, no se instala.
            val leida = huella.digest().joinToString("") { "%02x".format(it) }
            if (a.huella?.equals(leida, ignoreCase = true) == false) error("Descarga dañada")
            return destino
        } finally {
            c.disconnect()
        }
    }
}
