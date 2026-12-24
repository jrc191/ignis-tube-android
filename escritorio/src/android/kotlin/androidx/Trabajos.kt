@file:Suppress("unused", "UNUSED_PARAMETER")

package androidx.work

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/*
 * Los trabajos en segundo plano del móvil. En el PC se hacen mientras la app está abierta (también junto al reloj), sin prisa y de uno
 * en uno; los periódicos recuerdan cuándo se hicieron, así que cerrar y abrir la app no los repite.
 */

enum class NetworkType { CONNECTED, UNMETERED }
enum class ExistingPeriodicWorkPolicy { KEEP, UPDATE }
enum class ExistingWorkPolicy { KEEP, APPEND_OR_REPLACE }
class Data(private val m: Map<String, Any?>) { fun getBoolean(k: String, si: Boolean) = m[k] as? Boolean ?: si }
fun workDataOf(vararg p: Pair<String, Any?>) = Data(p.toMap())

class Constraints {
    class Builder {
        fun setRequiredNetworkType(t: NetworkType) = this
        fun setRequiresBatteryNotLow(si: Boolean) = this
        fun setRequiresCharging(si: Boolean) = this
        fun build() = Constraints()
    }
}

class WorkerParameters(internal val datos: Data)
abstract class CoroutineWorker(val applicationContext: Context, parametros: WorkerParameters) {
    enum class Result { BIEN, OTRA_VEZ; companion object { fun success() = BIEN; fun retry() = OTRA_VEZ } }
    val inputData = parametros.datos
    @Volatile var isStopped = false
        internal set
    abstract suspend fun doWork(): Result
}

class WorkRequest(internal val clase: Class<*>, internal val cadaMs: Long, internal val datos: Data)
class ConstructorTrabajo(private val clase: Class<*>, private val cadaMs: Long) {
    private var datos = Data(emptyMap())
    fun setConstraints(c: Constraints) = this
    fun setInputData(d: Data) = apply { datos = d }
    fun build() = WorkRequest(clase, cadaMs, datos)
}
@Suppress("FunctionName") inline fun <reified T : CoroutineWorker> PeriodicWorkRequestBuilder(cada: Long, u: TimeUnit) = ConstructorTrabajo(T::class.java, u.toMillis(cada))
@Suppress("FunctionName") inline fun <reified T : CoroutineWorker> OneTimeWorkRequestBuilder() = ConstructorTrabajo(T::class.java, 0)

class WorkManager private constructor(private val app: Context) {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    private val tareas = ConcurrentHashMap<String, Job>()
    private val prefs = app.getSharedPreferences("trabajos", Context.MODE_PRIVATE)

    fun cancelUniqueWork(n: String) { tareas.remove(n)?.cancel() }

    fun enqueueUniquePeriodicWork(n: String, p: ExistingPeriodicWorkPolicy, t: WorkRequest) {
        if (p == ExistingPeriodicWorkPolicy.KEEP && tareas[n]?.isActive == true) return
        cancelUniqueWork(n)
        tareas[n] = ambito.launch {
            delay(AL_ABRIR_MS)   // primero, que la app acabe de abrirse
            while (currentCoroutineContext().isActive) {
                val falta = prefs.getLong(n, 0) + t.cadaMs - System.currentTimeMillis()
                if (falta > 0) { delay(minOf(falta, t.cadaMs)); continue }
                if (hacer(t)) prefs.edit().putLong(n, System.currentTimeMillis()).apply() else delay(OTRA_VEZ_MS)
            }
        }
    }

    fun enqueueUniqueWork(n: String, p: ExistingWorkPolicy, t: WorkRequest) {
        val antes = tareas[n]?.takeIf { it.isActive }
        if (antes != null && p == ExistingWorkPolicy.KEEP) return
        tareas[n] = ambito.launch { antes?.join(); hacer(t) }
    }

    private suspend fun hacer(t: WorkRequest): Boolean = try {
        val w = t.clase.getConstructor(Context::class.java, WorkerParameters::class.java).newInstance(app, WorkerParameters(t.datos)) as CoroutineWorker
        try { w.doWork() == CoroutineWorker.Result.BIEN } finally { w.isStopped = true }
    } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { false }

    companion object {
        private const val AL_ABRIR_MS = 15_000L
        private const val OTRA_VEZ_MS = 30 * 60_000L
        @Volatile private var uno: WorkManager? = null
        fun getInstance(c: Context): WorkManager = uno ?: synchronized(this) { uno ?: WorkManager(c.applicationContext).also { uno = it } }
    }
}
