package dev.arranque.musica.trabajo

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.arranque.musica.data.BaseMusica
import dev.arranque.musica.data.RepositorioSqlite
import dev.arranque.musica.presentation.ContenedorMusica
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Analiza poco a poco la biblioteca (tempo, tonalidad, final del sonido y dónde empieza el estribillo) para que
 * «Mezclar», «Quitar el silencio del final» y «Descubrir» no tengan que esperar. Las canciones nuevas, nada más añadirlas; el resto, con el móvil cargando. Siempre con
 * la batería no baja; cada vez trabaja unos minutos y sigue en la siguiente. Lo ya analizado no se repite.
 */
class AnalisisBiblioteca(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {
    override suspend fun doWork(): Result {
        // Con la app abierta se usa su repositorio (una sola conexión a la base); si no, uno propio sin arrancar el reproductor.
        val repo = ContenedorMusica.existente()?.let { it.biblioteca to it.analisis }
            ?: RepositorioSqlite(applicationContext, BaseMusica(applicationContext)).let { it to it }
        val (biblioteca, analisis) = repo
        val limite = System.currentTimeMillis() + MINUTOS_POR_VEZ * 60_000L   // WorkManager corta a los 10 min
        var quedan = false
        for (cancion in biblioteca.canciones.first()) {
            if (isStopped) break
            val analizar = analisis.necesitaAnalisis(cancion.id)
            val estribillo = analisis.necesitaEstribillo(cancion.id)
            if (!analizar && !estribillo) continue
            if (System.currentTimeMillis() > limite) { quedan = true; break }
            // Primero el análisis: con los compases, el estribillo entra con el «1».
            if (analizar) analisis.analizar(cancion, actualizar = true)
            if (estribillo) analisis.estribillo(cancion, actualizar = true)
        }
        // Las tandas tras añadir canciones (o tras mejorar los cálculos) siguen hasta acabar, una detrás de otra.
        if (quedan && inputData.getBoolean(SEGUIR, false)) analizarNuevas(applicationContext)
        return Result.success()
    }

    companion object {
        private const val PERIODICO = "analisis_biblioteca"
        private const val AHORA = "analisis_biblioteca_ahora"
        private const val NUEVAS = "analisis_biblioteca_nuevas"
        private const val SEGUIR = "seguir"
        private const val MINUTOS_POR_VEZ = 8

        private val alCargar = Constraints.Builder().setRequiresCharging(true).setRequiresBatteryNotLow(true).build()

        /** Activa (o quita) el análisis periódico mientras carga. Se puede llamar siempre: si ya está programado, no cambia. */
        fun programar(contexto: Context, activo: Boolean) {
            val wm = WorkManager.getInstance(contexto)
            // En la tele (Ignis Tube TV) analiza el móvil: aquí no se decodifica nada.
            if (!activo || dev.arranque.musica.tele.Tele.activa) { wm.cancelUniqueWork(PERIODICO); return }
            val peticion = PeriodicWorkRequestBuilder<AnalisisBiblioteca>(6, TimeUnit.HOURS).setConstraints(alCargar).build()
            wm.enqueueUniquePeriodicWork(PERIODICO, ExistingPeriodicWorkPolicy.KEEP, peticion)
        }

        /**
         * Tras una actualización que mejora los cálculos (intro, outro, compases...), la biblioteca se vuelve a analizar
         * poco a poco, como al añadir canciones. Lo de antes se sigue usando mientras tanto.
         */
        fun alActualizar(contexto: Context) {
            val prefs = contexto.getSharedPreferences("analisis", Context.MODE_PRIVATE)
            val version = dev.arranque.musica.data.AnalizadorArchivo.VERSION
            val estribillo = dev.arranque.musica.data.AnalizadorArchivo.VERSION_ESTRIBILLO
            if (prefs.getInt("version", 0) == version && prefs.getInt("version_estribillo", 0) == estribillo) return
            prefs.edit().putInt("version", version).putInt("version_estribillo", estribillo).apply()
            analizarNuevas(contexto)
        }

        /** Una tanda ahora mismo (aunque no esté cargando), si la batería no está baja. */
        fun analizarAhora(contexto: Context) {
            val peticion = OneTimeWorkRequestBuilder<AnalisisBiblioteca>()
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build()).build()
            WorkManager.getInstance(contexto).enqueueUniqueWork(AHORA, ExistingWorkPolicy.KEEP, peticion)
        }

        /**
         * Tras añadir canciones: una tanda en cuanto la batería no esté baja. Si ya hay una en marcha, esta va detrás
         * (la que está en marcha pudo empezar antes de que llegaran las nuevas).
         */
        fun analizarNuevas(contexto: Context) {
            if (dev.arranque.musica.tele.Tele.activa) return
            val peticion = OneTimeWorkRequestBuilder<AnalisisBiblioteca>()
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                .setInputData(androidx.work.workDataOf(SEGUIR to true)).build()
            WorkManager.getInstance(contexto).enqueueUniqueWork(NUEVAS, ExistingWorkPolicy.APPEND_OR_REPLACE, peticion)
        }
    }
}
