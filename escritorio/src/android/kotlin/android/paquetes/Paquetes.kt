@file:Suppress("unused", "UNUSED_PARAMETER")

package android.content.pm

class ActivityInfo(val packageName: String, val name: String)
class ResolveInfo(val activityInfo: ActivityInfo)
class PackageInfo(val versionName: String?, val longVersionCode: Long, val versionCode: Int = longVersionCode.toInt())
class PackageManager {
    class NameNotFoundException : Exception()
    fun getPackageInfo(p: String, b: Int): PackageInfo =
        if (p.startsWith("dev.arranque")) PackageInfo(System.getProperty("ignis.version") ?: "0", (System.getProperty("ignis.ejecucion") ?: "0").toLong()) else throw NameNotFoundException()
    fun queryIntentActivities(i: android.content.Intent, b: Int): List<ResolveInfo> = emptyList()
    fun getApplicationIcon(p: String): android.graphics.drawable.Drawable = throw NameNotFoundException()
    fun canRequestPackageInstalls() = true
    companion object { const val PERMISSION_GRANTED = 0; const val PERMISSION_DENIED = -1 }
}
