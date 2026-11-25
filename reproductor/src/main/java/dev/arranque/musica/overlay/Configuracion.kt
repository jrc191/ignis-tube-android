package dev.arranque.musica.overlay

import android.app.AppOpsManager
import android.content.Context
import android.os.Build
import android.os.Process
import android.provider.Settings

/**
 * Cómo se distribuye la app. El mini controlador flotante necesita permisos que Google Play no admite para una app de música,
 * así que solo existe en la versión que se instala por APK.
 *
 * AL PUBLICAR EN PLAY STORE: poner `PERMITE_OVERLAY = false` y quitar del manifiesto los permisos
 * SYSTEM_ALERT_WINDOW y PACKAGE_USAGE_STATS (lo ideal es hacerlo con un «product flavor»).
 */
object Distribucion {
    const val PERMITE_OVERLAY = true

    private fun desdePlayStore(contexto: Context): Boolean = try {
        val pm = contexto.packageManager
        val origen = if (Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(contexto.packageName).installingPackageName
        else @Suppress("DEPRECATION") pm.getInstallerPackageName(contexto.packageName)
        origen == "com.android.vending"
    } catch (_: Exception) {
        false
    }

    /** ¿Se ofrece la opción? No si la versión la desactiva o si la app se instaló desde Google Play. */
    fun overlayPermitido(contexto: Context) = PERMITE_OVERLAY && !desdePlayStore(contexto)
}

/** Aplicaciones de navegación conocidas (paquete → nombre) sobre las que se puede mostrar el mini controlador. */
object AppsNavegacion {
    val conocidas: Map<String, String> = linkedMapOf(
        "com.waze" to "Waze",
        "com.google.android.apps.maps" to "Google Maps",
        "com.google.android.apps.mapslite" to "Google Maps Go",
        "com.here.app.maps" to "HERE WeGo",
        "net.osmand" to "OsmAnd",
        "net.osmand.plus" to "OsmAnd+",
        "app.organicmaps" to "Organic Maps",
        "com.sygic.aura" to "Sygic",
        "com.tomtom.gplay.navapp" to "TomTom GO",
        "ru.yandex.yandexnavi" to "Yandex Navigator",
        "com.mapfactor.navigator" to "Navigator",
    )

    /** Las que están instaladas en este móvil. */
    fun instaladas(contexto: Context): List<Pair<String, String>> = conocidas.entries.filter {
        try { contexto.packageManager.getApplicationInfo(it.key, 0); true } catch (_: Exception) { false }
    }.map { it.key to it.value }
}

/** Ajustes del mini controlador (en las preferencias de la app). Todo empieza apagado: se activa solo con permiso explícito. */
object ConfigOverlay {
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("musica_ajustes", Context.MODE_PRIVATE)

    fun activo(c: Context) = prefs(c).getBoolean("overlay_activo", false)
    fun fijarActivo(c: Context, v: Boolean) = prefs(c).edit().putBoolean("overlay_activo", v).apply()

    fun cualquierApp(c: Context) = prefs(c).getBoolean("overlay_cualquiera", false)
    fun fijarCualquierApp(c: Context, v: Boolean) = prefs(c).edit().putBoolean("overlay_cualquiera", v).apply()

    fun apps(c: Context): Set<String> = prefs(c).getStringSet("overlay_apps", null)?.toSet() ?: emptySet()
    fun fijarApps(c: Context, v: Set<String>) = prefs(c).edit().putStringSet("overlay_apps", v.toSet()).apply()

    /** Opacidad de los botones (0,3 a 0,8: por encima de 0,8 Android 12 trata la ventana como opaca para los toques). */
    fun opacidad(c: Context) = prefs(c).getFloat("overlay_opacidad", 0.7f).coerceIn(0.3f, 0.8f)
    fun fijarOpacidad(c: Context, v: Float) = prefs(c).edit().putFloat("overlay_opacidad", v.coerceIn(0.3f, 0.8f)).apply()

    fun posicion(c: Context): Pair<Int, Int>? = prefs(c).let { if (it.contains("overlay_x")) it.getInt("overlay_x", 0) to it.getInt("overlay_y", 0) else null }
    fun fijarPosicion(c: Context, x: Int, y: Int) = prefs(c).edit().putInt("overlay_x", x).putInt("overlay_y", y).apply()
    fun restablecerPosicion(c: Context) = prefs(c).edit().remove("overlay_x").remove("overlay_y").apply()

    // Permisos especiales de Android: los concede el usuario en Ajustes del sistema, nunca la app.
    fun puedeDibujar(c: Context) = Settings.canDrawOverlays(c)
    fun usoConcedido(c: Context): Boolean = try {
        val ops = c.getSystemService(AppOpsManager::class.java)
        val modo = if (Build.VERSION.SDK_INT >= 29) ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
        else @Suppress("DEPRECATION") ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
        modo == AppOpsManager.MODE_ALLOWED
    } catch (_: Exception) {
        false
    }
    fun permisosConcedidos(c: Context) = puedeDibujar(c) && usoConcedido(c)
}
